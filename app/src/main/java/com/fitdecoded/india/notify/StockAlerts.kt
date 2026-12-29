package com.fitdecoded.india.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.SupplementSupply
import com.fitdecoded.india.util.exact

/** Tells the user once when a supplement runs low and once when it is finished. A new pack starts this over. */
object StockAlerts {
    private const val NOTIF_OFFSET = 60_000

    suspend fun check(context: Context, repo: FitRepository, supplementId: Long, account: String) {
        val s = repo.supplementDao.get(supplementId) ?: return
        val left = repo.supplementDao.stock().firstOrNull { it.supplementId == supplementId }?.left ?: return
        val prefs = context.getSharedPreferences("fd_stock_alerts", Context.MODE_PRIVATE)
        val key = "$account:$supplementId"
        val nid = NOTIF_OFFSET + (supplementId % 10_000).toInt()
        val level = SupplementSupply.level(left, s.reorderThreshold)
        val told = prefs.getInt(key, 0)
        if (level.ordinal < told) {
            prefs.edit().putInt(key, level.ordinal).apply()
            NotificationManagerCompat.from(context).cancel(nid)
        }
        if (level.ordinal <= told || !s.isActive || !Reminders.canNotify(context)) return
        val out = level == SupplementSupply.Level.OUT
        val title = if (out) "${s.name} is finished" else "${s.name} is running low"
        val text = if (out) "Bought more? Tap to add the new pack." else "${left.exact()} ${s.servingUnit} left. Time to reorder; tap to add the new pack when you have it."
        val open = PendingIntent.getActivity(
            context, nid,
            Intent(context, MainActivity::class.java)
                .putExtra("route", com.fitdecoded.india.ui.nav.R.supplement(supplementId))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        try {
            NotificationManagerCompat.from(context).notify(nid, n)
            prefs.edit().putInt(key, level.ordinal).apply()
        } catch (_: SecurityException) { }
    }
}
