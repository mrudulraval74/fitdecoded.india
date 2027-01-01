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
    /** For loose dry foods (mamra, chana, sev): the space the pile takes, and the pieces counted. 0 when not given. */
    val volumeMl: Double = 0.0,
    val count: Double = 0.0,
)

data class ScaleReading(val weightKg: Double, val confidence: Double, val rawText: String, val method: String)

data class ScaleReadResult(val reading: ScaleReading?, val hint: String? = null)

/**
 * Orchestrates AI features with privacy rules. AI is set up and managed by the owner only (owner console › AI:
 * on/off, model, fallbacks, limits, per-feature switches); there is nothing to configure in the app.
 *  - Requests go through the owner's server (ai-proxy) to Google Gemini, and only after the user's cloud consent.
 *  - Without consent, or when the owner pauses AI, the offline tools are used (on-device OCR, offline coach, rules).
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
        return when {
            // The owner switched AI off or blocked this install: the offline tools take over.
            owner?.configured == true && (!owner.state.value.aiEnabled || owner.state.value.blocked) -> Availability.Offline
            !usesProxy() && geminiKey() == null -> Availability.Offline
            !s.cloudAiConsent -> Availability.NeedsConsent(AiProvider.GEMINI)
            else -> Availability.Ready(AiProvider.GEMINI)
        }
    }

    /** True when the owner has AI switched on for this install (whatever the user's consent). */
    fun ownerAllowsAi(): Boolean = owner?.configured != true || (owner.state.value.aiEnabled && !owner.state.value.blocked)

    internal val appContext: Context get() = context

    /** The build's own key, used only as a fallback while the owner's server can't be reached (null if the build has none). */
    fun geminiKey(): String? = com.fitdecoded.india.BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() }

    /** AI goes through the owner's server (ai-proxy), which uses the model and limits set in the owner console. */
    private fun usesProxy(): Boolean = owner?.configured == true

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
        if (availability() !is Availability.Ready) return null
        val fallbackModel = com.fitdecoded.india.data.prefs.Settings().geminiModel
        return if (usesProxy()) {
            com.fitdecoded.india.owner.ProxyLlmClient(owner!!, feature, geminiKey()?.let { GeminiClient(it, fallbackModel) })
        } else GeminiClient(geminiKey()!!, fallbackModel)
    }

    suspend fun providerName(): String = if (availability() is Availability.Ready) "gemini" else "rules"

    internal fun toBase64(bmp: Bitmap, quality: Int = 80): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ---------------- Food photo recognition ----------------
    suspend fun analyseFood(image: Uri, dietNote: String): List<DetectedFood> {
        val c = client(vision = true, feature = "food_photo") ?: throw AiException("Food photo recognition needs AI. Allow AI features in Settings › Privacy & data › AI features, or add foods manually.")
        val bmp = withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1280) }
            ?: throw AiException("Couldn't read that image")
        val foods = repo.foodDao.allFoods()
        // Keep the vision request small. The app matches detected names locally against the full food set
        // and replaces model nutrition with the stored values whenever a safe match is found.
        val raw = c.generate(FOOD_PHOTO_SYSTEM,
            "Identify foods in this meal photo and estimate portions. User diet: $dietNote.",
            toBase64(bmp, quality = 82), json = true, maxOutputTokens = 1024)
        return FoodJson.withDatabase(FoodJson.withLooseWeights(parseFoods(raw)), foods)
    }

    internal fun parseFoods(raw: String): List<DetectedFood> = FoodJson.parse(raw)

    // ---------------- Typed food not in the database ----------------
    /**
     * Looks up one typed food that isn't in the list (e.g. "kaju kari nu shaak 1 katori", "Too Yumm multigrain chips"): the
     * AI searches the internet for its values, or estimates them when the server can't search. Only the text is sent,
     * never photos or history.
     */
    suspend fun estimateTypedFood(description: String, dietNote: String): com.fitdecoded.india.domain.AiFoodGuess {
        val c = client(vision = false, feature = "food_web") ?: throw AiException("AI estimates need AI. Allow AI features in Settings › Privacy & data › AI features, or create the food yourself.")
        val raw = c.generate(com.fitdecoded.india.domain.AiFoodGuesses.SYSTEM_PROMPT, com.fitdecoded.india.domain.AiFoodGuesses.prompt(description, dietNote), json = true)
        val web = (c as? com.fitdecoded.india.owner.ProxyLlmClient)?.lastWeb
        return com.fitdecoded.india.domain.AiFoodGuesses.parse(raw)?.copy(web = web)
            ?: throw AiException("The AI couldn't estimate \"${description.trim()}\". Try adding a quantity (e.g. 1 katori) or create the food yourself.")
    }

    // ---------------- Weighing-scale OCR (on-device 7-seg + multi-pass ML Kit) ----------------
    /** Reads a scale display on-device with 7-segment vision + multi-pass ML Kit. Never auto-saved: user confirms. */
    suspend fun readScale(image: Uri): ScaleReading? = readScaleDetailed(image).reading

    suspend fun readScaleDetailed(image: Uri): ScaleReadResult {
        val bmp = withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1280) }
        // The last saved weigh-in lets us reject numbers that can't be today's weight (e.g. a printed "MAX 180kg").
        val recentKg = runCatching { repo.weightDao.latest()?.weightKg }.getOrNull()
        val segReading = bmp?.let { withContext(Dispatchers.Default) { SevenSegmentScaleReader.read(it) } }

        val candidates = mutableListOf<ScaleReading>()
        var errorShown = false
        segReading?.let { candidates += it }

        /** Runs one ML Kit pass and adds its best weight. The input's rotation tells ML Kit how far to turn the photo upright. */
        suspend fun runMlKit(input: InputImage) {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val result = try {
                suspendCancellableCoroutine { cont ->
                    recognizer.process(input).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
                }
            } finally {
                recognizer.close()
            }
            val tokens = mutableListOf<Pair<String, Int>>()
            result.textBlocks.forEach { b ->
                b.lines.forEach { l ->
                    val lh = l.boundingBox?.height() ?: 0
                    if (l.text.isNotBlank()) tokens += l.text to lh
                    l.elements.forEach { e ->
                        if (e.text.isNotBlank()) tokens += e.text to (e.boundingBox?.height() ?: lh)
                    }
                }
            }
            if (ScaleParser.showsError(tokens.map { it.first })) errorShown = true
            ScaleParser.best(tokens, result.text)?.let { candidates += it.copy(rawText = result.text.take(200)) }
        }

        fun settled(): Boolean = ScaleParser.choose(candidates, recentKg)?.let { !it.farFromRecent && it.reading.confidence >= ScaleParser.CLEAR } == true

        if (bmp != null) {
            runCatching { runMlKit(InputImage.fromBitmap(bmp, 0)) }
            if (!settled()) {
                // Thresholded copies help with thin 7-segment digits: glowing LEDs and black-digit LCDs.
                for (bright in listOf(true, false)) {
                    if (settled()) break
                    val dilated = withContext(Dispatchers.Default) { SevenSegmentScaleReader.createDilatedBwBitmap(bmp, brightForeground = bright) }
                    try {
                        runCatching { runMlKit(InputImage.fromBitmap(dilated, 0)) }
                    } finally {
                        dilated.recycle()
                    }
                }
            }
            // Photo taken sideways or from the far side of the scale: try it turned.
            for (rotation in listOf(90, 270, 180)) {
                if (settled()) break
                runCatching { runMlKit(InputImage.fromBitmap(bmp, rotation)) }
            }
        } else {
            val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, image) }
            runCatching { runMlKit(input) }
        }

        val local = ScaleParser.choose(candidates, recentKg)?.takeUnless(ScaleParser::isPrintedNumber)
        if (local != null && settled()) return ScaleReadResult(local.reading)

        // Nobody on the scale yet, or an error: say so instead of guessing a weight (and don't use up an AI read).
        if (local == null) {
            val idle = bmp?.let { withContext(Dispatchers.Default) { SevenSegmentScaleReader.readIdle(it) } }
            if (idle != null) return ScaleReadResult(null, ScaleParser.idleHint("${idle} kg"))
            if (errorShown) return ScaleReadResult(null, ScaleParser.idleHint("Err"))
        }

        fun farHint(r: ScaleReading) = "Read ${"%.1f".format(java.util.Locale.US, r.weightKg)} kg, which is far from your last weigh-in" +
            (recentKg?.let { " (${"%.1f".format(java.util.Locale.US, it)} kg)" } ?: "") +
            ". Check it matches the display. Tip: hold the phone straight above the display, not from the side, and ignore the MAX label."

        fun checkHint(c: ScaleParser.Choice) = if (c.farFromRecent) farHint(c.reading) else
            "Not sure about this number. Check every digit and the decimal point against the display. Tip: move closer so the display fills the photo."

        // Optional AI fallback when local computer vision could not extract digits, wasn't sure, or only found an unlikely number.
        return when (val avail = availability()) {
            Availability.Offline -> local?.let { ScaleReadResult(it.reading, checkHint(it)) } ?: ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Fill the frame with just the display and avoid glare, or enter manually.",
            )
            is Availability.NeedsKey -> local?.let { ScaleReadResult(it.reading, checkHint(it)) } ?: ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Enter it manually.",
            )
            is Availability.NeedsConsent -> local?.let { ScaleReadResult(it.reading, checkHint(it)) } ?: ScaleReadResult(
                null,
                "Couldn't read a weight on-device. Allow AI features in Settings › Privacy & data › AI features for an AI fallback, or enter it manually.",
            )
            is Availability.Ready -> {
                val localResult = local?.let { ScaleReadResult(it.reading, checkHint(it)) }
                val aiBmp = bmp ?: withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(context).decodeScaled(image, 1024) }
                    ?: return localResult ?: ScaleReadResult(null, "Couldn't decode image for AI reading.")
                val c = client(vision = true, feature = "scale_read") ?: return localResult ?: ScaleReadResult(null)
                val raw = try {
                    c.generate(
                        "Read the exact weight number shown on the digital display of a bathroom scale (including both decimal digits if shown, e.g. 76.65). " +
                            "The photo may be sideways or upside down: turn it in your head before reading. The display may have light or dark digits. " +
                            "Ignore numbers printed on the scale body, such as the maximum capacity (e.g. 'MAX 180kg') or the division ('d=100g'). " +
                            "If the display shows an error, dashes, or 0.0, the weight is null. " +
                            "Return ONLY JSON {\"display\":string (exactly what the display shows, e.g. \"76.65\", \"0.0\", \"Err\", or \"\" if unreadable),\"weight\":number|null,\"unit\":\"kg\"|\"lb\",\"confidence\":number 0-1}.",
                        "What exact weight does the scale display show?",
                        toBase64(aiBmp),
                        json = true,
                    )
                } catch (e: Exception) {
                    return localResult ?: ScaleReadResult(null, "On-device scan missed and AI fallback failed (${e.message ?: "error"}). Enter weight manually.")
                }
                val answer = runCatching { lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject }.getOrNull()
                val parsed = runCatching {
                    val o = answer ?: return@runCatching null
                    val w = o["weight"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                    val kg = if (o["unit"]?.jsonPrimitive?.content == "lb") w * 0.453592 else w
                    if (kg !in 25.0..300.0) null else ScaleReading(kg, (o["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.5).coerceIn(0.0, 1.0), raw.take(200), "ai")
                }.getOrNull()
                when {
                    parsed != null && ScaleParser.plausible(parsed.weightKg, recentKg) -> ScaleReadResult(parsed)
                    // The AI saw the display and it holds no weight, so an unlikely number read from elsewhere in the photo is wrong.
                    parsed == null && local?.farFromRecent != false && ScaleParser.isIdleDisplay(answer?.get("display")?.jsonPrimitive?.content) ->
                        ScaleReadResult(null, ScaleParser.idleHint(answer?.get("display")?.jsonPrimitive?.content.orEmpty().trim().take(12)))
                    localResult != null -> localResult
                    parsed != null -> ScaleReadResult(parsed.copy(confidence = minOf(parsed.confidence, 0.4)), farHint(parsed))
                    else -> ScaleReadResult(null, "Couldn't find a valid weight reading in this photo. Enter manually.")
                }
            }
        }
    }

    // ---------------- Workout plan builder ----------------
    /**
     * The AI's weekly plan, or an error the user can read. Used where a plan must be made by the AI or not at all
     * (challenges and transformation programs); [buildPlan] is the version that falls back to the offline rules.
     */
    suspend fun generateWorkoutPlan(c: com.fitdecoded.india.domain.PlanBuilder.Choices, library: List<com.fitdecoded.india.data.db.Exercise>): com.fitdecoded.india.domain.PlanBuilder.Draft {
        val client = client(vision = false, feature = "workout_plan")
            ?: throw AiException("Workout plans for challenges are made with AI, which is off right now. Allow AI features in Settings › Privacy & data › AI features.")
        return askForPlan(client, c, library) ?: throw AiException("The AI couldn't finish your workout plan this time. Please try again.")
    }

    /**
     * Builds a weekly plan from the user's choices. With an AI provider the model designs the plan but may only
     * use exercises from the allowed library list; its answer is validated. Without AI, or if the answer is
     * unusable, the offline rules engine builds it. The health summary (conditions, medicines, flagged vitals,
     * readiness) is sent so the plan avoids what could be unsafe; no name, email or contacts are sent.
     */
    suspend fun buildPlan(c: com.fitdecoded.india.domain.PlanBuilder.Choices, library: List<com.fitdecoded.india.data.db.Exercise>): com.fitdecoded.india.domain.PlanBuilder.Draft {
        val pb = com.fitdecoded.india.domain.PlanBuilder
        val client = client(vision = false, feature = "workout_plan") ?: return pb.rulesPlan(c, library)
        return try {
            askForPlan(client, c, library) ?: pb.rulesPlan(c, library).copy(source = "Smart rules (AI answer wasn't usable)")
        } catch (e: AiException) {
            pb.rulesPlan(c, library).copy(source = "Smart rules (AI didn't respond)")
        }
    }

    /** Asks the AI for a plan and checks it. Null if the answer isn't usable; throws [AiException] if there was no answer. */
    private suspend fun askForPlan(client: LlmClient, c: com.fitdecoded.india.domain.PlanBuilder.Choices, library: List<com.fitdecoded.india.data.db.Exercise>): com.fitdecoded.india.domain.PlanBuilder.Draft? {
        val pb = com.fitdecoded.india.domain.PlanBuilder
        val allowed = pb.aiCandidates(pb.allowedExercises(c, library))
        val system = "You are an expert strength and conditioning coach designing a weekly gym plan for a fitness app. " +
            "Use ONLY exercise names copied exactly from the ALLOWED list. Respect the user's limitations: leave out anything that could aggravate them. " +
            "Use beginner-friendly plain language for workout-day names, such as 'Chest, back & arms', 'Back & biceps', and 'Legs & core'. Do not use 'push day', 'pull day', or 'upper/lower split' as day names. " +
            "Order each day with big compound lifts first, then accessories, then core. The app adds a mobility warm-up and yoga cooldown stretches itself, so don't list stretches. Balance the muscles worked and train each muscle about twice a week where days allow. " +
            "Fit the session length (about 10 minutes per exercise). Use sensible sets (2-5), rep ranges and rest seconds for the goals; for timed holds the reps are seconds. " +
            "Return ONLY JSON: {\"name\":string,\"rationale\":[string],\"days\":[{\"name\":string,\"exercises\":[{\"name\":string,\"sets\":int,\"repMin\":int,\"repMax\":int,\"restSeconds\":int}]}]}. " +
            "Give exactly the requested number of training days and 3-5 short rationale points written to the user. " +
            HealthContext.RULES + " If the health context changes the plan, make one rationale point say how."
        val prompt = buildString {
            appendLine("Goals: ${c.goals.joinToString { it.label }}")
            appendLine("Experience: ${c.experience}")
            if (c.fitnessLevel.isNotBlank()) appendLine("Current fitness level: ${c.fitnessLevel}")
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
            kotlinx.coroutines.withTimeoutOrNull(90_000L) { client.generate(system, prompt, json = true) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException("The AI couldn't make your workout plan (${e.message ?: "no answer"}). Please try again.")
        } ?: throw AiException("The AI took too long to make your workout plan. Please try again.")
        return parsePlan(c, raw, allowed, providerName())?.let { pb.withStretches(c, it, library) }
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
            "AI coach")
    }.getOrNull()

    // ---------------- Recipes ----------------
    /** Creates a recipe that fits [diet], using only the user's foods. Tries twice; throws with a friendly message if AI is off or fails. */
    suspend fun generateRecipe(request: String, meal: String?, diet: com.fitdecoded.india.domain.DietType, foods: List<com.fitdecoded.india.data.db.FoodItem>): RecipeAi.Generated {
        val c = client(vision = false, feature = "recipes") ?: throw AiException("Allow AI features in Settings › Privacy & data › AI features to create new recipes. The recipe library works offline.")
        val allowed = RecipeAi.offered(RecipeAi.allowedFoods(foods.filter { !it.isCustom || it.kcalPer100 > 0 }, diet), request)
        val health = runCatching { HealthContext.build(repo) }.getOrDefault("")
        val deadline = System.currentTimeMillis() + 60_000L
        for (attempt in 0..1) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1_000L)
            // The client's own message (no internet, AI credit used up) goes to the user as it is; don't blame their request for it.
            val raw = kotlinx.coroutines.withTimeoutOrNull(remaining) { c.generate(RecipeAi.system(diet) + " " + HealthContext.RULES, health + "\n" + RecipeAi.prompt(request, meal, allowed), json = true) }
                ?: throw AiException("The AI took too long to make your recipe. Please try again.")
            RecipeAi.parse(raw, allowed, diet, meal)?.let { return it }
        }
        throw AiException("The AI couldn't make a recipe that fits your diet this time. Try again or reword your request.")
    }

    // ---------------- Meal plan ----------------
    /**
     * Writes a 7-day meal plan from [foods] (already filtered to what suits the user). There is no offline version on
     * purpose: a plan exists only when the AI made one. Tries twice; throws a friendly message if AI is off or fails.
     */
    suspend fun generateMealPlan(
        request: String, diet: com.fitdecoded.india.domain.DietType, foods: List<com.fitdecoded.india.data.db.FoodItem>,
        kcal: Int, proteinG: Int?, healthNotes: List<String>,
    ): com.fitdecoded.india.domain.MealPlanner.SavedPlan {
        // Counted under "recipes" on the server, whose answer limit is long enough for a full week.
        val c = client(vision = false, feature = "recipes") ?: throw AiException("Meal plans are made with AI, which is off right now. Allow AI features in Settings › Privacy & data › AI features.")
        val health = runCatching { HealthContext.build(repo) }.getOrDefault("")
        val deadline = System.currentTimeMillis() + 90_000L
        for (attempt in 0..1) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining < 10_000L) break
            val raw = kotlinx.coroutines.withTimeoutOrNull(remaining) {
                c.generate(MealPlanAi.system(diet) + " " + HealthContext.RULES, health + "\n" + MealPlanAi.prompt(request, kcal, proteinG, healthNotes, foods), json = true)
            } ?: break
            MealPlanAi.parse(raw, foods, kcal, com.fitdecoded.india.util.Dates.today(), request)?.let { return it }
        }
        throw AiException("The AI couldn't finish your meal plan this time. Please try again.")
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
        if (com.fitdecoded.india.LaunchFeatures.later() && (lower.contains("breath") || lower.contains("calm down") || lower.contains("4-7-8") || lower.contains("stretch"))) {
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
            "Answer only what was asked, in as few words as it needs; don't add sections on other topics. Don't bring up the user's medicines or conditions unless the question is about them or your suggestion depends on them. " +
            "The app's pages are called Today, Food, Train and You; use those names. " +
            "Be warm, concise and practical, with short bullet points where they help. Write plain text without Markdown marks such as ** or #. Use kg, cm, kcal, g." + com.fitdecoded.india.ui.i18n.Translator.aiInstruction()
        val recentHistory = history.takeLast(6).joinToString("\n") { m ->
            "${if (m.isUser) "User" else "Coach"}: ${m.text.take(280)}"
        }
        val prompt = "DATA (from the user's FitDecoded app, today is ${java.time.LocalDate.now()}):\n$facts\n\n$health\n\n" +
            (if (recentHistory.isNotBlank()) "RECENT CONVERSATION:\n$recentHistory\n\n" else "") +
            (if (care != null) "FIRST-AID GUIDE THAT MAY BE RELEVANT (use it, don't contradict its warnings):\n$offline\n\n" else "OFFLINE ENGINE DRAFT ANSWER (computed from the same data):\n$offline\n\n") +
            "QUESTION: $question"
        return runCatching {
            kotlinx.coroutines.withTimeout(45_000L) { CoachAnswer(com.fitdecoded.india.domain.CareGuide.withEmergencyNumbers(care, c.generate(system, prompt)), providerName(), action) }
        }.getOrElse { CoachAnswer("${offline.removeSuffix(CoachEngine.NEEDS_AI_HINT).trimEnd()}\n\n(AI unavailable: ${(it.message ?: "timed out").trimEnd('.')}. Answer from the offline coach.)", "offline", action) }
    }

    /** Generic short text generation for insights; returns null when AI is not available. */
    suspend fun summarise(system: String, prompt: String): String? = client(vision = false, feature = "summary")?.let { runCatching { it.generate(system, prompt) }.getOrNull() }
}

