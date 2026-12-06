package com.fitdecoded.india.domain

import kotlin.math.roundToInt

/**
 * Unified daily Readiness & Training Strain calculator (0–100%, Whoop/Oura style).
 * Strictly distinguishes missing inputs from low scores: only available signals contribute weights.
 */
object ReadinessEngine {
    data class Component(val label: String, val score: Int, val detail: String)
    data class Readiness(
        val score: Int?,
        val band: String,
        val advice: String,
        val acuteChronicRatio: Double?,
        val components: List<Component>,
    )

    /**
     * Computes readiness from optional signals:
     * - [sleepHours], [sleepQuality] (1..5)
     * - [restingHrToday], [restingHrBaseline] (bpm; lower than baseline is better)
     * - [hrvToday], [hrvBaseline] (ms RMSSD; higher than baseline is better)
     * - [subjectiveOverall] (1..5), [subjectiveSoreness] (1..5), [subjectiveFatigue] (1..5)
     * - [load7d], [load28d] (kg volume over 7d and 28d; chronic weekly load = load28d / 4)
     */
    fun compute(
        sleepHours: Double? = null,
        sleepQuality: Int? = null,
        restingHrToday: Double? = null,
        restingHrBaseline: Double? = null,
        hrvToday: Double? = null,
        hrvBaseline: Double? = null,
        subjectiveOverall: Int? = null,
        subjectiveSoreness: Int? = null,
        subjectiveFatigue: Int? = null,
        load7d: Double = 0.0,
        load28d: Double = 0.0,
    ): Readiness {
        val weighted = mutableListOf<Pair<Component, Double>>()

        if (sleepHours != null) {
            val durScore = ((sleepHours / 8.0).coerceIn(0.4, 1.05) * 85.0).roundToInt()
            val qualBonus = sleepQuality?.let { (it - 3) * 6 } ?: 0
            val s = (durScore + qualBonus).coerceIn(15, 100)
            weighted += Component("Sleep", s, "${String.format(java.util.Locale.US, "%.1f", sleepHours)} h" + (sleepQuality?.let { " · $it/5" } ?: "")) to 0.30
        }

        if (hrvToday != null && hrvBaseline != null && hrvBaseline > 5.0) {
            val ratio = hrvToday / hrvBaseline
            val s = (75.0 + (ratio - 1.0) * 90.0).roundToInt().coerceIn(20, 100)
            weighted += Component("HRV", s, "${hrvToday.roundToInt()} ms vs ${hrvBaseline.roundToInt()} ms avg") to 0.25
        } else if (restingHrToday != null && restingHrBaseline != null && restingHrBaseline > 30.0) {
            val diff = restingHrToday - restingHrBaseline // negative = fresher
            val s = (80.0 - diff * 4.5).roundToInt().coerceIn(20, 100)
            weighted += Component("Resting HR", s, "${restingHrToday.roundToInt()} bpm vs ${restingHrBaseline.roundToInt()} bpm avg") to 0.20
        }

        if (subjectiveOverall != null) {
            val sorenessPenalty = ((subjectiveSoreness ?: 2) - 2).coerceAtLeast(0) * 7
            val fatiguePenalty = ((subjectiveFatigue ?: 2) - 2).coerceAtLeast(0) * 7
            val s = (subjectiveOverall * 20 - sorenessPenalty - fatiguePenalty).coerceIn(15, 100)
            weighted += Component("Check-in", s, "Overall $subjectiveOverall/5") to 0.25
        }

        val chronicWeekly = load28d / 4.0
        val acwr = if (chronicWeekly > 100.0 && load7d > 0.0) load7d / chronicWeekly else null
        if (acwr != null) {
            // Optimal ACWR sweet spot ~0.8–1.3; >1.5 indicates acute spike / higher fatigue.
            val s = when {
                acwr < 0.7 -> 92
                acwr <= 1.25 -> 88
                acwr <= 1.5 -> 68
                else -> (55 - ((acwr - 1.5) * 30).roundToInt()).coerceAtLeast(25)
            }
            weighted += Component("Training load", s, "Acute:Chronic ${String.format(java.util.Locale.US, "%.2f", acwr)}") to 0.20
        }

        if (weighted.isEmpty()) {
            return Readiness(
                score = null,
                band = "No signals yet",
                advice = "Log sleep, do a recovery check-in, or sync Health Connect to unlock your daily readiness score.",
                acuteChronicRatio = acwr,
                components = emptyList(),
            )
        }

        val totalW = weighted.sumOf { it.second }
        val score = (weighted.sumOf { it.first.score * it.second } / totalW).roundToInt().coerceIn(0, 100)
        val (band, advice) = when {
            score >= 80 -> "Primed to push" to "High readiness. Great day for heavy compounds or chasing a PR."
            score >= 60 -> "Steady" to "Normal readiness. Stick to your planned session and keep reps crisp."
            score >= 40 -> "Take it steady" to "Moderate fatigue signals. Consider dropping 1 set per lift or focusing on technique."
            else -> "Prioritise recovery" to "Low readiness. Favour walking, mobility, hydration and earlier sleep today."
        }
        return Readiness(score, band, advice, acwr, weighted.map { it.first })
    }
}
