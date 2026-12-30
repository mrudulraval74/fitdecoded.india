package com.fitdecoded.india.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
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
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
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
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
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
 * READ (watch → FitDecoded): steps, distance, active calories, workouts, heart rate, resting HR, HRV, SpO₂, sleep,
 * blood pressure, blood glucose, weight. Watch workouts deleted in Health Connect are removed here too.
 * WRITE (FitDecoded → Health Connect): weight, gym sessions, manual cardio, sleep, water, meals. Every record has a
 * stable clientRecordId, so an edit here updates the same record there, and a delete here deletes it there.
 * Our own records are skipped when reading back (no echo).
 *
 * Runs automatically: when the app opens or returns to the screen, every minute while it is open, a few seconds after
 * you log something, and every 15 minutes in the background (see [HealthSyncWorker]).
 * Every part runs only if the user granted that specific permission; partial grants work.
 */
class HealthConnectSync(private val context: Context, private val repo: FitRepository) {
    private val readTypes: List<KClass<out Record>> = listOf(
        StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, ExerciseSessionRecord::class,
        HeartRateRecord::class, RestingHeartRateRecord::class, HeartRateVariabilityRmssdRecord::class,
        OxygenSaturationRecord::class, SleepSessionRecord::class, BloodPressureRecord::class, BloodGlucoseRecord::class, WeightRecord::class,
    )
    private val writeTypes: List<KClass<out Record>> = listOf(
        WeightRecord::class, ExerciseSessionRecord::class, HydrationRecord::class, NutritionRecord::class, SleepSessionRecord::class,
    )

    /** Data permissions, plus background reading where this phone's Health Connect supports it. */
    val permissions: Set<String> = readTypes.map { HealthPermission.getReadPermission(it) }.toSet() +
        writeTypes.map { HealthPermission.getWritePermission(it) }.toSet() +
        (if (supportsBackgroundRead()) setOf(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND) else emptySet())

    fun status(): Int = HealthConnectClient.getSdkStatus(context)
    fun isAvailable() = status() == HealthConnectClient.SDK_AVAILABLE