/** Picks the most plausible body weight from OCR tokens: 1–2 decimal places, spaced decimals, or lb conversion. */
object ScaleParser {
    private val num = Regex("""(\d{2,3})(?:[.,](\d{1,2}))?""")
    private val fourDigitImplied = Regex("""\b([2-9]\d{3}|1\d{3}|2\d{3})\b""")

    /** Printed capacity labels such as "MAX 180kg", "Capacity: 150 kg" or "Max.180". */
    private val capacityLabel = Regex("""(?:max(?:imum)?|capacity|cap)\.?\s*[:=]?\s*(\d{2,3})""")
    private val capacityWord = Regex("""max|capacity|cap\b""", RegexOption.IGNORE_CASE)

    /** Usual maximum loads printed on bathroom scales. A whole number like this with no decimal is most likely that label. */
    private val commonCapacities = setOf(120, 125, 130, 136, 150, 160, 180, 200, 220, 250, 300)

    /** The scale's step size printed next to the maximum: "d=100 g", "d = 0.1kg". Text recognition often splits it up. */
    private val divisionLabel = Regex("""\bd\s*[=:-]\s*[\d.,]*""", RegexOption.IGNORE_CASE)
    private val gramsLabel = Regex("""\b\d{2,3}\s*g(?:m|rams?)?\b""", RegexOption.IGNORE_CASE)
    private val wholeNumber = Regex("""(?<![\d.,])\d{2,3}(?![\d.,]*\d)""")
    private fun isLabel(text: String) = capacityWord.containsMatchIn(text) || divisionLabel.containsMatchIn(text) || gramsLabel.containsMatchIn(text)

