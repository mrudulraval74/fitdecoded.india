package com.fitdecoded.india.owner

import android.content.Context
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.container
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Anonymous feature-usage counts, sent only if the user turned on "Share usage analytics" in
 * Privacy & delete data (off by default).
 *
 * What is counted: how many times a day each feature's page was opened, and how many times something
 * was logged with one tap from "Log anything". Only the feature name (e.g. "water", "snap"), the date
 * and the two counts leave the phone, with the anonymous install ID and the app version. Never the
 * amounts, foods, weights, doses or any other health data.
 *
 * Counts wait in private storage and go out with the next owner sync. Turning sharing off deletes
 * anything not yet sent.
 */
object UsageReport {
    private const val PREFS = "fd_usage"
    private const val MAX_KEYS = 400
    private val lock = Mutex()

    /** A feature's page was opened. */
    suspend fun open(context: Context, toolId: String) = bump(context, toolId, opens = 1, logs = 0)

    /** Something was logged with one tap from the Log sheet (e.g. "water", "fasting", "supplements"). */
    suspend fun logged(context: Context, toolId: String) = bump(context, toolId, opens = 0, logs = 1)

    private suspend fun bump(context: Context, toolId: String, opens: Int, logs: Int) {
        val app = context.applicationContext
        if (!app.container.settings.current().usageAnalytics) return
        val day = java.time.LocalDate.now().toString()
        val key = "$day|${toolId.take(40)}"
        lock.withLock {
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!p.contains(key) && p.all.size >= MAX_KEYS) return
            val (o, l) = parse(p.getString(key, null))
            p.edit().putString(key, "${o + opens},${l + logs}").apply()
        }
        if (opens + logs > 0 && pendingCount(app) % 25 == 0) flush(app)
    }

    private fun parse(v: String?): Pair<Int, Int> {
        val parts = v?.split(',') ?: return 0 to 0
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun pendingCount(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.values.sumOf { v -> parse(v as? String).let { it.first + it.second } }

    /** Deletes counts that haven't been sent (used when the user turns sharing off). */
    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Sends waiting counts. Best effort: anything not accepted by the server stays for next time. */
    suspend fun flush(context: Context) {
        val app = context.applicationContext
        val c = app.container
        if (!c.owner.configured) return
        if (!c.settings.current().usageAnalytics) { clear(app); return }
        lock.withLock {
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val snapshot = p.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.take(200)
            if (snapshot.isEmpty()) return
            val items = JsonArray(snapshot.mapNotNull { (k, v) ->
                val day = k.substringBefore('|'); val tool = k.substringAfter('|', "")
                if (tool.isEmpty()) return@mapNotNull null
                val (o, l) = parse(v)
                buildJsonObject { put("day", day); put("tool", tool); put("opens", o); put("logs", l) }
            })
            val body = buildJsonObject {
                put("action", "usage"); put("device_id", c.owner.deviceId); put("app_version", BuildConfig.VERSION_NAME)
                put("items", items)
            }
            val ok = runCatching { c.owner.post("app-sync", body).first in 200..299 }.getOrDefault(false)
            if (ok) {
                // Remove what was sent; counts added meanwhile for the same key are kept as the difference.
                val e = p.edit()
                for ((k, sent) in snapshot) {
                    val now = parse(p.getString(k, null)); val was = parse(sent)
                    val left = (now.first - was.first).coerceAtLeast(0) to (now.second - was.second).coerceAtLeast(0)
                    if (left.first + left.second == 0) e.remove(k) else e.putString(k, "${left.first},${left.second}")
                }
                e.apply()
            }
        }
    }
}
