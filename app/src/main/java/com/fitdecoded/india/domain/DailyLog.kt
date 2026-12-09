package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.Meal
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession

/**
 * Day-by-day breakdown of what was logged: every meal with its foods and macros, every completed
 * workout with its exercises, and any other activity. Built only from stored records; days with
 * nothing logged are left out rather than shown as zeros.
 */
object DailyLog {

    data class Macros(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double) {
        operator fun plus(o: Macros) = Macros(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, fibre + o.fibre)
        companion object { val ZERO = Macros(0.0, 0.0, 0.0, 0.0, 0.0) }
    }

    data class FoodLine(val name: String, val serving: String, val grams: Double, val macros: Macros, val isEstimate: Boolean)
    data class MealLog(val label: String, val foods: List<FoodLine>, val totals: Macros)

    data class ExerciseLog(
        val name: String, val muscle: String, val trackingType: String,
        val sets: Int, val reps: Int, val topWeightKg: Double?, val volumeKg: Double,
        val durationSec: Int, val distanceM: Double,
    )
    data class WorkoutLog(val name: String, val activeMinutes: Long, val effort: Int?, val exercises: List<ExerciseLog>) {
        val totalSets get() = exercises.sumOf { it.sets }
        val totalVolumeKg get() = exercises.sumOf { it.volumeKg }
    }

    data class ActivityLog(val type: String, val steps: Int?, val distanceKm: Double?, val durationMin: Int?, val activeKcal: Double?)

    data class Day(
        val epochDay: Long,
        val meals: List<MealLog>,
        val totals: Macros,
        val workouts: List<WorkoutLog>,
        val activities: List<ActivityLog>,
    ) {
        val hasFood get() = meals.isNotEmpty()
        val exerciseCount get() = workouts.sumOf { it.exercises.size }
        val activeKcal: Double? get() = activities.mapNotNull { it.activeKcal }.takeIf { it.isNotEmpty() }?.sum()
    }

    fun mealLabel(m: Meal): String =
        m.customName.ifBlank { MealType.of(m.mealType).takeIf { it != MealType.CUSTOM }?.label ?: m.mealType.lowercase().replaceFirstChar { it.uppercase() } }

    private fun macros(i: MealItem) = Macros(i.kcal, i.protein, i.carbs, i.fat, i.fibre)

    /** Returns one entry per day that has any meal, workout or activity, newest day first. */
    fun build(
        meals: List<Meal>,
        items: List<MealItem>,
        sessions: List<WorkoutSession>,
        sets: List<SetRow>,
        activity: List<ActivityEntry> = emptyList(),
    ): List<Day> {
        val itemsByMeal = items.groupBy { it.mealId }
        val mealsByDay = meals.groupBy { it.epochDay }
        val sessionsByDay = sessions.groupBy { it.epochDay }
        val setsBySession = sets.groupBy { it.sessionId }
        val activityByDay = activity.groupBy { it.epochDay }
        val days = (mealsByDay.keys + sessionsByDay.keys + activityByDay.keys).sortedDescending()

        return days.mapNotNull { day ->
            val mealLogs = mealsByDay[day].orEmpty().sortedBy { it.timestamp }.mapNotNull { m ->
                val foods = itemsByMeal[m.id].orEmpty()
                if (foods.isEmpty()) return@mapNotNull null
                val lines = foods.map { FoodLine(it.name, it.servingLabel, it.grams, macros(it), it.isEstimate) }
                MealLog(mealLabel(m), lines, lines.fold(Macros.ZERO) { a, f -> a + f.macros })
            }
            val workoutLogs = sessionsByDay[day].orEmpty().sortedBy { it.startedAt }.map { s ->
                val rows = setsBySession[s.id].orEmpty()
                val exercises = rows.groupBy { it.exerciseId }.values.map { ex ->
                    val work = ex.filter { !TrainingMath.isWarmupRow(it) }
                    val first = ex.first()
                    ExerciseLog(
                        name = first.exerciseName, muscle = first.primaryMuscle, trackingType = first.trackingType,
                        sets = work.size, reps = work.sumOf { it.reps ?: 0 },
                        topWeightKg = work.mapNotNull { it.weightKg }.filter { it > 0 }.maxOrNull(),
                        volumeKg = TrainingMath.volume(ex),
                        durationSec = work.sumOf { it.durationSec ?: 0 }, distanceM = work.sumOf { it.distanceM ?: 0.0 },
                    )
                }
                WorkoutLog(s.name, s.accumulatedActiveMs / 60_000, s.perceivedEffort, exercises)
            }
            val acts = activityByDay[day].orEmpty().map { ActivityLog(it.type, it.steps, it.distanceKm, it.durationMin, it.activeKcal) }
            if (mealLogs.isEmpty() && workoutLogs.isEmpty() && acts.isEmpty()) null
            else Day(day, mealLogs, mealLogs.fold(Macros.ZERO) { a, m -> a + m.totals }, workoutLogs, acts)
        }
    }

    /** Short human summary of one exercise, e.g. "3 sets · 30 reps · top 60 kg". Weight is passed pre-formatted for the unit setting. */
    fun exerciseSummary(e: ExerciseLog, fmtWeight: (Double) -> String = { "${trim(it)} kg" }): String {
        val parts = mutableListOf("${e.sets} set" + if (e.sets == 1) "" else "s")
        if (e.reps > 0) parts += "${e.reps} reps"
        e.topWeightKg?.let { parts += "top ${fmtWeight(it)}" }
        if (e.durationSec > 0) parts += fmtDuration(e.durationSec)
        if (e.distanceM > 0) parts += if (e.distanceM >= 1000) "${trim(e.distanceM / 1000)} km" else "${e.distanceM.toInt()} m"
        return parts.joinToString(" · ")
    }

    fun activitySummary(a: ActivityLog): String = listOfNotNull(
        a.steps?.let { "$it steps" }, a.distanceKm?.let { "${trim(it)} km" }, a.durationMin?.let { "$it min" }, a.activeKcal?.let { "${it.toInt()} kcal" },
    ).joinToString(" · ")

    private fun fmtDuration(sec: Int) = if (sec >= 60) "${sec / 60} min" + (if (sec % 60 > 0) " ${sec % 60} s" else "") else "$sec s"
    private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else String.format(java.util.Locale.US, "%.1f", d)
}