    /** A whole number that text recognition found and that can't be today's weight is print on the scale, not the display. */
    fun isPrintedNumber(c: Choice): Boolean = c.reading.method == "ocr" && c.reading.weightKg % 1.0 == 0.0 &&
        (c.farFromRecent || c.reading.confidence <= 0.35) &&
        // "100.0" with its decimal comes from the display.
        !Regex("${c.reading.weightKg.toInt()}\\s?[.,]\\s?0").containsMatchIn(c.reading.rawText)

    fun showsError(texts: List<String>): Boolean = texts.any { Regex("""\s*e\s?rr(?:or)?\s*\d?\s*""", RegexOption.IGNORE_CASE).matches(it) }

    /** What the AI says the display shows: an error, dashes or almost zero. */
    fun isIdleDisplay(shown: String?): Boolean {
        val s = shown?.trim()?.lowercase()?.removeSuffix("kg")?.removeSuffix("lb")?.trim().orEmpty()
        return s.isNotEmpty() && (showsError(listOf(s)) || s.all { it in "-_. " } || s.replace(',', '.').toDoubleOrNull()?.let { it < 25 } == true)
    }

    fun idleHint(shown: String) = "The scale shows $shown, so there's no weight to read yet. " +
        (if (showsError(listOf(shown))) "Step off, wait for 0.0, then step on again" else "Step on and wait until the number stops changing") + ", and take a new photo."

