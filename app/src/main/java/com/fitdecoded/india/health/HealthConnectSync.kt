package com.fitdecoded.india.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.BiomarkerEntry
import com.fitdecoded.india.data.db.HealthMetric
import com.fitdecoded.india.data.db.SleepEntry
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/**
 * Two-way Health Connect sync. Health Connect is where watches (Galaxy Watch / Samsung Health, Pixel Watch / Fitbit,
 * Amazfit / Zepp, Mi Fitness, Noise, Garmin via apps, etc.) and the phone's health app share data.
 *
 * READ (watch → FitDecoded): steps, distance, active calories, workouts, heart rate, resting HR, HRV, SpO₂, sleep, weight.
 * WRITE (FitDecoded → phone health): weight, workouts, water, meals. Writes use stable clientRecordIds, so re-syncing
 * updates instead of duplicating, and our own records are skipped when reading back (no echo).
 *
 * Every part runs only if the user granted that specific permission; partial grants work.
 */
class HealthConnectSync(private val context: Context, private val repo: FitRepository) {
    private val readTypes: List<KClass<out Record>> = listOf(
        StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, ExerciseSessionRecord::class,
        HeartRateRecord::class, RestingHeartRateRecord::class, HeartRateVariabilityRmssdRecord::class,
        OxygenSaturationRecord::class, SleepSessionRecord::class, BloodPressureRecord::class, BloodGlucoseRecord::class, WeightRecord::class,
    )
    private val writeTypes: List<KClass<out Record>> = listOf(WeightRecord::class, ExerciseSessionRecord::class, HydrationRecord::class, NutritionRecord::class)

    val permissions: Set<String> = readTypes.map { HealthPermission.getReadPermission(it) }.toSet() +
        writeTypes.map { HealthPermission.getWritePermission(it) }.toSet()

    fun status(): Int = HealthConnectClient.getSdkStatus(context)
    fun isAvailable() = status() == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(): Set<String> = if (!isAvailable()) emptySet() else HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
    suspend fun hasPermissions(): Boolean = granted().any { it in permissions }

    data class Result(val imported: Int, val exported: Int, val skipped: List<String>)

