package com.fitdecoded.india.data.repo

import androidx.room.withTransaction
import com.fitdecoded.india.data.db.PlanDay
import com.fitdecoded.india.data.db.PlanDayExercise
import com.fitdecoded.india.data.db.WorkoutExercise
import com.fitdecoded.india.data.db.WorkoutPlan
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.domain.WorkoutRecommender
import com.fitdecoded.india.util.Dates

/** Built-in split templates. Every plan created from a template is fully editable afterwards. */
object PlanTemplates {
    data class Template(val key: String, val name: String, val description: String, val days: List<Pair<String, List<String>>>)

    val all = listOf(
        Template("ppl", "Three focused workout types", "Alternate chest, shoulders & arms; back & biceps; and legs & core. Choose 3 or 6 days a week.", listOf(
            "Chest, shoulders & arms" to listOf("Barbell Bench Press", "Incline Dumbbell Press", "Overhead Press", "Lateral Raise", "Triceps Pushdown", "Overhead Triceps Extension"),
            "Back & biceps" to listOf("Deadlift", "Lat Pulldown", "Seated Cable Row", "Face Pull", "Barbell Curl", "Hammer Curl"),
            "Legs & core" to listOf("Barbell Back Squat", "Romanian Deadlift", "Leg Press", "Lying Leg Curl", "Standing Calf Raise", "Plank"),
        )),
        Template("upper_lower", "Chest, back & arms / legs & hips", "4 days a week: alternate workouts for your chest, back & arms with workouts for your legs & hips.", listOf(
            "Chest, back & arms A" to listOf("Barbell Bench Press", "Barbell Row", "Seated Dumbbell Shoulder Press", "Lat Pulldown", "Dumbbell Curl", "Triceps Pushdown"),
            "Legs & hips A" to listOf("Barbell Back Squat", "Romanian Deadlift", "Walking Lunge", "Standing Calf Raise", "Hanging Leg Raise"),
            "Chest, back & arms B" to listOf("Incline Dumbbell Press", "Pull-up", "One-arm Dumbbell Row", "Lateral Raise", "Hammer Curl", "Overhead Triceps Extension"),
            "Legs & hips B" to listOf("Deadlift", "Leg Press", "Bulgarian Split Squat", "Lying Leg Curl", "Seated Calf Raise", "Cable Crunch"),
        )),
        Template("full_body", "Full body", "3 days a week; great for beginners.", listOf(
            "Full body A" to listOf("Barbell Back Squat", "Barbell Bench Press", "Barbell Row", "Plank"),
            "Full body B" to listOf("Deadlift", "Overhead Press", "Lat Pulldown", "Walking Lunge"),
            "Full body C" to listOf("Goblet Squat", "Incline Dumbbell Press", "Seated Cable Row", "Hip Thrust"),
        )),
        Template("bro_split", "One muscle group each day", "5 days; focus on one main muscle group each workout.", listOf(
            "Chest" to listOf("Barbell Bench Press", "Incline Dumbbell Press", "Cable Chest Fly", "Chest Dip"),
            "Back" to listOf("Deadlift", "Pull-up", "Barbell Row", "Seated Cable Row"),
            "Shoulders" to listOf("Overhead Press", "Lateral Raise", "Rear Delt Fly", "Face Pull"),
            "Legs & hips" to listOf("Barbell Back Squat", "Leg Press", "Romanian Deadlift", "Leg Extension", "Standing Calf Raise"),
            "Arms & abs" to listOf("Barbell Curl", "Skull Crusher", "Hammer Curl", "Triceps Pushdown", "Hanging Leg Raise"),
        )),
        Template("home", "Home bodyweight & dumbbells", "3–4 days; minimal equipment.", listOf(
            "Chest, back & arms at home" to listOf("Push-up", "One-arm Dumbbell Row", "Seated Dumbbell Shoulder Press", "Dumbbell Curl", "Bench Dip"),
            "Legs & hips at home" to listOf("Goblet Squat", "Bulgarian Split Squat", "Glute Bridge", "Plank", "Bicycle Crunch"),
        )),
        Template("home_bodyweight", "Home, no equipment", "3–4 days; only your bodyweight, no dumbbells needed.", listOf(
            "Full body at home A" to listOf("Bodyweight Squat", "Push-up", "Glute Bridge", "Superman Hold", "Plank", "Jumping Jacks"),
            "Full body at home B" to listOf("Wall Sit", "Incline Push-up", "Donkey Kick", "Dead Bug", "Side Plank", "Mountain Climber"),
        )),
        Template("fitness", "Fitness & health", "For staying fit and healthy: strength, cardio and mobility. No weight goal and no equipment needed.", listOf(
            "Strength & balance" to listOf("Bodyweight Squat", "Incline Push-up", "Glute Bridge", "Single-leg Calf Raise", "Dead Bug", "Plank"),
            "Cardio & heart" to listOf("Brisk Walk", "Jumping Jacks", "High Knees", "Mountain Climber"),
            "Mobility & yoga" to listOf("Suryanamaskar (Sun Salutation)", "Cat-Cow Stretch", "World's Greatest Stretch", "Downward Dog (Adho Mukha Svanasana)", "Child's Pose"),
        )),
    )
}

