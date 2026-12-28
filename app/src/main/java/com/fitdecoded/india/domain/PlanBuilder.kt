package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.Exercise

/**
 * Builds a personalised weekly workout plan from the user's choices. Pure Kotlin (unit tested).
 *
 * The AI planner (when an AI provider is enabled) proposes a plan from the same choices, restricted to
 * exercises from [allowedExercises]; anything it returns is checked with [validate]. Without AI, or if the
 * AI answer is unusable, [rulesPlan] builds an evidence-based plan offline, so the feature always works.
 */
object PlanBuilder {
    data class Choices(
        val goals: Set<Goal>,
        val experience: String,          // beginner | intermediate | advanced
        val daysPerWeek: Int,            // 2..6
        val minutes: Int,                // per session
        val location: String,            // gym | home
        val equipment: Set<String>,      // onboarding labels, used for home training
        val focus: Set<String> = emptySet(),  // muscle groups to emphasise
        val limitations: String = "",    // injuries / movements to avoid (free text)
        val notes: String = "",
        val mesocycleWeeks: Int = 4,     // 4 | 6 | 8 week block with scheduled deload
        /** Exercise keywords to leave out because of health conditions ([HealthScreening.Result.exerciseAvoid]). */
        val healthAvoid: Set<String> = emptySet(),
        val fitnessLevel: String = "",   // low | average | good | excellent; empty = not answered. Only the AI uses it
    )

    data class Item(val exercise: Exercise, val sets: Int, val repMin: Int, val repMax: Int, val restSeconds: Int)
    data class Day(val name: String, val items: List<Item>)
    data class Draft(val name: String, val splitType: String, val days: List<Day>, val rationale: List<String>, val source: String)

    data class Scheme(val sets: Int, val repMin: Int, val repMax: Int, val rest: Int)

    private val curated get() = com.fitdecoded.india.data.seed.Seeder.curatedNames

    /** The list offered to the AI: hand-written exercises first, capped to keep the prompt small. */
    fun aiCandidates(allowed: List<Exercise>, max: Int = 260): List<Exercise> =
        allowed.sortedBy { if (it.name.lowercase() in curated) 0 else 1 }.take(max)

    private val LEVEL = mapOf("beginner" to 0, "intermediate" to 1, "advanced" to 2)

    /** Equipment names in the exercise library that the choices allow. */
    fun allowedEquipment(c: Choices): Set<String>? {
        if (c.location == "gym" || "Full gym" in c.equipment) return null // everything
        val s = mutableSetOf("Bodyweight", "None", "Box")
        if ("Dumbbell" in c.equipment) s += "Dumbbell"
        if ("Barbell" in c.equipment) s += setOf("Barbell", "Plate")
        if ("Kettlebell" in c.equipment) s += "Kettlebell"
        if ("Machine" in c.equipment) s += "Machine"
        if ("Cable" in c.equipment) s += "Cable"
        if ("Resistance bands" in c.equipment) s += "Band"
        if ("Treadmill" in c.equipment) s += "Treadmill"
        if ("Bike" in c.equipment) s += "Bike"
        return s
    }

    /** Exercises that fit the equipment, the experience level and the stated limitations. */
    fun allowedExercises(c: Choices, library: List<Exercise>): List<Exercise> {
        val eq = allowedEquipment(c)
        val lvl = LEVEL[c.experience] ?: 0
        val avoid = avoidWords(c.limitations) + c.healthAvoid
        val needsBar = "Pull-up bar" in c.equipment || c.location == "gym" || "Full gym" in c.equipment
        return library.filter { e ->
            (eq == null || e.equipment in eq) &&
                (LEVEL[e.difficulty] ?: 0) <= lvl &&
                (needsBar || !(e.name.contains("Pull-up") || e.name.contains("Chin-up") || e.name.contains("Hanging") || e.name == "Dead Hang")) &&
                avoid.none { w -> e.name.lowercase().contains(w) || e.primaryMuscle.lowercase().contains(w) || e.secondaryMuscles.lowercase().contains(w) }
        }
    }

