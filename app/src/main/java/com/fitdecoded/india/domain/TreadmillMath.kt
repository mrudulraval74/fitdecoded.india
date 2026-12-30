package com.fitdecoded.india.domain

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Works out distance, steps and calories of a walk or run from speed and time, so they needn't be typed.
 * All of it is an estimate: the calories use the ACSM walking and running equations, the steps a typical step length
 * for the person's height at that speed.
 */
object TreadmillMath {
    /** From here most people run rather than walk (km/h). */
    const val RUN_FROM_KMH = 8.0
    val SPEED_KMH = 0.5..25.0
    val INCLINE_PCT = 0.0..40.0

    data class Result(val distanceKm: Double, val steps: Int?, val activeKcal: Int?)

    fun isRun(kmh: Double) = kmh >= RUN_FROM_KMH

    /** Null when speed, time or incline can't be right. Steps need a height and calories a weight; without them they stay null. */
    fun estimate(kmh: Double, minutes: Int, inclinePct: Double = 0.0, weightKg: Double? = null, heightCm: Double? = null): Result? {
        if (kmh !in SPEED_KMH || minutes !in 1..1440 || inclinePct !in INCLINE_PCT) return null
        return Result(kmh * minutes / 60.0, heightCm?.let { (stepsPerMinute(kmh, it) * minutes).roundToInt() },
            weightKg?.let { (activeKcalPerMinute(kmh, inclinePct, it) * minutes).roundToInt() })
    }

    /** On top of what the body burns at rest (the 3.5 ml/kg/min of the equations), like "active" calories from a watch. */
    private fun activeKcalPerMinute(kmh: Double, inclinePct: Double, weightKg: Double): Double {
        val mPerMin = kmh * 1000 / 60; val grade = inclinePct / 100
        val vo2 = if (isRun(kmh)) 0.2 * mPerMin + 0.9 * mPerMin * grade else 0.1 * mPerMin + 1.8 * mPerMin * grade
        return vo2 * weightKg / 200 // ml/kg/min to kcal/min, at 5 kcal per litre of oxygen
    }

    private fun stepsPerMinute(kmh: Double, heightCm: Double): Double =
        if (isRun(kmh)) 155 + 2 * (kmh - RUN_FROM_KMH) // runners go faster mostly with longer steps
        else kmh * 1000 / 60 / (0.414 * heightCm / 100 * sqrt(kmh / 4.8)) // slow steps are shorter
}