/**
 * Weekdays for day [index] of a template with [templateDays] days. When the user trains more days a week than
 * the template has, the template's days repeat in order (3 days at 4 a week: A Mon+Fri, B Tue, C Thu).
 */
internal fun templateWeekdays(templateDays: Int, daysPerWeek: Int, index: Int): String =
    if (daysPerWeek <= templateDays) defaultWeekdaysFor(templateDays, index)
    else (0 until daysPerWeek.coerceAtMost(7)).filter { it % templateDays == index }
        .map { defaultWeekdaysFor(daysPerWeek.coerceAtMost(7), it) }.joinToString(",")

internal fun defaultWeekdaysFor(totalDays: Int, index: Int): String = when (totalDays) {
    1 -> listOf("1")
    2 -> listOf("1", "4")
    3 -> listOf("1", "3", "5")
    4 -> listOf("1", "2", "4", "5")
    5 -> listOf("1", "2", "3", "4", "5")
    6 -> listOf("1", "2", "3", "4", "5", "6")
    else -> (1..7).map { it.toString() }
}.getOrElse(index) { ((index % 7) + 1).toString() }

suspend fun FitRepository.autoFillPlanDay(day: PlanDay) = db.withTransaction {
    if (planDao.dayExercises(day.id).isNotEmpty()) return@withTransaction
    val all = exerciseDao.all()
    if (all.isEmpty()) return@withTransaction
    val profile = profileDao.get()
    // Home with nothing ticked means bodyweight only, not "everything".
    val equip = profile?.equipment.orEmpty().lowercase().ifBlank { if (profile?.trainingLocation == "home") "bodyweight only" else "" }
    val slots = com.fitdecoded.india.domain.PlanBuilder.slotsForDayName(day.name)
    val curated = com.fitdecoded.india.data.seed.Seeder.curatedNames
    var order = 0
    val usedIds = mutableSetOf<Long>()
    slots.forEach { muscle ->
        val pick = all.filter { e ->
            e.primaryMuscle == muscle && e.id !in usedIds && !com.fitdecoded.india.domain.Stretches.isYogaOrStretch(e) &&
                (equip.isBlank() || equip.contains("full gym") || e.equipment in setOf("Bodyweight", "None") || equip.contains(e.equipment.lowercase()))
        }.sortedWith(compareByDescending<com.fitdecoded.india.data.db.Exercise> { it.name.lowercase() in curated }
            .thenByDescending { it.trackingType in setOf("weight_reps", "bodyweight_reps") })
            .firstOrNull() ?: return@forEach
        usedIds += pick.id
        planDao.insertDayExercise(PlanDayExercise(
            planDayId = day.id, exerciseId = pick.id, orderIndex = order++,
            sets = pick.defaultSets.coerceAtLeast(1), repMin = pick.repRangeMin.coerceAtLeast(1),
            repMax = pick.repRangeMax.coerceAtLeast(pick.repRangeMin.coerceAtLeast(1)), restSeconds = pick.restSeconds.coerceAtLeast(0),
        ))
    }
}