    /** "bad knee, lower back" → keywords whose exercises are skipped. Conservative on purpose. */
    fun avoidWords(text: String): Set<String> {
        val t = text.lowercase()
        val out = mutableSetOf<String>()
        if ("knee" in t) out += setOf("jump", "lunge", "squat", "leg extension", "box", "split squat")
        if ("back" in t) out += setOf("deadlift", "good morning", "barbell row", "rack pull", "t-bar")
        if ("shoulder" in t) out += setOf("overhead", "upright row", "dip", "behind", "arnold", "pike")
        if ("wrist" in t) out += setOf("push-up", "wrist curl", "skull crusher")
        if ("elbow" in t) out += setOf("skull crusher", "dip", "close-grip")
        if ("neck" in t) out += setOf("shrug")
        return out
    }

    /** Sets/reps/rest for the goal. Compounds get heavier, lower-rep work for strength goals. */
    fun scheme(goal: Goal, compound: Boolean, experience: String): Scheme {
        val extraSet = if (experience == "advanced" && compound) 1 else 0
        return when (goal) {
            Goal.STRENGTH -> if (compound) Scheme(4 + extraSet, 4, 6, 180) else Scheme(3, 8, 10, 90)
            Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> if (compound) Scheme(3 + extraSet, 6, 10, 120) else Scheme(3, 10, 15, 75)
            Goal.RECOMPOSITION -> if (compound) Scheme(3 + extraSet, 6, 10, 120) else Scheme(3, 10, 12, 60)
            Goal.FAT_LOSS -> if (compound) Scheme(3, 8, 12, 90) else Scheme(3, 12, 15, 45)
            Goal.GENERAL_FITNESS, Goal.MAINTENANCE -> if (compound) Scheme(3, 8, 12, 90) else Scheme(2, 10, 15, 60)
        }
    }

    fun slotsForDayName(name: String): List<String> {
        val t = name.lowercase()
        return when {
            "chest" in t && "back" in t -> listOf("Chest", "Back", "Shoulders", "Back", "Biceps", "Triceps")
            "push" in t -> listOf("Chest", "Chest", "Shoulders", "Shoulders", "Triceps", "Abs")
            "pull" in t -> listOf("Back", "Back", "Back", "Shoulders", "Biceps", "Forearms")
            "leg" in t || "hip" in t || "lower" in t -> listOf("Quadriceps", "Hamstrings", "Glutes", "Quadriceps", "Calves", "Abs")
            "upper" in t -> listOf("Chest", "Back", "Shoulders", "Back", "Biceps", "Triceps")
            "chest" in t -> listOf("Chest", "Chest", "Shoulders", "Triceps")
            "back" in t -> listOf("Back", "Back", "Biceps", "Forearms")
            "shoulder" in t -> listOf("Shoulders", "Shoulders", "Triceps", "Abs")
            "arm" in t -> listOf("Biceps", "Triceps", "Biceps", "Triceps", "Forearms")
            else -> listOf("Quadriceps", "Chest", "Back", "Hamstrings", "Shoulders", "Abs")
        }
    }

    /** Training split for the number of days and experience. */
    fun split(days: Int, experience: String): Pair<String, List<Pair<String, List<String>>>> {
        val push = listOf("Chest", "Chest", "Shoulders", "Shoulders", "Triceps", "Abs")
        val pull = listOf("Back", "Back", "Back", "Shoulders", "Biceps", "Forearms")
        val legs = listOf("Quadriceps", "Hamstrings", "Glutes", "Quadriceps", "Calves", "Abs")
        val upper = listOf("Chest", "Back", "Shoulders", "Back", "Biceps", "Triceps")
        val lower = listOf("Quadriceps", "Hamstrings", "Glutes", "Calves", "Abs", "Quadriceps")
        val full = listOf("Quadriceps", "Chest", "Back", "Hamstrings", "Shoulders", "Abs")
        return when (days.coerceIn(2, 6)) {
            2 -> "full_body" to listOf("Full body A" to full, "Full body B" to full)
            3 -> if (experience == "beginner") "full_body" to listOf("Whole body A" to full, "Whole body B" to full, "Whole body C" to full)
                 else "ppl" to listOf("Chest, shoulders & triceps" to push, "Back & biceps" to pull, "Legs & core" to legs)
            4 -> "upper_lower" to listOf("Chest, back & arms A" to upper, "Legs & hips A" to lower, "Chest, back & arms B" to upper, "Legs & hips B" to lower)
            5 -> "custom" to listOf("Chest, back & arms" to upper, "Legs & hips" to lower, "Chest, shoulders & triceps" to push, "Back & biceps" to pull, "Legs & core" to legs)
            else -> "ppl" to listOf("Chest, shoulders & triceps A" to push, "Back & biceps A" to pull, "Legs & core A" to legs, "Chest, shoulders & triceps B" to push, "Back & biceps B" to pull, "Legs & core B" to legs)
        }
    }

