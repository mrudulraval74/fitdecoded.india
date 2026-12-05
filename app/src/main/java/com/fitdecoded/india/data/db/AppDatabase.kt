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
        HealthMetric::class, FastingSession::class,
    ],
    version = 3,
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
    abstract fun healthDao(): HealthDao
    abstract fun fastingDao(): FastingDao

    companion object {
        const val NAME = "fitdecoded.db"
        /** Future schema changes add explicit Migration objects here; destructive fallback is never enabled. */
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>(MIGRATION_1_2, MIGRATION_2_3)

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}

/** v2: daily health metrics imported from Health Connect (watch data). Additive only; no existing data touched. */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `health_metrics` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `type` TEXT NOT NULL, `value` REAL NOT NULL, `source` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_health_metrics_type_epochDay_source` ON `health_metrics` (`type`, `epochDay`, `source`)")
    }
}

/** v3: intermittent fasting sessions. Additive only. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `fasting_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, `targetHours` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_fasting_sessions_startAt` ON `fasting_sessions` (`startAt`)")
    }
}
