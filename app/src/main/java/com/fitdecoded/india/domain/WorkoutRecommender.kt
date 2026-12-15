package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.PlanDay
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates

/**
 * Deterministic next-workout engine. Uses only stored data: recent sessions, muscle recovery windows,
 * the active plan, soreness/fatigue check-ins, sleep, equipment and goal. Works fully offline and is
 * the fallback whenever AI is unavailable. Output is a suggestion the user accepts, edits or rejects.
 */
class WorkoutRecommender(private val repo: FitRepository) {

    data class ExerciseSuggestion(
        val exercise: Exercise, val sets: Int, val repMin: Int, val repMax: Int, val restSeconds: Int,
        val suggestedWeightKg: Double?, val note: String, val alternatives: List<Exercise>,
    )

    data class Recommendation(
        val title: String, val focus: List<String>, val isRestDay: Boolean, val planDayId: Long?,
        val exercises: List<ExerciseSuggestion>, val explanation: String,
    )

    /** Hours a muscle group typically needs between hard sessions (general guidance, adjusted by soreness). */
    private val recoveryHours = mapOf(
        "Chest" to 48, "Back" to 48, "Shoulders" to 48, "Biceps" to 36, "Triceps" to 36, "Forearms" to 24, "Abs" to 24,
        "Quadriceps" to 72, "Hamstrings" to 72, "Glutes" to 60, "Calves" to 36, "Full body" to 48, "Cardio" to 12,
    )

    private val splits = listOf(
        "Push" to listOf("Chest", "Shoulders", "Triceps"),
        "Pull" to listOf("Back", "Biceps", "Forearms"),
        "Legs" to listOf("Quadriceps", "Hamstrings", "Glutes", "Calves"),
    )

