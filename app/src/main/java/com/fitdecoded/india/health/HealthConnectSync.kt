package com.fitdecoded.india.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates
import java.time.Instant

/**
 * Optional, read-only Health Connect import. Requires the user to grant permissions in the
 * Health Connect UI. Imports are idempotent: rows are keyed by (source, externalId), so re-syncing
 * replaces rather than duplicates. Daily steps are one aggregate row per day.
 */
class HealthConnectSync(private val context: Context, private val repo: FitRepository) {
    val permissions = setOf(HealthPermission.getReadPermission(StepsRecord::class), HealthPermission.getReadPermission(ExerciseSessionRecord::class))

    fun status(): Int = HealthConnectClient.getSdkStatus(context)
    fun isAvailable() = status() == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasPermissions(): Boolean = isAvailable() &&
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().containsAll(permissions)

    /** Imports the last [days] days. Returns number of records written. */
    suspend fun sync(days: Int = 14): Int {
        if (!hasPermissions()) return 0
        val client = HealthConnectClient.getOrCreate(context)
        var count = 0
        val today = Dates.today()
        for (d in (today - days + 1)..today) {
            val start = Instant.ofEpochMilli(Dates.startOfDayMillis(d)); val end = Instant.ofEpochMilli(Dates.startOfDayMillis(d + 1))
            val agg = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, end)))
            val steps = agg[StepsRecord.COUNT_TOTAL] ?: continue
            repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = d, type = "steps", steps = steps.toInt(), source = "health_connect", externalId = "steps-$d"))
            count++
        }
        val from = Instant.ofEpochMilli(Dates.startOfDayMillis(today - days + 1))
        val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.after(from))).records
        sessions.forEach { s ->
            val type = when (s.exerciseType) {
                ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "running"
                ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "walking"
                ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "cycling"
                else -> "cardio"
            }
            repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = Dates.dayOf(s.startTime.toEpochMilli()), type = type,
                durationMin = ((s.endTime.toEpochMilli() - s.startTime.toEpochMilli()) / 60_000).toInt(),
                source = "health_connect", externalId = s.metadata.id, notes = s.title.orEmpty()))
            count++
        }
        return count
    }

    companion object {
        /** Steps for a day without double counting: Health Connect total wins over manual step entries. */
        fun effectiveSteps(entries: List<ActivityEntry>): Int? {
            val hc = entries.filter { it.type == "steps" && it.source == "health_connect" }.mapNotNull { it.steps }
            if (hc.isNotEmpty()) return hc.max()
            return entries.mapNotNull { it.steps }.takeIf { it.isNotEmpty() }?.sum()
        }
    }
}