    /** ~10 minutes per exercise including warm-up and rest; 3–8 exercises. */
    fun exercisesPerDay(minutes: Int) = (minutes / 10).coerceIn(3, 8)

    private fun isCompound(e: Exercise) = e.secondaryMuscles.split(',').count { it.isNotBlank() } >= 2 ||
        e.equipment == "Barbell" && e.primaryMuscle in setOf("Chest", "Back", "Quadriceps", "Hamstrings", "Glutes", "Shoulders")

    /** Offline plan: picks the best-fitting exercise for each muscle slot, rotating variety across days. */
    fun rulesPlan(c: Choices, library: List<Exercise>): Draft {
        // Strength slots: no cardio machines, and timed holds/stretches only for core.
        // Yoga and stretches are added afterwards as warm-up and cooldown, never in a strength slot.
        val pool = allowedExercises(c, library).filter { it.trackingType != "distance_duration" && (it.trackingType != "duration" || it.primaryMuscle == "Abs") && !Stretches.isYogaOrStretch(it) }
        val goal = GoalMix.planGoal(c.goals.ifEmpty { setOf(Goal.GENERAL_FITNESS) })
        val (splitType, days) = split(c.daysPerWeek, c.experience)
        val perDay = exercisesPerDay(c.minutes)
        val used = mutableMapOf<Long, Int>()
        val builtDays = days.mapIndexed { dayIdx, (dayName, slots0) ->
            // Focus muscles that belong on this day get an extra slot near the front.
            val dayMuscles = slots0.toSet()
            val extra = c.focus.filter { it in dayMuscles }
            val slots = (slots0.take(2) + extra + slots0.drop(2)).take(perDay + extra.size.coerceAtMost(1))
            val picked = mutableListOf<Exercise>()
            slots.forEachIndexed { slotIdx, muscle ->
                val candidates = pool.filter { it.primaryMuscle == muscle && it !in picked }
                    .sortedWith(compareBy<Exercise>(
                        { if (it.name.lowercase() in curated) 0 else 1 },        // hand-written coaching first
                        { used[it.id] ?: 0 },                                   // variety across days
                        { if (slotIdx < 2) (if (isCompound(it)) 0 else 1) else 0 }, // compounds first
                        { (it.name.hashCode() + dayIdx * 31).mod(97) },          // stable rotation
                    ))
                candidates.firstOrNull()?.let { picked += it; used[it.id] = (used[it.id] ?: 0) + 1 }
            }
            Day(dayName, picked.map { e ->
                val s = scheme(goal, isCompound(e), c.experience)
                val timed = e.trackingType == "duration"
                Item(e, s.sets, if (timed) e.repRangeMin else s.repMin, if (timed) e.repRangeMax else s.repMax, s.rest)
            })
        }.filter { it.items.isNotEmpty() }
        return withStretches(c, Draft(planName(c, goal), splitType, builtDays, rationale(c, goal, splitType), "Smart rules (offline)"), library)
    }

    /** A plan item for a yoga pose or stretch: its own hold time (seconds) or rounds, with a short rest. */
    fun stretchItem(e: Exercise) = Item(e, e.defaultSets.coerceIn(1, 2), e.repRangeMin.coerceAtLeast(1), e.repRangeMax.coerceAtLeast(e.repRangeMin.coerceAtLeast(1)), e.restSeconds.coerceIn(10, 30))

