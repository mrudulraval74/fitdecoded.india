package com.fitdecoded.india.domain

enum class Goal(val label: String) {
    MUSCLE_GAIN("Muscle gain"), WEIGHT_GAIN("Healthy weight gain"), FAT_LOSS("Fat loss"),
    RECOMPOSITION("Body recomposition"), STRENGTH("Strength improvement"),
    GENERAL_FITNESS("General fitness"), MAINTENANCE("Maintenance");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: GENERAL_FITNESS }
}

/**
 * Users may pick several goals. Calories can only move in one direction, so the combination resolves to a single
 * "plan goal" that drives calories, macros and rep ranges; the full selection is kept and shown.
 */
object GoalMix {
    private const val PREFIX = "SET:"

    fun encode(goals: Set<Goal>) = PREFIX + goals.sortedBy { it.ordinal }.joinToString(",") { it.name }

    /** Selected goals from storage. Also reads the older "primary + one secondary" format. */
    fun selected(primary: String?, secondary: String?): Set<Goal> =
        if (secondary?.startsWith(PREFIX) == true)
            secondary.removePrefix(PREFIX).split(",").mapNotNull { n -> Goal.entries.firstOrNull { it.name == n } }.toSet().ifEmpty { setOf(Goal.of(primary)) }
        else setOfNotNull(Goal.of(primary), secondary?.let { s -> Goal.entries.firstOrNull { it.name == s } })

    fun planGoal(goals: Set<Goal>): Goal {
        val lose = Goal.FAT_LOSS in goals
        val gain = Goal.MUSCLE_GAIN in goals || Goal.WEIGHT_GAIN in goals
        return when {
            Goal.RECOMPOSITION in goals || (lose && (gain || Goal.STRENGTH in goals)) -> Goal.RECOMPOSITION
            lose -> Goal.FAT_LOSS
            Goal.MUSCLE_GAIN in goals -> Goal.MUSCLE_GAIN
            Goal.WEIGHT_GAIN in goals -> Goal.WEIGHT_GAIN
            Goal.STRENGTH in goals -> Goal.STRENGTH
            Goal.MAINTENANCE in goals -> Goal.MAINTENANCE
            else -> Goal.GENERAL_FITNESS
        }
    }

    fun label(goals: Set<Goal>) = goals.sortedBy { it.ordinal }.joinToString(" + ") { it.label }.ifEmpty { "Not set" }

    /** Plain-language explanation of how the selected goals were combined, or null for a single goal. */
    fun note(goals: Set<Goal>): String? {
        if (goals.size <= 1) return null
        val plan = planGoal(goals)
        return when {
            Goal.FAT_LOSS in goals && Goal.WEIGHT_GAIN in goals ->
                "Fat loss and weight gain pull in opposite directions, so calories are planned for body recomposition: a small deficit with high protein."
            plan == Goal.RECOMPOSITION && Goal.RECOMPOSITION !in goals ->
                "Losing fat while building muscle or strength is body recomposition: calories slightly below maintenance, with high protein."
            else -> "Calories and macros follow ${plan.label.lowercase()}. Your other goals shape training and insights."
        }
    }

    /** Strength together with a size goal gets a mixed 6–10 rep range. */
    fun strengthAndSize(goals: Set<Goal>) = Goal.STRENGTH in goals &&
        (Goal.MUSCLE_GAIN in goals || Goal.WEIGHT_GAIN in goals || Goal.RECOMPOSITION in goals)
}

enum class ActivityLevel(val label: String, val factor: Double, val hint: String) {
    SEDENTARY("Sedentary", 1.2, "Desk job, little exercise"),
    LIGHT("Lightly active", 1.375, "Exercise 1–3 days/week"),
    MODERATE("Moderately active", 1.55, "Exercise 3–5 days/week"),
    ACTIVE("Very active", 1.725, "Hard exercise 6–7 days/week"),
    EXTRA("Extra active", 1.9, "Physical job + hard training");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: MODERATE }
}

enum class DietType(val label: String) {
    VEGETARIAN("Vegetarian"), VEGAN("Vegan"), EGGETARIAN("Eggetarian"),
    NON_VEGETARIAN("Non-vegetarian"), CUSTOM("Custom");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: VEGETARIAN }
}

enum class MealType(val label: String) {
    BREAKFAST("Breakfast"), MORNING_SNACK("Morning snack"), LUNCH("Lunch"),
    EVENING_SNACK("Evening snack"), DINNER("Dinner"), CUSTOM("Custom");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: CUSTOM }
}

enum class HabitType(val label: String) {
    WORKOUT("Workout completed"), NUTRITION_LOGGED("Nutrition logged"), PROTEIN_TARGET("Protein target achieved"),
    WATER_TARGET("Water target achieved"), SLEEP_RECORDED("Sleep recorded"), MEASUREMENT("Progress measurement completed");
    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } }
}

val MUSCLE_GROUPS = listOf(
    "Chest", "Back", "Shoulders", "Biceps", "Triceps", "Forearms", "Abs",
    "Quadriceps", "Hamstrings", "Glutes", "Calves", "Full body", "Cardio",
)
