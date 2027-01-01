package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.NutritionTargets
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * MacroFactor-style weekly adaptive coaching engine (pure Kotlin, unit tested).
 *
 * Uses observed expenditure ([BodyTrends.Tdee]) plus current targets & goals to propose a safe,
 * bounded calorie/macro adjustment once per week. Never forces a change: the user reviews and applies.
 */
object AdaptiveCoach {
    data class CheckIn(
        val canCheckIn: Boolean,
        val daysSinceLast: Long?,
        val currentCalories: Int,
        val estimatedTdee: Int?,
        val suggestedCalories: Int,
        val deltaKcal: Int,
        val proteinG: Int,
        val carbsG: Int,
        val fatG: Int,
        val headline: String,
        val rationale: String,
    )

    /** Desired weekly weight change (% of body weight or kg/week) for the active goal. */
    fun targetWeeklyKg(goal: Goal, currentWeightKg: Double): Double = when (goal) {
        Goal.FAT_LOSS -> -(currentWeightKg * 0.005).coerceIn(0.25, 0.75) // ~0.5% BW/week
        Goal.RECOMPOSITION -> -0.15
        Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> (currentWeightKg * 0.0025).coerceIn(0.15, 0.35) // lean ~0.25% BW/week
        Goal.STRENGTH -> 0.10
        Goal.GENERAL_FITNESS, Goal.MAINTENANCE -> 0.0
    }

    /**
     * Proposes new weekly targets from [tdee] (4-week intake vs weight trend).
     * Caps shifts at ±250 kcal/week and respects safe calorie floors (1500 male / 1200 otherwise).
     */
    fun evaluate(
        goal: Goal,
        gender: String?,
        currentWeightKg: Double,
        targets: NutritionTargets,
        tdee: BodyTrends.Tdee?,
        todayEpochDay: Long,
        lastCheckInDay: Long,
        /** True in pregnancy or when underweight: the check-in then aims at maintenance, never below it. */
        noDeficit: Boolean = false,
    ): CheckIn {
        if (noDeficit && targetWeeklyKg(goal, currentWeightKg) < 0)
            return evaluate(Goal.MAINTENANCE, gender, currentWeightKg, targets, tdee, todayEpochDay, lastCheckInDay)
        val daysSince = if (lastCheckInDay > 0L) (todayEpochDay - lastCheckInDay).coerceAtLeast(0L) else null
        val due = daysSince == null || daysSince >= 7L
        val floor = if (gender == "male") 1500 else 1200

        if (tdee == null) {
            return CheckIn(
                canCheckIn = false,
                daysSinceLast = daysSince,
                currentCalories = targets.calories,
                estimatedTdee = null,
                suggestedCalories = targets.calories,
                deltaKcal = 0,
                proteinG = targets.proteinG,
                carbsG = targets.carbsG,
                fatG = targets.fatG,
                headline = "Building your baseline",
                rationale = "Need at least 10 logged food days and 2 weigh-ins ≥10 days apart in the last 4 weeks before adjusting targets from real expenditure.",
            )
        }

        val desiredKgPerWeek = targetWeeklyKg(goal, currentWeightKg)
        // Energy gap needed per day: 7700 kcal per kg / 7 = 1100 kcal/day per 1 kg/week.
        val idealKcal = (tdee.kcal + desiredKgPerWeek * 1100.0).roundToInt().coerceAtLeast(floor)
        val rawDelta = idealKcal - targets.calories
        val cappedDelta = rawDelta.coerceIn(-250, 250)
        val suggested = (targets.calories + cappedDelta).coerceAtLeast(floor)
        val finalDelta = suggested - targets.calories

        // Keep protein high, scale fat ~27%, rest carbs (min 50 g).
        val protein = targets.proteinG
        val fat = ((suggested * 0.27) / 9.0).roundToInt().coerceAtLeast(35)
        val carbs = ((suggested - protein * 4 - fat * 9) / 4.0).roundToInt().coerceAtLeast(50)

        val headline = when {
            !due -> "Next check-in in ${7 - daysSince!!} day(s)"
            abs(finalDelta) < 40 -> "Targets are right on track"
            finalDelta < 0 -> "Nudge down ${-finalDelta} kcal/day"
            else -> "Nudge up +$finalDelta kcal/day"
        }
        val rationale = buildString {
            append("Your observed 4-week maintenance is ~${tdee.kcal} kcal (from ${tdee.loggedDays} logged days, trend ${"%+.2f".format(tdee.weeklyChangeKg)} kg/wk). ")
            when {
                abs(finalDelta) < 40 -> append("Your current ${targets.calories} kcal target already matches your ${goal.label.lowercase()} pace.")
                finalDelta < 0 -> append("To stay aligned with ${goal.label.lowercase()}, a modest ${-finalDelta} kcal reduction to $suggested kcal keeps progress moving without crashing energy.")
                else -> append("Your real burn is higher than expected; raising intake by +$finalDelta kcal to $suggested kcal supports ${goal.label.lowercase()} and training recovery.")
            }
        }
        return CheckIn(
            canCheckIn = due && abs(finalDelta) >= 40,
            daysSinceLast = daysSince,
            currentCalories = targets.calories,
            estimatedTdee = tdee.kcal,
            suggestedCalories = suggested,
            deltaKcal = finalDelta,
            proteinG = protein,
            carbsG = carbs,
            fatG = fat,
            headline = headline,
            rationale = rationale,
        )
    }

    /** Daily calorie budget factoring in optional Calorie Cycling (training vs rest day) and Health Connect active burn credit. */
    fun effectiveDailyCalories(
        baseKcal: Int,
        trainedToday: Boolean,
        cyclingEnabled: Boolean,
        cyclingBonusKcal: Int,
        activeKcal: Double?,
        activeCreditPct: Int,
    ): Int {
        val cyclingOffset = when {
            !cyclingEnabled -> 0
            trainedToday -> cyclingBonusKcal
            else -> -(cyclingBonusKcal * 0.4).roundToInt() // slight rest-day offset to keep weekly average close
        }
        val burnCredit = ((activeKcal ?: 0.0) * (activeCreditPct.coerceIn(0, 100) / 100.0)).roundToInt()
        return (baseKcal + cyclingOffset + burnCredit).coerceAtLeast(1000)
    }

    /**
     * Explains why today's calorie target differs from the base target, e.g. "1,988 base + 250 training day + 331 from activity".
     * Null when nothing was added, so the screens stay quiet on ordinary days.
     */
    fun targetBreakdown(
        baseKcal: Int,
        trainedToday: Boolean,
        cyclingEnabled: Boolean,
        cyclingBonusKcal: Int,
        activeKcal: Double?,
        activeCreditPct: Int,
    ): String? {
        val parts = mutableListOf<String>()
        if (cyclingEnabled) {
            if (trainedToday) parts += "+%,d training day".format(cyclingBonusKcal)
            else parts += "−%,d rest day".format((cyclingBonusKcal * 0.4).roundToInt())
        }
        val burnCredit = ((activeKcal ?: 0.0) * (activeCreditPct.coerceIn(0, 100) / 100.0)).roundToInt()
        if (burnCredit > 0) parts += "+%,d from activity".format(burnCredit)
        if (parts.isEmpty()) return null
        return "Base %,d ".format(baseKcal) + parts.joinToString(" ")
    }
}