    /** Syncs the last [days] days both ways. */
    suspend fun sync(days: Int = 14): Result {
        val g = granted()
        if (g.isEmpty()) return Result(0, 0, listOf("No Health Connect permissions"))
        val client = HealthConnectClient.getOrCreate(context)
        fun canRead(k: KClass<out Record>) = HealthPermission.getReadPermission(k) in g
        fun canWrite(k: KClass<out Record>) = HealthPermission.getWritePermission(k) in g
        val zone = ZoneId.systemDefault()
        val today = Dates.today()
        val fromDay = today - days + 1
        val fromInstant = Instant.ofEpochMilli(Dates.startOfDayMillis(fromDay))
        val range = TimeRangeFilter.after(fromInstant)
        val own = context.packageName
        var imported = 0; var exported = 0
        val skipped = mutableListOf<String>()

        suspend fun metric(day: Long, type: String, v: Double?) { if (v != null && v > 0) { repo.healthDao.upsert(HealthMetric(epochDay = day, type = type, value = v)); imported++ } }

        // ---- Daily aggregates (steps / distance / calories / heart rate), one call per day bucket ----
        val metrics = buildSet {
            if (canRead(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (canRead(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            if (canRead(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (canRead(HeartRateRecord::class)) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MIN); add(HeartRateRecord.BPM_MAX) }
            if (canRead(RestingHeartRateRecord::class)) add(RestingHeartRateRecord.BPM_AVG)
        }
        if (metrics.isNotEmpty()) {
            val start = LocalDate.ofEpochDay(fromDay).atStartOfDay(); val end = LocalDate.ofEpochDay(today + 1).atStartOfDay()
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, TimeRangeFilter.between(start, end), Period.ofDays(1))).forEach { b ->
                val day = b.startTime.toLocalDate().toEpochDay(); val r = b.result
                val steps = r[StepsRecord.COUNT_TOTAL]
                val km = r[DistanceRecord.DISTANCE_TOTAL]?.inKilometers
                val kcal = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                if (steps != null || km != null || kcal != null) {
                    // One aggregate activity row per day keeps the Activity screen and step de-duplication working.
                    repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = day, type = "steps", steps = steps?.toInt(), distanceKm = km,
                        activeKcal = kcal, source = "health_connect", externalId = "steps-$day"))
                }
                metric(day, "steps", steps?.toDouble()); metric(day, "distance_km", km); metric(day, "active_kcal", kcal)
                metric(day, "avg_hr", r[HeartRateRecord.BPM_AVG]?.toDouble()); metric(day, "min_hr", r[HeartRateRecord.BPM_MIN]?.toDouble())
                metric(day, "max_hr", r[HeartRateRecord.BPM_MAX]?.toDouble()); metric(day, "resting_hr", r[RestingHeartRateRecord.BPM_AVG]?.toDouble())
            }
        }

        // ---- HRV and SpO₂: daily averages of samples ----
        if (canRead(HeartRateVariabilityRmssdRecord::class)) {
            readAll(client, HeartRateVariabilityRmssdRecord::class, range).groupBy { Dates.dayOf(it.time.toEpochMilli()) }
                .forEach { (d, l) -> metric(d, "hrv_ms", l.map { it.heartRateVariabilityMillis }.average()) }
        } else skipped += "HRV"
        if (canRead(OxygenSaturationRecord::class)) {
            readAll(client, OxygenSaturationRecord::class, range).groupBy { Dates.dayOf(it.time.toEpochMilli()) }
                .forEach { (d, l) -> metric(d, "spo2", l.map { it.percentage.value }.average()) }
        } else skipped += "Blood oxygen"

        // ---- Sleep: total minutes per wake-up day; also fills the Sleep log when the user hasn't logged that night ----
        if (canRead(SleepSessionRecord::class)) {
            readAll(client, SleepSessionRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }
                .groupBy { Dates.dayOf(it.endTime.toEpochMilli()) }.forEach { (d, l) ->
                    metric(d, "sleep_min", l.sumOf { (it.endTime.toEpochMilli() - it.startTime.toEpochMilli()) / 60_000.0 })
                    val main = l.maxBy { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }
                    if (repo.healthDao.sleepCount(d) == 0) repo.lifestyleDao.insertSleep(SleepEntry(epochDay = d, sleepStart = main.startTime.toEpochMilli(),
                        sleepEnd = main.endTime.toEpochMilli(), quality = 3, notes = "From Health Connect (quality not rated)"))
                }
        } else skipped += "Sleep"

        // ---- Workouts recorded on the watch ----
        if (canRead(ExerciseSessionRecord::class)) {
            readAll(client, ExerciseSessionRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { s ->
                repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = Dates.dayOf(s.startTime.toEpochMilli()), type = exerciseLabel(s.exerciseType),
                    durationMin = ((s.endTime.toEpochMilli() - s.startTime.toEpochMilli()) / 60_000).toInt(),
                    source = "health_connect", externalId = s.metadata.id, notes = s.title.orEmpty()))
                imported++
            }
        }