    /**
     * Adds yoga and stretching to every training day: one mobility warm-up first (rotating World's Greatest Stretch,
     * Cat-Cow and Sun Salutation) and a cooldown of stretches matched to the muscles that day trains. Moves already
     * in a day aren't repeated, and stretches respect the same equipment, level and health limits as the rest.
     */
    fun withStretches(c: Choices, d: Draft, library: List<Exercise>): Draft {
        val allowed = allowedExercises(c, library)
        val count = Stretches.cooldownCount(c.minutes)
        var added = false
        val days = d.days.mapIndexed { i, day ->
            val have = day.items.map { it.exercise.id }.toSet()
            val startsWithMobility = day.items.firstOrNull()?.let { Stretches.isYogaOrStretch(it.exercise) } == true
            val warm = if (startsWithMobility) null else Stretches.warmup(allowed, i, have)
            val already = day.items.drop(if (startsWithMobility) 1 else 0).count { Stretches.isYogaOrStretch(it.exercise) }
            val cool = Stretches.forWorkout(day.items.map { it.exercise }, allowed, (count - already).coerceAtLeast(0), have + listOfNotNull(warm?.id))
            if (warm != null || cool.isNotEmpty()) added = true
            day.copy(items = listOfNotNull(warm?.let(::stretchItem)) + day.items + cool.map(::stretchItem))
        }
        val why = "Each day starts with a short mobility move and ends with yoga stretches for the muscles you trained, to help you recover and stay flexible."
        return d.copy(days = days, rationale = if (added && why !in d.rationale) d.rationale + why else d.rationale)
    }

    fun planName(c: Choices, goal: Goal) = "${goal.label} · ${c.daysPerWeek} days"

    fun rationale(c: Choices, goal: Goal, split: String): List<String> = buildList {
        add(when (split) {
            "full_body" -> "Each workout trains your whole body. This is a simple way to build a routine with ${c.daysPerWeek} days a week."
            "upper_lower" -> "Alternate chest, back & arm workouts with leg & hip workouts. Each group gets trained twice a week."
            "ppl" -> "Each day focuses on chest/shoulders/arms, back/biceps, or legs/core."
            else -> "A 5-day mix spreads work across chest, back, arms, legs and hips through the week."
        })
        add(when (goal) {
            Goal.STRENGTH -> "Heavy compounds at 4–6 reps build strength; accessories use moderate reps."
            Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> "6–15 reps close to failure with progressive overload drives muscle growth."
            Goal.FAT_LOSS -> "Higher reps and shorter rests keep the pace up; strength work protects muscle while dieting."
            Goal.RECOMPOSITION -> "Moderate reps with steady overload let you build muscle while losing fat."
            else -> "Balanced sets and reps for all-round fitness without excessive fatigue."
        })
        add("About ${exercisesPerDay(c.minutes)} exercises per session fit your ${c.minutes}-minute window.")
        if (c.focus.isNotEmpty()) add("Extra work for ${c.focus.joinToString()} as you asked.")
        if (c.limitations.isNotBlank()) add("Movements that commonly aggravate \"${c.limitations.trim()}\" were left out. Check with a professional if pain persists.")
        add("Add weight or a rep when you hit the top of the rep range on every set.")
        add("${c.mesocycleWeeks}-week block: train progressively for ${c.mesocycleWeeks - 1} weeks, then take week ${c.mesocycleWeeks} as a deload (~50% fewer sets at ~70% load).")
    }

    /**
     * Keeps only exercises that exist in [allowed], clamps numbers to safe ranges and drops empty days.
     * Returns null if the result isn't a usable plan for [c].
     */
    fun validate(c: Choices, name: String, days: List<Pair<String, List<RawItem>>>, rationale: List<String>, allowed: List<Exercise>, source: String): Draft? {
        val byName = allowed.associateBy { it.name.lowercase() }
        val built = days.mapNotNull { (dn, items) ->
            val its = items.mapNotNull { r ->
                val e = byName[r.name.trim().lowercase()] ?: return@mapNotNull null
                val min = r.repMin.coerceIn(1, 60); val max = r.repMax.coerceIn(min, 100)
                Item(e, r.sets.coerceIn(1, 6), min, max, r.restSeconds.coerceIn(30, 300))
            }.distinctBy { it.exercise.id }.take(10)
            if (its.size >= 2) Day(dn.ifBlank { "Day" }.take(40), its) else null
        }.take(7)
        if (built.size < (c.daysPerWeek - 1).coerceAtLeast(1)) return null
        return Draft(name.ifBlank { planName(c, GoalMix.planGoal(c.goals)) }.take(60), "custom", built, rationale.filter { it.isNotBlank() }.take(8), source)
    }

    data class RawItem(val name: String, val sets: Int, val repMin: Int, val repMax: Int, val restSeconds: Int)
}
