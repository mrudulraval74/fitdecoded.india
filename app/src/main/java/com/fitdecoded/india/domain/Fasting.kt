package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FastingSession
import java.time.Instant
import java.time.ZoneId

/** Pure helpers for the fasting timer (kept free of Android so they can be unit tested). */
object Fasting {
    val PLANS = listOf(12, 14, 16, 18, 20)

    fun planNote(hours: Int) = when (hours) {
        12 -> "Beginner friendly: e.g. 8 pm to 8 am. Mostly overnight."
        14 -> "Gentle step up: e.g. 8 pm to 10 am."
        16 -> "The popular 16:8: e.g. 8 pm to 12 pm, eating 12–8 pm."
        18 -> "Advanced: a 6-hour eating window."
        else -> "Very advanced: a 4-hour eating window. Not for beginners."
    }

    /** h:mm:ss for a duration in ms (negative clamps to 0). */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000)
        return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    /** Rough, commonly described phases. Labelled as general information, not a physiological measurement. */
    fun stage(elapsedMs: Long): Pair<String, String> {
        val h = elapsedMs / 3_600_000.0
        return when {
            h < 4 -> "Digesting" to "Your body is still processing your last meal."
            h < 12 -> "Blood sugar settling" to "Insulin falls; the body starts drawing on stored energy."
            h < 16 -> "Fat-burning zone" to "Generally, more energy now comes from stored fat."
            h < 24 -> "Deep fast" to "Stay hydrated; water, black coffee and plain tea are fine."
            else -> "Extended fast" to "Long fasts need care. Stop if you feel unwell."
        }
    }

    /**
     * Consecutive days (ending today or yesterday) with at least one completed fast that met its goal.
     * A fast counts for the day it ended.
     */
    fun streak(done: List<FastingSession>, zone: ZoneId = ZoneId.systemDefault(), today: Long = java.time.LocalDate.now(zone).toEpochDay()): Int {
        val days = done.filter { it.endAt != null && it.endAt - it.startAt >= it.targetHours * 3_600_000L }
            .map { Instant.ofEpochMilli(it.endAt!!).atZone(zone).toLocalDate().toEpochDay() }.toSet()
        var d = if (today in days) today else today - 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }
}