    private fun supportsBackgroundRead(): Boolean = runCatching {
        isAvailable() && HealthConnectClient.getOrCreate(context).features
            .getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    suspend fun granted(): Set<String> = if (!isAvailable()) emptySet() else HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
    suspend fun hasPermissions(): Boolean = granted().any { it in permissions }

    /** [skipped] are types the user has not allowed; [failed] are allowed ones that could not be read or written this time. */
    data class Result(val imported: Int, val exported: Int, val skipped: List<String>, val failed: List<String> = emptyList())

    /** Looks at what Health Connect holds for each box on the Watch & health page, and which apps wrote it. */
    suspend fun inspect(days: Int = 30): Map<WatchMetric, MetricCheck> {
        if (!isAvailable()) return emptyMap()
        val g = granted()
        if (g.none { it in permissions }) return emptyMap()
        val client = HealthConnectClient.getOrCreate(context)
        val range = TimeRangeFilter.after(Instant.ofEpochMilli(Dates.startOfDayMillis(Dates.today() - days + 1)))
        suspend fun <T : Record> check(type: KClass<T>): MetricCheck {
            if (HealthPermission.getReadPermission(type) !in g) return MetricCheck(MetricCheck.State.NOT_ALLOWED)
            suspend fun apps(only: Set<DataOrigin>, size: Int) = client.readRecords(
                ReadRecordsRequest(type, range, dataOriginFilter = only, ascendingOrder = false, pageSize = size),
            ).records.map { it.metadata.dataOrigin.packageName }.filter { it != context.packageName }.toSet()
            return try {
                val recent = apps(emptySet(), 100)
                // The phone can write steps every minute, so a watch app's own entries may be further back.
                val watch = if (recent.isNotEmpty() && recent.all(WatchData::isPhone)) apps(WatchData.knownApps.map { DataOrigin(it) }.toSet(), 1) else emptySet()
                MetricCheck(if (recent.isEmpty()) MetricCheck.State.EMPTY else MetricCheck.State.FOUND, recent + watch)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { MetricCheck(MetricCheck.State.FAILED) }
        }
        return WatchMetric.entries.associateWith { m ->
            when (m) {
                WatchMetric.STEPS -> check(StepsRecord::class)
                WatchMetric.DISTANCE -> check(DistanceRecord::class)
                WatchMetric.ACTIVE_ENERGY -> check(ActiveCaloriesBurnedRecord::class)
                WatchMetric.RESTING_HR -> check(RestingHeartRateRecord::class)
                WatchMetric.HEART_RATE -> check(HeartRateRecord::class)
                WatchMetric.HRV -> check(HeartRateVariabilityRmssdRecord::class)
                WatchMetric.BLOOD_OXYGEN -> check(OxygenSaturationRecord::class)
                WatchMetric.SLEEP -> check(SleepSessionRecord::class)
            }
        }
    }

    /**
     * Syncs the last [days] days both ways. With [background] true (no app on screen), reads happen only if the user
     * allowed background reading; writes always do.
     */
    suspend fun sync(days: Int = 14, background: Boolean = false): Result = lock.withLock { syncLocked(days, background) }

    private suspend fun syncLocked(days: Int, background: Boolean): Result {
        val g = granted()
        if (g.none { it in permissions }) return Result(0, 0, listOf("No Health Connect permissions"))
        val client = HealthConnectClient.getOrCreate(context)
        val mayRead = !background || HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in g
        fun canRead(k: KClass<out Record>) = mayRead && HealthPermission.getReadPermission(k) in g
        fun canWrite(k: KClass<out Record>) = HealthPermission.getWritePermission(k) in g
        val zone = ZoneId.systemDefault()
        val today = Dates.today()
        val fromDay = today - days + 1
        val fromInstant = Instant.ofEpochMilli(Dates.startOfDayMillis(fromDay))
        val range = TimeRangeFilter.after(fromInstant)
        val own = context.packageName
        var imported = 0; var exported = 0
        val skipped = mutableListOf<String>(); val failed = mutableListOf<String>()
        // One failing data type (e.g. a permission revoked mid-sync) must not stop the others.
        suspend fun part(label: String, block: suspend () -> Unit) {
            runCatching { block() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; failed += label }
        }

        suspend fun metric(day: Long, type: String, v: Double?) { if (v != null && v > 0) { repo.healthDao.upsert(HealthMetric(epochDay = day, type = type, value = v)); imported++ } }

        // ---- Daily aggregates (steps / distance / calories / heart rate), one call per day bucket ----
        // Heart rate is asked for apart from steps, so a problem with one never empties the other.
        suspend fun daily(metrics: Set<AggregateMetric<*>>, use: suspend (Long, AggregationResult) -> Unit) {
            val start = LocalDate.ofEpochDay(fromDay).atStartOfDay(); val end = LocalDate.ofEpochDay(today + 1).atStartOfDay()
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, TimeRangeFilter.between(start, end), Period.ofDays(1)))
                .forEach { use(it.startTime.toLocalDate().toEpochDay(), it.result) }
        }
        val activity = buildSet<AggregateMetric<*>> {
            if (canRead(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (canRead(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            if (canRead(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        }
        if (activity.isNotEmpty()) part("Steps") {
            daily(activity) { day, r ->
                val steps = r[StepsRecord.COUNT_TOTAL]
                val km = r[DistanceRecord.DISTANCE_TOTAL]?.inKilometers
                val kcal = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                if (steps != null || km != null || kcal != null) {
                    // One aggregate activity row per day keeps the Activity screen and step de-duplication working.
                    repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = day, type = "steps", steps = steps?.toInt(), distanceKm = km,
                        activeKcal = kcal, source = "health_connect", externalId = "steps-$day"))
                }
                metric(day, "steps", steps?.toDouble()); metric(day, "distance_km", km); metric(day, "active_kcal", kcal)
            }
        }
        if (canRead(HeartRateRecord::class)) part("Heart rate") {
            daily(setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX)) { day, r ->
                metric(day, "avg_hr", r[HeartRateRecord.BPM_AVG]?.toDouble()); metric(day, "min_hr", r[HeartRateRecord.BPM_MIN]?.toDouble())
                metric(day, "max_hr", r[HeartRateRecord.BPM_MAX]?.toDouble())
            }
        } else if (mayRead) skipped += "Heart rate"
        if (canRead(RestingHeartRateRecord::class)) part("Resting heart rate") {
            daily(setOf(RestingHeartRateRecord.BPM_AVG)) { day, r -> metric(day, "resting_hr", r[RestingHeartRateRecord.BPM_AVG]?.toDouble()) }
        } else if (mayRead) skipped += "Resting heart rate"

        // ---- HRV and SpO₂: daily averages of samples ----
        if (canRead(HeartRateVariabilityRmssdRecord::class)) part("HRV") {
            readAll(client, HeartRateVariabilityRmssdRecord::class, range).groupBy { Dates.dayOf(it.time.toEpochMilli()) }
                .forEach { (d, l) -> metric(d, "hrv_ms", l.map { it.heartRateVariabilityMillis }.average()) }
        } else if (mayRead) skipped += "HRV"
        if (canRead(OxygenSaturationRecord::class)) part("Blood oxygen") {
            readAll(client, OxygenSaturationRecord::class, range).groupBy { Dates.dayOf(it.time.toEpochMilli()) }
                .forEach { (d, l) -> metric(d, "spo2", l.map { it.percentage.value }.average()) }
        } else if (mayRead) skipped += "Blood oxygen"

        // ---- Sleep: total minutes per wake-up day; also fills the Sleep log when the user hasn't logged that night ----
        if (canRead(SleepSessionRecord::class)) part("Sleep") {
            // Reads from a day earlier: a night belongs to the day you wake up, but it starts the evening before.
            readAll(client, SleepSessionRecord::class, TimeRangeFilter.after(Instant.ofEpochMilli(Dates.startOfDayMillis(fromDay - 1))))
                .filter { it.metadata.dataOrigin.packageName != own }
                .groupBy { Dates.dayOf(it.endTime.toEpochMilli()) }.filterKeys { it >= fromDay }.forEach { (d, l) ->
                    metric(d, "sleep_min", WatchData.sleepMinutes(l.map { s ->
                        SleepSpan(s.startTime.toEpochMilli(), s.endTime.toEpochMilli(),
                            s.stages.filter { it.stage in AWAKE_STAGES }.map { it.startTime.toEpochMilli() to it.endTime.toEpochMilli() })
                    }))
                    val main = l.maxBy { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }
                    if (repo.healthDao.sleepCount(d) == 0) repo.lifestyleDao.insertSleep(SleepEntry(epochDay = d, sleepStart = main.startTime.toEpochMilli(),
                        sleepEnd = main.endTime.toEpochMilli(), quality = 3, notes = HC_SLEEP_NOTE))
                }
        } else if (mayRead) skipped += "Sleep"

        // ---- Workouts recorded on the watch (and removal of ones deleted there) ----
        if (canRead(ExerciseSessionRecord::class)) part("Workouts") {
            val sessions = readAll(client, ExerciseSessionRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }
            sessions.forEach { s ->
                repo.lifestyleDao.upsertImported(ActivityEntry(epochDay = Dates.dayOf(s.startTime.toEpochMilli()), type = exerciseLabel(s.exerciseType),
                    durationMin = ((s.endTime.toEpochMilli() - s.startTime.toEpochMilli()) / 60_000).toInt(),
                    source = "health_connect", externalId = s.metadata.id, notes = s.title.orEmpty(), timestamp = s.startTime.toEpochMilli()))
                imported++
            }
            repo.lifestyleDao.deleteImportedWorkoutsExcept(fromDay, today, sessions.map { it.metadata.id })
        }

        // ---- Blood pressure and blood glucose ----
        if (canRead(BloodPressureRecord::class)) part("Blood pressure") {
            readAll(client, BloodPressureRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { bp ->
                val ts = bp.time.toEpochMilli()
                repo.habitDao.upsertBiomarker(BiomarkerEntry(epochDay = Dates.dayOf(ts), type = "blood_pressure",
                    value = bp.systolic.inMillimetersOfMercury, secondaryValue = bp.diastolic.inMillimetersOfMercury, unit = "mmHg",
                    source = "health_connect", externalId = bp.metadata.id, timestamp = ts))
                imported++
            }
        } else if (mayRead) skipped += "Blood pressure"

        if (canRead(BloodGlucoseRecord::class)) part("Blood glucose") {
            readAll(client, BloodGlucoseRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { bg ->
                val ts = bg.time.toEpochMilli()
                val type = if (bg.relationToMeal == BloodGlucoseRecord.RELATION_TO_MEAL_AFTER_MEAL) "postmeal_glucose" else "fasting_glucose"
                repo.habitDao.upsertBiomarker(BiomarkerEntry(epochDay = Dates.dayOf(ts), type = type, value = bg.level.inMilligramsPerDeciliter,
                    unit = "mg/dL", source = "health_connect", externalId = bg.metadata.id, timestamp = ts))
                imported++
            }
        } else if (mayRead) skipped += "Blood glucose"

        // ---- Weight from smart scales / other apps (skip our own writes, skip duplicates) ----
        if (canRead(WeightRecord::class)) part("Weight") {
            var newWeights = 0
            readAll(client, WeightRecord::class, range).filter { it.metadata.dataOrigin.packageName != own }.forEach { w ->
                val kg = w.weight.inKilograms; val ts = w.time.toEpochMilli()
                if (kg in 20.0..350.0 && repo.weightDao.findNear(kg, ts, 60_000) == null) {
                    repo.weightDao.insert(WeightEntry(weightKg = kg, epochDay = Dates.dayOf(ts), timestamp = ts, notes = "From Health Connect", source = "health_connect")); imported++; newWeights++
                }
            }
            if (newWeights > 0) repo.recalculateTargets(force = false)
        }

        // ================= WRITE: FitDecoded → Health Connect =================
        // Only new or changed records are written; records deleted here are deleted there.
        fun offset(ms: Long): ZoneOffset = zone.rules.getOffset(Instant.ofEpochMilli(ms))
        val version = System.currentTimeMillis()
        fun meta(id: String) = Metadata.manualEntry(clientRecordId = id, clientRecordVersion = version)

        if (canWrite(WeightRecord::class)) part("Write weight") {
            exported += export(client, WeightRecord::class, "weight", fromDay, today,
                repo.healthDao.weights(fromDay, today).filter { it.source != "health_connect" }.map { w ->
                    Out("fd-weight-${w.id}", w.epochDay, "${w.timestamp}|${w.weightKg}") {
                        WeightRecord(time = Instant.ofEpochMilli(w.timestamp), zoneOffset = offset(w.timestamp), weight = Mass.kilograms(w.weightKg), metadata = meta(it))
                    }
                })
        }
        if (canWrite(ExerciseSessionRecord::class)) part("Write workouts") {
            val gym = repo.sessionDao.completedInRange(fromDay, today).filter { it.endedAt != null && it.endedAt > it.startedAt }.map { s ->
                Out("fd-session-${s.id}", s.epochDay, "${s.startedAt}|${s.endedAt}|${s.name}") {
                    ExerciseSessionRecord(startTime = Instant.ofEpochMilli(s.startedAt), startZoneOffset = offset(s.startedAt),
                        endTime = Instant.ofEpochMilli(s.endedAt!!), endZoneOffset = offset(s.endedAt),
                        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, title = s.name, metadata = meta(it))
                }
            }
            // Cardio logged by hand in the Activity screen (watch workouts are already in Health Connect).
            val cardio = repo.lifestyleDao.activityRange(fromDay, today)
                .filter { it.source != "health_connect" && it.type != "steps" && (it.durationMin ?: 0) > 0 }.map { a ->
                    val end = a.timestamp; val start = end - a.durationMin!! * 60_000L
                    Out("fd-activity-${a.id}", a.epochDay, "${a.timestamp}|${a.durationMin}|${a.type}") {
                        ExerciseSessionRecord(startTime = Instant.ofEpochMilli(start), startZoneOffset = offset(start),
                            endTime = Instant.ofEpochMilli(end), endZoneOffset = offset(end),
                            exerciseType = if (a.type == "treadmill") treadmillType(a) else exerciseType(a.type), title = a.type.replaceFirstChar { c -> c.uppercase() }, metadata = meta(it))
                    }
                }
            exported += export(client, ExerciseSessionRecord::class, "exercise", fromDay, today, gym + cardio)
        }
        if (canWrite(SleepSessionRecord::class)) part("Write sleep") {
            exported += export(client, SleepSessionRecord::class, "sleep", fromDay, today,
                repo.lifestyleDao.sleepRange(fromDay, today).filter { it.notes != HC_SLEEP_NOTE && it.sleepEnd > it.sleepStart }.map { s ->
                    Out("fd-sleep-${s.id}", s.epochDay, "${s.sleepStart}|${s.sleepEnd}") {
                        SleepSessionRecord(startTime = Instant.ofEpochMilli(s.sleepStart), startZoneOffset = offset(s.sleepStart),
                            endTime = Instant.ofEpochMilli(s.sleepEnd), endZoneOffset = offset(s.sleepEnd), metadata = meta(it))
                    }
                })
        }
        if (canWrite(HydrationRecord::class)) part("Write water") {
            exported += export(client, HydrationRecord::class, "water", fromDay, today,
                repo.healthDao.waterEntries(fromDay, today).filter { it.amountMl > 0 }.map { w ->
                    Out("fd-water-${w.id}", w.epochDay, "${w.timestamp}|${w.amountMl}") {
                        HydrationRecord(startTime = Instant.ofEpochMilli(w.timestamp), startZoneOffset = offset(w.timestamp),
                            endTime = Instant.ofEpochMilli(w.timestamp + 60_000), endZoneOffset = offset(w.timestamp),
                            volume = Volume.milliliters(w.amountMl.toDouble()), metadata = meta(it))
                    }
                })
        }
        if (canWrite(NutritionRecord::class)) part("Write meals") {
            exported += export(client, NutritionRecord::class, "meals", fromDay, today,
                repo.healthDao.mealTotals(fromDay, today).filter { it.kcal > 0 }.map { m ->
                    val startMs = mealEpochMillis(m.epochDay, m.mealType, m.timestamp)
                    Out("fd-meal-${m.id}", m.epochDay, "$startMs|${m.kcal}|${m.protein}|${m.carbs}|${m.fat}|${m.fibre}|${m.customName}") {
                        NutritionRecord(startTime = Instant.ofEpochMilli(startMs), startZoneOffset = offset(startMs),
                            endTime = Instant.ofEpochMilli(startMs + 60_000), endZoneOffset = offset(startMs),
                            energy = Energy.kilocalories(m.kcal), protein = Mass.grams(m.protein), totalCarbohydrate = Mass.grams(m.carbs),
                            totalFat = Mass.grams(m.fat), dietaryFiber = Mass.grams(m.fibre),
                            name = m.customName.ifBlank { m.mealType.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() } },
                            mealType = mapHcMealType(m.mealType), metadata = meta(it))
                    }
                })
        }
        return Result(imported, exported, skipped.distinct(), failed.distinct())
    }

    /** One record to write: its stable id, its day, a fingerprint of its content, and how to build it. */
    private class Out(val id: String, val day: Long, val fingerprint: String, val build: (String) -> Record)

    /**
     * Writes new and changed records and deletes ones that were removed here. A per-type ledger remembers what was
     * last written (id → day + fingerprint), so unchanged records are not rewritten every minute.
     */
    private suspend fun <T : Record> export(client: HealthConnectClient, type: KClass<T>, key: String, fromDay: Long, toDay: Long, current: List<Out>): Int {
        val namespace = context.applicationContext.container.localStorageNamespace
        val prefs = context.getSharedPreferences(if (namespace == "legacy") LEDGER else "${LEDGER}_$namespace", Context.MODE_PRIVATE)
        val ledger = runCatching { JSONObject(prefs.getString(key, "{}")!!) }.getOrDefault(JSONObject())
        val scoped = if (namespace == "legacy") current else current.map { row ->
            Out("fd-$namespace-${row.id}", row.day, row.fingerprint, row.build)
        }
        val currentIds = scoped.map { it.id }.toHashSet()
        val changed = scoped.filter { ledger.optString(it.id) != "${it.day}|${it.fingerprint}" }
        val stale = ledger.keys().asSequence().toList().filter { id ->
            id !in currentIds && (ledger.optString(id).substringBefore('|').toLongOrNull() ?: Long.MIN_VALUE) in fromDay..toDay
        }
        if (changed.isNotEmpty()) changed.chunked(500).forEach { batch -> client.insertRecords(batch.map { it.build(it.id) }) }
        if (stale.isNotEmpty()) client.deleteRecords(type, recordIdsList = emptyList(), clientRecordIdsList = stale)
        changed.forEach { ledger.put(it.id, "${it.day}|${it.fingerprint}") }
        stale.forEach { ledger.remove(it) }
        // Forget entries far outside any sync window so the ledger stays small.
        ledger.keys().asSequence().toList().filter { (ledger.optString(it).substringBefore('|').toLongOrNull() ?: 0) < toDay - 120 }.forEach { ledger.remove(it) }
        prefs.edit().putString(key, ledger.toString()).apply()
        return changed.size + stale.size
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

    /** Health Connect only has a treadmill type for running, so a treadmill walk goes in as walking. */
    private fun treadmillType(a: ActivityEntry): Int {
        val km = a.distanceKm; val min = a.durationMin ?: 0
        return if (km != null && min > 0 && com.fitdecoded.india.domain.TreadmillMath.isRun(km * 60 / min)) ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
        else ExerciseSessionRecord.EXERCISE_TYPE_WALKING
    }

    private fun exerciseType(label: String) = when (label) {
        "running" -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        "walking" -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        "cycling" -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }

    companion object {
        private const val LEDGER = "hc_export_ledger"
        const val HC_SLEEP_NOTE = "From Health Connect (quality not rated)"
        private val AWAKE_STAGES = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)
        /** One sync at a time across the screen loop, the "Sync now" button and the background worker. */
        private val lock = Mutex()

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
