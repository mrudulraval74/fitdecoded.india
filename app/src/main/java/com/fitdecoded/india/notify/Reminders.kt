package com.fitdecoded.india.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.ReminderSetting
import com.fitdecoded.india.data.repo.programPlanDays
import com.fitdecoded.india.util.Dates
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Optional reminders using WorkManager periodic work (battery friendly; Android may delay delivery slightly).
 * Each reminder only fires if still relevant (e.g. water reminder is skipped once the target is reached).
 */
object Reminders {
    const val CHANNEL = "fd_reminders"

    val labels = mapOf(
        "workout" to "Workout", "water" to "Water", "meals" to "Meals", "supplements" to "Supplements",
        "sleep" to "Sleep", "weight" to "Weight check-in", "measurements" to "Weekly measurements", "challenges" to "Challenge check-in",
    )

    /** Reminder types people can see and get; the challenge check-in waits for the later phase. */
    fun available(type: String): Boolean = type != "challenges" || com.fitdecoded.india.LaunchFeatures.later()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Optional FitDecoded reminders you enable in Settings"
        })
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun schedule(context: Context, r: ReminderSetting) {
        val wm = WorkManager.getInstance(context)
        val name = "reminder_${r.type}"
        if (!r.enabled) { wm.cancelUniqueWork(name); return }
        val periodHours = when (r.type) { "water" -> r.intervalHours.coerceIn(1, 6).toLong(); "measurements" -> 24L * 7; else -> 24L }
        val delay = firstDelayMinutes(LocalDateTime.now(), r.hour, r.minute, periodHours)
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(periodHours, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .setInputData(workDataOf("type" to r.type))
            .build()
        // Not UPDATE: UPDATE keeps the old enqueue time and adds the new delay to it, so every reschedule
        // (app update, reboot, settings change) moved reminders earlier. Re-enqueueing starts the clock now.
        wm.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, req)
    }

    /** Minutes until the next slot at hour:minute (repeating every [periodHours] within the day for water), never negative. */
    fun firstDelayMinutes(now: LocalDateTime, hour: Int, minute: Int, periodHours: Long): Long {
        var first = now.with(LocalTime.of(hour, minute)).withSecond(0).withNano(0)
        val step = periodHours.coerceAtMost(24)
        while (!first.isAfter(now)) first = first.plusHours(step)
        return Duration.between(now, first).toMinutes().coerceAtLeast(0)
    }

    fun routeForType(type: String): String = when (type) {
        "water" -> com.fitdecoded.india.ui.nav.R.WATER
        "workout" -> com.fitdecoded.india.ui.nav.R.TRAIN
        "meals" -> com.fitdecoded.india.ui.nav.R.FUEL
        "supplements" -> com.fitdecoded.india.ui.nav.R.SUPPLEMENTS
        "sleep" -> com.fitdecoded.india.ui.nav.R.SLEEP
        "weight" -> com.fitdecoded.india.ui.nav.R.WEIGHT
        "measurements" -> com.fitdecoded.india.ui.nav.R.MEASUREMENTS
        "challenges" -> com.fitdecoded.india.ui.nav.R.CHALLENGES
        else -> com.fitdecoded.india.ui.nav.R.HOME
    }

    /**
     * Makes WorkManager match the saved settings: queues enabled reminders that have no pending work (after a
     * restore, a reset or switching account, the settings come back but the queued work does not) and cancels
     * disabled ones. Reminders already queued are left alone, so their times don't move.
     */
    fun ensureScheduled(context: Context, settings: List<ReminderSetting>) {
        val wm = WorkManager.getInstance(context)
        settings.forEach { r ->
            val name = "reminder_${r.type}"
            if (!r.enabled) { wm.cancelUniqueWork(name); return@forEach }
            val queued = runCatching { wm.getWorkInfosForUniqueWork(name).get() }.getOrNull().orEmpty().any { !it.state.isFinished }
            if (!queued) schedule(context, r)
        }
    }

    fun cancelAll(context: Context) = labels.keys.forEach { WorkManager.getInstance(context).cancelUniqueWork("reminder_$it") }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val type = inputData.getString("type") ?: return Result.success()
        val repo = applicationContext.container.repo
        val today = Dates.today()
        val hour = LocalTime.now().hour
        val message: String? = when (type) {
            "water" -> {
                if (hour < 8 || hour >= 22) null else {
                    val target = repo.profileDao.targets()?.waterMl ?: 2500
                    val had = repo.lifestyleDao.waterByDay(today, today).firstOrNull()?.amount?.toInt() ?: 0
                    if (had >= target) null else "You've had $had of $target ml today. Time for a glass of water."
                }
            }
            "workout" -> if (repo.sessionDao.completedInRange(today, today).isNotEmpty()) null else {
                // During a transformation program, remind only on its training days and name the session.
                val program = applicationContext.container.settings.current().transformation?.takeIf { today in it.startEpochDay..it.endEpochDay }
                val planDays = program?.let { repo.programPlanDays(it.planId) }.orEmpty()
                if (program != null && planDays.isNotEmpty()) com.fitdecoded.india.domain.Transformation.workoutReminder(
                    com.fitdecoded.india.domain.Transformation.day(program, today, planDays), program.lengthDays)
                else "Ready to train? Your next workout is waiting in Train."
            }
            "meals" -> {
                val loggedKcal = repo.mealDao.dailyTotals(today, today).firstOrNull()?.kcal ?: 0.0
                val calTarget = repo.profileDao.targets()?.calories ?: 1500
                when {
                    loggedKcal <= 0 -> "Don't forget to log today's meals in Food."
                    hour >= 17 && loggedKcal < calTarget * 0.4 -> "You've logged ${loggedKcal.toInt()} kcal so far today — remember to log dinner and snacks in Food."
                    else -> null
                }
            }
            "supplements" -> if (repo.supplementDao.active().isEmpty()) null else "Supplement check-in: record today's intake."
            "sleep" -> "Wind down for a good night's sleep. Record your sleep in the morning."
            "weight" -> if (repo.weightDao.range(today, today).isNotEmpty()) null else "Morning weigh-in: record your weight before breakfast."
            "measurements" -> "Weekly check-in: record body measurements and progress photos."
            "challenges" -> if (!Reminders.available(type) || repo.habitDao.activeChallenges().isEmpty()) null else "Check today's challenge habits before the day ends."
            else -> null
        }
        if (message != null && Reminders.canNotify(applicationContext)) {
            val pi = PendingIntent.getActivity(applicationContext, type.hashCode(),
                Intent(applicationContext, MainActivity::class.java)
                    .putExtra("route", Reminders.routeForType(type))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(applicationContext, Reminders.CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("FitDecoded · ${Reminders.labels[type]}")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(pi).setAutoCancel(true).build()
            try { NotificationManagerCompat.from(applicationContext).notify(type.hashCode(), n) } catch (_: SecurityException) { }
        }
        return Result.success()
    }
}
