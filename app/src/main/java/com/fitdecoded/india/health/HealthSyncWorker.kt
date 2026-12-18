package com.fitdecoded.india.health

import android.content.Context
import androidx.room.InvalidationTracker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.AppDatabase
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/**
 * Keeps FitDecoded and Health Connect in step without the user pressing "Sync":
 *  - every minute while the app is on screen ([live]),
 *  - a few seconds after a meal, water, weight, sleep or gym session is logged, edited or deleted ([attach]),
 *  - every 15 minutes in the background ([HealthSyncWorker]). Background runs always write; they read watch data
 *    only if the user allowed "access data in the background" in Health Connect.
 */
object HealthAutoSync {
    private const val PERIODIC = "hc_sync_periodic"
    private const val SOON = "hc_sync_soon"
    const val LIVE_INTERVAL_MS = 60_000L

    /** Tables whose changes should reach Health Connect quickly. Imports never rewrite these on every run, so no loop. */
    private val WATCHED = arrayOf("meals", "meal_items", "water_entries", "weight_entries", "sleep_entries", "workout_sessions")

    fun schedulePeriodic(context: Context) {
        val namespace = context.applicationContext.container.localStorageNamespace
        val work = if (namespace == "legacy") PERIODIC else "${PERIODIC}_$namespace"
        val req = PeriodicWorkRequestBuilder<HealthSyncWorker>(15, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString("storage_namespace", namespace).build()).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(work, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Debounced: repeated changes within a few seconds produce one sync. */
    fun scheduleSoon(context: Context, delaySeconds: Long = 4) {
        val namespace = context.applicationContext.container.localStorageNamespace
        val work = if (namespace == "legacy") SOON else "${SOON}_$namespace"
        val req = OneTimeWorkRequestBuilder<HealthSyncWorker>()
            .setInputData(Data.Builder().putString("storage_namespace", namespace).build())
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(work, ExistingWorkPolicy.REPLACE, req)
    }

    fun attach(context: Context, db: AppDatabase) {
        val app = context.applicationContext
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(WATCHED) {
            override fun onInvalidated(tables: Set<String>) { scheduleSoon(app) }
        })
    }

    /** Runs while the app is on screen: syncs now, then every minute. Cancel the calling coroutine to stop. */
    suspend fun live(context: Context) {
        val c = context.container
        while (true) {
            if (c.settings.current().healthConnectEnabled) runCatching { HealthConnectSync(context.applicationContext, c.repo).sync(days = 3) }
            delay(LIVE_INTERVAL_MS)
        }
    }
}

class HealthSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val expected = inputData.getString("storage_namespace") ?: "legacy"
        if (c.localStorageNamespace != expected) return Result.success()
        if (!c.settings.current().healthConnectEnabled) return Result.success()
        runCatching { HealthConnectSync(applicationContext, c.repo).sync(days = 3, background = true) }
        return Result.success()
    }
}
