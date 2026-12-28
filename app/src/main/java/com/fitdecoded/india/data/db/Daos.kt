package com.fitdecoded.india.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1") fun observe(): Flow<UserProfile?>
    @Query("SELECT * FROM user_profile WHERE id = 1") suspend fun get(): UserProfile?
    @Upsert suspend fun upsert(p: UserProfile)
    /** Only the Today layout: no target recalculation, nothing else on the profile touched. */
    @Query("UPDATE user_profile SET todayLayout = :layout, updatedAt = :now WHERE id = 1") suspend fun setTodayLayout(layout: String, now: Long)
    /** Only the two training answers: no target recalculation, nothing else on the profile touched. */
    @Query("UPDATE user_profile SET experience = :experience, fitnessLevel = :fitnessLevel, updatedAt = :now WHERE id = 1")
    suspend fun setTrainingLevel(experience: String, fitnessLevel: String, now: Long)

    @Query("SELECT * FROM fitness_goals WHERE active = 1 ORDER BY startEpochDay DESC LIMIT 1") fun observeGoal(): Flow<FitnessGoal?>
    @Query("SELECT * FROM fitness_goals WHERE active = 1 ORDER BY startEpochDay DESC LIMIT 1") suspend fun currentGoal(): FitnessGoal?
    @Query("SELECT * FROM fitness_goals ORDER BY startEpochDay DESC") suspend fun goalHistory(): List<FitnessGoal>
    @Query("UPDATE fitness_goals SET active = 0") suspend fun deactivateGoals()
    @Insert suspend fun insertGoal(g: FitnessGoal): Long
    @Transaction suspend fun setGoal(g: FitnessGoal) { deactivateGoals(); insertGoal(g.copy(active = true)) }

    @Query("SELECT * FROM nutrition_targets WHERE id = 1") fun observeTargets(): Flow<NutritionTargets?>
    @Query("SELECT * FROM nutrition_targets WHERE id = 1") suspend fun targets(): NutritionTargets?
    @Upsert suspend fun upsertTargets(t: NutritionTargets)
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC") fun observeAll(): Flow<List<WeightEntry>>
    /** Weights the user added themselves (not the "Starting weight" saved by setup), for the First week card. */
    @Query("SELECT COUNT(*) FROM weight_entries WHERE notes != 'Starting weight'") fun observeUserAddedCount(): Flow<Int>
    @Query("SELECT * FROM weight_entries ORDER BY timestamp ASC") suspend fun all(): List<WeightEntry>
    @Query("SELECT * FROM weight_entries WHERE epochDay BETWEEN :from AND :to ORDER BY timestamp ASC") suspend fun range(from: Long, to: Long): List<WeightEntry>
    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC LIMIT 1") fun observeLatest(): Flow<WeightEntry?>
    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC LIMIT 1") suspend fun latest(): WeightEntry?
    /** Used for accidental double-submit detection. */
    @Query("SELECT * FROM weight_entries WHERE ABS(weightKg - :kg) < 0.001 AND ABS(timestamp - :ts) < :windowMs LIMIT 1")
    suspend fun findNear(kg: Double, ts: Long, windowMs: Long): WeightEntry?
    @Insert suspend fun insert(e: WeightEntry): Long
    @Update suspend fun update(e: WeightEntry)
    @Delete suspend fun delete(e: WeightEntry)
}

data class DailyNutrition(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double)
data class DayNutrition(val epochDay: Long, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double, val meals: Int)

