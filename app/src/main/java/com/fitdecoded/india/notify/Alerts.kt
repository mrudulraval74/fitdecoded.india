package com.fitdecoded.india.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Timer alerts (rest timer finished, fast completed) and live ongoing rest-timer notification
 * with chronometer countdown + interactive +15s / Skip controls.
 */
object Alerts {
    const val CHANNEL = "fd_timers"
    const val LIVE_CHANNEL = "fd_rest_live"
    const val REST = 7001
    const val REST_LIVE = 7003
    const val FAST = 7002

    const val ACTION_REST_ADD = "com.fitdecoded.india.ACTION_REST_ADD"
    const val ACTION_REST_SKIP = "com.fitdecoded.india.ACTION_REST_SKIP"

    data class RestTimerState(val endsAtMs: Long = 0L, val totalSec: Int = 0)

    private val _restState = MutableStateFlow(RestTimerState())
    val restState = _restState.asStateFlow()

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Timers", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Rest timer and fasting timer alerts"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(LIVE_CHANNEL, "Active Rest Timer", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Live countdown while resting between sets"
                setShowBadge(false)
            }
        )
    }

    private fun pending(context: Context, id: Int, title: String = "", text: String = "") = PendingIntent.getBroadcast(
        context, id,
        Intent(context, AlertReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("text", text),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun actionPending(context: Context, action: String, reqCode: Int) = PendingIntent.getBroadcast(
        context, reqCode,
        Intent(context, AlertReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context, id: Int, atMillis: Long, title: String, text: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        setOnTime(am, atMillis, pending(context, id, title, text))
    }

    /** Sets the "fast complete" alert, unless it was already shown for this fast (a restart must not repeat it). */
    fun scheduleFast(context: Context, fast: com.fitdecoded.india.data.db.FastingSession) {
        if (fastPrefs(context).getLong(FAST_SHOWN, 0L) == fast.startAt) return
        schedule(
            context, FAST, fast.startAt + fast.targetHours * 3_600_000L, "Fast complete 🎉",
            "You reached your ${fast.targetHours}h fasting goal. Break it with a balanced, protein-rich meal.",
        )
    }

    /** True once for a running fast that has reached its goal. A fast that runs later than the alarm gets a new alarm. */
    internal suspend fun fastJustReached(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val fast = context.container.repo.fastingDao.active() ?: return false
        if (fast.startAt + fast.targetHours * 3_600_000L > now + 60_000L) { scheduleFast(context, fast); return false }
        if (fastPrefs(context).getLong(FAST_SHOWN, 0L) == fast.startAt) return false
        fastPrefs(context).edit().putLong(FAST_SHOWN, fast.startAt).apply()
        return true
    }

    private const val FAST_SHOWN = "shown_for_start"
    private fun fastPrefs(context: Context) = context.getSharedPreferences("fd_fast_alert", Context.MODE_PRIVATE)

    private fun persistRest(context: Context, state: RestTimerState) {
        context.getSharedPreferences("fd_rest_timer", Context.MODE_PRIVATE).edit()
            .putLong("ends_at_ms", state.endsAtMs)
            .putInt("total_sec", state.totalSec)
            .apply()
    }

    fun restoreIfActive(context: Context) {
        if (_restState.value.endsAtMs > System.currentTimeMillis()) return
        val prefs = context.getSharedPreferences("fd_rest_timer", Context.MODE_PRIVATE)
        val end = prefs.getLong("ends_at_ms", 0L)
        val total = prefs.getInt("total_sec", 0)
        if (end > System.currentTimeMillis() && total > 0) {
            _restState.value = RestTimerState(end, total)
        } else if (end != 0L) {
            persistRest(context, RestTimerState())
        }
    }

    fun startRest(context: Context, seconds: Int) {
        if (seconds <= 0) return
        val end = System.currentTimeMillis() + seconds * 1000L
        val next = RestTimerState(end, seconds)
        _restState.value = next
        persistRest(context, next)
        schedule(context, REST, end, "Rest over", "Time for your next set.")
        showLiveRestNotification(context, end)
    }

    internal fun extendRestEndMs(nowMs: Long, currentEndMs: Long, deltaSec: Int): Long =
        maxOf(nowMs, currentEndMs) + deltaSec * 1000L

    fun extendRest(context: Context, extraSeconds: Int = 15) {
        val cur = _restState.value
        val nowMs = System.currentTimeMillis()
        val end = extendRestEndMs(nowMs, cur.endsAtMs, extraSeconds)
        if (end <= nowMs) {
            cancelRest(context)
            return
        }
        val remSec = kotlin.math.ceil((end - nowMs) / 1000.0).toInt().coerceAtLeast(1)
        val nextTotal = if (extraSeconds > 0) maxOf(cur.totalSec + extraSeconds, remSec) else cur.totalSec.coerceAtLeast(remSec)
        val next = RestTimerState(end, nextTotal)
        _restState.value = next
        persistRest(context, next)
        schedule(context, REST, end, "Rest over", "Time for your next set.")
        showLiveRestNotification(context, end)
    }

    /** Clears the ongoing notification & UI banner without cancelling a finish alarm that is about to ring. */
    fun clearRestBanner(context: Context) {
        _restState.value = RestTimerState()
        persistRest(context, RestTimerState())
        NotificationManagerCompat.from(context).cancel(REST_LIVE)
    }

    fun cancelRest(context: Context) {
        _restState.value = RestTimerState()
        persistRest(context, RestTimerState())
        cancel(context, REST)
        NotificationManagerCompat.from(context).cancel(REST_LIVE)
    }

    fun showLiveRestNotification(context: Context, endsAtMs: Long) {
        if (!Reminders.canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, REST_LIVE,
            Intent(context, MainActivity::class.java)
                .putExtra("route", com.fitdecoded.india.ui.nav.R.SESSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, LIVE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Resting between sets")
            .setContentText("Next set countdown")
            .setWhen(endsAtMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, "+15s", actionPending(context, ACTION_REST_ADD, 7101))
            .addAction(0, "Skip", actionPending(context, ACTION_REST_SKIP, 7102))
            .build()
        try { NotificationManagerCompat.from(context).notify(REST_LIVE, n) } catch (_: SecurityException) { }
    }

    fun cancel(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, id))
        NotificationManagerCompat.from(context).cancel(id)
        if (id == REST) NotificationManagerCompat.from(context).cancel(REST_LIVE)
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Alerts.ACTION_REST_ADD -> {
                Alerts.extendRest(context, 15)
                return
            }
            Alerts.ACTION_REST_SKIP -> {
                Alerts.cancelRest(context)
                return
            }
        }
        val id = intent.getIntExtra("id", 0)
        if (id == 0 || !Reminders.canNotify(context)) return
        if (id == Alerts.FAST) {
            // The fast may have been ended early or changed on another phone since the alarm was set.
            val pending: PendingResult? = goAsync()
            context.container.appScope.launch {
                try { if (Alerts.fastJustReached(context)) show(context, id, intent) } finally { pending?.finish() }
            }
            return
        }
        show(context, id, intent)
    }

    private fun show(context: Context, id: Int, intent: Intent) {
        if (id == Alerts.REST) {
            NotificationManagerCompat.from(context).cancel(Alerts.REST_LIVE)
        }
        val targetRoute = if (id == Alerts.REST) com.fitdecoded.india.ui.nav.R.SESSION else com.fitdecoded.india.ui.nav.R.FASTING
        val open = PendingIntent.getActivity(context, id,
            Intent(context, MainActivity::class.java)
                .putExtra("route", targetRoute)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, Alerts.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(intent.getStringExtra("title"))
            .setContentText(intent.getStringExtra("text"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .setTimeoutAfter(if (id == Alerts.REST) 60_000 else 0)
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) { }
    }
}

/**
 * Wakes the phone at [atMillis], exactly when Android allows it (Android 12+ asks for exact-alarm access),
 * otherwise as close as the system's batching allows. A refused exact alarm never crashes the app.
 */
internal fun setOnTime(am: AlarmManager, atMillis: Long, operation: android.app.PendingIntent) {
    val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    if (exact) {
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation); return } catch (_: SecurityException) { }
    }
    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
}
