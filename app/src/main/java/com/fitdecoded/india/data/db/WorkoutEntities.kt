package com.fitdecoded.india.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "muscle_groups", indices = [Index(value = ["name"], unique = true)])
data class MuscleGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(tableName = "exercises", indices = [Index("primaryMuscle"), Index(value = ["name"], unique = true)])
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val primaryMuscle: String,        // Chest, Back, ...
    val secondaryMuscles: String,     // comma separated
    val equipment: String,            // Barbell, Dumbbell, Machine, Cable, Bodyweight, ...
    val difficulty: String,           // beginner | intermediate | advanced
    val instructions: String,         // newline separated steps
    val safetyTips: String,
    val defaultSets: Int = 3,
    val repRangeMin: Int = 8,
    val repRangeMax: Int = 12,
    val restSeconds: Int = 90,
    val trackingType: String = "weight_reps", // weight_reps | bodyweight_reps | duration | distance_duration
    val isCustom: Boolean = false,
)

@Entity(tableName = "workout_plans")
data class WorkoutPlan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val splitType: String,            // ppl | upper_lower | full_body | bro_split | custom
    val daysPerWeek: Int,
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** One training day in a plan (e.g. "Push"). [weekdays] = comma separated ISO weekday numbers (1=Mon). */
@Entity(
    tableName = "plan_days",
    foreignKeys = [ForeignKey(WorkoutPlan::class, ["id"], ["planId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("planId")],
)
data class PlanDay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val name: String,
    val orderIndex: Int,
    val weekdays: String = "",
    val isRestDay: Boolean = false,
)

@Entity(
    tableName = "plan_day_exercises",
    foreignKeys = [
        ForeignKey(PlanDay::class, ["id"], ["planDayId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("planDayId"), Index("exerciseId")],
)
data class PlanDayExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planDayId: Long,
    val exerciseId: Long,
    val orderIndex: Int,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
    val restSeconds: Int,
)

/**
 * A workout session. status = in_progress | paused | completed | discarded.
 * In-progress sessions are persisted continuously so they survive app closure.
 */
@Entity(tableName = "workout_sessions", indices = [Index("epochDay"), Index("status")])
data class WorkoutSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val planDayId: Long? = null,
    val epochDay: Long,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: String = "in_progress",
    val accumulatedActiveMs: Long = 0, // active time excluding pauses
    val lastResumedAt: Long? = null,
    val notes: String = "",
    val perceivedEffort: Int? = null,  // 1-10
)

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(WorkoutSession::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class WorkoutExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val orderIndex: Int,
    val restSeconds: Int = 90,
    val notes: String = "",
    val supersetGroup: Int? = null,
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(WorkoutExercise::class, ["id"], ["workoutExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setIndex: Int,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
    val distanceM: Double? = null,
    val isWarmup: Boolean = false,
    val completed: Boolean = false,
    val completedAt: Long? = null,
    val setType: String = "normal",     // normal | warmup | dropset | failure
    val rpe: Double? = null,            // optional 5.0-10.0 Rate of Perceived Exertion
)

@Entity(
    tableName = "personal_records",
    foreignKeys = [ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("exerciseId"), Index(value = ["exerciseId", "recordType"], unique = true)],
)
data class PersonalRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val recordType: String,           // max_weight | max_reps | est_1rm | max_volume | longest_duration | longest_distance
    val value: Double,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val sessionId: Long?,
    val achievedAt: Long,
)
