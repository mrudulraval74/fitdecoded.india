package com.fitdecoded.india.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Parses FSSAI / international Nutrition Facts labels from OCR text (pure Kotlin, unit tested).
 */
object NutritionLabelParser {
    data class ParsedLabel(
        val perServing: Boolean,
        val servingGrams: Double?,
        val kcal: Double?,
        val protein: Double?,
        val carbs: Double?,
        val fat: Double?,
        val fibre: Double?,
        val sugar: Double?,
        val satFat: Double?,
        val sodiumMg: Double?,
        val calciumMg: Double? = null,
        val ironMg: Double? = null,
        val vitB12Mcg: Double? = null,
        val vitDIu: Double? = null,
        val rawText: String = "",
    ) {
        val hasAnyValue get() = listOf(kcal, protein, carbs, fat, fibre).any { it != null }
    }

    fun parse(raw: String): ParsedLabel {
        val norm = raw.replace(',', '.')
            .replace(Regex("(?<=\\d)[Oo](?=\\d|\\.)"), "0")
            .replace(Regex("[ \\t]+"), " ")

        val lower = norm.lowercase()
        val m100 = Regex("per\\s*100\\s*(g|ml)|/\\s*100\\s*(g|ml)").find(lower)
        val mServ = Regex("per\\s*(serving|serve|pack|portion)").find(lower)
        val hasPer100 = m100 != null
        val hasPerServing = mServ != null
        // Dual-column header: if "Per Serve" appears to the left of "Per 100g" on the header row, first column numbers are per-serving.
        val dualServeFirst = m100 != null && mServ != null && mServ.range.first < m100.range.first && (m100.range.first - mServ.range.first) <= 45
        val servingGrams = Regex("(?:serving\\s*size|per\\s*serving|per\\s*serve|1\\s*serving)[^\\d\\n]{0,18}(\\d{1,4}(?:\\.\\d{1,2})?)\\s*(?:g|gm|ml)")
            .find(lower)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 1.0..2000.0 }

        fun findValue(patterns: List<String>, maxVal: Double): Double? {
            for (pat in patterns) {
                val m = Regex(pat, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).find(norm) ?: continue
                val v = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toDoubleOrNull()
                if (v != null && v in 0.0..maxVal) return v
            }
            return null
        }

        // Energy: prefer explicit kcal number even when kJ appears first (e.g., "1800 kJ / 430 kcal").
        val kcal = findValue(
            listOf(
                "(?:energy|calories|calorific\\s*value)[^\\n]{0,40}?(\\d{1,4}(?:\\.\\d{1,2})?)\\s*kcal",
                "(\\d{1,4}(?:\\.\\d{1,2})?)\\s*kcal",
                "(?:energy|calories)[^\\d\\n]{0,16}(\\d{1,4}(?:\\.\\d{1,2})?)\\b(?!\\s*kj)",
            ),
            950.0,
        ) ?: findValue(listOf("(\\d{2,4}(?:\\.\\d{1,2})?)\\s*kj"), 4000.0)?.let { it / 4.184 }

        val protein = findValue(listOf("(?:protein|proteins)[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val carbs = findValue(listOf("(?:total\\s*carbohydrate|carbohydrates|carbohydrate|carbs)[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val sugar = findValue(listOf("(?:total\\s*sugars|sugars|sugar)[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val fibre = findValue(listOf("(?:dietary\\s*fib(?:re|er)|fib(?:re|er))[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val satFat = findValue(listOf("(?:saturated\\s*fat(?:ty\\s*acids)?|saturates)[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val fat = findValue(listOf("(?:total\\s*fat|\\bfat\\b)[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*g?"), 100.0)
        val sodiumMg = findValue(listOf("sodium[^\\d\\n]{0,20}(\\d{1,5}(?:\\.\\d{1,2})?)\\s*mg"), 15_000.0)
            ?: findValue(listOf("sodium[^\\d\\n]{0,20}(\\d{1,2}(?:\\.\\d{1,3})?)\\s*g"), 20.0)?.times(1000.0)
            ?: findValue(listOf("\\bsalt\\b[^\\d\\n]{0,20}(\\d{1,2}(?:\\.\\d{1,2})?)\\s*g"), 30.0)?.times(400.0)
        val calciumMg = findValue(listOf("calcium[^\\d\\n]{0,20}(\\d{1,4}(?:\\.\\d{1,2})?)\\s*mg"), 5000.0)
        val ironMg = findValue(listOf("\\biron\\b[^\\d\\n]{0,20}(\\d{1,3}(?:\\.\\d{1,2})?)\\s*mg"), 500.0)
        val vitB12Mcg = findValue(listOf("(?:vitamin\\s*b12|vit\\.?\\s*b12|\\bb12\\b)[^\\d\\n]{0,20}(\\d{1,4}(?:\\.\\d{1,2})?)\\s*(?:mcg|µg|ug)"), 1000.0)
        val vitDIu = findValue(listOf("(?:vitamin\\s*d|vit\\.?\\s*d)[^\\d\\n]{0,20}(\\d{1,5}(?:\\.\\d{1,2})?)\\s*iu"), 50_000.0)
            ?: findValue(listOf("(?:vitamin\\s*d|vit\\.?\\s*d)[^\\d\\n]{0,20}(\\d{1,4}(?:\\.\\d{1,2})?)\\s*(?:mcg|µg|ug)"), 1200.0)?.times(40.0)

        return ParsedLabel(
            perServing = dualServeFirst || (!hasPer100 && hasPerServing),
            servingGrams = servingGrams,
            kcal = kcal,
            protein = protein,
            carbs = carbs,
            fat = fat,
            fibre = fibre,
            sugar = sugar,
            satFat = satFat,
            sodiumMg = sodiumMg,
            calciumMg = calciumMg,
            ironMg = ironMg,
            vitB12Mcg = vitB12Mcg,
            vitDIu = vitDIu,
            rawText = raw.take(400),
        )
    }

    suspend fun readFromImage(context: Context, image: Uri): ParsedLabel {
        val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, image) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val result = try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(input).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
        return parse(result.text)
    }
}
