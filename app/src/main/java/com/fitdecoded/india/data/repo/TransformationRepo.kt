package com.fitdecoded.india.data.repo

import androidx.room.withTransaction
import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.data.db.Challenge
import com.fitdecoded.india.data.db.ReminderSetting
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.HabitType
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.util.Dates

/** Reminders a transformation program turns on. Times the user already chose are kept, except the workout time. */
internal val PROGRAM_REMINDERS = listOf("workout", "meals", "weight", "measurements", "challenges")

/**
 * Starts a transformation program: builds and activates a workout plan with fixed training weekdays, starts a
 * habit challenge for the same number of days, saves the program and (optionally) turns on its reminders.
 * The meal plan needs no setup: it is always sized to the current nutrition targets.
 */
suspend fun AppContainer.startTransformation(
    lengthDays: Int,
    goals: Set<Goal>,
    choices: PlanBuilder.Choices,
    targetWeightKg: Double?,
    reminders: Boolean,
    workoutHour: Int,
    workoutMinute: Int,
): Transformation.Program {
    if (lengthDays !in 7..365) throw ValidationException("Pick a program length")
    if (goals.isEmpty()) throw ValidationException("Pick at least one goal")
    val current = repo.profileDao.currentGoal()?.goals
    if (current != goals) repo.changeGoal(goals)
    val goal = com.fitdecoded.india.domain.GoalMix.planGoal(goals)

    // Building the plan may call the AI, so it runs before the database transaction.
    val draft = ai.buildPlan(choices, repo.exerciseDao.all())
    previousProgramCleanup()
    val today = Dates.today()
    val startKg = repo.weightDao.latest()?.weightKg ?: repo.profileDao.get()?.startWeightKg ?: 70.0
    val program = repo.db.withTransaction {
        val planId = repo.saveGeneratedPlan(draft.copy(name = "$lengthDays-day transformation · ${goal.label}"))
        val week = Transformation.weekdaysFor(draft.days.size)
        repo.planDao.days(planId).forEachIndexed { i, d ->
            repo.planDao.updateDay(d.copy(weekdays = week.getOrElse(i) { emptySet() }.joinToString(",")))
        }
        val challengeId = repo.habitDao.insertChallenge(
            Challenge(
                name = "$lengthDays-day transformation",
                durationDays = lengthDays,
                startEpochDay = today,
                habits = listOf(HabitType.NUTRITION_LOGGED, HabitType.WATER_TARGET).joinToString(",") { it.name },
            )
        )
        Transformation.Program(today, lengthDays, goal, planId, challengeId, startKg, targetWeightKg)
    }
    settings.setProgram(program)
    if (reminders) enableProgramReminders(workoutHour, workoutMinute)
    return program
}

/** Ends the running program. The workout plan, challenge history and reminders stay; the challenge stops counting. */
suspend fun AppContainer.endTransformation() {
    previousProgramCleanup()
    settings.setProgram(null)
}

private suspend fun AppContainer.previousProgramCleanup() {
    val p = settings.current().transformation ?: return
    repo.habitDao.activeChallenges().firstOrNull { it.id == p.challengeId }?.let { repo.habitDao.updateChallenge(it.copy(isActive = false)) }
}

suspend fun AppContainer.enableProgramReminders(workoutHour: Int, workoutMinute: Int) {
    val existing = repo.habitDao.reminders().associateBy { it.type }
    PROGRAM_REMINDERS.forEach { type ->
        val old = existing[type]
        val r = when (type) {
            "workout" -> ReminderSetting(type, true, workoutHour.coerceIn(0, 23), workoutMinute.coerceIn(0, 59))
            else -> old?.copy(enabled = true) ?: ReminderSetting(type, true, defaultHour(type), 0)
        }
        repo.habitDao.upsertReminder(r)
        Reminders.schedule(appContext, r)
    }
}

private fun defaultHour(type: String) = when (type) { "meals" -> 13; "weight" -> 7; "measurements" -> 8; "challenges" -> 20; else -> 18 }

/** The program's plan days with their weekdays and exercise counts, for the roadmap and reminders. */
suspend fun FitRepository.programPlanDays(planId: Long): List<Transformation.PlanDayInfo> =
    planDao.days(planId).map { d ->
        Transformation.PlanDayInfo(
            id = d.id, name = d.name,
            weekdays = d.weekdays.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet(),
            exerciseCount = planDao.dayExercises(d.id).size,
            isRest = d.isRestDay,
        )
    }

/** Average of the weigh-ins in the last 7 days, or null if there were none. */
suspend fun FitRepository.recentAverageWeight(today: Long = Dates.today()): Double? =
    weightDao.range(today - 6, today).map { it.weightKg }.takeIf { it.isNotEmpty() }?.average()
