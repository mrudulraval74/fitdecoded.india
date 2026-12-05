package com.fitdecoded.india.domain

/**
 * A short daily challenge that makes every day a little different: a new one each day, scaled to the
 * user's level, doable at home in 5–15 minutes. Completing it builds a streak, points and badges.
 * Pure Kotlin (unit tested).
 */
object DailyChallenge {
    const val HABIT = "DAILY_CHALLENGE"

    enum class Kind(val label: String) { STRENGTH("Strength"), CORE("Core"), CARDIO("Cardio"), MOBILITY("Mobility"), MIX("Mix") }

    /** [amount] is for a beginner; intermediate ×1.5, advanced ×2. [unit] is "reps", "sec", "min" or "steps". */
    data class Template(val id: String, val title: String, val kind: Kind, val amount: Int, val unit: String, val how: String, val exercise: String, val points: Int)

    data class Today(val template: Template, val amount: Int, val text: String)

    data class Badge(val name: String, val need: Int)

    private fun c(id: String, title: String, kind: Kind, amount: Int, unit: String, how: String, exercise: String, points: Int = 10) =
        Template(id, title, kind, amount, unit, how, exercise, points)

    val POOL: List<Template> = listOf(
        c("squat100", "Squat century", Kind.STRENGTH, 60, "reps", "Bodyweight squats spread across the day, in any number of sets.", "Bodyweight Squat"),
        c("pushups", "Push-up ladder", Kind.STRENGTH, 30, "reps", "Push-ups in sets of 5–10. Use a bench or wall to make them easier.", "Push-up"),
        c("plank", "Plank total", Kind.CORE, 90, "sec", "Total plank time in as many holds as you need.", "Plank"),
        c("wallsit", "Wall sit", Kind.STRENGTH, 90, "sec", "Back against a wall, thighs parallel; total time in any number of holds.", "Wall Sit"),
        c("lunges", "Lunge walk", Kind.STRENGTH, 40, "reps", "Walking or stationary lunges, counted per leg in total.", "Walking Lunge"),
        c("burpees", "Burpee blast", Kind.CARDIO, 25, "reps", "Burpees at your own pace. Step back instead of jumping to make it easier.", "Burpee"),
        c("steps", "Step goal", Kind.CARDIO, 8000, "steps", "Walk your way to the step count today; take the stairs where you can.", "Brisk Walk"),
        c("jacks", "Jumping jacks", Kind.CARDIO, 150, "reps", "Jumping jacks in sets of 25–50.", "Jumping Jacks"),
        c("skip", "Rope skips", Kind.CARDIO, 300, "reps", "Skips with or without a rope, in sets.", "Skipping Rope"),
        c("climbers", "Mountain climbers", Kind.CARDIO, 80, "reps", "Count each knee drive; keep the hips low.", "Mountain Climber"),
        c("glute", "Glute bridge burn", Kind.STRENGTH, 60, "reps", "Glute bridges, squeezing for a second at the top.", "Glute Bridge"),
        c("calf", "Calf raises", Kind.STRENGTH, 100, "reps", "Calf raises on a step or the floor.", "Standing Calf Raise"),
        c("crunch", "Core crusher", Kind.CORE, 60, "reps", "Crunches or bicycle crunches, slow and controlled.", "Bicycle Crunch"),
        c("sideplank", "Side plank", Kind.CORE, 45, "sec", "Side plank on each side (the time is per side).", "Side Plank"),
        c("deadbug", "Dead bug", Kind.CORE, 30, "reps", "Dead bugs with the lower back pressed to the floor.", "Dead Bug"),
        c("surya", "Sun salutations", Kind.MOBILITY, 6, "rounds", "Rounds of Suryanamaskar, moving with the breath.", "Suryanamaskar (Sun Salutation)"),
        c("stretch", "Stretch break", Kind.MOBILITY, 10, "min", "A full-body stretch: hamstrings, hips, chest and shoulders.", "World's Greatest Stretch"),
        c("walk", "Walk after meals", Kind.CARDIO, 30, "min", "Total walking time, e.g. 10 minutes after each main meal.", "Brisk Walk"),
        c("stairs", "Stair climb", Kind.CARDIO, 10, "floors", "Climb stairs instead of the lift; count the floors.", "Stair Climber"),
        c("highknees", "High knees", Kind.CARDIO, 120, "sec", "High knees in 30-second bursts.", "High Knees"),
        c("dips", "Chair dips", Kind.STRENGTH, 30, "reps", "Triceps dips off a sturdy chair or bench.", "Bench Dip"),
        c("superman", "Superman holds", Kind.CORE, 60, "sec", "Lie face down and lift arms and legs; total hold time.", "Superman Hold"),
        c("mix1", "5-move circuit", Kind.MIX, 3, "rounds", "Each round: 10 squats, 8 push-ups, 10 lunges, 20 s plank, 20 jumping jacks.", "Bodyweight Squat"),
        c("mix2", "Every-minute challenge", Kind.MIX, 8, "min", "At the start of each minute: 5 squats + 3 push-ups, rest for the rest of the minute.", "Push-up"),
        c("hold", "Hollow hold", Kind.CORE, 60, "sec", "Lower back on the floor, arms and legs raised; total time.", "Hollow Body Hold"),
        c("shadow", "Shadow boxing", Kind.CARDIO, 6, "min", "Punch combinations with light footwork, in 2-minute rounds.", "Shadow Boxing"),
        c("pikes", "Pike push-ups", Kind.STRENGTH, 20, "reps", "Hips high, lower the head towards the floor. Builds shoulders.", "Pike Push-up"),
        c("splitsquat", "Split squats", Kind.STRENGTH, 30, "reps", "Split squats, total per leg. Hold a chair for balance if needed.", "Bulgarian Split Squat"),
    )

