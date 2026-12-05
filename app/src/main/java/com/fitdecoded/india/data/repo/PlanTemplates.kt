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
        Template("ppl", "Push / Pull / Legs", "6 or 3 days a week; each muscle hit 1–2×/week.", listOf(
            "Push" to listOf("Barbell Bench Press", "Incline Dumbbell Press", "Overhead Press", "Lateral Raise", "Triceps Pushdown", "Overhead Triceps Extension"),
            "Pull" to listOf("Deadlift", "Lat Pulldown", "Seated Cable Row", "Face Pull", "Barbell Curl", "Hammer Curl"),
            "Legs" to listOf("Barbell Back Squat", "Romanian Deadlift", "Leg Press", "Lying Leg Curl", "Standing Calf Raise", "Plank"),
        )),
        Template("upper_lower", "Upper / Lower", "4 days a week; balanced strength and size.", listOf(
            "Upper A" to listOf("Barbell Bench Press", "Barbell Row", "Seated Dumbbell Shoulder Press", "Lat Pulldown", "Dumbbell Curl", "Triceps Pushdown"),
            "Lower A" to listOf("Barbell Back Squat", "Romanian Deadlift", "Walking Lunge", "Standing Calf Raise", "Hanging Leg Raise"),
            "Upper B" to listOf("Incline Dumbbell Press", "Pull-up", "One-arm Dumbbell Row", "Lateral Raise", "Hammer Curl", "Overhead Triceps Extension"),
            "Lower B" to listOf("Deadlift", "Leg Press", "Bulgarian Split Squat", "Lying Leg Curl", "Seated Calf Raise", "Cable Crunch"),
        )),
        Template("full_body", "Full body", "3 days a week; great for beginners.", listOf(
            "Full body A" to listOf("Barbell Back Squat", "Barbell Bench Press", "Barbell Row", "Plank"),
            "Full body B" to listOf("Deadlift", "Overhead Press", "Lat Pulldown", "Walking Lunge"),
            "Full body C" to listOf("Goblet Squat", "Incline Dumbbell Press", "Seated Cable Row", "Hip Thrust"),
        )),
        Template("bro_split", "Muscle-group split", "5 days; one major muscle group per day.", listOf(
            "Chest" to listOf("Barbell Bench Press", "Incline Dumbbell Press", "Cable Chest Fly", "Chest Dip"),
            "Back" to listOf("Deadlift", "Pull-up", "Barbell Row", "Seated Cable Row"),
            "Shoulders" to listOf("Overhead Press", "Lateral Raise", "Rear Delt Fly", "Face Pull"),
            "Legs" to listOf("Barbell Back Squat", "Leg Press", "Romanian Deadlift", "Leg Extension", "Standing Calf Raise"),
            "Arms & abs" to listOf("Barbell Curl", "Skull Crusher", "Hammer Curl", "Triceps Pushdown", "Hanging Leg Raise"),
        )),
        Template("home", "Home bodyweight & dumbbells", "3–4 days; minimal equipment.", listOf(
            "Home upper" to listOf("Push-up", "One-arm Dumbbell Row", "Seated Dumbbell Shoulder Press", "Dumbbell Curl", "Bench Dip"),
            "Home lower" to listOf("Goblet Squat", "Bulgarian Split Squat", "Glute Bridge", "Plank", "Bicycle Crunch"),
        )),
    )
}

suspend fun FitRepository.createPlanFromTemplate(t: PlanTemplates.Template, daysPerWeek: Int): Long = db.withTransaction {
    val planId = planDao.insertPlan(WorkoutPlan(name = t.name, splitType = t.key, daysPerWeek = daysPerWeek))
    t.days.forEachIndexed { i, (dayName, exNames) ->
        val dayId = planDao.insertDay(PlanDay(planId = planId, name = dayName, orderIndex = i))
        exNames.mapNotNull { exerciseDao.byName(it) }.forEachIndexed { j, e ->
            planDao.insertDayExercise(PlanDayExercise(planDayId = dayId, exerciseId = e.id, orderIndex = j, sets = e.defaultSets, repMin = e.repRangeMin, repMax = e.repRangeMax, restSeconds = e.restSeconds))
        }
    }
    if (planDao.active() == null) planDao.activate(planId)
    planId
}

suspend fun FitRepository.createEmptyPlan(name: String, daysPerWeek: Int): Long = db.withTransaction {
    if (name.isBlank()) throw ValidationException("Plan name is required")
    val id = planDao.insertPlan(WorkoutPlan(name = name.trim(), splitType = "custom", daysPerWeek = daysPerWeek))
    planDao.insertDay(PlanDay(planId = id, name = "Day 1", orderIndex = 0))
    if (planDao.active() == null) planDao.activate(id)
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

/** Saves a generated plan (fully editable afterwards) and makes it the active plan. */
suspend fun FitRepository.saveGeneratedPlan(d: com.fitdecoded.india.domain.PlanBuilder.Draft): Long = db.withTransaction {
    val planId = planDao.insertPlan(WorkoutPlan(name = d.name, splitType = d.splitType, daysPerWeek = d.days.size))
    d.days.forEachIndexed { i, day ->
        val dayId = planDao.insertDay(PlanDay(planId = planId, name = day.name, orderIndex = i))
        day.items.forEachIndexed { j, it ->
            planDao.insertDayExercise(PlanDayExercise(planDayId = dayId, exerciseId = it.exercise.id, orderIndex = j, sets = it.sets, repMin = it.repMin, repMax = it.repMax, restSeconds = it.restSeconds))
        }
    }
    planDao.activate(planId)
    planId
}