    private data class Cand(val kg: Double, val h: Int, val hasDecimal: Boolean, val capacityLike: Boolean)

    fun best(tokens: List<Pair<String, Int>>, contextText: String = ""): ScaleReading? {
        val combinedContext = (contextText + " " + tokens.joinToString(" ") { it.first }).lowercase()
        val isLb = Regex("""\b(lb|lbs)\b""").containsMatchIn(combinedContext) &&
            !Regex("""\bkg\b""").containsMatchIn(combinedContext)
        val labelledCapacities = capacityLabel.findAll(combinedContext).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet() +
            // Every whole number in the printed line, because its words also arrive one by one ("d=100", "g").
            (contextText.lines() + tokens.map { it.first }).filter(::isLabel).flatMap { l -> wholeNumber.findAll(l.replace(Regex("(?<=\\d)[Oo]"), "0")).mapNotNull { it.value.toIntOrNull() } }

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
            // "MAX 180kg" printed on the glass is the scale's limit, never the reading.
            if (isLabel(t)) return@flatMap emptyList()
            val cleaned = normalizeToken(t)
            val explicit = num.findAll(cleaned).mapNotNull { m ->
                val dec = m.groupValues[2]
                val rawNum = (m.groupValues[1] + (dec.takeIf { it.isNotEmpty() }?.let { ".$it" } ?: "")).toDoubleOrNull()
                    ?: return@mapNotNull null
                val whole = dec.isEmpty()
                if (whole && rawNum.toInt() in labelledCapacities) return@mapNotNull null
                val kg = if (isLb) rawNum * 0.453592 else rawNum
                if (kg in 25.0..300.0) Cand(kg, h, !whole, whole && rawNum.toInt() in commonCapacities) else null
            }.toList()
            val implied = if (explicit.any { it.hasDecimal }) emptyList() else {
                fourDigitImplied.findAll(cleaned).mapNotNull { m ->
                    val raw = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                    val kg = (if (isLb) (raw / 100.0) * 0.453592 else (raw / 100.0))
                    if (kg in 25.0..99.99) Cand(kg, h - 1, true, false) else null
                }.toList()
            }
            explicit + implied
        }
        if (parsed.isEmpty()) return null
        val maxH = parsed.maxOf { it.h }.coerceAtLeast(1)
        // A capacity-like whole number only wins when nothing else was read.
        val top = parsed.maxWith(compareBy<Cand>({ !it.capacityLike }, { it.h * 10 + (if (it.hasDecimal) 5 else 0) }))
        var conf = 0.52 + (if (top.hasDecimal) 0.22 else 0.0) + (if (top.h >= maxH) 0.14 else 0.0)
        if (parsed.map { kotlin.math.round(it.kg * 10) }.distinct().size > 2) conf -= 0.18
        if (top.capacityLike) conf = minOf(conf, 0.35)
        return ScaleReading(top.kg, conf.coerceIn(0.1, 0.95), "", "ocr")
    }

    /** True when [kg] is believable next to the last saved weigh-in [recentKg] (within 15%, at least 8 kg). */
    fun plausible(kg: Double, recentKg: Double?): Boolean =
        recentKg == null || kotlin.math.abs(kg - recentKg) <= maxOf(8.0, recentKg * 0.15)

    /** Readings below this confidence are double-checked and shown with a request to compare them with the display. */
    const val CLEAR = 0.80

    data class Choice(val reading: ScaleReading, val farFromRecent: Boolean)

    /**
     * Chooses among on-device readings (7-segment and ML Kit passes). Readings close to the last weigh-in
     * win over far ones, two readings that agree within 0.06 kg boost each other, and a reading far from the
     * last weigh-in is kept only when nothing else was read, with its confidence capped.
     *
     * ML Kit is made for printed text and often takes a display's 7 for a 1 (78.7 read as 78.1). So the 7-segment
     * reader wins when the two disagree and it saw a decimal point, and ML Kit alone never counts as a clear reading.
     */
    fun choose(candidates: List<ScaleReading>, recentKg: Double?): Choice? {
        if (candidates.isEmpty()) return null
        val near = candidates.filter { plausible(it.weightKg, recentKg) }
        val pool = near.ifEmpty { candidates }
        var best = pool.filter { it.method == "7seg" && it.confidence >= 0.65 }.maxByOrNull { it.confidence } ?: pool.maxBy { it.confidence }
        val agree = pool.filter { kotlin.math.abs(it.weightKg - best.weightKg) <= 0.06 }
        if (agree.map { it.method }.distinct().size >= 2) {
            val chosen = agree.firstOrNull { it.method == "ocr" && it.rawText.contains('.') } ?: best
            best = chosen.copy(confidence = maxOf(agree.maxOf { it.confidence }, 0.94))
        } else if (best.method == "ocr") {
            best = best.copy(confidence = minOf(best.confidence, 0.74))
        }
        val far = near.isEmpty()
        if (far) best = best.copy(confidence = minOf(best.confidence, 0.4))
        return Choice(best, far)
    }
}

