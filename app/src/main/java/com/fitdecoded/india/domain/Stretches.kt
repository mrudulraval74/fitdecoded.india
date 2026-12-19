package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.Exercise

/**
 * Yoga and stretching picked for the muscles a workout trains. Used by the plan builder (a mobility warm-up and a
 * matching cooldown on every training day), by "Add matching stretches" in the plan editor, and by the post-workout
 * cooldown screen. Pure Kotlin so it can be unit-tested.
 */
object Stretches {
    /** Whole-session yoga flows: shown on the Yoga screen, not used as single stretches. */
    val FLOWS = listOf("Yoga Flow", "Suryanamaskar (Sun Salutation)")

    /** Mobility moves that suit the start of a workout, rotated across days. */
    val WARMUPS = listOf("World's Greatest Stretch", "Cat-Cow Stretch", "Suryanamaskar (Sun Salutation)")

    /** Gentle stretches that fit after any workout, used when nothing matches the muscles trained. */
    val GENERAL = listOf("Child's Pose", "Cat-Cow Stretch", "Knees-to-Chest Stretch")

    /** Single stretches and yoga poses, in the order the Yoga screen lists them. */
    val STRETCHES = listOf(
        "Cat-Cow Stretch",
        "World's Greatest Stretch",
        "Downward Dog (Adho Mukha Svanasana)",
        "Cobra Pose (Bhujangasana)",
        "Child's Pose",
        "Low Lunge (Anjaneyasana)",
        "Warrior II (Virabhadrasana II)",
        "Triangle Pose (Trikonasana)",
        "Tree Pose (Vrikshasana)",
        "Standing Forward Fold (Uttanasana)",
        "Seated Spinal Twist (Ardha Matsyendrasana)",
        "Bridge Pose (Setu Bandhasana)",
        "Butterfly Stretch (Baddha Konasana)",
        "Happy Baby (Ananda Balasana)",
        "Thread the Needle",
        "Doorway Chest Stretch",
        "Cross-Body Shoulder Stretch",
        "Neck & Upper Trap Stretch",
        "Overhead Triceps Stretch",
        "Wall Biceps Stretch",
        "Wrist Flexor Stretch",
        "Kneeling Lat Stretch",
        "Knees-to-Chest Stretch",
        "Standing Quadriceps Stretch",
        "Seated Hamstring Stretch",
        "Figure-Four Glute Stretch",
        "Half-Kneeling Hip Flexor Stretch",
        "Wall Calf Stretch",
        "Shavasana (Relaxation Pose)",
    )

    private val stretchSet = STRETCHES.map { it.lowercase() }.toSet()
    private val allSet = stretchSet + FLOWS.map { it.lowercase() }

    /** True for any yoga pose, stretch or flow. */
    fun isYogaOrStretch(e: Exercise) = e.name.lowercase() in allSet

    /** Groups muscle names so "Lats" matches "Back" and "Core" matches "Abs". */
    fun group(raw: String): String {
        val t = raw.lowercase().trim()
        return when {
            "chest" in t -> "chest"
            "shoulder" in t || "delt" in t -> "shoulders"
            "tricep" in t -> "triceps"
            "bicep" in t -> "biceps"
            "forearm" in t || "wrist" in t -> "forearms"
            "hamstring" in t -> "hamstrings"
            "quad" in t -> "quadriceps"
            "glute" in t || "hip" in t -> "glutes"
            "calf" in t || "calves" in t -> "calves"
            "back" in t || "lat" in t -> "back"
            "abs" in t || "core" in t -> "abs"
            else -> t
        }
    }

    private fun muscles(e: Exercise) =
        (listOf(e.primaryMuscle) + e.secondaryMuscles.split(",")).map { it.trim() }.filter { it.isNotEmpty() }

    /** How many of [stretch]'s muscles were trained; a stretch for a trained main muscle counts double. */
    fun matchScore(stretch: Exercise, trained: Collection<String>): Int {
        val t = trained.map(::group).toSet()
        val primary = if (group(stretch.primaryMuscle) in t) 2 else 0
        return primary + stretch.secondaryMuscles.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map(::group).distinct().count { it in t }
    }

    /**
     * Up to [count] stretches for the muscles worked by [worked], best match first, drawn from [library] and leaving
     * out [exclude]. Main muscles of the workout weigh more than helper muscles. Tops up with gentle general stretches.
     */
    fun forWorkout(worked: List<Exercise>, library: List<Exercise>, count: Int = 3, exclude: Set<Long> = emptySet()): List<Exercise> {
        val training = worked.filterNot { isYogaOrStretch(it) }
        val main = training.map { it.primaryMuscle }.filter { it != "Full body" && it != "Cardio" }
        val helpers = training.flatMap { it.secondaryMuscles.split(",") }.map { it.trim() }.filter { it.isNotEmpty() }
        val fullBody = training.any { it.primaryMuscle == "Full body" || it.primaryMuscle == "Cardio" }
        val pool = library.filter { it.name.lowercase() in stretchSet && it.id !in exclude && !it.name.startsWith("Shavasana") }
        // Rank by the main muscles first; helper muscles only break ties. Muscles trained more often rank higher.
        val mainCounts = main.map(::group).groupingBy { it }.eachCount()
        val ranked = pool.map { s ->
            val sGroups = muscles(s).map(::group).distinct()
            val mainHit = (if (group(s.primaryMuscle) in mainCounts) 2 * (mainCounts[group(s.primaryMuscle)] ?: 0) else 0) +
                sGroups.drop(1).sumOf { mainCounts[it] ?: 0 }
            Triple(s, mainHit, matchScore(s, helpers))
        }.filter { it.second > 0 || it.third > 0 }
            .sortedWith(compareByDescending<Triple<Exercise, Int, Int>> { it.second }.thenByDescending { it.third }.thenBy { STRETCHES.indexOf(it.first.name) })
        // Spread the picks across muscles: one per main muscle before doubling up.
        val picked = mutableListOf<Exercise>()
        val covered = mutableSetOf<String>()
        ranked.forEach { (s, _, _) -> if (picked.size < count && covered.add(group(s.primaryMuscle))) picked += s }
        ranked.forEach { (s, _, _) -> if (picked.size < count && s !in picked) picked += s }
        if (picked.size < count || fullBody) {
            GENERAL.mapNotNull { n -> pool.firstOrNull { it.name == n } }.forEach { if (picked.size < count && it !in picked) picked += it }
        }
        return picked.take(count)
    }

    /** The mobility warm-up for day [dayIndex] (rotates), or null if none are in [library]. */
    fun warmup(library: List<Exercise>, dayIndex: Int, exclude: Set<Long> = emptySet()): Exercise? {
        val options = WARMUPS.mapNotNull { n -> library.firstOrNull { it.name == n && it.id !in exclude } }
        return options.getOrNull(dayIndex.mod(options.size.coerceAtLeast(1)))
    }

    /** Stretches per training day for a session of [minutes]. */
    fun cooldownCount(minutes: Int) = if (minutes <= 30) 2 else 3
}
