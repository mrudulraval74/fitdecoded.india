package com.fitdecoded.india.domain

import kotlin.math.abs

/**
 * Weight-trend maths used by the Progress and Nutrition screens. Pure Kotlin so it can be unit tested.
 *
 * Daily scale weight swings 0.5–2 kg with water and food, so decisions use a smoothed trend instead
 * (exponential moving average, the approach used by "trend weight" apps).
 */
object BodyTrends {
    data class Point(val epochDay: Long, val kg: Double)

    /** EMA trend per weigh-in day. Gaps decay by the number of days between entries. [alpha] ≈ 10% per day. */
    fun trend(points: List<Point>, alpha: Double = 0.1): List<Point> {
        val byDay = points.groupBy { it.epochDay }.map { (d, l) -> Point(d, l.map { it.kg }.average()) }.sortedBy { it.epochDay }
        if (byDay.isEmpty()) return emptyList()
        var t = byDay.first().kg
        var lastDay = byDay.first().epochDay
        return byDay.map { p ->
            val gap = (p.epochDay - lastDay).coerceAtLeast(1)
            val a = 1 - Math.pow(1 - alpha, gap.toDouble())
            if (p.epochDay != byDay.first().epochDay) t += a * (p.kg - t)
            lastDay = p.epochDay
            Point(p.epochDay, t)
        }
    }

    /** kg per week from a least-squares fit of the trend over the last [windowDays]. Null if under 7 days of data. */
    fun weeklyRate(trend: List<Point>, windowDays: Int = 28): Double? {
        if (trend.isEmpty()) return null
        val end = trend.last().epochDay
        val w = trend.filter { it.epochDay > end - windowDays }
        if (w.size < 2 || w.last().epochDay - w.first().epochDay < 7) return null
        val mx = w.map { it.epochDay.toDouble() }.average(); val my = w.map { it.kg }.average()
        val num = w.sumOf { (it.epochDay - mx) * (it.kg - my) }; val den = w.sumOf { (it.epochDay - mx) * (it.epochDay - mx) }
        return if (den == 0.0) null else num / den * 7
    }

    /**
     * Estimated day the trend reaches [target] at the current [weeklyRate].
     * Null when the rate is ~0 or heading away from the target, or the estimate is over 2 years out.
     */
    fun etaDay(currentTrend: Double, target: Double, weeklyRate: Double?, today: Long): Long? {
        val r = weeklyRate ?: return null
        val diff = target - currentTrend
        if (abs(diff) < 0.2) return today
        if (abs(r) < 0.02 || diff * r < 0) return null
        val days = kotlin.math.round(diff / r * 7).toLong()
        return if (days in 0..730) today + days else null
    }

    data class Tdee(val kcal: Int, val avgIntake: Int, val weeklyChangeKg: Double, val loggedDays: Int, val spanDays: Int)

    /**
     * Adaptive maintenance estimate (energy balance): TDEE ≈ average intake − (trend change × 7700 kcal/kg) / days.
     * Needs ≥14 days in the window, ≥10 logged food days and ≥2 weigh-ins at least 10 days apart.
     * Unlogged days are skipped (treated as missing, not zero).
     */
    fun adaptiveTdee(dailyKcal: Map<Long, Double>, weights: List<Point>, from: Long, to: Long): Tdee? {
        val logged = dailyKcal.filterKeys { it in from..to }.filterValues { it > 300 }
        if (to - from + 1 < 14 || logged.size < 10) return null
        val tr = trend(weights.filter { it.epochDay in (from - 14)..to })
        val inWin = tr.filter { it.epochDay in from..to }
        if (inWin.size < 2) return null
        val span = inWin.last().epochDay - inWin.first().epochDay
        if (span < 10) return null
        val change = inWin.last().kg - inWin.first().kg
        val avgIntake = logged.values.average()
        val tdee = avgIntake - change * 7700.0 / span
        if (tdee !in 1000.0..6000.0) return null
        return Tdee(tdee.toInt(), avgIntake.toInt(), change / span * 7, logged.size, span.toInt())
    }
}
