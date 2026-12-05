package com.fitdecoded.india.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import com.fitdecoded.india.data.prefs.AiProvider
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.data.prefs.SettingsStore
import com.fitdecoded.india.data.repo.FitRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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

    // ---------------- Coach ----------------
    data class CoachAnswer(val text: String, val source: String)

    /** Answers using the user's real data. AI (if enabled) only rephrases from a factual data summary. */
    suspend fun ask(question: String): CoachAnswer {
        val engine = CoachEngine(repo)
        val facts = engine.factSheet()
        val offline = engine.answer(question)
        val c = client(vision = false) ?: return CoachAnswer(offline, "offline")
        val system = "You are FitDecoded's fitness coach. Answer ONLY from the DATA provided; never invent records. " +
            "If data is missing, say so (missing is not zero). Show simple calculations. Mark estimates as estimates. " +
            "You are not a doctor: do not diagnose; suggest a professional for medical concerns. Respect the user's diet type " +
            "(never suggest meat/fish/egg to vegetarians). Be concise and practical. Use kg, cm, kcal, g."
        val prompt = "DATA (from the user's FitDecoded app, today is ${java.time.LocalDate.now()}):\n$facts\n\n" +
            "OFFLINE ENGINE DRAFT ANSWER (computed from the same data):\n$offline\n\nQUESTION: $question"
        return runCatching { CoachAnswer(c.generate(system, prompt), providerName()) }
            .getOrElse { CoachAnswer("$offline\n\n(AI unavailable: ${it.message}. Answer computed offline.)", "offline") }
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