internal val FOOD_PHOTO_SYSTEM = """You are an expert Indian dietitian estimating the nutrition of a meal from one photo.
Work in this order:
1. Look at the whole photo. Identify every separate food or drink, including chutney, raita, pickle, salad, papad and drinks. Use the specific common Indian name (e.g. "dal tadka", "jeera rice", "aloo gobi", "paneer butter masala"), not a generic word like "curry" or "vegetables". If a dish has visible oil, ghee, butter or cream, account for it in fat and kcal.
2. Estimate each portion in grams from visual cues: a steel katori holds about 150 g, a dinner plate is about 26 cm across, a roti is about 40 g, a tablespoon is about 15 g. Count pieces when you can (rotis, idlis, eggs, pieces of paneer).
   Loose or scattered dry foods (mamra/puffed rice, roasted chana, sev, chevdo, gathiya, namkeen, peanuts, almonds, makhana, popcorn): name them plainly ("mamra", "roasted chana", "sev", "namkeen mixture"), list each one separately if they are clearly separate piles, and judge the space they take:
   - in a bowl: how much the bowl holds × how full it is; - spread on a plate, paper or table: covered area in cm² × average depth in cm (a single scattered layer is only about 0.5-1 cm deep, with gaps); - in a hand: one handful is about 50 ml.
   Use a coin, spoon, hand, phone or plate in the photo for scale. Give that space as "volume_ml" (1 cm³ = 1 ml), and "count" if you can count the pieces (e.g. 12 almonds). ${com.fitdecoded.india.domain.LooseFoods.PROMPT}
3. Name dishes specifically (e.g. "dal tadka", "jeera rice", "aloo gobi"). Nutrition values are estimates; the app checks its own food database locally and uses a matching entry when available.
4. Give total nutrition for the estimated portion (not per 100 g). kcal must agree with 4*protein + 4*carbs + 9*fat within about 15%.
Return ONLY JSON:
{"items":[{"name":string,"portion":string,"grams":number,"kcal":number,"protein":number,"carbs":number,"fat":number,"fibre":number,"confidence":number,"volume_ml":number,"count":number}]}
"volume_ml" and "count" are only for loose dry foods; use 0 for everything else. "portion" is a household measure such as "2 rotis" or "1 katori". "confidence" is 0-1: how sure you are of the identity of the food. If no food is visible return {"items":[]}."""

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
                dbName = str("db_name").ifBlank { null }, portion = str("portion"),
                volumeMl = d("volume_ml", "volume").coerceIn(0.0, 3000.0), count = d("count").coerceIn(0.0, 500.0))
        }
    }.getOrElse { throw AiException("The AI response couldn't be understood. Please add foods manually.") }

    /**
     * Weighs loose dry foods (mamra, chana, sev, nuts) from the space or pieces the AI saw. It judges space fairly well but
     * tends to give a bowl of mamra the weight of a bowl of rice. Nutrition is scaled to the corrected weight.
     */
    fun withLooseWeights(items: List<DetectedFood>): List<DetectedFood> = items.map { d ->
        val g = com.fitdecoded.india.domain.LooseFoods.fromPhoto(d.name, d.volumeMl, d.count) ?: return@map d
        val k = if (d.grams > 0) g / d.grams else return@map d.copy(grams = g)
        d.copy(grams = g, kcal = d.kcal * k, protein = d.protein * k, carbs = d.carbs * k, fat = d.fat * k, fibre = d.fibre * k)
    }

    /**
     * Where the model matched an entry in the food database, uses that entry's per-100 g values for its portion:
     * the database values are checked, while the model's own numbers are a guess. The AI keeps the portion size.
     */
    fun withDatabase(items: List<DetectedFood>, foods: List<com.fitdecoded.india.data.db.FoodItem>): List<DetectedFood> {
        val byName = foods.associateBy { it.name.lowercase().trim() }
        return items.map { d ->
            val f = d.dbName?.let { byName[it.lowercase().trim()] }
                ?: closestLocalFood(d.name, foods)
                ?: return@map d
            val grams = d.grams.takeIf { it > 0 } ?: f.servingGrams
            val k = grams / 100.0
            d.copy(name = f.name, grams = grams, kcal = f.kcalPer100 * k, protein = f.proteinPer100 * k, carbs = f.carbsPer100 * k,
                fat = f.fatPer100 * k, fibre = f.fibrePer100 * k, foodId = f.id)
        }
    }

    /** Conservative local name lookup: exact aliases first, then only an unambiguous close dish-name match. */
    private fun closestLocalFood(name: String, foods: List<com.fitdecoded.india.data.db.FoodItem>): com.fitdecoded.india.data.db.FoodItem? {
        fun norm(s: String) = s.lowercase().replace(Regex("\\([^)]*\\)"), " ").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
        val q = norm(name)
        if (q.isBlank()) return null
        val exact = foods.filter { norm(it.name) == q }
        // "Roasted chana" and "Roasted chana (flavoured)" are the same without the brackets: the plain one is meant.
        exact.singleOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { return it }
        if (exact.size == 1) return exact.single()
        val words = q.split(' ').filter { it.length >= 3 }
        if (words.size < 2) return null
        val close = foods.filter { com.fitdecoded.india.domain.MealTextParser.fuzzyMatches(q, norm(it.name)) }
        return close.singleOrNull()
    }
}
