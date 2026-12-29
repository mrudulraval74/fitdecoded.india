package com.fitdecoded.india.ai

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import com.fitdecoded.india.domain.Biomarkers
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One value read from a lab report, BP monitor or glucometer photo. Always reviewed by the user before saving. */
data class ScannedBiomarker(val type: String, val value: Double, val secondary: Double?, val epochDay: Long?, val labName: String = "")

/** Product details read from a supplement label. */
data class ScannedSupplement(
    val name: String, val brand: String, val category: String, val servingSize: Double?, val servingUnit: String,
    val directions: String, val packQuantity: Double?,
    /** Read on the phone without AI, so more fields may be empty. */
    val onDevice: Boolean = false,
)

/** Details read from a medicine strip, box or prescription line. */
data class ScannedMedication(
    val name: String, val dosage: String, val form: String, val instructions: String, val prescribedBy: String,
    /** The reason written on the prescription or pack, if any. */
    val writtenUse: String = "",
    /** What this medicine is generally taken for, as the AI knows it. */
    val commonUse: String = "",
)

/**
 * Photo scanning for health documents: lab reports, BP / glucose meter screens, supplement labels and medicine packs.
 * Uses AI (Gemini through the owner's server) because these documents vary too much for on-device OCR rules.
 * Supplement labels are also read on the phone, for when AI is off, out of allowance or can't be reached.
 * Nothing is saved automatically: every screen shows what was read so the user can correct it first.
 */
object DocumentScan {
    private const val NEEDS_AI = "Reading photos needs AI. Allow AI features in Settings › Privacy & data › AI features, or enter the values by hand."

    private suspend fun ask(ai: AiService, image: Uri, system: String, prompt: String): JsonObject {
        val c = ai.client(vision = true, feature = "document_scan") ?: throw AiException(NEEDS_AI)
        return ask(ai, c, decode(ai, image), system, prompt)
    }

    private suspend fun ask(ai: AiService, c: LlmClient, bmp: Bitmap, system: String, prompt: String): JsonObject =
        parseObject(c.generate(system, prompt, withContext(Dispatchers.Default) { ai.toBase64(bmp, quality = 90) }, json = true))

    private suspend fun decode(ai: AiService, image: Uri): Bitmap =
        withContext(Dispatchers.IO) { com.fitdecoded.india.util.ImageStore(ai.appContext).decodeScaled(image, 1600) }
            ?: throw AiException("Couldn't read that image")

    internal fun parseObject(raw: String): JsonObject = runCatching {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        require(a >= 0 && b > a)
        lenientJson.parseToJsonElement(raw.substring(a, b + 1)).jsonObject
    }.getOrElse { throw AiException("The AI response couldn't be understood. Try a clearer photo or enter the values by hand.") }

    private val NUMBER = Regex("""-?\d+(\.\d+)?""")
    private fun JsonObject.num(k: String): Double? = this[k]?.jsonPrimitive?.content?.let { NUMBER.find(it)?.value?.toDoubleOrNull() }
    private fun JsonObject.str(k: String): String = this[k]?.jsonPrimitive?.takeIf { it.isString }?.content?.trim().orEmpty()

    // ---------------- Lab reports, BP monitors, glucometers ----------------
    private val REPORT_SYSTEM = buildString {
        append("You read Indian lab reports and health-device screens (blood pressure monitors, glucometers) from a photo. ")
        append("Extract only these tests, converting to the unit given:\n")
        Biomarkers.TYPES.forEach { append("- ${it.key}: ${it.label} in ${it.unit}\n") }
        append("Rules: blood_pressure is systolic in \"value\" and diastolic in \"secondary\" (a monitor shows SYS on top, DIA below; ignore PULSE). ")
        append("A glucometer reading is fasting_glucose unless the photo says after meal / PP / post-prandial (then postmeal_glucose). ")
        append("Glucose in mmol/L: multiply by 18. Cholesterol in mmol/L: multiply by 38.67. Triglycerides in mmol/L: multiply by 88.57. Vitamin D in nmol/L: divide by 2.5. ")
        append("Hemoglobin in g/L: divide by 10. Use the patient's result, never the reference range. Skip tests not in the list and values you cannot read clearly. ")
        append("\"date\" is the sample / report date as yyyy-mm-dd if printed, else null. \"lab\" is the lab or device name if printed.\n")
        append("Return ONLY JSON: {\"date\":string|null,\"lab\":string,\"results\":[{\"type\":string,\"value\":number,\"secondary\":number|null}]}")
    }

    suspend fun readHealthReport(ai: AiService, image: Uri): List<ScannedBiomarker> =
        parseReport(ask(ai, image, REPORT_SYSTEM, "Read every listed test result in this photo."))

