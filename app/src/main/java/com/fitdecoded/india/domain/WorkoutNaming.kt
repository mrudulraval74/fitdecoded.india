package com.fitdecoded.india.domain

/**
 * Gives a finished workout a readable label from the muscles it trained, so saved workouts don't all
 * show the generic "Workout" title in history.
 */
object WorkoutNaming {
    const val GENERIC = "Workout"

    fun isGeneric(name: String): Boolean = name.isBlank() || name.trim().equals(GENERIC, ignoreCase = true)

    /** "Chest & Triceps", "Back, Biceps & Abs", "Full body" (4+ muscle groups), or "Workout" when nothing is known. */
    fun suggest(primaryMuscles: List<String>): String {
        val ranked = primaryMuscles.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { primaryMuscles.indexOf(it.key) })
            .map { it.key }
        return when {
            ranked.isEmpty() -> GENERIC
            ranked.size == 1 -> ranked[0]
            ranked.size == 2 -> "${ranked[0]} & ${ranked[1]}"
            ranked.size == 3 -> "${ranked[0]}, ${ranked[1]} & ${ranked[2]}"
            else -> "Full body"
        }
    }
}

/** Body-map intensities for one exercise: primary muscle full, secondary muscles half. "Full body" lights every region. */
object ExerciseMuscles {
    private val BODY = listOf("Chest", "Back", "Shoulders", "Biceps", "Triceps", "Forearms", "Abs", "Quadriceps", "Hamstrings", "Glutes", "Calves")

    fun scores(primary: String, secondaryCsv: String): Map<String, Float> = buildMap {
        secondaryCsv.split(",").map { it.trim() }.filter { it in BODY }.forEach { put(it, 0.5f) }
        when {
            primary.equals("Full body", ignoreCase = true) -> BODY.forEach { if (it !in this) put(it, 0.7f) }
            primary in BODY -> put(primary, 1f)
        }
    }
}
