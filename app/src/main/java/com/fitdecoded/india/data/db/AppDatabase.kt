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
        SavedMeal::class, SavedMealItem::class, GroceryItem::class,
        CoachMessage::class, BiomarkerEntry::class, CycleLog::class,
        MedicalProfile::class, Medication::class, MedicationIntake::class, ItemSchedule::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun weightDao(): WeightDao
    abstract fun foodDao(): FoodDao
    abstract fun mealDao(): MealDao
    abstract fun recipeDao(): RecipeDao
    abstract fun savedMealDao(): SavedMealDao
    abstract fun groceryDao(): GroceryDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun sessionDao(): SessionDao
    abstract fun bodyDao(): BodyDao
    abstract fun lifestyleDao(): LifestyleDao
    abstract fun supplementDao(): SupplementDao
    abstract fun habitDao(): HabitDao
    abstract fun healthDao(): HealthDao
    abstract fun fastingDao(): FastingDao
    abstract fun medicalDao(): MedicalDao

    companion object {
        const val NAME = "fitdecoded.db"
        /** Future schema changes add explicit Migration objects here; destructive fallback is never enabled. */
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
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

/** v4: micronutrients, saved meals, grocery list, supersets/RPE/setType, training bonus, coach chat, biomarkers, cycle logs. */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        listOf("sodiumMg", "sugarG", "satFatG", "calciumMg", "ironMg", "vitB12Mcg", "vitDIu").forEach { col ->
            db.execSQL("ALTER TABLE `food_items` ADD COLUMN `$col` REAL")
            db.execSQL("ALTER TABLE `meal_items` ADD COLUMN `$col` REAL")
        }
        db.execSQL("ALTER TABLE `nutrition_targets` ADD COLUMN `trainingDayBonusKcal` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `workout_exercises` ADD COLUMN `supersetGroup` INTEGER")
        db.execSQL("ALTER TABLE `workout_sets` ADD COLUMN `setType` TEXT NOT NULL DEFAULT 'normal'")
        db.execSQL("ALTER TABLE `workout_sets` ADD COLUMN `rpe` REAL")

        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_meals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `mealType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_meal_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `savedMealId` INTEGER NOT NULL, `foodId` INTEGER, `name` TEXT NOT NULL, `grams` REAL NOT NULL, `servingLabel` TEXT NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `carbs` REAL NOT NULL, `fat` REAL NOT NULL, `fibre` REAL NOT NULL, `sodiumMg` REAL, `sugarG` REAL, `satFatG` REAL, `calciumMg` REAL, `ironMg` REAL, `vitB12Mcg` REAL, `vitDIu` REAL, FOREIGN KEY(`savedMealId`) REFERENCES `saved_meals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`foodId`) REFERENCES `food_items`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_meal_items_savedMealId` ON `saved_meal_items` (`savedMealId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_meal_items_foodId` ON `saved_meal_items` (`foodId`)")

        db.execSQL("CREATE TABLE IF NOT EXISTS `grocery_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `grams` REAL NOT NULL, `category` TEXT NOT NULL, `checked` INTEGER NOT NULL, `source` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_grocery_items_checked` ON `grocery_items` (`checked`)")

        db.execSQL("CREATE TABLE IF NOT EXISTS `coach_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `isUser` INTEGER NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `actionJson` TEXT, `actionApplied` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_coach_messages_createdAt` ON `coach_messages` (`createdAt`)")

        db.execSQL("CREATE TABLE IF NOT EXISTS `biomarkers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `type` TEXT NOT NULL, `value` REAL NOT NULL, `secondaryValue` REAL, `unit` TEXT NOT NULL, `source` TEXT NOT NULL, `externalId` TEXT, `notes` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_biomarkers_epochDay` ON `biomarkers` (`epochDay`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_biomarkers_type` ON `biomarkers` (`type`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_biomarkers_source_externalId` ON `biomarkers` (`source`, `externalId`)")

        db.execSQL("CREATE TABLE IF NOT EXISTS `cycle_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `flow` TEXT NOT NULL, `isPeriodStart` INTEGER NOT NULL, `symptoms` TEXT NOT NULL, `notes` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_logs_epochDay` ON `cycle_logs` (`epochDay`)")
    }
}

/** v5: medical/ICE profile, medications, adherence logs, and per-item medication/supplement schedules. */
val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `medical_profile` (`id` INTEGER NOT NULL, `bloodGroup` TEXT NOT NULL, `conditions` TEXT NOT NULL, `drugAllergies` TEXT NOT NULL, `pastSurgeries` TEXT NOT NULL, `vaccinations` TEXT NOT NULL, `doctorName` TEXT NOT NULL, `doctorPhone` TEXT NOT NULL, `emergencyContactName` TEXT NOT NULL, `emergencyContactRelation` TEXT NOT NULL, `emergencyContactPhone` TEXT NOT NULL, `insuranceInfo` TEXT NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `medications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `dosage` TEXT NOT NULL, `form` TEXT NOT NULL, `instructions` TEXT NOT NULL, `prescribedBy` TEXT NOT NULL, `unitLabel` TEXT NOT NULL, `dosePerTake` REAL NOT NULL, `stockCount` REAL, `refillThreshold` REAL NOT NULL, `isAsNeeded` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `notes` TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `medication_intake` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `medicationId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `scheduleId` INTEGER, `status` TEXT NOT NULL, `doseLabel` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`medicationId`) REFERENCES `medications`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_intake_medicationId` ON `medication_intake` (`medicationId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_intake_epochDay` ON `medication_intake` (`epochDay`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `item_schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemType` TEXT NOT NULL, `itemId` INTEGER NOT NULL, `label` TEXT NOT NULL, `hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `daysMask` TEXT NOT NULL, `enabled` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_schedules_itemType_itemId` ON `item_schedules` (`itemType`, `itemId`)")
    }
}

/** v6: extra per-food nutrition detail (brand, potassium, cholesterol, vitamins A/C, zinc, magnesium, folate, phosphorus). Additive only. */
val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `food_items` ADD COLUMN `brand` TEXT")
        listOf("potassiumMg", "cholesterolMg", "vitCMg", "vitAMcg", "zincMg", "magnesiumMg", "folateMcg", "phosphorusMg").forEach { col ->
            db.execSQL("ALTER TABLE `food_items` ADD COLUMN `$col` REAL")
        }
    }
}

/** v7: what each medicine is used for. Additive only. */
val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `medications` ADD COLUMN `usedFor` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `medications` ADD COLUMN `usedForIsCommon` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v8: the user's own order of the cards on Today (FIT-185). Additive only; empty means the standard order. */
val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `todayLayout` TEXT NOT NULL DEFAULT ''")
    }
}
