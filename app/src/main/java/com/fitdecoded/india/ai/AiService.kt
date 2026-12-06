package com.fitdecoded.india.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import com.fitdecoded.india.data.db.CoachMessage
import com.fitdecoded.india.data.prefs.AiProvider
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.data.prefs.SettingsStore
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Units
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A food detected in a photo. All numbers are AI ESTIMATES and must be confirmed by the user. */
data class DetectedFood(
    val name: String, val grams: Double, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double,
    val fibre: Double, val confidence: Double,
)

data class ScaleReading(val weightKg: Double, val confidence: Double, val rawText: String, val method: String)

/**
 * Orchestrates AI features with privacy rules:
 *  - Provider NONE: no network AI. OCR runs on-device (ML Kit). Coach uses the offline engine.
 *  - Provider GEMINI: requires explicit cloud consent; data/images are sent to Google only after consent.
 *  - Provider OLLAMA: requests go to the user's own server.
 */
class AiService(
    private val context: Context,
    private val settings: SettingsStore,
    private val secure: SecureStore,
    private val repo: FitRepository,
) {
    sealed interface Availability {
        data object Offline : Availability
        data class NeedsConsent(val provider: AiProvider) : Availability
        data class NeedsKey(val provider: AiProvider) : Availability
        data class Ready(val provider: AiProvider) : Availability
    }

    suspend fun availability(): Availability {
        val s = settings.current()
        return when (s.aiProvider) {
            AiProvider.NONE -> Availability.Offline
            AiProvider.GEMINI -> when {
                secure.get(SecureStore.GEMINI_KEY).isNullOrBlank() -> Availability.NeedsKey(AiProvider.GEMINI)
                !s.cloudAiConsent -> Availability.NeedsConsent(AiProvider.GEMINI)
                else -> Availability.Ready(AiProvider.GEMINI)
            }
            AiProvider.OLLAMA -> Availability.Ready(AiProvider.OLLAMA)
        }
    }

    internal suspend fun client(vision: Boolean): LlmClient? {
        val s = settings.current()
        if (availability() !is Availability.Ready) return null
        return when (s.aiProvider) {
            AiProvider.GEMINI -> GeminiClient(secure.get(SecureStore.GEMINI_KEY)!!, s.geminiModel)
            AiProvider.OLLAMA -> OllamaClient(s.ollamaUrl, if (vision) s.ollamaVisionModel else s.ollamaModel)
            AiProvider.NONE -> null
        }
    }

    suspend fun providerName(): String = when ((availability() as? Availability.Ready)?.provider) {
        AiProvider.GEMINI -> "gemini"; AiProvider.OLLAMA -> "ollama"; else -> "rules"
    }

    internal fun toBase64(bmp: Bitmap): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ---------------- Food photo recognition ----------------
    suspend fun analyseFood(image: Uri, dietNote: String): List<DetectedFood> {
        val c = client(vision = true) ?: throw AiException("Food photo recognition needs an AI provider. Enable Gemini or Ollama in Settings › AI, or add foods manually.")
        val bmp = withContext(Dispatchers.IO) { repo.let { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1024) } }
            ?: throw AiException("Couldn't read that image")
        val system = "You are a nutrition estimation assistant for an Indian fitness app. You estimate, you do not measure. " +
            "Return ONLY JSON: {\"items\":[{\"name\":string,\"grams\":number,\"kcal\":number,\"protein\":number,\"carbs\":number,\"fat\":number,\"fibre\":number,\"confidence\":number 0-1}]}. " +
            "Nutrition values are totals for the estimated portion, not per 100 g. Prefer common Indian dish names (e.g. roti, dal tadka, paneer bhurji). " +
            "If no food is visible return {\"items\":[]}."
        val raw = c.generate(system, "Identify each separate food item in this meal photo and estimate portion and nutrition. User diet: $dietNote.", toBase64(bmp), json = true)
        return parseFoods(raw)
    }

    internal fun parseFoods(raw: String): List<DetectedFood> = FoodJson.parse(raw)

    // ---------------- Weighing-scale OCR (on-device) ----------------
    /** Reads a scale display on-device with ML Kit. Never auto-saved: the user confirms or corrects. */
    suspend fun readScale(image: Uri): ScaleReading? {
        val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, image) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val result = try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(input).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally { recognizer.close() }
        val candidates = result.textBlocks.flatMap { b -> b.lines.flatMap { l -> l.elements.map { it.text to (it.boundingBox?.height() ?: 0) } } }
        val local = ScaleParser.best(candidates)
        if (local != null) return local.copy(rawText = result.text.take(200))
        // Optional AI fallback (only with consent / local server). Seven-segment digits often defeat OCR.
        val c = client(vision = true) ?: return null
        val bmp = withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1024) } ?: return null
        val raw = runCatching {
            c.generate("Read the number on a digital bathroom scale display. Return ONLY JSON {\"weight\":number|null,\"unit\":\"kg\"|\"lb\",\"confidence\":number 0-1}.",
                "What weight does the scale show?", toBase64(bmp), json = true)
        }.getOrNull() ?: return null
        return runCatching {
            val o = lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject
            val w = o["weight"]?.jsonPrimitive?.doubleOrNull ?: return null
            val kg = if (o["unit"]?.jsonPrimitive?.content == "lb") w * 0.453592 else w
            if (kg !in 25.0..300.0) null else ScaleReading(kg, (o["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.5).coerceIn(0.0, 1.0), raw.take(200), "ai")
        }.getOrNull()
    }

    // ---------------- Workout plan builder ----------------
    /**
     * Builds a weekly plan from the user's choices. With an AI provider the model designs the plan but may only
     * use exercises from the allowed library list; its answer is validated. Without AI, or if the answer is
     * unusable, the offline rules engine builds it. No name, email or health records are sent.
     */
    suspend fun buildPlan(c: com.fitdecoded.india.domain.PlanBuilder.Choices, library: List<com.fitdecoded.india.data.db.Exercise>): com.fitdecoded.india.domain.PlanBuilder.Draft {
        val pb = com.fitdecoded.india.domain.PlanBuilder
        val client = client(vision = false) ?: return pb.rulesPlan(c, library)
        val allowed = pb.aiCandidates(pb.allowedExercises(c, library))
        val system = "You are an expert strength and conditioning coach designing a weekly gym plan for a fitness app. " +
            "Use ONLY exercise names copied exactly from the ALLOWED list. Respect the user's limitations: leave out anything that could aggravate them. " +
            "Order each day with big compound lifts first, then accessories, then core. Balance push and pull and train each muscle about twice a week where days allow. " +
            "Fit the session length (about 10 minutes per exercise). Use sensible sets (2-5), rep ranges and rest seconds for the goals; for timed holds the reps are seconds. " +
            "Return ONLY JSON: {\"name\":string,\"rationale\":[string],\"days\":[{\"name\":string,\"exercises\":[{\"name\":string,\"sets\":int,\"repMin\":int,\"repMax\":int,\"restSeconds\":int}]}]}. " +
            "Give exactly the requested number of training days and 3-5 short rationale points written to the user."
        val prompt = buildString {
            appendLine("Goals: ${c.goals.joinToString { it.label }}")
            appendLine("Experience: ${c.experience}")
            appendLine("Training days per week: ${c.daysPerWeek}")
            appendLine("Session length: ${c.minutes} minutes")
            appendLine("Location: ${c.location}; equipment: ${c.equipment.joinToString().ifBlank { "bodyweight only" }}")
            if (c.focus.isNotEmpty()) appendLine("Muscles to emphasise: ${c.focus.joinToString()}")
            if (c.limitations.isNotBlank()) appendLine("Injuries / limitations: ${c.limitations.take(200)}")
            if (c.notes.isNotBlank()) appendLine("Preferences: ${c.notes.take(300)}")
            appendLine("ALLOWED exercises (name | muscle | equipment | level):")
            allowed.forEach { appendLine("${it.name} | ${it.primaryMuscle} | ${it.equipment} | ${it.difficulty}") }
        }
        val raw = try {
            kotlinx.coroutines.withTimeout(20_000L) { client.generate(system, prompt, json = true) }
        } catch (e: Exception) {
            return pb.rulesPlan(c, library).copy(source = "Smart rules (AI didn't respond)")
        }
        return parsePlan(c, raw, allowed, providerName()) ?: pb.rulesPlan(c, library).copy(source = "Smart rules (AI answer wasn't usable)")
    }

    internal fun parsePlan(c: com.fitdecoded.india.domain.PlanBuilder.Choices, raw: String, allowed: List<com.fitdecoded.india.data.db.Exercise>, provider: String): com.fitdecoded.india.domain.PlanBuilder.Draft? = runCatching {
        val pb = com.fitdecoded.india.domain.PlanBuilder
        val o = lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject
        fun kotlinx.serialization.json.JsonObject.int(k: String, d: Int) = this[k]?.jsonPrimitive?.content?.toDoubleOrNull()?.toInt() ?: d
        val days = o["days"]!!.jsonArray.map { dEl ->
            val d = dEl.jsonObject
            (d["name"]?.jsonPrimitive?.content ?: "Day") to d["exercises"]!!.jsonArray.map { xEl ->
                val x = xEl.jsonObject
                com.fitdecoded.india.domain.PlanBuilder.RawItem(x["name"]?.jsonPrimitive?.content.orEmpty(), x.int("sets", 3), x.int("repMin", 8), x.int("repMax", 12), x.int("restSeconds", 90))
            }
        }
        val rationale = o["rationale"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        pb.validate(c, o["name"]?.jsonPrimitive?.content.orEmpty(), days, rationale, allowed,
            "AI coach (${if (provider == "gemini") "Gemini" else "Ollama"})")
    }.getOrNull()

    // ---------------- Recipes ----------------
    /** Creates a recipe that fits [diet], using only the user's foods. Tries twice; throws with a friendly message if AI is off or fails. */
    suspend fun generateRecipe(request: String, meal: String?, diet: com.fitdecoded.india.domain.DietType, foods: List<com.fitdecoded.india.data.db.FoodItem>): RecipeAi.Generated {
        val c = client(vision = false) ?: throw AiException("Turn on AI in Settings › AI to create new recipes. The recipe library works offline.")
        val allowed = RecipeAi.allowedFoods(foods.filter { !it.isCustom || it.kcalPer100 > 0 }, diet)
        val deadline = System.currentTimeMillis() + 20_000L
        for (attempt in 0..1) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val raw = runCatching { kotlinx.coroutines.withTimeout(remaining) { c.generate(RecipeAi.system(diet), RecipeAi.prompt(request, meal, allowed), json = true) } }.getOrNull()
                ?: break // Network timeout or transport error — avoid stacking another blocking call
            RecipeAi.parse(raw, allowed, diet, meal)?.let { return it }
        }
        throw AiException("The AI couldn't make a recipe that fits your diet this time. Try again or reword your request.")
    }

    // ---------------- Coach ----------------
    @Serializable
    data class CoachAction(
        val kind: String,     // water | weight | food | nav
        val label: String,
        val amount: Double = 0.0,
        val mealType: String = "EVENING_SNACK",
        val query: String = "",
    ) {
        fun encode(): String = lenientJson.encodeToString(this)

        companion object {
            fun decode(raw: String?): CoachAction? =
                raw?.takeIf { it.isNotBlank() }?.let { runCatching { lenientJson.decodeFromString<CoachAction>(it) }.getOrNull() }
        }
    }

    data class CoachAnswer(val text: String, val source: String, val action: CoachAction? = null)

    /** Detects safe, user-confirmable logging or navigation intents in natural requests. */
    internal fun detectAction(question: String): CoachAction? {
        val q = question.trim()
        val lower = q.lowercase()
        Regex("""(?:log|add|drank|drink)\s+(\d+(?:\.\d+)?)\s*(ml|l|liter|litre)s?\b.*water""").find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let null
            val ml = if (m.groupValues[2].startsWith("l")) v * 1000.0 else v
            if (ml in 50.0..3000.0) return CoachAction("water", "Log ${ml.toInt()} ml water", amount = ml)
        }
        Regex("""(?:log|add|drank|drink)\s+(\d+(?:\.\d+)?)\s*ml\b""").find(lower)?.let { m ->
            val ml = m.groupValues[1].toDoubleOrNull() ?: return@let null
            if (ml in 50.0..3000.0) return CoachAction("water", "Log ${ml.toInt()} ml water", amount = ml)
        }
        Regex("""(?:log|record|weight\s+is)\s+(\d{2,3}(?:\.\d+)?)\s*(kg|lb|lbs)""").find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return@let null
            val kg = if (m.groupValues[2].startsWith("lb")) Units.displayToKg(v, "imperial") else v
            if (kg in 25.0..300.0) return CoachAction("weight", "Log ${"%.1f".format(kg)} kg weigh-in", amount = kg)
        }
        Regex("""^(?:log|ate|had|i ate)\s+(.{3,80})$""", RegexOption.IGNORE_CASE).find(q)?.let { m ->
            val foodPart = m.groupValues[1].trim()
            if (!lower.contains("water") && !lower.contains("weight") && !lower.contains("kg") && !lower.contains("workout")) {
                return CoachAction("food", "Parse & log \"$foodPart\"", query = foodPart)
            }
        }
        if (lower.contains("breath") || lower.contains("calm down") || lower.contains("4-7-8") || lower.contains("stretch")) {
            return CoachAction("nav", "Open guided Breathwork & mobility", query = "breathwork")
        }
        if (lower.contains("blood pressure") || lower.contains("hba1c") || lower.contains("vitamin d") || lower.contains("b12") || lower.contains("biomarker")) {
            return CoachAction("nav", "Open Vitals & blood labs", query = "biomarkers")
        }
        return null
    }

    /** Answers using the user's real data + recent conversation history. */
    suspend fun ask(question: String, history: List<CoachMessage> = emptyList()): CoachAnswer {
        val action = detectAction(question)
        val engine = CoachEngine(repo)
        val facts = engine.factSheet()
        val care = com.fitdecoded.india.domain.CareGuide.match(question)
        val offline = if (action != null && care == null) {
            when (action.kind) {
                "water", "weight", "food" -> "I prepared a quick log entry for you (${action.label}). Tap Confirm below to save it to your log."
                else -> engine.answer(question)
            }
        } else {
            care?.let { com.fitdecoded.india.domain.CareGuide.format(it) } ?: engine.answer(question)
        }
        val c = client(vision = false) ?: return CoachAnswer(offline, "offline", action)
        val system = "You are FitDecoded's personal coach for an Indian user: a personal trainer, a dietitian and a careful first-aid / everyday-health helper in one. " +
            "For questions about the user's own numbers, answer ONLY from the DATA provided; never invent records, and if data is missing say so (missing is not zero). " +
            "For general training, nutrition or health questions you may use sound, mainstream evidence-based knowledge. " +
            "Training: give specific exercises, sets, reps and form cues matched to their goal, level and any pain they mention. " +
            "Diet: respect the user's diet type strictly (never suggest meat/fish/egg to vegetarians, nor dairy/egg/meat to vegans); prefer Indian foods with grams and protein. " +
            "Health: you are not a doctor and do not diagnose. Give safe first aid and self-care steps, what to avoid, and clear warning signs for seeing a doctor. " +
            "If anything suggests an emergency (chest pain, trouble breathing, stroke signs, severe bleeding, unconsciousness, seizure, severe allergic reaction, poisoning, snake bite, thoughts of self-harm) " +
            "start with: call 112 or 108 now (Tele-MANAS 14416 for mental-health crises). Only mention common over-the-counter medicines such as paracetamol or ORS and say to follow the label; " +
            "never give prescription drugs, antibiotics or doses beyond the label. Advise no training with fever or chest symptoms. " +
            "Be warm, concise and practical, with short bullet points. Use kg, cm, kcal, g." + com.fitdecoded.india.ui.i18n.Translator.aiInstruction()
        val recentHistory = history.takeLast(6).joinToString("\n") { m ->
            "${if (m.isUser) "User" else "Coach"}: ${m.text.take(280)}"
        }
        val prompt = "DATA (from the user's FitDecoded app, today is ${java.time.LocalDate.now()}):\n$facts\n\n" +
            (if (recentHistory.isNotBlank()) "RECENT CONVERSATION:\n$recentHistory\n\n" else "") +
            (if (care != null) "FIRST-AID GUIDE THAT MAY BE RELEVANT (use it, don't contradict its warnings):\n$offline\n\n" else "OFFLINE ENGINE DRAFT ANSWER (computed from the same data):\n$offline\n\n") +
            "QUESTION: $question"
        return runCatching {
            kotlinx.coroutines.withTimeout(15_000L) { CoachAnswer(c.generate(system, prompt), providerName(), action) }
        }.getOrElse { CoachAnswer("$offline\n\n(AI unavailable: ${it.message ?: "timed out"}. Answer from the offline coach.)", "offline", action) }
    }

    /** Generic short text generation for insights; returns null when AI is not available. */
    suspend fun summarise(system: String, prompt: String): String? = client(vision = false)?.let { runCatching { it.generate(system, prompt) }.getOrNull() }
}

