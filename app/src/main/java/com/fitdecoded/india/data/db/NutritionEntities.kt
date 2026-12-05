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