suspend fun FitRepository.createPlanFromTemplate(t: PlanTemplates.Template, daysPerWeek: Int): Long = db.withTransaction {
    val planId = planDao.insertPlan(WorkoutPlan(name = t.name, splitType = t.key, daysPerWeek = daysPerWeek))
    t.days.forEachIndexed { i, (dayName, exNames) ->
        val dayId = planDao.insertDay(PlanDay(planId = planId, name = dayName, orderIndex = i, weekdays = templateWeekdays(t.days.size, daysPerWeek, i)))
        exNames.mapNotNull { exerciseDao.byName(it) }.forEachIndexed { j, e ->
            planDao.insertDayExercise(PlanDayExercise(planDayId = dayId, exerciseId = e.id, orderIndex = j, sets = e.defaultSets, repMin = e.repRangeMin, repMax = e.repRangeMax, restSeconds = e.restSeconds))
        }
    }
    makeOnlyPlan(planId)
    planId
}

/** There's one workout plan at a time: [planId] becomes it and any other plan is removed (the UI warns first). */
internal suspend fun FitRepository.makeOnlyPlan(planId: Long) {
    planDao.deleteAllExcept(planId)
    planDao.activate(planId)
}

suspend fun FitRepository.createEmptyPlan(name: String, daysPerWeek: Int): Long = db.withTransaction {
    if (name.isBlank()) throw ValidationException("Plan name is required")
    val id = planDao.insertPlan(WorkoutPlan(name = name.trim(), splitType = "custom", daysPerWeek = daysPerWeek))
    planDao.insertDay(PlanDay(planId = id, name = "Day 1", orderIndex = 0))
    makeOnlyPlan(id)
    id
}

/** Starts a session from an accepted recommendation, pre-filling suggested loads (user can change anything). */
suspend fun FitRepository.startFromRecommendation(r: WorkoutRecommender.Recommendation): Long = db.withTransaction {
    sessionDao.open()?.let { throw ValidationException("Finish or discard your current workout first") }
    val now = System.currentTimeMillis()
    val sid = sessionDao.insert(WorkoutSession(name = r.title, planDayId = r.planDayId, epochDay = Dates.today(), startedAt = now, lastResumedAt = now))
    r.exercises.forEachIndexed { i, s ->
        val weId = sessionDao.insertExercise(WorkoutExercise(sessionId = sid, exerciseId = s.exercise.id, orderIndex = i, restSeconds = s.restSeconds))
        val last = lastSessionSets(s.exercise.id)
        sessionDao.insertSets((0 until s.sets).map { k ->
            val prev = last.getOrNull(k) ?: last.lastOrNull()
            WorkoutSet(workoutExerciseId = weId, setIndex = k, weightKg = s.suggestedWeightKg ?: prev?.weightKg, reps = prev?.reps ?: s.repMax,
                durationSec = prev?.durationSec, distanceM = prev?.distanceM)
        })
    }
    sid
}

/** Saves a generated plan (fully editable afterwards) as the one plan, replacing any other. */
suspend fun FitRepository.saveGeneratedPlan(d: com.fitdecoded.india.domain.PlanBuilder.Draft): Long = db.withTransaction {
    val planId = planDao.insertPlan(WorkoutPlan(name = d.name, splitType = d.splitType, daysPerWeek = d.days.size))
    d.days.forEachIndexed { i, day ->
        val dayId = planDao.insertDay(PlanDay(planId = planId, name = day.name, orderIndex = i))
        day.items.forEachIndexed { j, it ->
            planDao.insertDayExercise(PlanDayExercise(planDayId = dayId, exerciseId = it.exercise.id, orderIndex = j, sets = it.sets, repMin = it.repMin, repMax = it.repMax, restSeconds = it.restSeconds))
        }
    }
    makeOnlyPlan(planId)
    planId
}