    suspend fun recommend(now: Long = System.currentTimeMillis()): Recommendation {
        val today = Dates.today()
        val profile = repo.profileDao.get()
        val goalRow = repo.profileDao.currentGoal()
        val goal = Goal.of(goalRow?.primaryGoal)
        val selectedGoals = goalRow?.let { GoalMix.selected(it.primaryGoal, it.secondaryGoal) } ?: setOf(goal)
        val history = repo.sessionDao.completedSets(today - 28, today)
        val sessions = repo.sessionDao.completedInRange(today - 28, today)
        val recovery = repo.lifestyleDao.recoveryRange(today - 1, today).lastOrNull()
        val lastSleep = repo.lifestyleDao.sleepRange(today - 1, today).lastOrNull()
        val reasons = mutableListOf<String>()
        val health = runCatching { HealthScreening.load(repo) }.getOrNull()

        // 0. Health red flags (very high BP, very high/low sugar, low SpO2…) always mean rest.
        if (health != null && health.stopToday.isNotEmpty()) {
            return Recommendation("Rest today: health check", emptyList(), true, null, emptyList(),
                health.stopToday.joinToString(" ") + " Update the reading in You › Health once it's back in range.")
        }

        // 1. Readiness check from the user's own check-ins.
        val sleepHours = lastSleep?.let { (it.sleepEnd - it.sleepStart) / 3_600_000.0 }
        val lowReadiness = recovery != null && (recovery.fatigue >= 4 || recovery.overall <= 2 || recovery.soreness >= 4)
        val trainedDaysThisWeek = sessions.filter { it.epochDay > today - 7 }.map { it.epochDay }.distinct().size
        val targetDays = profile?.workoutDaysPerWeek ?: 4
        val trainedToday = sessions.any { it.epochDay == today }
        val consecutive = generateSequence(today - 1) { it - 1 }.takeWhile { d -> sessions.any { it.epochDay == d } }.count()

        if (trainedToday) reasons += "You already completed a workout today."
        if (lowReadiness) reasons += "Your latest recovery check-in shows high fatigue or soreness (fatigue ${recovery!!.fatigue}/5, soreness ${recovery.soreness}/5)."
        if (sleepHours != null && sleepHours < 5.5) reasons += "You slept about ${"%.1f".format(sleepHours)} h last night."
        if (trainedDaysThisWeek >= targetDays) reasons += "You've already trained $trainedDaysThisWeek of your planned $targetDays days this week."
        if (consecutive >= 4) reasons += "You've trained $consecutive days in a row."

        val restDay = trainedToday || lowReadiness || trainedDaysThisWeek >= targetDays || consecutive >= 4
        if (restDay) {
            return Recommendation("Rest & recover", emptyList(), true, null, emptyList(),
                reasons.joinToString(" ") + " A rest day or light walking/mobility is recommended so you can train well next session.")
        }

        // 2. Hours since each muscle group was last trained.
        val lastTrained = history.groupBy { it.primaryMuscle }.mapValues { (_, r) -> r.maxOf { it.startedAt } }
        val sore = recovery?.soreMuscles?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        fun hoursSince(m: String) = lastTrained[m]?.let { (now - it) / 3_600_000.0 }
        fun ready(m: String) = m !in sore && (hoursSince(m)?.let { it >= (recoveryHours[m] ?: 48) } ?: true)

        // 3. Prefer the next non-empty day of the active plan if its muscles are recovered.
        val plan = repo.planDao.active()
        if (plan != null) {
            val allDays = repo.planDao.days(plan.id)
            val counts = allDays.associate { it.id to repo.planDao.dayExercises(it.id).size }
            val next = nextNonEmptyPlanDay(allDays, { counts[it] ?: 0 }, sessions.map { it.planDayId })
            if (next != null) {
                val planEx = repo.planDao.dayExercises(next.id)
                val allExs = planEx.mapNotNull { repo.exerciseDao.get(it.exerciseId)?.let { e -> e to it } }
                // Plan exercises that clash with a health condition are swapped for a safe one on the same muscle.
                val exs = allExs.map { (e, pe) ->
                    if (health == null || health.exerciseOk(e.name, e.primaryMuscle, e.secondaryMuscles)) e to pe
                    else (safeSwap(e, profile?.equipment.orEmpty(), health)?.let { it to pe }) ?: (e to pe.copy(sets = 0))
                }.filter { it.second.sets > 0 }
                val muscles = exs.map { it.first.primaryMuscle }.distinct()
                val notReady = muscles.filterNot { ready(it) }
                if (exs.isNotEmpty() && (notReady.isEmpty() || notReady.size < muscles.size / 2.0)) {
                    val lastPlanName = sessions.lastOrNull()?.name
                    reasons += if (lastPlanName != null) "Your last session was \"$lastPlanName\". Next in your \"${plan.name}\" plan is \"${next.name}\"."
                    else "\"${next.name}\" is the next day in your \"${plan.name}\" plan."
                    if (notReady.isNotEmpty()) reasons += "${notReady.joinToString()} may still be recovering, so keep those sets lighter."
                    if (exs.zip(allExs).any { (a, b) -> a.first.id != b.first.id } || exs.size < allExs.size)
                        reasons += "Some plan exercises were swapped for safer options because of your health details."
                    health?.let { reasons += healthReasons(it) }
                    return Recommendation(next.name, muscles, false, next.id,
                        exs.map { (e, pe) ->
                            if (health?.lowerIntensity == true) suggestion(e, minOf(pe.sets, 3), maxOf(pe.repMin, 10), maxOf(pe.repMax, 15), maxOf(pe.restSeconds, 90), goal, profile?.equipment, health)
                            else suggestion(e, pe.sets, pe.repMin, pe.repMax, pe.restSeconds, goal, profile?.equipment, health)
                        },
                        reasons.joinToString(" "))
                }
                reasons += "\"${next.name}\" is next in your plan, but ${notReady.joinToString()} haven't recovered yet, so here's an alternative."
            }
        }

        // 4. Otherwise pick the split whose muscles are most recovered and least recently trained.
        val recent = sessions.lastOrNull()
        val lastSplitName = recent?.name?.let { n -> splits.firstOrNull { it.first.equals(n.trim(), ignoreCase = true) }?.first }
        val (name, muscles) = pickSplit(splits, { ready(it) }, { hoursSince(it) }, lastSplitName)
        if (recent != null) {
            val recentMuscles = history.filter { it.sessionId == recent.id }.map { it.primaryMuscle }.distinct()
            reasons += "You trained ${recentMuscles.joinToString().ifBlank { "earlier" }} on ${Dates.relative(recent.epochDay).lowercase()}. " +
                "Your next session can focus on ${muscles.take(2).joinToString(" and ").lowercase()}, giving those muscle groups time to recover."
        } else {
            reasons += "No workouts recorded in the last 4 weeks, so start with a balanced $name session at moderate effort."
        }
        val neglected = muscles.filter { hoursSince(it) == null }
        if (recent != null && neglected.isNotEmpty()) reasons += "${neglected.joinToString()} haven't been trained in the last 4 weeks."

        val allEx = repo.exerciseDao.all()
        val equipment = profile?.equipment.orEmpty()
        val safeEx = if (health == null) allEx else allEx.filter { health.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) }
        val picks = muscles.flatMap { m -> pickExercises(safeEx, m, equipment, history, if (m == muscles.first()) 2 else 1) }
        val (sets, rMin, rMax, rest) = if (health?.lowerIntensity == true) Scheme(3, 12, 15, 90) else repScheme(goal, selectedGoals)
        if (GoalMix.strengthAndSize(selectedGoals) && health?.lowerIntensity != true) reasons += "You chose strength and size goals together, so sets use a mixed 6–10 rep range with longer rests."
        health?.let { reasons += healthReasons(it) }
        return Recommendation(name, muscles, false, null,
            picks.map { suggestion(it, sets, rMin, rMax, rest, goal, equipment, health) }, reasons.joinToString(" "))
    }

    companion object {
        /** Cap on how "stale" a muscle can count, so a never-trained group doesn't win every single day. */
        internal const val MAX_STALE_HOURS = 24.0 * 7

        /**
         * Picks the split to suggest. Scores are averaged per muscle so a split with more muscle groups (Legs has
         * four, Push and Pull have three) gets no built-in advantage, and the split of the last session is skipped
         * on ties so suggestions rotate instead of repeating.
         */
        internal fun pickSplit(
            splits: List<Pair<String, List<String>>>,
            ready: (String) -> Boolean,
            hoursSince: (String) -> Double?,
            lastSplitName: String?,
        ): Pair<String, List<String>> = splits.maxWith(
            compareBy<Pair<String, List<String>>> { (_, m) -> m.count(ready).toDouble() / m.size }
                .thenBy { (_, m) -> m.sumOf { minOf(hoursSince(it) ?: MAX_STALE_HOURS, MAX_STALE_HOURS) } / m.size }
                .thenBy { (n, _) -> if (n == lastSplitName) 0 else 1 }
                .thenByDescending { (n, _) -> splits.indexOfFirst { it.first == n } },
        )

        /** Picks the next active non-rest plan day that actually has exercises programmed. */
        internal fun nextNonEmptyPlanDay(days: List<PlanDay>, exerciseCount: (Long) -> Int, doneDayIds: List<Long?>): PlanDay? {
            val playable = days.filter { !it.isRestDay && exerciseCount(it.id) > 0 }
            if (playable.isEmpty()) return null
            val lastDone = doneDayIds.lastOrNull { id -> id != null && playable.any { it.id == id } } ?: return playable.first()
            val idx = playable.indexOfFirst { it.id == lastDone }
            return playable[(idx + 1) % playable.size]
        }
    }

    /** Short reasons when the health screen changed the session. */
    private fun healthReasons(h: HealthScreening.Result): List<String> = buildList {
        if (h.lowerIntensity) add("Because of your health details, sets stay moderate (12–15 reps, 3 reps left in the tank, no maximal lifts).")
        if (h.exerciseAvoid.isNotEmpty()) add("Movements that don't suit your conditions or injuries are left out.")
        if (h.needsDoctorClearance) add("Please get your doctor's OK before hard exercise.")
    }

    /** A same-muscle exercise that passes the health screen and the equipment, or null. */
    private suspend fun safeSwap(e: Exercise, equipment: String, h: HealthScreening.Result): Exercise? {
        val curated = com.fitdecoded.india.data.seed.Seeder.curatedNames
        return repo.exerciseDao.all()
            .filter { it.primaryMuscle == e.primaryMuscle && it.id != e.id && equipmentOk(it, equipment) && h.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) && !Hyrox.isHyroxExercise(it.name) }
            .sortedWith(compareByDescending<Exercise> { it.name.lowercase() in curated }.thenBy { isStretchOrMobility(it) })
            .firstOrNull()
    }

    private data class Scheme(val sets: Int, val repMin: Int, val repMax: Int, val rest: Int)

    private fun repScheme(goal: Goal, selected: Set<Goal>) = if (GoalMix.strengthAndSize(selected)) Scheme(4, 6, 10, 120) else when (goal) {
        Goal.STRENGTH -> Scheme(4, 4, 6, 180)
        Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> Scheme(3, 8, 12, 90)
        Goal.FAT_LOSS, Goal.RECOMPOSITION -> Scheme(3, 10, 15, 75)
        else -> Scheme(3, 8, 12, 90)
    }

    private fun equipmentOk(e: Exercise, equipment: String): Boolean {
        if (equipment.isBlank()) return true
        val have = equipment.lowercase()
        return e.equipment in setOf("Bodyweight", "None") || have.contains(e.equipment.lowercase()) || have.contains("full gym")
    }

    /** Prefers exercises the user has done before, then curated strength exercises over stretches/mobility. */
    internal fun pickExercises(all: List<Exercise>, muscle: String, equipment: String, history: List<SetRow>, n: Int): List<Exercise> {
        val done = history.map { it.exerciseId }.toSet()
        val curated = com.fitdecoded.india.data.seed.Seeder.curatedNames
        return all.filter { it.primaryMuscle == muscle && equipmentOk(it, equipment) && !Hyrox.isHyroxExercise(it.name) }
            .sortedWith(
                compareByDescending<Exercise> { it.id in done }
                    .thenByDescending { it.name.lowercase() in curated }
                    .thenByDescending { it.trackingType in setOf("weight_reps", "bodyweight_reps") }
                    .thenBy { isStretchOrMobility(it) }
                    .thenBy { it.difficulty == "advanced" },
            )
            .take(n)
    }

    private fun isStretchOrMobility(e: Exercise): Boolean {
        val n = e.name.lowercase()
        val d = e.description.lowercase()
        return d.contains("stretch") || d.contains("mobility") ||
            listOf("stretch", "circles", "rollout", "smr", "foam", "cat ", "windmill", "warm-up").any { it in n }
    }

    private suspend fun suggestion(e: Exercise, sets: Int, rMin: Int, rMax: Int, rest: Int, goal: Goal, equipment: String?, health: HealthScreening.Result? = null): ExerciseSuggestion {
        val last = repo.lastSessionSets(e.id)
        val prog = TrainingMath.progression(last, rMin, rMax, e.primaryMuscle in TrainingMath.LOWER_BODY)
        val curated = com.fitdecoded.india.data.seed.Seeder.curatedNames
        val alts = repo.exerciseDao.all()
            .filter { it.primaryMuscle == e.primaryMuscle && it.id != e.id && equipmentOk(it, equipment.orEmpty()) && health?.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) != false }
            .sortedWith(compareByDescending<Exercise> { it.name.lowercase() in curated }.thenBy { isStretchOrMobility(it) })
            .take(3)
        return ExerciseSuggestion(
            exercise = e, sets = sets, repMin = prog?.suggestedReps?.first ?: rMin, repMax = prog?.suggestedReps?.last ?: rMax,
            restSeconds = rest, suggestedWeightKg = prog?.suggestedWeightKg,
            note = prog?.reason ?: "No history yet. Pick a weight you can lift for $rMax reps with good form, leaving 1–2 reps in reserve.",
            alternatives = alts,
        )
    }
}
