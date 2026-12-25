package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * The user's 7-day meal plan. The app never makes one by itself: the AI writes it when the user asks
 * (see [com.fitdecoded.india.ai.MealPlanAi]). This sizes portions, saves the plan and reads it back.
 */
object MealPlanner {
    data class PlanItem(val food: FoodItem, val grams: Double) {
        val kcal get() = food.kcalPer100 * grams / 100
        val protein get() = food.proteinPer100 * grams / 100
        val carbs get() = food.carbsPer100 * grams / 100
        val fat get() = food.fatPer100 * grams / 100
    }
    data class PlanMeal(val type: MealType, val items: List<PlanItem>) {
        val kcal get() = items.sumOf { it.kcal }
        val protein get() = items.sumOf { it.protein }
    }

    @Serializable data class SavedItem(val food: String, val grams: Double)
    @Serializable data class SavedMeal(val type: String, val items: List<SavedItem>)

    /** What is kept on the phone: food names and grams, so nutrition always comes from the food database. */
    @Serializable
    data class SavedPlan(val createdDay: Long, val request: String = "", val days: List<List<SavedMeal>>) {
        fun encode(): String = json.encodeToString(serializer(), this)

        /** The plan day (0-based) for [today]; day 1 is the day the plan was made and the week repeats. */
        fun dayIndex(today: Long): Int = Math.floorMod(today - createdDay, days.size.toLong()).toInt()

        companion object {
            fun of(days: List<List<PlanMeal>>, today: Long, request: String = "") = SavedPlan(today, request,
                days.map { d -> d.map { m -> SavedMeal(m.type.name, m.items.map { SavedItem(it.food.name, it.grams) }) } })

            fun decode(raw: String?): SavedPlan? =
                raw?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }?.takeIf { it.days.isNotEmpty() }
        }
    }

    /** One day of a saved plan with its foods looked up; [removed] names foods that are gone or no longer fit the user. */
    data class PlanDay(val meals: List<PlanMeal>, val removed: List<String>)

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Looks up a saved day in the food database ([foods] by lowercase name). [fits] is checked again every time, so a
     * plan made before the user added an allergy or condition never shows a food they should avoid.
     */
    fun resolve(day: List<SavedMeal>, foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean): PlanDay {
        val removed = mutableListOf<String>()
        // One card per meal type, each food once (repeats add up), at most MAX_MEAL_ITEMS foods in a meal.
        val meals = day.groupBy { MealType.of(it.type) }.mapNotNull { (type, same) ->
            val items = same.flatMap { it.items }.mapNotNull { i ->
                val food = foods[i.food.lowercase()]?.takeIf(fits)
                if (food == null) { removed += i.food; null } else PlanItem(food, i.grams)
            }.groupBy { it.food.name.lowercase() }
                .map { (_, g) -> PlanItem(g.first().food, g.sumOf { it.grams }) }
                .take(MAX_MEAL_ITEMS)
            if (items.isEmpty()) null else PlanMeal(type, items)
        }
        return PlanDay(meals, removed.distinct())
    }

    /** The most foods one planned meal shows. */
    const val MAX_MEAL_ITEMS = 8

    /** Adjusts a day's portions to land near [targetKcal] (0.6×–1.6×, rounded to 5 g). The foods stay the same. */
    fun fitToTarget(meals: List<PlanMeal>, targetKcal: Int): List<PlanMeal> {
        val kcal = meals.sumOf { it.kcal }
        if (kcal <= 0) return meals
        val f = (targetKcal / kcal).coerceIn(0.6, 1.6)
        return meals.map { m -> m.copy(items = m.items.map { it.copy(grams = (it.grams * f / 5).roundToInt().coerceAtLeast(1) * 5.0) }) }
    }

    /** Checks allergies, intolerances and avoided foods against food name (comma-separated terms). */
    fun fitsPreferences(f: FoodItem, allergies: String = "", intolerances: String = "", foodsToAvoid: String = ""): Boolean {
        val avoid = listOf(allergies, intolerances, foodsToAvoid).joinToString(",")
            .split(',').map { it.trim().lowercase() }.filter { it.length >= 2 }
        if (avoid.isEmpty()) return true
        val n = f.name.lowercase()
        return avoid.none { term ->
            when (term) {
                "dairy", "lactose", "milk" -> "milk" in n || "paneer" in n || "curd" in n || "dahi" in n || "cheese" in n || "butter" in n || "ghee" in n || "lassi" in n || "chaas" in n || "whey" in n || "yoghurt" in n
                "gluten", "wheat" -> "roti" in n || "paratha" in n || "bread" in n || "naan" in n || "upma" in n || "dalia" in n || "thepla" in n || "puri" in n || "wheat" in n
                "nuts", "peanuts" -> "almond" in n || "walnut" in n || "cashew" in n || "peanut" in n
                "soy", "soya" -> "soy" in n || "tofu" in n
                else -> term in n
            }
        }
    }

    data class GroceryEntry(val name: String, val grams: Double)

    /** Aggregates all ingredients across one or more planned days into a combined shopping list. */
    fun groceryList(days: List<List<PlanMeal>>): List<GroceryEntry> =
        days.flatten().flatMap { it.items }
            .groupBy { it.food.name }
            .map { (name, list) -> GroceryEntry(name, list.sumOf { it.grams }) }
            .sortedBy { it.name }
}
