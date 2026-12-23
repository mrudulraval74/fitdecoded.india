package com.fitdecoded.india.ai

import android.content.Context
import java.time.LocalDate

/** Counts today's AI food estimates on this phone, for the free limit (ProPlans.FREE_AI_FOOD_PER_DAY). */
class AiFoodQuota(context: Context, private val today: () -> Long = { LocalDate.now().toEpochDay() }) {
    private val prefs = context.applicationContext.getSharedPreferences("fd_ai_quota", Context.MODE_PRIVATE)

    /** Estimates used today; a new day starts again at 0. */
    fun usedToday(): Int = if (prefs.getLong(KEY_DAY, -1) == today()) prefs.getInt(KEY_COUNT, 0) else 0

    /** Records one successful estimate and returns today's new total. */
    fun recordUse(): Int {
        val n = usedToday() + 1
        prefs.edit().putLong(KEY_DAY, today()).putInt(KEY_COUNT, n).apply()
        return n
    }

    private companion object { const val KEY_DAY = "day"; const val KEY_COUNT = "count" }
}