@Dao
interface FoodDao {
    @Query("SELECT * FROM food_categories ORDER BY name") fun observeCategories(): Flow<List<FoodCategory>>
    @Query("SELECT * FROM food_categories") suspend fun categories(): List<FoodCategory>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCategory(c: FoodCategory): Long
    @Query("SELECT COUNT(*) FROM food_items") suspend fun foodCount(): Int
    /** Foods the user created themselves (the free plan allows a limited number). */
    @Query("SELECT COUNT(*) FROM food_items WHERE isCustom = 1") suspend fun customFoodCount(): Int
    /** True when any logged meal, recipe or saved combo points at this food. */
    @Query("""SELECT EXISTS(SELECT 1 FROM meal_items WHERE foodId = :id) OR EXISTS(SELECT 1 FROM recipe_ingredients WHERE foodId = :id)
              OR EXISTS(SELECT 1 FROM saved_meal_items WHERE foodId = :id)""") suspend fun isFoodReferenced(id: Long): Boolean
    @Query("SELECT * FROM food_items WHERE name LIKE '%' || :q || '%' ORDER BY isFavourite DESC, lastUsedAt DESC, name LIMIT 400")
    fun search(q: String): Flow<List<FoodItem>>
    @Query("SELECT * FROM food_items WHERE categoryId = :cat ORDER BY name") fun byCategory(cat: Long): Flow<List<FoodItem>>
    @Query("SELECT * FROM food_items WHERE isFavourite = 1 ORDER BY name") fun favourites(): Flow<List<FoodItem>>
    @Query("SELECT * FROM food_items WHERE lastUsedAt IS NOT NULL ORDER BY lastUsedAt DESC LIMIT 20") fun recent(): Flow<List<FoodItem>>
    @Query("SELECT * FROM food_items WHERE id = :id") suspend fun get(id: Long): FoodItem?
    @Query("SELECT * FROM food_items WHERE barcode = :code LIMIT 1") suspend fun byBarcode(code: String): FoodItem?
    @Query("SELECT * FROM food_items WHERE LOWER(name) = LOWER(:name) LIMIT 1") suspend fun byName(name: String): FoodItem?
    @Query("SELECT * FROM food_items") suspend fun allFoods(): List<FoodItem>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFood(f: FoodItem): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFoods(f: List<FoodItem>)
    @Update suspend fun updateFood(f: FoodItem)
    @Delete suspend fun deleteFood(f: FoodItem)
    @Query("UPDATE food_items SET lastUsedAt = :ts WHERE id = :id") suspend fun touch(id: Long, ts: Long)
    @Query("UPDATE food_items SET isFavourite = :fav WHERE id = :id") suspend fun setFavourite(id: Long, fav: Boolean)
}

@Dao
interface MealDao {
    @Query("SELECT * FROM meals WHERE epochDay = :day ORDER BY timestamp") fun observeDay(day: Long): Flow<List<Meal>>
    @Query("SELECT * FROM meal_items WHERE mealId IN (SELECT id FROM meals WHERE epochDay = :day)") fun observeDayItems(day: Long): Flow<List<MealItem>>
    @Query("SELECT COUNT(*) FROM meals WHERE id IN (SELECT mealId FROM meal_items)") fun observeLoggedCount(): Flow<Int>
    @Query("SELECT * FROM meals WHERE id = :id") suspend fun meal(id: Long): Meal?
    /** Meals with at least one food, logged between [from] and [to] (epoch ms), e.g. during the free trial. */
    @Query("SELECT COUNT(*) FROM meals WHERE timestamp BETWEEN :from AND :to AND id IN (SELECT mealId FROM meal_items)") suspend fun countLoggedBetween(from: Long, to: Long): Int
    @Query("SELECT * FROM meal_items WHERE mealId = :mealId") suspend fun items(mealId: Long): List<MealItem>
    @Query("SELECT * FROM meals WHERE epochDay = :day AND mealType = :type AND customName = :custom LIMIT 1") suspend fun find(day: Long, type: String, custom: String): Meal?
    @Insert suspend fun insertMeal(m: Meal): Long
    @Update suspend fun updateMeal(m: Meal)
    @Delete suspend fun deleteMeal(m: Meal)
    @Insert suspend fun insertItems(items: List<MealItem>)
    @Update suspend fun updateItem(i: MealItem)
    @Delete suspend fun deleteItem(i: MealItem)
    @Query("DELETE FROM meals WHERE id = :mealId AND NOT EXISTS (SELECT 1 FROM meal_items WHERE mealId = :mealId)") suspend fun deleteIfEmpty(mealId: Long)

