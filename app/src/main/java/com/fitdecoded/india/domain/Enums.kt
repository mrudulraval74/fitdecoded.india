package com.fitdecoded.india.domain

enum class Goal(val label: String) {
    MUSCLE_GAIN("Muscle gain"), WEIGHT_GAIN("Healthy weight gain"), FAT_LOSS("Fat loss"),
    RECOMPOSITION("Body recomposition"), STRENGTH("Strength improvement"),
    GENERAL_FITNESS("General fitness"), MAINTENANCE("Maintenance");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: GENERAL_FITNESS }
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
