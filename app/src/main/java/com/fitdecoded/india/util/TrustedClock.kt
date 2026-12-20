package com.fitdecoded.india.util

import android.content.Context

/**
 * A clock for Pro end dates (free trial, owner grants, test plans) that doesn't go backwards when the phone's date
 * is set back by hand. It remembers the latest time it has seen (signed, see [SealedPrefs]) and never answers
 * earlier than that. The server's time from each sync also counts, and corrects a phone clock that was set
 * too far ahead, so a wrong clock can't end a trial early either.
 */
class TrustedClock private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("fd_clock", Context.MODE_PRIVATE)
    private val sealed = SealedPrefs(prefs)
    @Volatile private var latest: Long = sealed.getLong(KEY_LATEST) ?: 0L

    /** Now, but never earlier than the latest time already seen. */
    fun now(): Long {
        val wall = System.currentTimeMillis()
        if (wall > latest + SAVE_STEP_MS) save(wall)
        return maxOf(wall, latest)
    }

    /** The server's time from a sync: the most trusted answer. */
    fun sawServerTime(serverTime: Long) {
        // A phone clock set far ahead must not end trials early: the server's time wins.
        if (serverTime > latest || latest > serverTime + AHEAD_LIMIT_MS) save(serverTime)
    }

    @Synchronized private fun save(t: Long) {
        latest = t
        sealed.putLong(prefs.edit(), KEY_LATEST, t).apply()
    }

    companion object {
        private const val KEY_LATEST = "latest_seen"
        private const val SAVE_STEP_MS = 60_000L
        private const val AHEAD_LIMIT_MS = 10 * 60_000L

        @Volatile private var instance: TrustedClock? = null
        fun get(context: Context): TrustedClock =
            instance ?: synchronized(this) { instance ?: TrustedClock(context.applicationContext).also { instance = it } }
    }
}