    @Query("""SELECT COALESCE(SUM(kcal),0) kcal, COALESCE(SUM(protein),0) protein, COALESCE(SUM(carbs),0) carbs,
              COALESCE(SUM(fat),0) fat, COALESCE(SUM(fibre),0) fibre FROM meal_items
              WHERE mealId IN (SELECT id FROM meals WHERE epochDay = :day)""")
    fun observeDayTotals(day: Long): Flow<DailyNutrition>

    @Query("""SELECT m.epochDay epochDay, COALESCE(SUM(i.kcal),0) kcal, COALESCE(SUM(i.protein),0) protein, COALESCE(SUM(i.carbs),0) carbs,
              COALESCE(SUM(i.fat),0) fat, COALESCE(SUM(i.fibre),0) fibre, COUNT(DISTINCT m.id) meals
              FROM meals m JOIN meal_items i ON i.mealId = m.id
              WHERE m.epochDay BETWEEN :from AND :to GROUP BY m.epochDay ORDER BY m.epochDay""")
    suspend fun dailyTotals(from: Long, to: Long): List<DayNutrition>

    @Query("SELECT * FROM meals WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, timestamp") suspend fun mealsInRange(from: Long, to: Long): List<Meal>
    @Query("SELECT * FROM meal_items WHERE mealId IN (SELECT id FROM meals WHERE epochDay BETWEEN :from AND :to)") suspend fun itemsInRange(from: Long, to: Long): List<MealItem>
}

data class RecipeWithIngredients(val recipe: Recipe, val ingredients: List<RecipeIngredient>)

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes ORDER BY isFavourite DESC, name") fun observeAll(): Flow<List<Recipe>>
    @Query("SELECT * FROM recipes WHERE id = :id") suspend fun get(id: Long): Recipe?
    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :id") suspend fun ingredients(id: Long): List<RecipeIngredient>
    @Insert suspend fun insert(r: Recipe): Long
    @Update suspend fun update(r: Recipe)
    @Delete suspend fun delete(r: Recipe)
    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :id") suspend fun clearIngredients(id: Long)
    @Insert suspend fun insertIngredients(list: List<RecipeIngredient>)
    @Transaction suspend fun save(r: Recipe, ingredients: List<RecipeIngredient>): Long {
        val id = if (r.id == 0L) insert(r) else { update(r); r.id }
        clearIngredients(id)
        insertIngredients(ingredients.map { it.copy(id = 0, recipeId = id) })
        return id
    }
}

@Dao
interface SavedMealDao {
    @Query("SELECT * FROM saved_meals ORDER BY name") fun observeAll(): Flow<List<SavedMeal>>
    @Query("SELECT * FROM saved_meal_items WHERE savedMealId = :id") suspend fun items(id: Long): List<SavedMealItem>
    @Query("SELECT * FROM saved_meal_items") fun observeAllItems(): Flow<List<SavedMealItem>>
    @Insert suspend fun insertMeal(m: SavedMeal): Long
    @Update suspend fun updateMeal(m: SavedMeal)
    @Delete suspend fun deleteMeal(m: SavedMeal)
    @Insert suspend fun insertItems(items: List<SavedMealItem>)
    @Transaction suspend fun save(m: SavedMeal, items: List<SavedMealItem>): Long {
        val id = insertMeal(m)
        insertItems(items.map { it.copy(id = 0, savedMealId = id) })
        return id
    }
}

@Dao
interface GroceryDao {
    @Query("SELECT * FROM grocery_items ORDER BY checked ASC, category ASC, name ASC") fun observeAll(): Flow<List<GroceryItem>>
    @Query("SELECT * FROM grocery_items") suspend fun all(): List<GroceryItem>
    @Insert suspend fun insertAll(items: List<GroceryItem>)
    @Insert suspend fun insert(item: GroceryItem): Long
    @Update suspend fun update(item: GroceryItem)
    @Delete suspend fun delete(item: GroceryItem)
    @Query("DELETE FROM grocery_items WHERE checked = 1") suspend fun clearChecked()
    @Query("DELETE FROM grocery_items") suspend fun clearAll()
}
