package com.fitdecoded.india.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.nav.R as Routes
import java.util.concurrent.TimeUnit

/**
 * One notification a day before the free trial ends, so it never ends by surprise. Scheduled when the trial starts
 * and again on every app start (in case the phone restarted or the app was updated); the worker checks the trial is
 * still running and the user hasn't bought a plan before it says anything.
 */
object TrialReminder {
    private const val WORK = "trial_reminder"
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val NOTIFICATION_ID = 0x7a1a1

    /** When the reminder should fire for a trial ending at [until], or null if that moment has passed. */
    fun fireAt(until: Long, now: Long): Long? = (until - DAY_MS).takeIf { it > now }

    fun schedule(context: Context, until: Long, now: Long = System.currentTimeMillis()) {
        val at = fireAt(until, now) ?: return
        val req = OneTimeWorkRequestBuilder<TrialReminderWorker>()
            .setInitialDelay(at - now, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("until" to until))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)

    internal fun notify(context: Context) {
        if (!Reminders.canNotify(context)) return
        val message = "Your free Pro trial ends tomorrow. Pick a plan to keep the AI coach, snap-a-meal and your AI plans."
        val pi = PendingIntent.getActivity(context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java)
                .putExtra("route", Routes.PAYWALL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("FitDecoded · Pro trial")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pi).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n) } catch (_: SecurityException) { }
    }
}

class TrialReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val billing = applicationContext.container.billing
        // Only while the trial is still on and nothing has been bought (a paid plan or a Pro grant from the owner).
        val until = billing.trialUntil ?: return Result.success()
        if (billing.activePlan.value != null || billing.grantedByOwner) return Result.success()
        if (until - System.currentTimeMillis() > 36 * 60 * 60 * 1000L) return Result.success() // trial moved; a newer reminder is queued
        TrialReminder.notify(applicationContext)
        return Result.success()
    }
}
