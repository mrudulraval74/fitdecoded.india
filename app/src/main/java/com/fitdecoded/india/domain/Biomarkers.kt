package com.fitdecoded.india.domain

import com.fitdecoded.india.util.exact

/**
 * Reference catalog for clinical vitals & blood biomarkers (informational tracking only; not a diagnosis).
 */
object Biomarkers {
    data class TypeSpec(
        val key: String,
        val label: String,
        val unit: String,
        val minNormal: Double,
        val maxNormal: Double,
        val secondaryRange: ClosedFloatingPointRange<Double>? = null, // Diastolic BP
        val note: String,
        /** What can be typed in: far wider than any real result, so only typing mistakes are refused. */
        val entry: ClosedFloatingPointRange<Double>,
    )

    val TYPES = listOf(
        TypeSpec("blood_pressure", "Blood pressure", "mmHg", 90.0, 120.0, 60.0..80.0, "Normal adult resting BP is generally under 120/80 mmHg.", entry = 70.0..260.0),
        TypeSpec("fasting_glucose", "Fasting blood glucose", "mg/dL", 70.0, 99.0, note = "Typical fasting adult range: 70–99 mg/dL.", entry = 20.0..800.0),
        TypeSpec("postmeal_glucose", "Post-meal glucose (2h)", "mg/dL", 70.0, 140.0, note = "Typical 2-hour post-meal value: below 140 mg/dL.", entry = 20.0..1000.0),
        TypeSpec("hba1c", "HbA1c", "%", 4.0, 5.6, note = "3-month glucose average; non-diabetic reference < 5.7%.", entry = 3.0..20.0),
        TypeSpec("vit_d", "Vitamin D (25-OH)", "ng/mL", 30.0, 100.0, note = "Common deficiency in India; typical sufficient range 30–100 ng/mL.", entry = 1.0..500.0),
        TypeSpec("vit_b12", "Vitamin B12", "pg/mL", 200.0, 900.0, note = "Essential for vegetarians/vegans; typical range 200–900 pg/mL.", entry = 20.0..10_000.0),
        TypeSpec("hemoglobin", "Hemoglobin", "g/dL", 12.0, 17.5, note = "Adult typical ~12–15.5 (F) / ~13.5–17.5 (M) g/dL.", entry = 2.0..25.0),
        TypeSpec("ferritin", "Ferritin (iron stores)", "ng/mL", 20.0, 250.0, note = "Reflects stored iron; ranges vary by sex and lab.", entry = 0.5..50_000.0),
        TypeSpec("total_chol", "Total cholesterol", "mg/dL", 120.0, 200.0, note = "Desirable total cholesterol is generally < 200 mg/dL.", entry = 30.0..1500.0),
        TypeSpec("ldl", "LDL cholesterol", "mg/dL", 0.0, 100.0, note = "Optimal LDL is typically < 100 mg/dL.", entry = 1.0..1000.0),
        TypeSpec("hdl", "HDL cholesterol", "mg/dL", 40.0, 100.0, note = "Higher HDL (≥40 mg/dL men, ≥50 mg/dL women) is generally favourable.", entry = 2.0..200.0),
        TypeSpec("triglycerides", "Triglycerides", "mg/dL", 0.0, 150.0, note = "Typical normal fasting level < 150 mg/dL.", entry = 10.0..10_000.0),
        TypeSpec("tsh", "TSH (Thyroid)", "mIU/L", 0.4, 4.5, note = "Typical adult reference ~0.4–4.5 mIU/L (check your lab sheet).", entry = 0.0..500.0),
    )

    fun byKey(key: String) = TYPES.firstOrNull { it.key == key }

    private val DIASTOLIC = 40.0..160.0

    /** Why a typed or scanned result can't be right, or null when it can. */
    fun problem(type: String, value: Double, secondary: Double?): String? {
        val spec = byKey(type) ?: return null
        val range = "${spec.entry.start.exact()}–${spec.entry.endInclusive.exact()} ${spec.unit}"
        return when {
            spec.key == "blood_pressure" -> when {
                value !in spec.entry -> "Systolic (top) blood pressure should be 70–260."
                secondary == null || secondary !in DIASTOLIC -> "Diastolic (bottom) blood pressure should be 40–160."
                secondary >= value -> "The top blood pressure number should be higher than the bottom one."
                else -> null
            }
            value <= 0 || value !in spec.entry -> "${spec.label} should be $range. Check the number and the unit."
            else -> null
        }
    }

    fun status(spec: TypeSpec, value: Double, secondary: Double? = null): String {
        if (spec.key == "blood_pressure" && secondary != null) {
            return when {
                value >= 140 || secondary >= 90 -> "High (stage 2 range)"
                value >= 130 || secondary >= 80 -> "Elevated / stage 1"
                value > 120 -> "Slightly elevated"
                value < 90 || secondary < 60 -> "Low"
                else -> "In typical range"
            }
        }
        return when {
            value < spec.minNormal -> "Below typical range"
            value > spec.maxNormal -> "Above typical range"
            else -> "In typical range"
        }
    }
}
