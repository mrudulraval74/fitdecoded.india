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
    /** Exact food-database entry the model matched, if any. */
    val dbName: String? = null,
    /** Household measure, e.g. "2 rotis" or "1 katori". */
    val portion: String = "",
    /** Set when the nutrition was computed from the app's food database instead of the AI's own estimate. */
    val foodId: Long? = null,
)

data class ScaleReading(val weightKg: Double, val confidence: Double, val rawText: String, val method: String)

data class ScaleReadResult(val reading: ScaleReading?, val hint: String? = null)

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
    private val owner: com.fitdecoded.india.owner.OwnerSync? = null,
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
                // The owner switched cloud AI off (or blocked this install): use the offline tools unless the user brought their own key.
                ownKey() == null && owner?.configured == true && (!owner.state.value.aiEnabled || owner.state.value.blocked) -> Availability.Offline
                geminiKey() == null && !usesProxy() -> Availability.NeedsKey(AiProvider.GEMINI)
                !s.cloudAiConsent -> Availability.NeedsConsent(AiProvider.GEMINI)
                else -> Availability.Ready(AiProvider.GEMINI)
            }
            AiProvider.OLLAMA -> Availability.Ready(AiProvider.OLLAMA)
        }
    }

    internal val appContext: Context get() = context

    /** The user's own key if they added one, otherwise the app's built-in key (null only if the build has none). */
    fun geminiKey(): String? = ownKey() ?: com.fitdecoded.india.BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() }

    private fun ownKey(): String? = secure.get(SecureStore.GEMINI_KEY)?.takeIf { it.isNotBlank() }

    /** Built-in AI goes through the owner's server (ai-proxy) unless the user added their own Gemini key. */
    private fun usesProxy(): Boolean = ownKey() == null && owner?.configured == true

    companion object {
        /**
         * True when AI works without the user adding a key: the build ships a Gemini key, or it can reach the
         * owner's ai-proxy server function (which holds the key server-side).
         */
        val hasBuiltInKey: Boolean get() = com.fitdecoded.india.BuildConfig.GEMINI_API_KEY.isNotBlank() ||
            (com.fitdecoded.india.BuildConfig.SUPABASE_URL.startsWith("https://") && com.fitdecoded.india.BuildConfig.SUPABASE_KEY.isNotBlank())
    }

    /** [feature] names the AI feature for the owner's usage reports and per-feature switches. */
    internal suspend fun client(vision: Boolean, feature: String = "other"): LlmClient? {
        val s = settings.current()
        if (availability() !is Availability.Ready) return null
        return when (s.aiProvider) {
            AiProvider.GEMINI -> if (usesProxy()) {
                com.fitdecoded.india.owner.ProxyLlmClient(owner!!, feature, geminiKey()?.let { GeminiClient(it, s.geminiModel) })
            } else GeminiClient(geminiKey()!!, s.geminiModel)
            AiProvider.OLLAMA -> OllamaClient(s.ollamaUrl, if (vision) s.ollamaVisionModel else s.ollamaModel)
            AiProvider.NONE -> null
        }
    }

    suspend fun providerName(): String = when ((availability() as? Availability.Ready)?.provider) {
        AiProvider.GEMINI -> "gemini"; AiProvider.OLLAMA -> "ollama"; else -> "rules"
    }

    internal fun toBase64(bmp: Bitmap, quality: Int = 80): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ---------------- Food photo recognition ----------------
    suspend fun analyseFood(image: Uri, dietNote: String): List<DetectedFood> {
        val c = client(vision = true, feature = "food_photo") ?: throw AiException("Food photo recognition needs an AI provider. Enable Gemini or Ollama in Settings › AI, or add foods manually.")
        val bmp = withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1280) }
            ?: throw AiException("Couldn't read that image")
        val foods = repo.foodDao.allFoods()
        // Most-used foods first so the list stays useful if it is ever cut short.
        val names = foods.sortedWith(compareByDescending<com.fitdecoded.india.data.db.FoodItem> { it.lastUsedAt ?: 0L }.thenBy { it.name })
            .map { it.name }.distinct().take(700)
        val raw = c.generate(FOOD_PHOTO_SYSTEM,
            "Identify each food in this meal photo and estimate its portion and nutrition. The user eats: $dietNote.\n\nFOOD DATABASE:\n" + names.joinToString("\n"),
            toBase64(bmp, quality = 88), json = true)
        return FoodJson.withDatabase(parseFoods(raw), foods)
    }

    internal fun parseFoods(raw: String): List<DetectedFood> = FoodJson.parse(raw)

    // ---------------- Typed food not in the database ----------------
    /** Estimates one typed food (e.g. "kaju kari nu shaak 1 katori"). Only the text is sent, never photos or history. */
    suspend fun estimateTypedFood(description: String, dietNote: String): com.fitdecoded.india.domain.AiFoodGuess {
        val c = client(vision = false, feature = "food_text") ?: throw AiException("AI estimates need an AI provider. Turn on Gemini or Ollama in Settings › AI, or create the food yourself.")
        val raw = c.generate(com.fitdecoded.india.domain.AiFoodGuesses.SYSTEM_PROMPT, com.fitdecoded.india.domain.AiFoodGuesses.prompt(description, dietNote), json = true)
        return com.fitdecoded.india.domain.AiFoodGuesses.parse(raw)
            ?: throw AiException("The AI couldn't estimate \"${description.trim()}\". Try adding a quantity (e.g. 1 katori) or create the food yourself.")
    }

    // ---------------- Weighing-scale OCR (on-device 7-seg + multi-pass ML Kit) ----------------
    /** Reads a scale display on-device with 7-segment vision + multi-pass ML Kit. Never auto-saved: user confirms. */
    suspend fun readScale(image: Uri): ScaleReading? = readScaleDetailed(image).reading

    suspend fun readScaleDetailed(image: Uri): ScaleReadResult {
        val bmp = withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1280) }
        val segReading = bmp?.let { withContext(Dispatchers.Default) { SevenSegmentScaleReader.read(it) } }

        val ocrCandidates = mutableListOf<Pair<String, Int>>()
        val ocrTexts = mutableListOf<String>()

        suspend fun runMlKit(input: InputImage) {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val result = try {
                suspendCancellableCoroutine { cont ->
                    recognizer.process(input).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
                }
            } finally {
                recognizer.close()
            }
            if (result.text.isNotBlank()) ocrTexts += result.text
            result.textBlocks.forEach { b ->
                b.lines.forEach { l ->
                    val lh = l.boundingBox?.height() ?: 0
                    if (l.text.isNotBlank()) ocrCandidates += l.text to lh
                    l.elements.forEach { e ->
                        if (e.text.isNotBlank()) ocrCandidates += e.text to (e.boundingBox?.height() ?: lh)
                    }
                }
            }
        }

        if (bmp != null) {
            runCatching { runMlKit(InputImage.fromBitmap(bmp, 0)) }
            val preMl = ScaleParser.best(ocrCandidates, ocrTexts.joinToString(" "))
            if (preMl == null || preMl.confidence < 0.80) {
                val dilated = withContext(Dispatchers.Default) { SevenSegmentScaleReader.createDilatedBwBitmap(bmp, brightForeground = true) }
                try {
                    runCatching { runMlKit(InputImage.fromBitmap(dilated, 0)) }
                } finally {
                    dilated.recycle()
                }
            }
        } else {
            val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, image) }
            runCatching { runMlKit(input) }
        }

        val fullText = ocrTexts.joinToString(" ")
        val mlReading = ScaleParser.best(ocrCandidates, fullText)?.copy(rawText = fullText.take(200))

        // Prefer 7-segment or ML Kit directly; boost confidence when both agree within 0.06 kg.
        val localBest = when {
            segReading != null && mlReading != null -> {
                if (kotlin.math.abs(segReading.weightKg - mlReading.weightKg) <= 0.06) {
                    val chosen = if (mlReading.rawText.contains('.')) mlReading else segReading
                    chosen.copy(confidence = maxOf(segReading.confidence, mlReading.confidence, 0.94))
                } else if (segReading.confidence >= mlReading.confidence) segReading else mlReading
            }
            segReading != null -> segReading
            mlReading != null -> mlReading
            else -> null
        }
        if (localBest != null) return ScaleReadResult(localBest)

        // Optional AI fallback when local computer vision could not extract digits.
        return when (val avail = availability()) {
            Availability.Offline -> ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Fill the frame with just the display and avoid glare, or enter manually.",
            )
            is Availability.NeedsKey -> ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Add a Gemini API key in Settings › AI for AI fallback, or enter manually.",
            )
            is Availability.NeedsConsent -> ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Turn on 'Allow sending data to Google' in Settings › AI for AI fallback, or enter manually.",
            )
            is Availability.Ready -> {
                val aiBmp = bmp ?: withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1024) }
                    ?: return ScaleReadResult(null, "Couldn't decode image for AI reading.")
                val c = client(vision = true, feature = "scale_read") ?: return ScaleReadResult(null)
                val raw = try {
                    c.generate(
                        "Read the exact weight number shown on a digital bathroom scale display (including both decimal digits if shown, e.g. 76.65). " +
                            "Return ONLY JSON {\"weight\":number|null,\"unit\":\"kg\"|\"lb\",\"confidence\":number 0-1}.",
                        "What exact weight does the scale show?",
                        toBase64(aiBmp),
                        json = true,
                    )
                } catch (e: Exception) {
                    return ScaleReadResult(null, "On-device scan missed and AI fallback failed (${e.message ?: "error"}). Enter weight manually.")
                }
                val parsed = runCatching {
                    val o = lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject
                    val w = o["weight"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                    val kg = if (o["unit"]?.jsonPrimitive?.content == "lb") w * 0.453592 else w
                    if (kg !in 25.0..300.0) null else ScaleReading(kg, (o["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.5).coerceIn(0.0, 1.0), raw.take(200), "ai")
                }.getOrNull()
                if (parsed != null) ScaleReadResult(parsed)
                else ScaleReadResult(null, "Couldn't find a valid weight reading in this photo. Enter manually.")
            }
        }
    }

    // ---------------- Workout plan builder ----------------
    /**
     * Builds a weekly plan from the user's choices. With an AI provider the model designs the plan but may only
     * use exercises from the allowed library list; its answer is validated. Without AI, or if the answer is
     * unusable, the offline rules engine builds it. The health summary (conditions, medicines, flagged vitals,
     * readiness) is sent so the plan avoids what could be unsafe; no name, email or contacts are sent.
     */
    suspend fun buildPlan(c: com.fitdecoded.india.domain.PlanBuilder.Choices, library: List<com.fitdecoded.india.data.db.Exercise>): com.fitdecoded.india.domain.PlanBuilder.Draft {
        val pb = com.fitdecoded.india.domain.PlanBuilder
        val client = client(vision = false, feature = "workout_plan") ?: return pb.rulesPlan(c, library)
        val allowed = pb.aiCandidates(pb.allowedExercises(c, library))
        val system = "You are an expert strength and conditioning coach designing a weekly gym plan for a fitness app. " +
            "Use ONLY exercise names copied exactly from the ALLOWED list. Respect the user's limitations: leave out anything that could aggravate them. " +
            "Order each day with big compound lifts first, then accessories, then core. Balance push and pull and train each muscle about twice a week where days allow. " +
            "Fit the session length (about 10 minutes per exercise). Use sensible sets (2-5), rep ranges and rest seconds for the goals; for timed holds the reps are seconds. " +
            "Return ONLY JSON: {\"name\":string,\"rationale\":[string],\"days\":[{\"name\":string,\"exercises\":[{\"name\":string,\"sets\":int,\"repMin\":int,\"repMax\":int,\"restSeconds\":int}]}]}. " +
            "Give exactly the requested number of training days and 3-5 short rationale points written to the user. " +
            HealthContext.RULES + " If the health context changes the plan, make one rationale point say how."
        val prompt = buildString {
            appendLine("Goals: ${c.goals.joinToString { it.label }}")
            appendLine("Experience: ${c.experience}")
            appendLine("Training days per week: ${c.daysPerWeek}")
            appendLine("Session length: ${c.minutes} minutes")
            appendLine("Location: ${c.location}; equipment: ${c.equipment.joinToString().ifBlank { "bodyweight only" }}")
            if (c.focus.isNotEmpty()) appendLine("Muscles to emphasise: ${c.focus.joinToString()}")
            if (c.limitations.isNotBlank()) appendLine("Injuries / limitations: ${c.limitations.take(200)}")
            if (c.notes.isNotBlank()) appendLine("Preferences: ${c.notes.take(300)}")
            appendLine(runCatching { HealthContext.build(repo) }.getOrDefault(""))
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
        val c = client(vision = false, feature = "recipes") ?: throw AiException("Turn on AI in Settings › AI to create new recipes. The recipe library works offline.")
        val allowed = RecipeAi.allowedFoods(foods.filter { !it.isCustom || it.kcalPer100 > 0 }, diet)
        val health = runCatching { HealthContext.build(repo) }.getOrDefault("")
        val deadline = System.currentTimeMillis() + 25_000L
        for (attempt in 0..1) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val raw = runCatching { kotlinx.coroutines.withTimeout(remaining) { c.generate(RecipeAi.system(diet) + " " + HealthContext.RULES, health + "\n" + RecipeAi.prompt(request, meal, allowed), json = true) } }.getOrNull()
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
        val c = client(vision = false, feature = "coach") ?: return CoachAnswer(offline, "offline", action)
        val health = runCatching { HealthContext.build(repo) }.getOrDefault("")
        val system = "You are FitDecoded's personal coach for an Indian user: a personal trainer, a dietitian and a careful first-aid / everyday-health helper in one. " +
            "For questions about the user's own numbers, answer ONLY from the DATA provided; never invent records, and if data is missing say so (missing is not zero). " +
            "For general training, nutrition or health questions you may use sound, mainstream evidence-based knowledge. " +
            "Training: give specific exercises, sets, reps and form cues matched to their goal, level and any pain they mention. " +
            "Diet: respect the user's diet type strictly (never suggest meat/fish/egg to vegetarians, nor dairy/egg/meat to vegans); prefer Indian foods with grams and protein. " +
            "Health: you are not a doctor and do not diagnose. Give safe first aid and self-care steps, what to avoid, and clear warning signs for seeing a doctor. " +
            "If anything suggests an emergency (chest pain, trouble breathing, stroke signs, severe bleeding, unconsciousness, seizure, severe allergic reaction, poisoning, snake bite, thoughts of self-harm) " +
            "start with: call 112 or 108 now (Tele-MANAS 14416 for mental-health crises). Only mention common over-the-counter medicines such as paracetamol or ORS and say to follow the label; " +
            "never give prescription drugs, antibiotics or doses beyond the label. Advise no training with fever or chest symptoms. " +
            HealthContext.RULES + " " +
            "Be warm, concise and practical, with short bullet points. Use kg, cm, kcal, g." + com.fitdecoded.india.ui.i18n.Translator.aiInstruction()
        val recentHistory = history.takeLast(6).joinToString("\n") { m ->
            "${if (m.isUser) "User" else "Coach"}: ${m.text.take(280)}"
        }
        val prompt = "DATA (from the user's FitDecoded app, today is ${java.time.LocalDate.now()}):\n$facts\n\n$health\n\n" +
            (if (recentHistory.isNotBlank()) "RECENT CONVERSATION:\n$recentHistory\n\n" else "") +
            (if (care != null) "FIRST-AID GUIDE THAT MAY BE RELEVANT (use it, don't contradict its warnings):\n$offline\n\n" else "OFFLINE ENGINE DRAFT ANSWER (computed from the same data):\n$offline\n\n") +
            "QUESTION: $question"
        return runCatching {
            kotlinx.coroutines.withTimeout(15_000L) { CoachAnswer(c.generate(system, prompt), providerName(), action) }
        }.getOrElse { CoachAnswer("$offline\n\n(AI unavailable: ${it.message ?: "timed out"}. Answer from the offline coach.)", "offline", action) }
    }

    /** Generic short text generation for insights; returns null when AI is not available. */
    suspend fun summarise(system: String, prompt: String): String? = client(vision = false, feature = "summary")?.let { runCatching { it.generate(system, prompt) }.getOrNull() }
}

/** Picks the most plausible body weight from OCR tokens: 1–2 decimal places, spaced decimals, or lb conversion. */
object ScaleParser {
    private val num = Regex("""(\d{2,3})(?:[.,](\d{1,2}))?""")
    private val fourDigitImplied = Regex("""\b([2-9]\d{3}|1\d{3}|2\d{3})\b""")

    fun best(tokens: List<Pair<String, Int>>, contextText: String = ""): ScaleReading? {
        val combinedContext = (contextText + " " + tokens.joinToString(" ") { it.first }).lowercase()
        val isLb = Regex("""\b(lb|lbs)\b""").containsMatchIn(combinedContext) &&
            !Regex("""\bkg\b""").containsMatchIn(combinedContext)

        fun normalizeToken(t: String): String {
            if (t.none { it.isDigit() } && !t.any { it in "OoIlSBZ" && t.any { ch -> ch == '.' || ch == ',' } }) {
                return t
            }
            return t
                .replace('O', '0').replace('o', '0')
                .replace('l', '1').replace('I', '1').replace('|', '1')
                .replace('S', '5').replace('B', '8')
                .replace(Regex("""(\d)\s*[.,]\s*(\d)"""), "$1.$2")
                .replace(Regex("""(?<=\d)\s+(?=\d)"""), "")
        }

        val parsed = tokens.flatMap { (t, h) ->
            val cleaned = normalizeToken(t)
            val explicit = num.findAll(cleaned).mapNotNull { m ->
                val dec = m.groupValues[2]
                val rawNum = (m.groupValues[1] + (dec.takeIf { it.isNotEmpty() }?.let { ".$it" } ?: "")).toDoubleOrNull()
                    ?: return@mapNotNull null
                val kg = if (isLb) rawNum * 0.453592 else rawNum
                if (kg in 25.0..300.0) Triple(kg, h, dec.isNotEmpty()) else null
            }.toList()
            val implied = if (explicit.any { it.third }) emptyList() else {
                fourDigitImplied.findAll(cleaned).mapNotNull { m ->
                    val raw = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                    val kg = (if (isLb) (raw / 100.0) * 0.453592 else (raw / 100.0))
                    if (kg in 25.0..99.99) Triple(kg, h - 1, true) else null
                }.toList()
            }
            explicit + implied
        }
        if (parsed.isEmpty()) return null
        val maxH = parsed.maxOf { it.second }.coerceAtLeast(1)
        val top = parsed.maxBy { it.second * 10 + (if (it.third) 5 else 0) }
        var conf = 0.52 + (if (top.third) 0.22 else 0.0) + (if (top.second >= maxH) 0.14 else 0.0)
        if (parsed.map { kotlin.math.round(it.first * 10) }.distinct().size > 2) conf -= 0.18
        return ScaleReading(top.first, conf.coerceIn(0.1, 0.95), "", "ocr")
    }
}

internal const val FOOD_PHOTO_SYSTEM = """You are an expert Indian dietitian estimating the nutrition of a meal from one photo.
Work in this order:
1. Look at the whole photo. Identify every separate food or drink, including chutney, raita, pickle, salad, papad and drinks. Use the specific common Indian name (e.g. "dal tadka", "jeera rice", "aloo gobi", "paneer butter masala"), not a generic word like "curry" or "vegetables". If a dish has visible oil, ghee, butter or cream, account for it in fat and kcal.
2. Estimate each portion in grams from visual cues: a steel katori holds about 150 g, a dinner plate is about 26 cm across, a roti is about 40 g, a tablespoon is about 15 g. Count pieces when you can (rotis, idlis, eggs, pieces of paneer).
3. If an item is the same food as an entry in the FOOD DATABASE list, put that exact entry text in "db_name"; otherwise set "db_name" to null. Only match the same food (e.g. "Dal tadka (homemade)" for dal tadka), never a merely similar one.
4. Give total nutrition for the estimated portion (not per 100 g). kcal must agree with 4*protein + 4*carbs + 9*fat within about 15%.
Return ONLY JSON:
{"items":[{"name":string,"db_name":string|null,"portion":string,"grams":number,"kcal":number,"protein":number,"carbs":number,"fat":number,"fibre":number,"confidence":number}]}
"portion" is a household measure such as "2 rotis" or "1 katori". "confidence" is 0-1: how sure you are of the identity of the food. If no food is visible return {"items":[]}."""

/** Parses the model's food JSON. Tolerates ```json fences and surrounding prose; clamps implausible values. */
object FoodJson {
    private val NUMBER = Regex("""-?\d+(\.\d+)?""")
    fun parse(raw: String): List<DetectedFood> = runCatching {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        require(a >= 0 && b > a)
        val root = lenientJson.parseToJsonElement(raw.substring(a, b + 1)).jsonObject
        (root["items"] ?: root["foods"])!!.jsonArray.mapNotNull { el ->
            val o = el.jsonObject
            // Models sometimes rename keys ("calories", "protein_g"); accept the common variants and numeric strings.
            fun d(vararg keys: String) = keys.firstNotNullOfOrNull { k -> o[k]?.jsonPrimitive?.content?.let { NUMBER.find(it)?.value?.toDoubleOrNull() } } ?: 0.0
            fun str(k: String) = o[k]?.jsonPrimitive?.takeIf { it.isString }?.content?.trim().orEmpty()
            val name = str("name")
            if (name.isEmpty()) return@mapNotNull null
            val protein = d("protein", "protein_g").coerceIn(0.0, 300.0)
            val carbs = d("carbs", "carbs_g", "carbohydrates").coerceIn(0.0, 600.0)
            val fat = d("fat", "fat_g").coerceIn(0.0, 300.0)
            var kcal = d("kcal", "calories", "energy_kcal").coerceIn(0.0, 5000.0)
            // Missing calories but known macros: derive them instead of logging a zero-calorie food.
            if (kcal <= 0.0) kcal = protein * 4 + carbs * 4 + fat * 9
            DetectedFood(name, d("grams", "weight_g", "grams_estimate").coerceIn(0.0, 3000.0), kcal, protein, carbs, fat,
                d("fibre", "fiber", "fibre_g").coerceIn(0.0, 100.0), d("confidence").coerceIn(0.0, 1.0),
                dbName = str("db_name").ifBlank { null }, portion = str("portion"))
        }
    }.getOrElse { throw AiException("The AI response couldn't be understood. Please add foods manually.") }

    /**
     * Where the model matched an entry in the food database, uses that entry's per-100 g values for its portion:
     * the database values are checked, while the model's own numbers are a guess. The AI keeps the portion size.
     */
    fun withDatabase(items: List<DetectedFood>, foods: List<com.fitdecoded.india.data.db.FoodItem>): List<DetectedFood> {
        val byName = foods.associateBy { it.name.lowercase().trim() }
        return items.map { d ->
            val f = d.dbName?.let { byName[it.lowercase().trim()] } ?: return@map d
            val grams = d.grams.takeIf { it > 0 } ?: f.servingGrams
            val k = grams / 100.0
            d.copy(name = f.name, grams = grams, kcal = f.kcalPer100 * k, protein = f.proteinPer100 * k, carbs = f.carbsPer100 * k,
                fat = f.fatPer100 * k, fibre = f.fibrePer100 * k, foodId = f.id)
        }
    }
}
