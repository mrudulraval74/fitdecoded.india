package com.fitdecoded.india.domain

/**
 * The most water one day can hold. It equals the highest water target the app accepts, so every goal stays
 * reachable, while a run of accidental taps can't fill the log. Days already over it keep their entries.
 */
object WaterLimit {
    const val DAILY_ML = 8000

    /** How much more fits in a day that already has [loggedMl]. */
    fun roomMl(loggedMl: Int): Int = (DAILY_ML - loggedMl).coerceAtLeast(0)

    /** Why adding [ml] to a day with [loggedMl] is refused, or null when it fits. */
    fun refusal(loggedMl: Int, ml: Int, units: String?): String? {
        val room = roomMl(loggedMl)
        if (ml <= room) return null
        val limit = Units.fmtWater(DAILY_ML, units)
        return if (room == 0) "Daily water limit of $limit reached"
        else "Daily water limit is $limit. You can add ${Units.fmtWater(room, units)} more today."
    }
}
