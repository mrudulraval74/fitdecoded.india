package com.fitdecoded.india.data.seed

import androidx.room.withTransaction
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.FoodCategory
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MuscleGroup
import com.fitdecoded.india.data.db.ReminderSetting
import com.fitdecoded.india.domain.MUSCLE_GROUPS

/** Idempotent first-run seeding of reference data. Never touches user-created records. */
object Seeder {
    /**
     * Reference-data version. Bump when foods or exercises are added; installs below it get the missing
     * ones once (matched by name). 3 = second exercise batch, 4 = open exercise library + cardio/sports,
     * 6 = regional Indian dishes (Gujarati farsan, sweets, state specialities).
     * 7 = gym supplements (creatine, mass gainer...) and Gujarati / Indian lunch & dinner foods (FoodSeedMeals).
     * 8 = all of the above merged; installs that ran any one of those builds get the rest.
     * 9 = more non-veg, egg and regional dishes (FoodSeedAdded); dairy picked from the library no longer tagged egg.
     * 10 = targeted post-workout yoga and stretching cooldown movements.
     * 11 = more yoga poses and stretches (biceps, forearms, abs, back, hips), used by plan stretching.
     */
    const val FOOD_SEED_VERSION = 11

    /** [foodSeedVersion] = version already applied on this install (0 = never). Returns the version now applied. */
    suspend fun seedIfNeeded(db: AppDatabase, foodSeedVersion: Int = 0, openLibrary: () -> List<Exercise> = { emptyList() }): Int = db.withTransaction {
        val foodDao = db.foodDao()
        if (foodSeedVersion < FOOD_SEED_VERSION || foodDao.foodCount() == 0) {
        // Reference foods: insert any seed category/food this install doesn't have yet (matched by name),
        // so updates add new foods without touching user-created or edited ones.
        (FoodSeed.categories + FoodSeedExtra.categories + FoodSeedRegional.categories).forEach { foodDao.insertCategory(FoodCategory(name = it)) }
        val catIds = foodDao.categories().associate { it.name to it.id }
        // Seed v6 builds shipped regional dishes that the v8 lists now carry under other names: drop the old
        // copies so they don't show twice, but only if the user never used, favourited, edited or linked them.
        if (foodSeedVersion == 6) {
            val drop = FoodSeedRegional.removedInV8.map { it.lowercase() }.toHashSet()
            foodDao.allFoods().filter {
                !it.isCustom && !it.isFavourite && it.lastUsedAt == null && it.name.lowercase() in drop &&
                    it.source == "Typical recipe (estimate)" && !foodDao.isFoodReferenced(it.id)
            }.forEach { foodDao.deleteFood(it) }
        }
        val existingFoods = foodDao.allFoods()
        val have = existingFoods.map { it.name.lowercase() }.toHashSet()
        foodDao.insertFoods((FoodSeed.foods + FoodSeedExtra.foods + FoodSeedRegional.foods + FoodSeedSupplements.foods + FoodSeedAdded.foods).filter { it.name.lowercase() !in have }.map {
            com.fitdecoded.india.domain.Micronutrients.applySeedMicros(FoodItem(
                name = it.name, categoryId = catIds[it.category],
                kcalPer100 = it.kcal, proteinPer100 = it.protein, carbsPer100 = it.carbs, fatPer100 = it.fat, fibrePer100 = it.fibre,
                servingName = it.serving, servingGrams = it.servingGrams,
                isVegetarian = it.veg, isVegan = it.vegan, containsEgg = it.egg, source = it.source,
            ))
        })
        // Backfill micronutrient estimates onto built-in foods on upgrade to seed v5.
        if (foodSeedVersion < 5) {
            existingFoods.filter { !it.isCustom }.forEach { f ->
                val enriched = com.fitdecoded.india.domain.Micronutrients.applySeedMicros(f)
                if (enriched !== f) foodDao.updateFood(enriched)
            }
        }
        // Library builds before seed v9 tagged every USDA "Dairy and Egg Products" food (milk, paneer, cheese, ghee)
        // as egg / non-veg. Fix the copies already in the user's foods; real egg foods keep their tag.
        if (foodSeedVersion in 1..8) {
            val eggWord = Regex("\\b(eggs?|egg-?white|yolk|omelet+e?|mayonnaise|meringue|eggnog)\\b", RegexOption.IGNORE_CASE)
            existingFoods.filter {
                !it.isCustom && it.containsEgg && !it.isVegetarian && !eggWord.containsMatchIn(it.name) &&
                    (it.source == "USDA FDC SR Legacy" || it.source == "USDA FDC Foundation")
            }.forEach { old -> foodDao.get(old.id)?.let { foodDao.updateFood(it.copy(isVegetarian = true, containsEgg = false)) } }
        }
        // Move built-in whey, plant protein and protein bar (under "Protein & pulses" before v8) into Supplements,
        // unless the user re-filed them.
        if (foodSeedVersion in 1..7) {
            val supCat = catIds[FoodSeedSupplements.CATEGORY]
            val oldCat = catIds["Protein & pulses"]
            val moving = FoodSeedSupplements.movedFromOtherCategories.map { it.lowercase() }.toSet()
            if (supCat != null) existingFoods.filter { !it.isCustom && it.categoryId == oldCat && it.name.lowercase() in moving }
                .forEach { old -> foodDao.get(old.id)?.let { foodDao.updateFood(it.copy(categoryId = supCat)) } }
        }
        }
        val exDao = db.exerciseDao()
        val empty = exDao.count() == 0
        val builtIn = if (empty || foodSeedVersion < FOOD_SEED_VERSION) builtInExercises(openLibrary()) else emptyList()
        if (empty) {
            exDao.insertMuscleGroups(MUSCLE_GROUPS.map { MuscleGroup(name = it) })
            exDao.insertAll(builtIn)
        } else if (foodSeedVersion < FOOD_SEED_VERSION) {
            // Top up built-in exercises without touching the user's own or edited ones.
            val have = exDao.all().map { it.name.lowercase() }.toHashSet()
            exDao.insertAll(builtIn.filter { it.name.lowercase() !in have })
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
        FOOD_SEED_VERSION
    }

    /** Curated exercises first, then the open library; one entry per name (case-insensitive). */
    fun builtInExercises(openLibrary: List<Exercise>): List<Exercise> =
        (ExerciseSeed.all + ExerciseSeedExtra.all + openLibrary).distinctBy { it.name.trim().lowercase() }

    /** Names of the hand-written exercises, preferred by the plan builder. */
    val curatedNames: Set<String> by lazy { (ExerciseSeed.all + ExerciseSeedExtra.all).map { it.name.lowercase() }.toSet() }
}
