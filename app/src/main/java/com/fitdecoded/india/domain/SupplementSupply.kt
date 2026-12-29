package com.fitdecoded.india.domain

import kotlin.math.floor

/** How long a supplement lasts and when to buy more (pure Kotlin, unit tested). Amounts are in the serving's unit. */
object SupplementSupply {
    enum class Level { OK, LOW, OUT }

    private const val DOSES_AHEAD = 7

    fun level(left: Double, reorderBelow: Double): Level = when {
        left < 0.005 -> Level.OUT
        left <= reorderBelow -> Level.LOW
        else -> Level.OK
    }

    fun dosesLeft(left: Double, serving: Double): Int = if (serving <= 0 || left <= 0) 0 else floor(left / serving + 1e-6).toInt()

    /** Days the stock lasts with the user's dose reminders ([dosesPerWeek]); null without reminders. */
    fun daysLeft(left: Double, serving: Double, dosesPerWeek: Int): Int? =
        if (dosesPerWeek <= 0 || serving <= 0) null else if (left <= 0) 0 else floor(left / (serving * dosesPerWeek / 7.0) + 1e-6).toInt()

    /** Suggested reorder level: a week of doses, but never more than half of what the user has. */
    fun suggestedReorder(serving: Double, haveNow: Double?): Double =
        (serving * DOSES_AHEAD).let { week -> if (haveNow != null && haveNow > 0) minOf(week, haveNow / 2) else week }

    /** "80 scoop left · about 40 days" */
    fun summary(left: Double, serving: Double, unit: String, dosesPerWeek: Int, amount: (Double) -> String): String {
        if (level(left, 0.0) == Level.OUT) return "Finished"
        val days = daysLeft(left, serving, dosesPerWeek)
        val lasts = if (days != null) (if (days == 1) "about 1 day" else "about $days days")
            else dosesLeft(left, serving).let { if (it == 1) "1 dose" else "$it doses" }
        return "${amount(left)} $unit left · $lasts"
    }
}
