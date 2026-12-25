package com.fitdecoded.india.notify

import com.fitdecoded.india.data.repo.RepeatDoseException
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.ItemSchedule
import com.fitdecoded.india.data.db.SupplementIntake
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Per-item timed reminders for medications and supplements. Uses AlarmManager `setAndAllowWhileIdle`
 * with automatic next-occurrence rescheduling, "Mark taken" & "Snooze 15m" actions.
 */
object MedReminders {
    const val CHANNEL = "fd_med_reminders"
    const val ACTION_FIRE = "com.fitdecoded.india.MED_REMINDER_FIRE"
    const val ACTION_MARK_TAKEN = "com.fitdecoded.india.MED_REMINDER_TAKEN"
    const val ACTION_SNOOZE = "com.fitdecoded.india.MED_REMINDER_SNOOZE"

    private const val NOTIF_OFFSET = 80_000
    private const val SNOOZE_REQ_OFFSET = 180_000

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Medication & supplement reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scheduled dose alerts with Mark taken and Snooze actions"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 120, 250)
            },
        )
    }

    fun parseDaysMask(mask: String): Set<Int> =
        mask.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

    fun formatDaysMask(mask: String): String {
        val days = parseDaysMask(mask)
        return when {
            days.size == 7 -> "Daily"
            days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
            days == setOf(6, 7) -> "Weekends"
            days.isEmpty() -> "No days selected"
            else -> days.sorted().joinToString(", ") {
                DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault())
            }
        }
    }

    fun nextTriggerZdt(hour: Int, minute: Int, daysMask: String, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        val days = parseDaysMask(daysMask)
        if (days.isEmpty()) return null
        val t = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        for (offset in 0L..7L) {
            val candidate = ZonedDateTime.of(now.toLocalDate().plusDays(offset), t, now.zone)
            if (candidate.dayOfWeek.value in days && candidate.isAfter(now)) return candidate
        }
        return null
    }

    fun snoozeTriggerMs(nowMs: Long, minutes: Int = 15): Long = nowMs + minutes * 60_000L

    fun notifId(scheduleId: Long): Int = NOTIF_OFFSET + (scheduleId % 90_000L).toInt()

    private fun firePending(
        context: Context,
        scheduleId: Long,
        reqCode: Int = notifId(scheduleId),
        snoozeTitle: String = "",
        snoozeText: String = "",
        itemType: String = "",
        itemId: Long = 0L,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        reqCode,
        Intent(context, MedReminderReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra("schedule_id", scheduleId)
            .putExtra("title", snoozeTitle)
            .putExtra("text", snoozeText)
            .putExtra("item_type", itemType)
            .putExtra("item_id", itemId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun actionPending(context: Context, action: String, scheduleId: Long, itemType: String, itemId: Long, reqCode: Int, title: String, text: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            reqCode,
            Intent(context, MedReminderReceiver::class.java)
                .setAction(action)
                .putExtra("schedule_id", scheduleId)
                .putExtra("item_type", itemType)
                .putExtra("item_id", itemId)
                .putExtra("title", title)
                .putExtra("text", text),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun schedule(context: Context, schedule: ItemSchedule, title: String, subtitle: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val next = if (schedule.enabled) nextTriggerZdt(schedule.hour, schedule.minute, schedule.daysMask) else null
        if (next == null) {
            cancel(context, schedule.id)
            return
        }
        setOnTime(
            am,
            next.toInstant().toEpochMilli(),
            firePending(context, schedule.id, notifId(schedule.id), title, subtitle, schedule.itemType, schedule.itemId),
        )
    }

    fun cancel(context: Context, scheduleId: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        am?.cancel(firePending(context, scheduleId))
        NotificationManagerCompat.from(context).cancel(notifId(scheduleId))
    }

    suspend fun syncAll(context: Context) {
        val db = context.container.db
        val dao = db.medicalDao()
        val meds = dao.activeMedications().associateBy { it.id }
        val sups = db.supplementDao().active().associateBy { it.id }
        val enabled = dao.enabledSchedules()
        enabled.forEach { s ->
            val title: String?
            val subtitle: String
            when (s.itemType) {
                "medication" -> {
                    val m = meds[s.itemId]
                    title = m?.let { "Take ${it.name}" + if (it.dosage.isNotBlank()) " · ${it.dosage}" else "" }
                    subtitle = listOfNotNull(
                        s.label.takeIf { it.isNotBlank() },
                        m?.instructions?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ").ifBlank { "%02d:%02d scheduled".format(Locale.US, s.hour, s.minute) }
                }
                "supplement" -> {
                    val sup = sups[s.itemId]
                    title = sup?.let { "Take ${it.name}" }
                    subtitle = listOfNotNull(
                        s.label.takeIf { it.isNotBlank() },
                        sup?.userDirectedDose?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ").ifBlank { "%02d:%02d scheduled".format(Locale.US, s.hour, s.minute) }
                }
                else -> {
                    title = null
                    subtitle = ""
                }
            }
            if (title == null) cancel(context, s.id) else schedule(context, s, title, subtitle)
        }
    }

    internal fun scheduleSnooze(context: Context, scheduleId: Long, itemType: String, itemId: Long, title: String, text: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val reqCode = SNOOZE_REQ_OFFSET + (scheduleId % 90_000L).toInt()
        setOnTime(
            am,
            snoozeTriggerMs(System.currentTimeMillis()),
            firePending(context, scheduleId, reqCode, title, text, itemType, itemId),
        )
    }

    internal fun showNotification(context: Context, scheduleId: Long, itemType: String, itemId: Long, title: String, text: String) {
        if (!Reminders.canNotify(context)) return
        val nid = notifId(scheduleId)
        val route = if (itemType == "supplement" && itemId > 0L) com.fitdecoded.india.ui.nav.R.supplement(itemId) else com.fitdecoded.india.ui.nav.R.MEDICATIONS
        val open = PendingIntent.getActivity(
            context,
            nid,
            Intent(context, MainActivity::class.java)
                .putExtra("route", route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val takeReq = (nid * 10) + 1
        val snoozeReq = (nid * 10) + 2
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Mark taken", actionPending(context, ACTION_MARK_TAKEN, scheduleId, itemType, itemId, takeReq, title, text))
            .addAction(0, "Snooze 15m", actionPending(context, ACTION_SNOOZE, scheduleId, itemType, itemId, snoozeReq, title, text))
            .build()
        try { NotificationManagerCompat.from(context).notify(nid, n) } catch (_: SecurityException) { }
    }
}

class MedReminderReceiver : BroadcastReceiver() {
    private suspend fun alreadyLogged(context: Context) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        android.widget.Toast.makeText(context, com.fitdecoded.india.ui.i18n.Translator.translate("This dose is already logged"), android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra("schedule_id", 0L)
        val itemType = intent.getStringExtra("item_type").orEmpty()
        val itemId = intent.getLongExtra("item_id", 0L)
        val title = intent.getStringExtra("title").orEmpty()
        val text = intent.getStringExtra("text").orEmpty()
        when (intent.action) {
            MedReminders.ACTION_SNOOZE -> {
                if (scheduleId > 0L) {
                    NotificationManagerCompat.from(context).cancel(MedReminders.notifId(scheduleId))
                    MedReminders.scheduleSnooze(context, scheduleId, itemType, itemId, title, text)
                }
            }
            MedReminders.ACTION_MARK_TAKEN -> {
                if (scheduleId <= 0L || itemId <= 0L) return
                NotificationManagerCompat.from(context).cancel(MedReminders.notifId(scheduleId))
                val pending = goAsync()
                context.container.appScope.launch {
                    try {
                        val repo = context.container.repo
                        if (itemType == "medication") {
                            // A dose already taken in the app, or a second press, isn't logged twice.
                            try { repo.logMedicationIntake(itemId, "taken", scheduleId, Dates.today()) } catch (e: RepeatDoseException) { alreadyLogged(context) }
                        } else if (itemType == "supplement") {
                            repo.supplementDao.get(itemId)?.let { sup ->
                                // Supplement doses don't carry their reminder, so count them: the 2nd reminder needs 2 doses to be done.
                                val today = Dates.today()
                                val dow = Dates.date(today).dayOfWeek.value
                                val slot = repo.medicalDao.enabledSchedules().filter { it.itemType == "supplement" && it.itemId == itemId && dow in MedReminders.parseDaysMask(it.daysMask) }.indexOfFirst { it.id == scheduleId }
                                val taken = repo.supplementDao.intakeRange(today, today).count { it.supplementId == itemId }
                                if (slot in 0 until taken) alreadyLogged(context)
                                else try { repo.logIntake(SupplementIntake(supplementId = sup.id, epochDay = today, amount = sup.servingSize)) } catch (e: RepeatDoseException) { alreadyLogged(context) }
                            }
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            MedReminders.ACTION_FIRE -> {
                if (scheduleId <= 0L) return
                val pending = goAsync()
                context.container.appScope.launch {
                    try {
                        val db = context.container.db
                        val sched = db.medicalDao().getSchedule(scheduleId)
                        if (sched != null && sched.enabled) {
                            val activeTitle = title.ifBlank { "Scheduled dose" }
                            val activeText = text.ifBlank { "%02d:%02d reminder".format(Locale.US, sched.hour, sched.minute) }
                            MedReminders.showNotification(context, sched.id, sched.itemType, sched.itemId, activeTitle, activeText)
                            MedReminders.syncAll(context)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

class MedBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) return
        val pending = goAsync()
        context.container.appScope.launch {
            try {
                MedReminders.syncAll(context)
                val repo = context.container.repo
                repo.habitDao.reminders().forEach { Reminders.schedule(context, it) }
                repo.fastingDao.active()?.let { fast ->
                    Alerts.schedule(
                        context,
                        Alerts.FAST,
                        fast.startAt + fast.targetHours * 3_600_000L,
                        "Fast complete 🎉",
                        "You reached your ${fast.targetHours}h fasting goal. Break it with a balanced, protein-rich meal.",
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
