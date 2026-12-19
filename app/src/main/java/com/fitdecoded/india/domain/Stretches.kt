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

    /**
     * Static stretches from the open exercise library (each has photo demos). Used for cooldowns after the
     * hand-written ones above, and listed on the Yoga screen by muscle.
     */
    val LIBRARY_STRETCHES = listOf(
        "90/90 Hamstring", "Adductor/Groin", "All Fours Quad Stretch", "Ankle On The Knee", "Behind Head Chest Stretch",
        "Calf Stretch Elbows Against Wall", "Calf Stretch Hands Against Wall", "Cat Stretch", "Chair Leg Extended Stretch",
        "Chair Lower Back Stretch", "Chair Upper Body Stretch", "Chest And Front Of Shoulder Stretch", "Chin To Chest Stretch",
        "Dancer's Stretch", "Elbows Back", "Groin and Back Stretch", "Hamstring Stretch", "Hug Knees To Chest",
        "IT Band and Glute Stretch", "Intermediate Groin Stretch", "Intermediate Hip Flexor and Quad Stretch",
        "Knee Across The Body", "Kneeling Forearm Stretch", "Kneeling Hip Flexor", "Leg-Up Hamstring Stretch",
        "Looking At Ceiling", "Lying Bent Leg Groin", "Lying Crossover", "Lying Glute", "Lying Hamstring",
        "Lying Prone Quadriceps", "Middle Back Stretch", "On-Your-Back Quad Stretch", "On Your Side Quad Stretch",
        "One Arm Against Wall", "One Half Locust", "One Knee To Chest", "Overhead Lat", "Overhead Stretch", "Overhead Triceps",
        "Pelvic Tilt Into Bridge", "Peroneals Stretch", "Posterior Tibialis Stretch", "Quad Stretch",
        "Round The World Shoulder Stretch", "Runner's Stretch", "Seated Biceps", "Seated Calf Stretch",
        "Seated Floor Hamstring Stretch", "Seated Front Deltoid", "Seated Glute", "Seated Hamstring",
        "Seated Hamstring and Calf Stretch", "Seated Overhead Stretch", "Shoulder Stretch", "Side-Lying Floor Stretch",
        "Side Lying Groin Stretch", "Side Neck Stretch", "Side Wrist Pull", "Spinal Stretch", "Standing Biceps Stretch",
        "Standing Elevated Quad Stretch", "Standing Gastrocnemius Calf Stretch", "Standing Hamstring and Calf Stretch",
        "Standing Hip Flexors", "Standing Lateral Stretch", "Standing Pelvic Tilt", "Standing Soleus And Achilles Stretch",
        "Standing Toe Touches", "The Straddle", "Tricep Side Stretch", "Triceps Stretch", "Upper Back-Leg Grab",
        "Upper Back Stretch", "Upward Stretch",
    )

    /** Moving mobility drills from the open library: good before a workout, so only used as warm-ups. */
    val LIBRARY_MOBILITY = listOf(
        "Arm Circles", "Shoulder Circles", "Elbow Circles", "Wrist Circles", "Ankle Circles", "Knee Circles",
        "Hip Circles (prone)", "Standing Hip Circles", "Inchworm", "Dynamic Chest Stretch", "Dynamic Back Stretch",
        "Windmills", "Front Leg Raises",
    )

    private val curatedSet = STRETCHES.map { it.lowercase() }.toSet()
    private val stretchSet = curatedSet + LIBRARY_STRETCHES.map { it.lowercase() }
    private val allSet = stretchSet + FLOWS.map { it.lowercase() } + LIBRARY_MOBILITY.map { it.lowercase() }

    /** True for the hand-written yoga poses and stretches (preferred over library ones). */
    fun isCurated(e: Exercise) = e.name.lowercase() in curatedSet

    /** True for any yoga pose, stretch or flow. */
    fun isYogaOrStretch(e: Exercise) = isYogaOrStretchName(e.name)
    fun isYogaOrStretchName(name: String) = name.lowercase() in allSet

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
            .sortedWith(compareByDescending<Triple<Exercise, Int, Int>> { it.second }
                .thenBy { if (isCurated(it.first)) 0 else 1 }   // hand-written coaching first, then library stretches
                .thenByDescending { it.third }
                .thenBy { STRETCHES.indexOf(it.first.name).let { i -> if (i < 0) STRETCHES.size + LIBRARY_STRETCHES.indexOf(it.first.name) else i } })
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
        val options = (WARMUPS + listOf("Inchworm", "Arm Circles", "Standing Hip Circles", "Dynamic Chest Stretch"))
            .mapNotNull { n -> library.firstOrNull { it.name == n && it.id !in exclude } }
        return options.getOrNull(dayIndex.mod(options.size.coerceAtLeast(1)))
    }

    /** Stretches per training day for a session of [minutes]. */
    fun cooldownCount(minutes: Int) = if (minutes <= 30) 2 else 3
}