/** Populates empty / accidentally rest-marked named workout days using the user's profile and [PlanBuilder] rules. */
suspend fun FitRepository.autoFillEmptyPlan(planId: Long): Int = db.withTransaction {
    val plan = planDao.get(planId) ?: return@withTransaction 0
    val days = planDao.days(planId)
    if (days.isEmpty()) return@withTransaction 0

    val p = profileDao.get()
    val goalSet = profileDao.currentGoal()?.goals?.ifEmpty { setOf(com.fitdecoded.india.domain.Goal.GENERAL_FITNESS) }
        ?: setOf(com.fitdecoded.india.domain.Goal.GENERAL_FITNESS)
    val choices = com.fitdecoded.india.domain.PlanBuilder.Choices(
        goals = goalSet,
        experience = p?.experience?.ifBlank { "beginner" } ?: "beginner",
        daysPerWeek = plan.daysPerWeek.coerceIn(2, 6),
        minutes = p?.preferredWorkoutMinutes?.coerceIn(20, 120) ?: 50,
        location = if (p?.trainingLocation == "home") "home" else "gym",
        equipment = p?.equipment?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet(),
        healthAvoid = runCatching { com.fitdecoded.india.domain.HealthScreening.load(this) }.getOrNull()?.exerciseAvoid.orEmpty(),
    )
    val pool = com.fitdecoded.india.domain.PlanBuilder.allowedExercises(choices, exerciseDao.all())
        .filter { it.trackingType != "distance_duration" && (it.trackingType != "duration" || it.primaryMuscle == "Abs") && !com.fitdecoded.india.domain.Stretches.isYogaOrStretch(it) }
    val perDay = com.fitdecoded.india.domain.PlanBuilder.exercisesPerDay(choices.minutes)
    val goal = com.fitdecoded.india.domain.GoalMix.planGoal(goalSet)
    val used = mutableMapOf<Long, Int>()
    var filled = 0

    days.forEachIndexed { idx, d ->
        val existing = planDao.dayExercises(d.id)
        if (existing.isNotEmpty()) return@forEachIndexed
        // Remove blank overflow days (e.g., empty "Day 7" beyond daysPerWeek) so the split stays tidy.
        val genericBlank = d.name.trim().lowercase().startsWith("day ") && d.orderIndex >= plan.daysPerWeek
        if (genericBlank) {
            planDao.deleteDay(d)
            return@forEachIndexed
        }
        if (d.name.contains("rest", ignoreCase = true)) return@forEachIndexed

        val slots = com.fitdecoded.india.domain.PlanBuilder.slotsForDayName(d.name).take(perDay)
        val picked = mutableListOf<com.fitdecoded.india.data.db.Exercise>()
        slots.forEachIndexed { slotIdx, muscle ->
            val cand = pool.filter { it.primaryMuscle == muscle && it !in picked }
                .sortedWith(
                    compareBy<com.fitdecoded.india.data.db.Exercise>(
                        { if (it.name.lowercase() in com.fitdecoded.india.data.seed.Seeder.curatedNames) 0 else 1 },
                        { used[it.id] ?: 0 },
                        { if (slotIdx < 2 && (it.equipment == "Barbell" || it.secondaryMuscles.count { ch -> ch == ',' } >= 1)) 0 else 1 },
                        { (it.name.hashCode() + idx * 31).mod(97) },
                    ),
                )
            cand.firstOrNull()?.let { picked += it; used[it.id] = (used[it.id] ?: 0) + 1 }
        }
        if (picked.isNotEmpty()) {
            if (d.isRestDay) planDao.updateDay(d.copy(isRestDay = false))
            picked.forEachIndexed { j, ex ->
                val compound = ex.equipment == "Barbell" || ex.secondaryMuscles.count { ch -> ch == ',' } >= 1
                val s = com.fitdecoded.india.domain.PlanBuilder.scheme(goal, compound, choices.experience)
                val timed = ex.trackingType == "duration"
                planDao.insertDayExercise(
                    PlanDayExercise(
                        planDayId = d.id,
                        exerciseId = ex.id,
                        orderIndex = j,
                        sets = s.sets,
                        repMin = if (timed) ex.repRangeMin else s.repMin,
                        repMax = if (timed) ex.repRangeMax else s.repMax,
                        restSeconds = s.rest,
                    ),
                )
            }
            filled++
        }
    }
    filled
}

