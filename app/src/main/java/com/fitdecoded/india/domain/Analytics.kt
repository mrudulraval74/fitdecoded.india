package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates
import kotlin.math.roundToInt

/**
 * Builds reports and habit status strictly from stored records. Every metric distinguishes
 * "no data" (null) from a real zero, so empty periods are never shown as fabricated numbers.
 */
class Analytics(private val repo: FitRepository) {

    data class WeightStats(
        val start: WeightEntry?, val current: WeightEntry?, val target: Double?, val netChange: Double?,
        val lowest: WeightEntry?, val highest: WeightEntry?, val weeklyRate: Double?, val entries: List<WeightEntry>,
    )

    data class NutritionStats(
        val daysLogged: Int, val avgKcal: Double?, val avgProtein: Double?, val avgCarbs: Double?, val avgFat: Double?, val avgFibre: Double?,
        val calorieTargetDays: Int, val proteinTargetDays: Int, val days: List<DayNutrition>,
        val calorieMin: Int? = null, val calorieMax: Int? = null, val proteinTarget: Int? = null,
    )

    data class WorkoutStats(
        val sessions: Int, val totalMinutes: Long, val totalVolume: Double, val totalSets: Int, val totalReps: Int,
        val muscleSets: Map<String, Int>, val newRecords: List<PersonalRecord>, val sessionsList: List<WorkoutSession>,
        val volumeByWeek: List<Pair<Long, Double>>,
    )

    data class LifestyleStats(
        val avgWaterMl: Double?, val waterDays: Int, val avgSleepHours: Double?, val sleepDays: Int, val avgSleepQuality: Double?,
        val totalSteps: Int?, val activeMinutes: Int?, val avgRecovery: Double?, val recoveryDays: Int,
    )

    data class MeasurementChange(val label: String, val first: Double, val last: Double)

    data class Report(
        val from: Long, val to: Long, val weight: WeightStats, val nutrition: NutritionStats, val workouts: WorkoutStats,
        val lifestyle: LifestyleStats, val measurements: List<MeasurementChange>, val photoCount: Int,
        val daily: List<DailyLog.Day> = emptyList(),
    )

    suspend fun report(from: Long, to: Long): Report {
        val profile = repo.profileDao.get()
        val targets = repo.profileDao.targets()

        val allWeights = repo.weightDao.all()
        val inRange = allWeights.filter { it.epochDay in from..to }
        val startW = allWeights.firstOrNull()
        val current = allWeights.lastOrNull()
        val spanDays = if (inRange.size >= 2) (inRange.last().epochDay - inRange.first().epochDay).coerceAtLeast(1) else 0
        val weight = WeightStats(
            start = startW, current = current, target = profile?.targetWeightKg,
            netChange = if (inRange.size >= 2) inRange.last().weightKg - inRange.first().weightKg else null,
            lowest = inRange.minByOrNull { it.weightKg }, highest = inRange.maxByOrNull { it.weightKg },
            weeklyRate = if (spanDays >= 7) (inRange.last().weightKg - inRange.first().weightKg) / spanDays * 7 else null,
            entries = inRange,
        )

        val days = repo.mealDao.dailyTotals(from, to)
        val n = days.size
        val nutrition = NutritionStats(
            daysLogged = n,
            avgKcal = days.takeIf { n > 0 }?.map { it.kcal }?.average(),
            avgProtein = days.takeIf { n > 0 }?.map { it.protein }?.average(),
            avgCarbs = days.takeIf { n > 0 }?.map { it.carbs }?.average(),
            avgFat = days.takeIf { n > 0 }?.map { it.fat }?.average(),
            avgFibre = days.takeIf { n > 0 }?.map { it.fibre }?.average(),
            calorieTargetDays = targets?.let { t -> days.count { it.kcal >= t.caloriesMin && it.kcal <= t.caloriesMax } } ?: 0,
            proteinTargetDays = targets?.let { t -> days.count { it.protein >= t.proteinG * 0.95 } } ?: 0,
            days = days,
            calorieMin = targets?.caloriesMin, calorieMax = targets?.caloriesMax, proteinTarget = targets?.proteinG,
        )

        val sessions = repo.sessionDao.completedInRange(from, to)
        val sets = repo.sessionDao.completedSets(from, to)
        val work = sets.filter { !it.isWarmup }
        val records = repo.sessionDao.allRecords().filter { Dates.dayOf(it.achievedAt) in from..to }
        val workouts = WorkoutStats(
            sessions = sessions.size,
            totalMinutes = sessions.sumOf { it.accumulatedActiveMs } / 60_000,
            totalVolume = TrainingMath.volume(sets),
            totalSets = work.size, totalReps = TrainingMath.totalReps(sets),
            muscleSets = work.groupingBy { it.primaryMuscle }.eachCount().toList().sortedByDescending { it.second }.toMap(),
            newRecords = records, sessionsList = sessions,
            volumeByWeek = sets.groupBy { it.epochDay - Math.floorMod(it.epochDay + 3, 7) }  // Monday-based week start
                .map { (wk, s) -> wk to TrainingMath.volume(s) }.sortedBy { it.first },
        )

        val water = repo.lifestyleDao.waterByDay(from, to)
        val sleep = repo.lifestyleDao.sleepRange(from, to)
        val activity = repo.lifestyleDao.activityRange(from, to)
        val recovery = repo.lifestyleDao.recoveryRange(from, to)
        val lifestyle = LifestyleStats(
            avgWaterMl = water.takeIf { it.isNotEmpty() }?.map { it.amount }?.average(), waterDays = water.size,
            avgSleepHours = sleep.takeIf { it.isNotEmpty() }?.map { (it.sleepEnd - it.sleepStart) / 3_600_000.0 }?.average(),
            sleepDays = sleep.map { it.epochDay }.distinct().size,
            avgSleepQuality = sleep.takeIf { it.isNotEmpty() }?.map { it.quality.toDouble() }?.average(),
            totalSteps = activity.groupBy { it.epochDay }.values.mapNotNull { com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(it) }.takeIf { it.isNotEmpty() }?.sum(),
            activeMinutes = activity.mapNotNull { it.durationMin }.takeIf { it.isNotEmpty() }?.sum(),
            avgRecovery = recovery.takeIf { it.isNotEmpty() }?.map { it.overall.toDouble() }?.average(), recoveryDays = recovery.size,
        )

        val ms = repo.bodyDao.measurements().filter { it.epochDay in from..to }
        val measurements = if (ms.size < 2) emptyList() else MEASUREMENT_FIELDS.mapNotNull { (label, get) ->
            val vals = ms.mapNotNull(get)
            if (vals.size >= 2) MeasurementChange(label, vals.first(), vals.last()) else null
        }
        val photos = repo.bodyDao.photos().count { it.epochDay in from..to }
        val daily = DailyLog.build(
            meals = repo.mealDao.mealsInRange(from, to), items = repo.mealDao.itemsInRange(from, to),
            sessions = sessions, sets = sets, activity = activity,
        )
        return Report(from, to, weight, nutrition, workouts, lifestyle, measurements, photos, daily)
    }

