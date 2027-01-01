package com.fitdecoded.india.domain

import kotlin.math.roundToInt

/**
 * Body and nutrition estimates. All outputs are population-level ESTIMATES, not medical diagnoses.
 * BMR: Mifflin-St Jeor. TDEE: BMR x activity factor. Macros: evidence-based ranges for active adults.
 */
object BodyCalculator {

    fun bmi(weightKg: Double, heightCm: Double): Double? {
        if (weightKg <= 0 || heightCm <= 0) return null
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** WHO adult categories plus the lower Asian-Indian cut-offs, since BMI under-reads risk for South Asians. */
    fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5 -> "Underweight"
        bmi < 23.0 -> "Normal range"
        bmi < 25.0 -> "Overweight (Asian cut-off)"
        bmi < 30.0 -> "Overweight"
        else -> "Obese range"
    }

    /** Mifflin-St Jeor. If gender is unknown, use the midpoint of the male/female constants. */
    fun bmr(weightKg: Double, heightCm: Double, ageYears: Int, gender: String?): Double {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * ageYears
        return base + when (gender) { "male" -> 5.0; "female" -> -161.0; else -> -78.0 }
    }

    fun maintenanceCalories(weightKg: Double, heightCm: Double, ageYears: Int, gender: String?, activity: ActivityLevel): Int =
        (bmr(weightKg, heightCm, ageYears, gender) * activity.factor).roundToInt()

    data class Targets(
        val maintenance: Int, val calories: Int, val caloriesMin: Int, val caloriesMax: Int,
        val proteinG: Int, val carbsG: Int, val fatG: Int, val fibreG: Int, val waterMl: Int,
        val explanation: String,
    )

    /**
     * Conservative adjustments only (no crash diets / aggressive bulks):
     * fat loss -15%, weight/muscle gain +10%, recomposition -5%, others maintenance.
     * [limits] from the health check win over the goal: no deficit in pregnancy or when underweight, less protein with kidney disease.
     */
    fun targets(weightKg: Double, heightCm: Double, ageYears: Int, gender: String?, activity: ActivityLevel, goal: Goal, limits: HealthScreening.IntakeLimits = HealthScreening.IntakeLimits()): Targets {
        val maint = maintenanceCalories(weightKg, heightCm, ageYears, gender, activity)
        val (goalAdj, goalWhy) = when (goal) {
            Goal.FAT_LOSS -> -0.15 to "a moderate ~15% deficit (about 0.5% body weight per week)"
            Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> 0.10 to "a lean ~10% surplus to limit fat gain"
            Goal.RECOMPOSITION -> -0.05 to "a small ~5% deficit with high protein"
            Goal.STRENGTH -> 0.05 to "a slight ~5% surplus to support training"
            Goal.GENERAL_FITNESS, Goal.MAINTENANCE -> 0.0 to "maintenance calories"
        }
        val heldAtMaintenance = limits.noDeficit && goalAdj < 0
        val adj = if (heldAtMaintenance) 0.0 else goalAdj
        val why = if (heldAtMaintenance) "maintenance calories instead of a deficit, because of your health details" else goalWhy
        val cal = (maint * (1 + adj)).roundToInt()
        // Floor protects against unsafe intakes from very low estimates.
        val safeCal = cal.coerceAtLeast(if (gender == "male") 1500 else 1200)
        val goalProtein = when (goal) {
            Goal.FAT_LOSS, Goal.RECOMPOSITION -> 2.0
            Goal.MUSCLE_GAIN, Goal.STRENGTH, Goal.WEIGHT_GAIN -> 1.8
            else -> 1.4
        }
        val proteinPerKg = limits.maxProteinPerKg?.let { minOf(it, goalProtein) } ?: goalProtein
        val protein = (weightKg * proteinPerKg).roundToInt()
        val fat = ((safeCal * 0.27) / 9).roundToInt()
        val carbs = ((safeCal - protein * 4 - fat * 9) / 4.0).roundToInt().coerceAtLeast(50)
        val fibre = ((safeCal / 1000.0) * 14).roundToInt() // 14 g per 1000 kcal guideline
        val water = ((weightKg * 35 / 50).roundToInt() * 50).coerceIn(2000, 4500) // nearest 50 ml: 2,650, not 2,653
        return Targets(
            maintenance = maint, calories = safeCal,
            caloriesMin = (safeCal * 0.95).roundToInt(), caloriesMax = (safeCal * 1.05).roundToInt(),
            proteinG = protein, carbsG = carbs, fatG = fat, fibreG = fibre, waterMl = water,
            explanation = "Estimated maintenance is ${"%,d".format(maint)} kcal (Mifflin-St Jeor x ${activity.factor} activity). " +
                "Your target uses $why. Protein: ${proteinPerKg} g/kg body weight" + (if (proteinPerKg < goalProtein) ", kept low for your kidneys; follow your doctor's amount if it's different. " else ". ") +
                "These are estimates, not a medical assessment. Adjust them as you learn how your body responds.",
        )
    }

    /**
     * Relative Fat Mass (Woolcott & Bergman, 2018): 64 − 20 × (height / waist) + 12 × (1 if female).
     * Validated against DEXA in adults; needs only height and waist. Null when gender isn't male/female.
     */
    fun relativeFatMass(heightCm: Double, waistCm: Double, gender: String?): Double? {
        val female = when (gender) { "male" -> 0; "female" -> 1; else -> return null }
        if (waistCm < 40 || heightCm < 100) return null
        return (64 - 20 * (heightCm / waistCm) + 12 * female).coerceIn(3.0, 60.0)
    }

    /** Waist-to-height ratio; above 0.5 is linked to higher cardiometabolic risk (NICE 2022 guidance). */
    fun waistToHeight(heightCm: Double, waistCm: Double) = waistCm / heightCm
}
