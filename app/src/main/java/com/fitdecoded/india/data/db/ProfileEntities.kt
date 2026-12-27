package com.fitdecoded.india.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Single-row profile (id is always 1). Height is stored once here and reused by every module. */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val dateOfBirthEpochDay: Long,
    val gender: String?,              // "male" | "female" | "other" | null (optional)
    val heightCm: Double,
    val startWeightKg: Double,
    val targetWeightKg: Double,
    val units: String = "metric",     // "metric" | "imperial"
    val activityLevel: String,        // ActivityLevel enum name
    val experience: String,           // beginner | intermediate | advanced
    val fitnessLevel: String,
    val trainingLocation: String,     // gym | home
    val workoutDaysPerWeek: Int,
    val preferredWorkoutMinutes: Int,
    val equipment: String,            // comma separated
    val trainingPreferences: String,
    val dietType: String,             // vegetarian | vegan | eggetarian | non_vegetarian | custom
    val customDiet: String = "",
    val allergies: String = "",
    val intolerances: String = "",
    val foodsToAvoid: String = "",
    val mealPreferences: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** The user's order of the cards on Today, see [com.fitdecoded.india.domain.TodayLayout]; empty = the standard order for their goal. */
    @ColumnInfo(defaultValue = "") val todayLayout: String = "",
)

/** Goal history: a new row each time the user changes goal, so past goals are preserved. */
@Entity(tableName = "fitness_goals", indices = [Index("startEpochDay")])
data class FitnessGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val primaryGoal: String,          // Goal enum name
    val secondaryGoal: String?,
    val startEpochDay: Long,
    val active: Boolean = true,
)

/** Current nutrition targets. Auto-calculated at onboarding, then user-editable. */
@Entity(tableName = "nutrition_targets")
data class NutritionTargets(
    @PrimaryKey val id: Int = 1,
    val calories: Int,
    val caloriesMin: Int,
    val caloriesMax: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fibreG: Int,
    val waterMl: Int,
    val maintenanceCalories: Int,
    val isCustom: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val trainingDayBonusKcal: Int = 0,
)

@Entity(tableName = "weight_entries", indices = [Index("epochDay"), Index("timestamp")])
data class WeightEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weightKg: Double,
    val epochDay: Long,
    val timestamp: Long,
    val notes: String = "",
    val photoPath: String? = null,    // app-private file path
    val source: String = "manual",    // manual | ocr
)
