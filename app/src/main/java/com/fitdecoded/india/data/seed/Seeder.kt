package com.fitdecoded.india.data.seed

import androidx.room.withTransaction
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.data.db.FoodCategory
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MuscleGroup
import com.fitdecoded.india.data.db.ReminderSetting
import com.fitdecoded.india.domain.MUSCLE_GROUPS

/** Idempotent first-run seeding of reference data. Never touches user-created records. */
object Seeder {
    suspend fun seedIfNeeded(db: AppDatabase) = db.withTransaction {
        val foodDao = db.foodDao()
        if (foodDao.foodCount() == 0) {
            FoodSeed.categories.forEach { foodDao.insertCategory(FoodCategory(name = it)) }
            val catIds = foodDao.categories().associate { it.name to it.id }
            foodDao.insertFoods(FoodSeed.foods.map {
                FoodItem(
                    name = it.name, categoryId = catIds[it.category],
                    kcalPer100 = it.kcal, proteinPer100 = it.protein, carbsPer100 = it.carbs, fatPer100 = it.fat, fibrePer100 = it.fibre,
                    servingName = it.serving, servingGrams = it.servingGrams,
                    isVegetarian = it.veg, isVegan = it.vegan, containsEgg = it.egg, source = it.source,
                )
            })
        }
        val exDao = db.exerciseDao()
        if (exDao.count() == 0) {
            exDao.insertMuscleGroups(MUSCLE_GROUPS.map { MuscleGroup(name = it) })
            exDao.insertAll(ExerciseSeed.all)
        }
        val habitDao = db.habitDao()
        if (habitDao.reminders().isEmpty()) {
            listOf(
                ReminderSetting("workout", false, 18, 0),
                ReminderSetting("water", false, 9, 0, intervalHours = 2),
                ReminderSetting("meals", false, 13, 0),
                ReminderSetting("supplements", false, 8, 30),
                ReminderSetting("sleep", false, 22, 30),
                ReminderSetting("weight", false, 7, 30),
                ReminderSetting("measurements", false, 8, 0),
                ReminderSetting("challenges", false, 20, 0),
            ).forEach { habitDao.upsertReminder(it) }
        }
    }
}
