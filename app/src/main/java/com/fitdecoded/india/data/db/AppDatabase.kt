package com.fitdecoded.india.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserProfile::class, FitnessGoal::class, NutritionTargets::class, WeightEntry::class,
        FoodCategory::class, FoodItem::class, Meal::class, MealItem::class, Recipe::class, RecipeIngredient::class,
        MuscleGroup::class, Exercise::class, WorkoutPlan::class, PlanDay::class, PlanDayExercise::class,
        WorkoutSession::class, WorkoutExercise::class, WorkoutSet::class, PersonalRecord::class,
        BodyMeasurement::class, ProgressPhoto::class, WaterEntry::class, SleepEntry::class, RecoveryEntry::class,
        ActivityEntry::class, Supplement::class, SupplementPurchase::class, SupplementIntake::class,
        Challenge::class, HabitLog::class, ReminderSetting::class, AiRecommendation::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun weightDao(): WeightDao
    abstract fun foodDao(): FoodDao
    abstract fun mealDao(): MealDao
    abstract fun recipeDao(): RecipeDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun sessionDao(): SessionDao
    abstract fun bodyDao(): BodyDao
    abstract fun lifestyleDao(): LifestyleDao
    abstract fun supplementDao(): SupplementDao
    abstract fun habitDao(): HabitDao

    companion object {
        const val NAME = "fitdecoded.db"
        /** Future schema changes add explicit Migration objects here; destructive fallback is never enabled. */
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>()

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
