package com.fitdecoded.india.domain

/** One short line about the weight goal, the same on the Progress tile and the Weight screen. */
object GoalText {
    /**
     * [goalKg] target, [nowKg] latest weigh-in, [startKg] where the goal started; [fmt] formats an amount in the
     * user's units. A goal within 0.5 kg of the start is maintaining: then it's "Holding steady" within 1 kg.
     */
    fun line(goalKg: Double, nowKg: Double, startKg: Double?, fmt: (Double) -> String): String {
        val diff = goalKg - nowKg
        val maintain = startKg != null && kotlin.math.abs(goalKg - startKg) < 0.5
        return when {
            maintain && kotlin.math.abs(diff) <= 1.0 -> "Holding steady"
            maintain -> "${fmt(kotlin.math.abs(diff))} ${if (diff > 0) "below" else "above"} goal"
            kotlin.math.abs(diff) < 0.05 -> "Goal reached"
            diff < 0 -> "${fmt(-diff)} to lose"
            else -> "${fmt(diff)} to gain"
        }
    }
}