    /** Habit completion for a day, derived from real records plus manual check-ins. */
    suspend fun habitsForDay(day: Long): Map<HabitType, Boolean> {
        val targets = repo.profileDao.targets()
        val nutri = repo.mealDao.dailyTotals(day, day).firstOrNull()
        val water = repo.lifestyleDao.waterByDay(day, day).firstOrNull()?.amount ?: 0.0
        val manual = repo.habitDao.logs(day, day).associate { it.habit to it.done }
        return mapOf(
            HabitType.WORKOUT to (repo.sessionDao.completedInRange(day, day).isNotEmpty() || manual["WORKOUT"] == true),
            HabitType.NUTRITION_LOGGED to (nutri != null),
            HabitType.PROTEIN_TARGET to (nutri != null && targets != null && nutri.protein >= targets.proteinG * 0.95),
            HabitType.WATER_TARGET to (targets != null && water >= targets.waterMl),
            HabitType.SLEEP_RECORDED to repo.lifestyleDao.sleepRange(day, day).isNotEmpty(),
            HabitType.MEASUREMENT to (manual["MEASUREMENT"] == true || repo.weightDao.range(day, day).isNotEmpty()),
        )
    }

    data class ChallengeProgress(val challenge: Challenge, val dayNumber: Int, val completedDays: Int, val currentStreak: Int, val bestStreak: Int, val grid: List<Boolean?>)

    /** A challenge day counts as complete when every tracked habit was achieved. Missed days stay in history. */
    suspend fun challengeProgress(c: Challenge): ChallengeProgress {
        val habits = c.habits.split(",").mapNotNull { HabitType.of(it.trim()) }
        val today = Dates.today()
        val lastDay = minOf(today, c.startEpochDay + c.durationDays - 1)
        val grid = (0 until c.durationDays).map { i ->
            val d = c.startEpochDay + i
            if (d > lastDay) null else habitsForDay(d).let { h -> habits.all { h[it] == true } }
        }
        var best = 0; var run = 0
        grid.filterNotNull().forEach { if (it) { run++; best = maxOf(best, run) } else run = 0 }
        // Current streak: today counts if done, otherwise streak runs up to yesterday.
        val past = grid.filterNotNull()
        var cur = 0
        val startIdx = if (past.lastOrNull() == false && lastDay == today) past.size - 2 else past.size - 1
        for (i in startIdx downTo 0) { if (past[i]) cur++ else break }
        return ChallengeProgress(c, (today - c.startEpochDay + 1).toInt().coerceIn(1, c.durationDays), past.count { it }, cur, best, grid)
    }

    /** Workout consistency: completed sessions per week for the last [weeks] weeks. */
    suspend fun weeklySessions(weeks: Int = 8): List<Pair<Long, Int>> {
        val today = Dates.today()
        val thisWeek = today - Math.floorMod(today + 3, 7)
        val from = thisWeek - (weeks - 1) * 7
        val sessions = repo.sessionDao.completedInRange(from, today)
        return (0 until weeks).map { w ->
            val ws = from + w * 7
            ws to sessions.count { it.epochDay in ws until ws + 7 }
        }
    }

    companion object {
        val MEASUREMENT_FIELDS: List<Pair<String, (BodyMeasurement) -> Double?>> = listOf(
            "Chest" to { it.chest }, "Waist" to { it.waist }, "Abdomen" to { it.abdomen }, "Shoulders" to { it.shoulders },
            "Left arm" to { it.leftArm }, "Right arm" to { it.rightArm }, "Left forearm" to { it.leftForearm },
            "Right forearm" to { it.rightForearm }, "Left thigh" to { it.leftThigh }, "Right thigh" to { it.rightThigh },
            "Left calf" to { it.leftCalf }, "Right calf" to { it.rightCalf },
        )
        fun pct(part: Int, whole: Int) = if (whole == 0) 0 else (part * 100.0 / whole).roundToInt()
    }
}