/** What [addMatchingStretches] added: a warm-up at the start (or not) and how many cooldown stretches. */
data class StretchesAdded(val warmup: String?, val stretches: Int)

/**
 * Adds a mobility warm-up at the start of [day] (if it doesn't start with one) and yoga stretches matched to the
 * muscles its exercises train at the end. Skips moves already in the day and any the user's health check advises
 * against.
 */
suspend fun FitRepository.addMatchingStretches(day: PlanDay, count: Int = 3): StretchesAdded = db.withTransaction {
    val S = com.fitdecoded.india.domain.Stretches
    val items = planDao.dayExercises(day.id).sortedBy { it.orderIndex }
    val worked = items.mapNotNull { exerciseDao.get(it.exerciseId) }
    if (worked.none { !S.isYogaOrStretch(it) }) return@withTransaction StretchesAdded(null, 0)
    // Never more than ExerciseLimits.MAX_STRETCHES: tapping again on a day that has its stretches adds nothing.
    var room = com.fitdecoded.india.domain.ExerciseLimits.stretchRoom(items.size, worked.count { S.isYogaOrStretch(it) })
    if (room == 0) return@withTransaction StretchesAdded(null, 0)
    val screening = runCatching { com.fitdecoded.india.domain.HealthScreening.load(this) }.getOrNull()
    val library = exerciseDao.all().filter { screening?.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) != false }
    val have = items.map { it.exerciseId }.toSet()

    // Warm-up first: shift the day's moves down one place and put it at the top.
    val startsWithMobility = worked.firstOrNull()?.let { S.isYogaOrStretch(it) } == true
    val warm = if (startsWithMobility) null else S.warmup(library, day.orderIndex, have)
    if (warm != null) {
        room--
        items.forEachIndexed { i, pe -> planDao.updateDayExercise(pe.copy(orderIndex = i + 1)) }
        val w = com.fitdecoded.india.domain.PlanBuilder.stretchItem(warm)
        planDao.insertDayExercise(PlanDayExercise(planDayId = day.id, exerciseId = warm.id, orderIndex = 0, sets = w.sets, repMin = w.repMin, repMax = w.repMax, restSeconds = w.restSeconds))
    }

    // Cooldown stretches already at the end count towards the [count] wanted.
    val cooldownNow = worked.drop(if (startsWithMobility) 1 else 0).count { S.isYogaOrStretch(it) }
    val want = minOf(count - cooldownNow, room).coerceAtLeast(0)
    val picks = if (want == 0) emptyList() else S.forWorkout(worked, library, want, have + listOfNotNull(warm?.id))
    var order = items.size + (if (warm != null) 1 else 0)
    picks.forEach { e ->
        val item = com.fitdecoded.india.domain.PlanBuilder.stretchItem(e)
        planDao.insertDayExercise(PlanDayExercise(planDayId = day.id, exerciseId = e.id, orderIndex = order++, sets = item.sets, repMin = item.repMin, repMax = item.repMax, restSeconds = item.restSeconds))
    }
    StretchesAdded(warm?.name, picks.size)
}