    val BADGES = listOf(Badge("First step", 1), Badge("On a roll", 3), Badge("One week strong", 7), Badge("Fortnight fighter", 14), Badge("Habit made", 30), Badge("Unstoppable", 60), Badge("Century", 100))

    /** Level multiplier: beginner 1, intermediate 1.5, advanced 2. */
    fun scale(experience: String) = when (experience) { "advanced" -> 2.0; "intermediate" -> 1.5; else -> 1.0 }

    /**
     * Today's challenge. Walks the pool in a shuffled order that's fixed per cycle, so no challenge
     * repeats until all of them have been done once, and consecutive days differ in kind where possible.
     */
    fun forDay(epochDay: Long, experience: String): Today {
        val n = POOL.size
        val cycle = Math.floorDiv(epochDay, n.toLong())
        val pos = Math.floorMod(epochDay, n.toLong()).toInt()
        val order = POOL.indices.shuffled(java.util.Random(cycle * 7919 + 17))
        val t = POOL[order[pos]]
        val raw = t.amount * scale(experience)
        val amount = when {
            t.unit == "steps" -> (raw / 500).toInt() * 500
            raw >= 20 -> (raw / 5).toInt() * 5
            else -> Math.round(raw).toInt()
        }.coerceAtLeast(1)
        val unitText = when (t.unit) { "sec" -> "seconds"; "min" -> "minutes"; else -> t.unit }
        return Today(t, amount, "$amount $unitText")
    }

    /** Points for completing: base × level, +5 for every 7 days of streak (max +20). */
    fun points(t: Template, experience: String, streak: Int) = (t.points * scale(experience)).toInt() + (streak / 7 * 5).coerceAtMost(20)

    /** Current streak ending today (or yesterday, if today isn't done yet). */
    fun streak(doneDays: Set<Long>, today: Long): Int {
        var d = if (today in doneDays) today else today - 1
        var s = 0
        while (d in doneDays) { s++; d-- }
        return s
    }

    fun bestStreak(doneDays: Set<Long>): Int {
        var best = 0; var cur = 0; var prev = Long.MIN_VALUE
        doneDays.sorted().forEach { d -> cur = if (d == prev + 1) cur + 1 else 1; best = maxOf(best, cur); prev = d }
        return best
    }

    fun badges(total: Int) = BADGES.filter { total >= it.need }
    fun nextBadge(total: Int) = BADGES.firstOrNull { total < it.need }
}