    internal fun parseReport(o: JsonObject): List<ScannedBiomarker> {
        val day = o.str("date").takeIf { it.isNotBlank() }?.let { d ->
            runCatching { java.time.LocalDate.parse(d.take(10)).toEpochDay() }.getOrNull()
        }?.takeIf { it <= com.fitdecoded.india.util.Dates.today() }
        val lab = o.str("lab")
        val list = o["results"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return list.mapNotNull { el ->
            val r = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val type = r.str("type").lowercase()
            val spec = Biomarkers.byKey(type) ?: return@mapNotNull null
            val v = r.num("value")?.takeIf { it > 0 && it < 10_000 } ?: return@mapNotNull null
            val sec = if (spec.key == "blood_pressure") r.num("secondary")?.takeIf { it > 0 && it < 300 } ?: return@mapNotNull null else null
            ScannedBiomarker(spec.key, v, sec, day, lab)
        }.distinctBy { it.type }
    }

    // ---------------- Supplement labels ----------------
    private const val SUPPLEMENT_SYSTEM = "You read supplement labels (front or back of a tub, bottle or sachet) from a photo. " +
        "Return ONLY JSON: {\"name\":string,\"brand\":string,\"category\":\"whey\"|\"creatine\"|\"mass_gainer\"|\"vitamins\"|\"electrolytes\"|\"other\"," +
        "\"serving_size\":number|null,\"serving_unit\":\"g\"|\"ml\"|\"scoop\"|\"capsule\"|\"tablet\"|\"sachet\"," +
        "\"directions\":string,\"pack_quantity\":number|null}. " +
        "name is the product name without the brand. serving_size and serving_unit come from \"Serving size\" (prefer scoop/capsule/tablet counts when given). " +
        "directions is the label's suggested use, copied briefly. pack_quantity is the number of servings in the pack (in serving_unit), if printed. " +
        "Use empty strings / null for anything not visible. Never invent a dose."

    /** Reads the label with AI when it's available, and on the phone when it isn't or when the AI fails. */
    suspend fun readSupplementLabel(ai: AiService, image: Uri): ScannedSupplement {
        val (photo, lines) = uprightText(decode(ai, image))
        val failure = try {
            val c = ai.client(vision = true, feature = "document_scan") ?: throw AiException(NEEDS_AI)
            return parseSupplement(ask(ai, c, photo, SUPPLEMENT_SYSTEM, "Read this supplement label."))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { e }
        return SupplementLabelParser.parse(lines)?.copy(onDevice = true) ?: throw failure
    }

    /**
     * Finds the text in a photo and the way up it was meant to be. A phone held flat over a tub often saves the photo
     * sideways, and text recognition misses most of a sideways label, so the photo is turned until the text reads well.
     */
    private suspend fun uprightText(photo: Bitmap): Pair<Bitmap, List<LabelLine>> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            var best = photo to emptyList<LabelLine>()
            var bestScore = 0
            for (turn in listOf(0, 90, 270, 180)) {
                val bmp = if (turn == 0) photo else withContext(Dispatchers.Default) {
                    Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
                }
                // Without text recognition the AI can still read the photo, so a failure here isn't shown.
                val lines = try { recognise(recognizer, bmp) } catch (e: CancellationException) { throw e } catch (_: Exception) { return best }
                val score = lines.sumOf { l -> Regex("[A-Za-z]{3,}").findAll(l.text).sumOf { it.value.length } }
                if (score > bestScore) { best = bmp to lines; bestScore = score }
                if (bestScore >= 60 && SupplementLabelParser.parse(best.second) != null) break
            }
            return best
        } finally {
            recognizer.close()
        }
    }

    private suspend fun recognise(recognizer: TextRecognizer, bmp: Bitmap): List<LabelLine> = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { t ->
                cont.resume(t.textBlocks.flatMap { it.lines }.filter { kotlin.math.abs(it.angle) < 30f }.mapNotNull { l ->
                    l.boundingBox?.let { b -> LabelLine(l.text, b.left, b.top, b.right, b.bottom) }
                })
            }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    internal fun parseSupplement(o: JsonObject): ScannedSupplement {
        val cat = o.str("category").lowercase().takeIf { it in setOf("whey", "creatine", "mass_gainer", "vitamins", "electrolytes", "other") } ?: "other"
        val name = o.str("name")
        if (name.isBlank()) throw AiException("Couldn't find a product name on that label. Try a clearer photo of the front.")
        return ScannedSupplement(name, o.str("brand"), cat, o.num("serving_size")?.takeIf { it > 0 }, o.str("serving_unit").ifBlank { "serving" },
            o.str("directions"), o.num("pack_quantity")?.takeIf { it > 0 })
    }

    // ---------------- Medicine strips, boxes, prescriptions ----------------
    private const val MAX_USE = 120
    private const val MEDICATION_SYSTEM = "You read medicine packs (strip, box, bottle) or a single prescription line from a photo. " +
        "Return ONLY JSON: {\"name\":string,\"dosage\":string,\"form\":\"tablet\"|\"capsule\"|\"syrup\"|\"drops\"|\"inhaler\"|\"injection\"|\"cream\"|\"other\"," +
        "\"instructions\":string,\"prescribed_by\":string,\"written_use\":string,\"common_use\":string}. " +
        "name is the brand or generic name as printed (e.g. \"Metformin\" or \"Glycomet\"). dosage is the strength (e.g. \"500 mg\"). " +
        "instructions only if printed or handwritten (e.g. \"1-0-1 after food\"). prescribed_by is the doctor's name on a prescription, else empty. " +
        "written_use is the diagnosis or reason for this medicine only if it is written on the prescription or printed on the pack, else empty. " +
        "common_use is what this medicine is most commonly taken for, in simple words, at most 10 words (e.g. \"High blood pressure\"). " +
        "Leave common_use empty unless you are certain which medicine this is; many brands have similar names. " +
        "If several medicines are visible, return the most prominent one. Use empty strings for anything not visible. Never invent a dose."

    suspend fun readMedication(ai: AiService, image: Uri): ScannedMedication =
        parseMedication(ask(ai, image, MEDICATION_SYSTEM, "Read this medicine pack or prescription."))

    internal fun parseMedication(o: JsonObject): ScannedMedication {
        val name = o.str("name")
        if (name.isBlank()) throw AiException("Couldn't find a medicine name in that photo. Try a clearer photo of the strip or box.")
        val form = o.str("form").lowercase().takeIf { it in setOf("tablet", "capsule", "syrup", "drops", "inhaler", "injection", "cream", "other") } ?: "tablet"
        return ScannedMedication(name, o.str("dosage"), form, o.str("instructions"), o.str("prescribed_by"),
            writtenUse = o.str("written_use").take(MAX_USE), commonUse = o.str("common_use").take(MAX_USE))
    }
}
