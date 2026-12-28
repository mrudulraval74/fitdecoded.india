package com.fitdecoded.india.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.fitdecoded.india.data.db.BodyMeasurement
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.data.db.WeightEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs

/** AI-estimated visual assessment of a progress photo. Estimates only, never a measurement or diagnosis. */
@Serializable
data class BodyAnalysis(
    val createdAt: Long = System.currentTimeMillis(),
    val provider: String = "",
    val bodyFatLow: Double? = null,
    val bodyFatHigh: Double? = null,
    val physique: String = "",
    val muscleNotes: List<String> = emptyList(),
    val posture: String = "",
    val symmetry: String = "",
    val changesSincePrevious: String? = null,
    val focus: List<String> = emptyList(),
    val photoQuality: String = "",
    val confidence: Double = 0.0,
)

/** Offline facts tied to a photo: what the user's logged data looked like when it was taken. */
data class PhotoSnapshot(
    val weight: WeightEntry?,
    val bmi: Double?,
    val measurement: BodyMeasurement?,
    val previous: ProgressPhoto?,
    val daysSincePrevious: Long?,
    val weightChange: Double?,
    val measurementChanges: List<Triple<String, Double, Double>>, // label, before, now
)

object BodyAnalysisStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    fun file(photo: ProgressPhoto) = File(photo.filePath + ".analysis.json")
    fun load(photo: ProgressPhoto): BodyAnalysis? = file(photo).takeIf { it.exists() }?.let { f ->
        runCatching { json.decodeFromString(BodyAnalysis.serializer(), f.readText()) }.getOrNull()
    }
    fun save(photo: ProgressPhoto, a: BodyAnalysis) = file(photo).writeText(json.encodeToString(BodyAnalysis.serializer(), a))
}

object PhotoTracking {
    /** Nearest weigh-in within 3 days, nearest measurement within 7 days, previous photo of the same pose. */
    fun snapshot(photo: ProgressPhoto, all: List<ProgressPhoto>, weights: List<WeightEntry>, measurements: List<BodyMeasurement>,
                 heightCm: Double?, fields: List<Pair<String, (BodyMeasurement) -> Double?>>): PhotoSnapshot {
        fun weightNear(day: Long) = weights.filter { abs(it.epochDay - day) <= 3 }.minByOrNull { abs(it.epochDay - day) * 10_000_000_000L - it.timestamp / 1000 }
        fun measureNear(day: Long) = measurements.filter { abs(it.epochDay - day) <= 7 }.minByOrNull { abs(it.epochDay - day) }
        val prev = all.filter { it.pose == photo.pose && it.id != photo.id && (it.epochDay < photo.epochDay || (it.epochDay == photo.epochDay && it.timestamp < photo.timestamp)) }
            .maxWithOrNull(compareBy({ it.epochDay }, { it.timestamp }))
        val w = weightNear(photo.epochDay); val pw = prev?.let { weightNear(it.epochDay) }
        val m = measureNear(photo.epochDay); val pm = prev?.let { measureNear(it.epochDay) }
        val changes = if (m != null && pm != null && m.id != pm.id) fields.mapNotNull { (l, g) -> val a = g(pm); val b = g(m); if (a != null && b != null) Triple(l, a, b) else null } else emptyList()
        return PhotoSnapshot(
            weight = w, bmi = if (w != null && heightCm != null && heightCm > 0) w.weightKg / ((heightCm / 100) * (heightCm / 100)) else null,
            measurement = m, previous = prev, daysSincePrevious = prev?.let { photo.epochDay - it.epochDay },
            weightChange = if (w != null && pw != null) w.weightKg - pw.weightKg else null, measurementChanges = changes,
        )
    }
}

/** Builds one image for the model: previous photo on the left, current on the right (works with any vision model). */
internal fun sideBySide(current: Bitmap, previous: Bitmap?): Bitmap {
    if (previous == null) return current
    val h = 1024
    fun scaled(b: Bitmap) = Bitmap.createScaledBitmap(b, (b.width * h / b.height.toFloat()).toInt().coerceAtLeast(1), h, true)
    val l = scaled(previous); val r = scaled(current)
    val out = Bitmap.createBitmap(l.width + r.width + 16, h, Bitmap.Config.RGB_565)
    Canvas(out).apply { drawColor(Color.BLACK); drawBitmap(l, 0f, 0f, Paint()); drawBitmap(r, (l.width + 16).toFloat(), 0f, Paint()) }
    return out
}

/** Runs the AI analysis. Caller must have obtained the user's explicit confirmation to send the photo(s). */
suspend fun AiService.analyseBody(photo: ProgressPhoto, previous: ProgressPhoto?, context: String): BodyAnalysis {
    val client = client(vision = true, feature = "body_photo") ?: throw AiException("Allow AI features in Settings › Privacy & data › AI features first.")
    val bmp = withContext(Dispatchers.IO) {
        fun load(p: ProgressPhoto) = BitmapFactory.decodeFile(p.filePath, BitmapFactory.Options().apply { inSampleSize = 2 })
        val cur = load(photo) ?: throw AiException("Couldn't open the photo")
        sideBySide(cur, previous?.let { load(it) })
    }
    val system = "You are a careful fitness coach assessing a progress photo for a fitness tracking app. You give visual ESTIMATES only, " +
        "never medical diagnoses, and you are encouraging and respectful. Never comment on attractiveness. " +
        "If the image isn't a person's body progress photo, set confidence to 0 and explain in photoQuality. " +
        "Return ONLY JSON with keys: bodyFatLow (number, %), bodyFatHigh (number, %), physique (one sentence), " +
        "muscleNotes (array of short strings about visible muscle development by area), posture (one sentence), symmetry (one sentence), " +
        "changesSincePrevious (string or null; only when two photos are given), focus (array of 2-4 short training/nutrition focus suggestions), " +
        "photoQuality (lighting/pose tips for more comparable photos), confidence (0-1)."
    val prompt = (if (previous != null) "The image shows TWO photos side by side: LEFT = previous (${previous.pose}), RIGHT = current. Assess the RIGHT photo and describe visible changes from LEFT to RIGHT. "
        else "Assess this ${photo.pose} progress photo. ") + "User context: $context"
    val raw = client.generate(system, prompt, toBase64(bmp), json = true)
    val start = raw.indexOf('{'); val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) throw AiException("The AI response couldn't be understood. Try again.")
    val parsed = runCatching { lenientJson.decodeFromString(BodyAnalysis.serializer(), raw.substring(start, end + 1)) }
        .getOrElse { throw AiException("The AI response couldn't be understood. Try again.") }
    return parsed.copy(
        createdAt = System.currentTimeMillis(), provider = providerName(),
        bodyFatLow = parsed.bodyFatLow?.coerceIn(2.0, 60.0), bodyFatHigh = parsed.bodyFatHigh?.coerceIn(2.0, 60.0),
        confidence = parsed.confidence.coerceIn(0.0, 1.0), changesSincePrevious = if (previous == null) null else parsed.changesSincePrevious,
    )
}