/** Picks the most plausible body weight from OCR tokens: a 25–300 number with decimals, preferring the tallest text. */
object ScaleParser {
    private val num = Regex("""(\d{2,3})(?:[.,](\d))?""")

    fun best(tokens: List<Pair<String, Int>>): ScaleReading? {
        val parsed = tokens.flatMap { (t, h) ->
            val cleaned = t.replace('O', '0').replace('o', '0').replace('l', '1').replace('I', '1').replace('S', '5')
            num.findAll(cleaned).mapNotNull { m ->
                val v = (m.groupValues[1] + (m.groupValues[2].takeIf { it.isNotEmpty() }?.let { ".$it" } ?: "")).toDoubleOrNull()
                if (v != null && v in 25.0..300.0) Triple(v, h, m.groupValues[2].isNotEmpty()) else null
            }.toList()
        }
        if (parsed.isEmpty()) return null
        val maxH = parsed.maxOf { it.second }.coerceAtLeast(1)
        val top = parsed.maxBy { it.second * 10 + (if (it.third) 5 else 0) }
        var conf = 0.5 + (if (top.third) 0.2 else 0.0) + (if (top.second >= maxH) 0.15 else 0.0)
        if (parsed.map { it.first }.distinct().size > 2) conf -= 0.2
        return ScaleReading(top.first, conf.coerceIn(0.1, 0.95), "", "ocr")
    }
}

/** Parses the model's food JSON. Tolerates ```json fences and surrounding prose; clamps implausible values. */
object FoodJson {
    fun parse(raw: String): List<DetectedFood> = runCatching {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        require(a >= 0 && b > a)
        val root = lenientJson.parseToJsonElement(raw.substring(a, b + 1)).jsonObject
        root["items"]!!.jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            fun d(k: String) = o[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val name = o["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (name.isEmpty()) null else DetectedFood(name, d("grams").coerceIn(0.0, 3000.0), d("kcal").coerceIn(0.0, 5000.0),
                d("protein").coerceIn(0.0, 300.0), d("carbs").coerceIn(0.0, 600.0), d("fat").coerceIn(0.0, 300.0), d("fibre").coerceIn(0.0, 100.0),
                d("confidence").coerceIn(0.0, 1.0))
        }
    }.getOrElse { throw AiException("The AI response couldn't be understood. Please add foods manually.") }
}