        // ---- Blood pressure and blood glucose ----
        if (canRead(BloodPressureRecord::class)) {
            readAll(client, BloodPressureRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { bp ->
                val ts = bp.time.toEpochMilli()
                repo.habitDao.upsertBiomarker(
                    BiomarkerEntry(
                        epochDay = Dates.dayOf(ts),
                        type = "blood_pressure",
                        value = bp.systolic.inMillimetersOfMercury,
                        secondaryValue = bp.diastolic.inMillimetersOfMercury,
                        unit = "mmHg",
                        source = "health_connect",
                        externalId = bp.metadata.id,
                        timestamp = ts,
                    ),
                )
                imported++
            }
        } else skipped += "Blood pressure"

        if (canRead(BloodGlucoseRecord::class)) {
            readAll(client, BloodGlucoseRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { bg ->
                val ts = bg.time.toEpochMilli()
                val type = if (bg.relationToMeal == BloodGlucoseRecord.RELATION_TO_MEAL_AFTER_MEAL) "postmeal_glucose" else "fasting_glucose"
                repo.habitDao.upsertBiomarker(
                    BiomarkerEntry(
                        epochDay = Dates.dayOf(ts),
                        type = type,
                        value = bg.level.inMilligramsPerDeciliter,
                        unit = "mg/dL",
                        source = "health_connect",
                        externalId = bg.metadata.id,
                        timestamp = ts,
                    ),
                )
                imported++
            }
        } else skipped += "Blood glucose"

        // ---- Weight from smart scales / other apps (skip our own writes, skip duplicates) ----
        if (canRead(WeightRecord::class)) {
            readAll(client, WeightRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { w ->
                val kg = w.weight.inKilograms; val ts = w.time.toEpochMilli()
                if (kg in 20.0..350.0 && repo.weightDao.findNear(kg, ts, 60_000) == null) {
                    repo.weightDao.insert(WeightEntry(weightKg = kg, epochDay = Dates.dayOf(ts), timestamp = ts, notes = "From Health Connect", source = "health_connect")); imported++
                }
            }
        }

        // ================= WRITE: FitDecoded → Health Connect =================
        fun offset(ms: Long): ZoneOffset = zone.rules.getOffset(Instant.ofEpochMilli(ms))
        if (canWrite(WeightRecord::class)) {
            val recs = repo.healthDao.weights(fromDay, today).filter { it.source != "health_connect" }.map { w ->
                WeightRecord(time = Instant.ofEpochMilli(w.timestamp), zoneOffset = offset(w.timestamp), weight = Mass.kilograms(w.weightKg),
                    metadata = Metadata.manualEntry(clientRecordId = "fd-weight-${w.id}"))
            }
            if (recs.isNotEmpty()) { client.insertRecords(recs); exported += recs.size }
        }
        if (canWrite(ExerciseSessionRecord::class)) {
            val recs = repo.sessionDao.completedInRange(fromDay, today).filter { it.endedAt != null && it.endedAt > it.startedAt }.map { s ->
                ExerciseSessionRecord(startTime = Instant.ofEpochMilli(s.startedAt), startZoneOffset = offset(s.startedAt),
                    endTime = Instant.ofEpochMilli(s.endedAt!!), endZoneOffset = offset(s.endedAt),
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, title = s.name,
                    metadata = Metadata.manualEntry(clientRecordId = "fd-session-${s.id}"))
            }
            if (recs.isNotEmpty()) { client.insertRecords(recs); exported += recs.size }
        }
        if (canWrite(HydrationRecord::class)) {
            val recs = repo.healthDao.waterEntries(fromDay, today).filter { it.amountMl > 0 }.map { w ->
                HydrationRecord(startTime = Instant.ofEpochMilli(w.timestamp), startZoneOffset = offset(w.timestamp),
                    endTime = Instant.ofEpochMilli(w.timestamp + 60_000), endZoneOffset = offset(w.timestamp),
                    volume = Volume.milliliters(w.amountMl.toDouble()), metadata = Metadata.manualEntry(clientRecordId = "fd-water-${w.id}"))
            }
            if (recs.isNotEmpty()) { client.insertRecords(recs); exported += recs.size }
        }
        if (canWrite(NutritionRecord::class)) {
            val recs = repo.healthDao.mealTotals(fromDay, today).filter { it.kcal > 0 }.map { m ->
                val startMs = mealEpochMillis(m.epochDay, m.mealType, m.timestamp)
                NutritionRecord(startTime = Instant.ofEpochMilli(startMs), startZoneOffset = offset(startMs),
                    endTime = Instant.ofEpochMilli(startMs + 60_000), endZoneOffset = offset(startMs),
                    energy = Energy.kilocalories(m.kcal), protein = Mass.grams(m.protein), totalCarbohydrate = Mass.grams(m.carbs),
                    totalFat = Mass.grams(m.fat), dietaryFiber = Mass.grams(m.fibre),
                    name = m.customName.ifBlank { m.mealType.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } },
                    mealType = mapHcMealType(m.mealType),
                    metadata = Metadata.manualEntry(clientRecordId = "fd-meal-${m.id}"))
            }
            if (recs.isNotEmpty()) { client.insertRecords(recs); exported += recs.size }
        }
        return Result(imported, exported, skipped)
    }

    /** Reads all pages of a record type. */
    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, range: TimeRangeFilter): List<T> {
        val out = mutableListOf<T>(); var token: String? = null
        do {
            val resp = client.readRecords(ReadRecordsRequest(type, range, pageSize = 1000, pageToken = token))
            out += resp.records; token = resp.pageToken
        } while (token != null && out.size < 20_000)
        return out
    }

    private fun exerciseLabel(t: Int) = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "running"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "walking"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "cycling"
        else -> "cardio"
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

internal fun mapHcMealType(mealType: String): Int = when (mealType.lowercase()) {
    "breakfast" -> MealType.MEAL_TYPE_BREAKFAST
    "lunch" -> MealType.MEAL_TYPE_LUNCH
    "dinner" -> MealType.MEAL_TYPE_DINNER
    "morning_snack", "evening_snack", "snack" -> MealType.MEAL_TYPE_SNACK
    else -> MealType.MEAL_TYPE_UNKNOWN
}

internal fun mealEpochMillis(epochDay: Long, mealType: String, loggedAtMs: Long): Long {
    if (Dates.dayOf(loggedAtMs) == epochDay) return loggedAtMs
    val hour = when (mealType.lowercase()) {
        "breakfast" -> 8
        "morning_snack" -> 11
        "lunch" -> 13
        "evening_snack", "snack" -> 17
        "dinner" -> 20
        else -> 12
    }
    return Dates.startOfDayMillis(epochDay) + hour * 3_600_000L
}
