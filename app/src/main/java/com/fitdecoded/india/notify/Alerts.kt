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

/**
 * One-shot timer alerts (rest timer finished, fast completed) that fire even when the screen is off.
 * Uses inexact allow-while-idle alarms, so no exact-alarm permission is needed; delivery is usually
 * within seconds while the phone is in use.
 */
object Alerts {
    const val CHANNEL = "fd_timers"
    const val REST = 7001
    const val FAST = 7002

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Timers", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Rest timer and fasting timer alerts"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
            })
    }

    private fun pending(context: Context, id: Int, title: String = "", text: String = "") = PendingIntent.getBroadcast(
        context, id,
        Intent(context, AlertReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("text", text),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context, id: Int, atMillis: Long, title: String, text: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending(context, id, title, text))
    }

    fun cancel(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, id))
        NotificationManagerCompat.from(context).cancel(id)
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        if (id == 0 || !Reminders.canNotify(context)) return
        val open = PendingIntent.getActivity(context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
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
