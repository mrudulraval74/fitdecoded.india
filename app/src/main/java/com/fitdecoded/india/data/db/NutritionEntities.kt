package com.fitdecoded.india.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "food_categories", indices = [Index(value = ["name"], unique = true)])
data class FoodCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

/**
 * A food with nutrition per 100 g (or per 100 ml). [servingName]/[servingGrams] give a common household unit.
 * [source] states where the numbers came from so estimates are never shown as verified facts.
 */
@Entity(
    tableName = "food_items",
    foreignKeys = [ForeignKey(FoodCategory::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("categoryId"), Index("name"), Index(value = ["barcode"], unique = true)],
)
data class FoodItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long?,
    val kcalPer100: Double,
    val proteinPer100: Double,
    val carbsPer100: Double,
    val fatPer100: Double,
    val fibrePer100: Double,
    val servingName: String = "100 g",
    val servingGrams: Double = 100.0,
    val isVegetarian: Boolean = true,
    val isVegan: Boolean = false,
    val containsEgg: Boolean = false,
    val barcode: String? = null,
    val source: String,               // e.g. "IFCT 2017 (approx.)", "USDA FDC", "Open Food Facts", "User", "AI estimate"
    val isCustom: Boolean = false,
    val isFavourite: Boolean = false,
    val lastUsedAt: Long? = null,
    // Optional key micronutrients per 100 g / 100 ml (null = not recorded; missing is never shown as zero).
    val sodiumMg: Double? = null,
    val sugarG: Double? = null,
    val satFatG: Double? = null,
    val calciumMg: Double? = null,
    val ironMg: Double? = null,
    val vitB12Mcg: Double? = null,
    val vitDIu: Double? = null,
    // v6: extra detail per 100 g / 100 ml, filled from the bundled food library (null = not recorded).
    val brand: String? = null,
    val potassiumMg: Double? = null,
    val cholesterolMg: Double? = null,
    val vitCMg: Double? = null,
    val vitAMcg: Double? = null,
    val zincMg: Double? = null,
    val magnesiumMg: Double? = null,
    val folateMcg: Double? = null,
    val phosphorusMg: Double? = null,
)

@Entity(tableName = "meals", indices = [Index("epochDay")])
data class Meal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val mealType: String,             // breakfast | morning_snack | lunch | evening_snack | dinner | custom
    val customName: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val photoPath: String? = null,
    val isAiEstimated: Boolean = false,
    val notes: String = "",
)

/** Nutrition values are copied (snapshotted) so editing a food later never rewrites history. */
@Entity(
    tableName = "meal_items",
    foreignKeys = [
        ForeignKey(Meal::class, ["id"], ["mealId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FoodItem::class, ["id"], ["foodId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("mealId"), Index("foodId")],
)
data class MealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val foodId: Long?,
    val name: String,
    val grams: Double,
    val servingLabel: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    val isEstimate: Boolean = false,
    val sodiumMg: Double? = null,
    val sugarG: Double? = null,
    val satFatG: Double? = null,
    val calciumMg: Double? = null,
    val ironMg: Double? = null,
    val vitB12Mcg: Double? = null,
    val vitDIu: Double? = null,
)

@Entity(tableName = "recipes")
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val servings: Double,
    val instructions: String = "",
    val isFavourite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "recipe_ingredients",
    foreignKeys = [
        ForeignKey(Recipe::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FoodItem::class, ["id"], ["foodId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("recipeId"), Index("foodId")],
)
data class RecipeIngredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val foodId: Long?,
    val name: String,
    val grams: Double,
    val kcalPer100: Double,
    val proteinPer100: Double,
    val carbsPer100: Double,
    val fatPer100: Double,
    val fibrePer100: Double,
)

/** A saved multi-food meal combo (e.g. "My usual breakfast") for one-tap logging. */
@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mealType: String = "BREAKFAST",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "saved_meal_items",
    foreignKeys = [
        ForeignKey(SavedMeal::class, ["id"], ["savedMealId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FoodItem::class, ["id"], ["foodId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("savedMealId"), Index("foodId")],
)
data class SavedMealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val savedMealId: Long,
    val foodId: Long?,
    val name: String,
    val grams: Double,
    val servingLabel: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    val sodiumMg: Double? = null,
    val sugarG: Double? = null,
    val satFatG: Double? = null,
    val calciumMg: Double? = null,
    val ironMg: Double? = null,
    val vitB12Mcg: Double? = null,
    val vitDIu: Double? = null,
)

/** Interactive grocery item generated from meal plans, recipes, or added manually. */
@Entity(tableName = "grocery_items", indices = [Index("checked")])
data class GroceryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val grams: Double,
    val category: String = "Groceries",
    val checked: Boolean = false,
    val source: String = "manual",
)
