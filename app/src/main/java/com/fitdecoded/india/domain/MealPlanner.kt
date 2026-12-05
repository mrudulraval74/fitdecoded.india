package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import kotlin.math.roundToInt

/**
 * Builds a one-day Indian meal plan from the food database, sized to the user's calorie target and
 * filtered by diet (a template is only offered if every food in it fits the diet).
 * Templates are ordinary home meals; portions are scaled per meal and rounded to 5 g.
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

    /** Share of the day's calories per meal. */
    val SPLIT = linkedMapOf(MealType.BREAKFAST to 0.25, MealType.MORNING_SNACK to 0.10, MealType.LUNCH to 0.30, MealType.EVENING_SNACK to 0.10, MealType.DINNER to 0.25)

    private val ROTI = "Roti / Chapati (plain, whole wheat)"
    private val RICE = "Rice, white (cooked)"
    private val SALAD = "Green salad (cucumber, tomato, onion)"
    private val CURD = "Curd / dahi (toned milk)"

    val TEMPLATES: Map<MealType, List<List<Pair<String, Double>>>> = mapOf(
        MealType.BREAKFAST to listOf(
            listOf("Poha (cooked, with vegetables)" to 200.0, CURD to 100.0),
            listOf("Besan chilla" to 140.0, CURD to 100.0),
            listOf("Idli" to 160.0, "Sambar" to 150.0),
            listOf("Oats porridge (with toned milk)" to 250.0, "Banana" to 100.0, "Almonds" to 10.0),
            listOf("Moong dal chilla" to 140.0, "Hung curd" to 80.0),
            listOf("Paneer paratha" to 110.0, CURD to 100.0),
            listOf("Upma (rava, cooked)" to 200.0, "Milk, toned (3% fat)" to 200.0),
            listOf("Omelette (2 eggs, with oil)" to 110.0, "Bread, whole wheat" to 60.0),
            listOf("Tofu bhurji" to 150.0, "Bread, whole wheat" to 60.0),
            listOf("Poha (cooked, with vegetables)" to 200.0, "Peanuts (raw)" to 15.0),
        ),
        MealType.MORNING_SNACK to listOf(
            listOf("Apple" to 150.0, "Almonds" to 15.0),
            listOf("Roasted chana" to 30.0, "Buttermilk / chaas (plain)" to 250.0),
            listOf("Greek yoghurt (plain, non-fat)" to 150.0, "Banana" to 100.0),
            listOf("Makhana / fox nuts (roasted)" to 25.0, "Orange" to 150.0),
            listOf("Papaya" to 200.0, "Walnuts" to 10.0),
        ),
        MealType.LUNCH to listOf(
            listOf(ROTI to 80.0, "Dal tadka (homemade)" to 150.0, "Mixed vegetable sabzi" to 150.0, CURD to 100.0),
            listOf("Rajma curry" to 200.0, RICE to 150.0, SALAD to 100.0),
            listOf("Chole (chickpea curry)" to 200.0, ROTI to 80.0, SALAD to 100.0),
            listOf("Palak paneer" to 150.0, ROTI to 80.0, RICE to 100.0),
            listOf("Kadhi (Gujarati / Punjabi)" to 150.0, RICE to 150.0, "Bhindi masala" to 100.0),
            listOf("Soya chunk curry" to 200.0, ROTI to 80.0, SALAD to 100.0),
            listOf("Chicken curry (home-style)" to 200.0, RICE to 150.0, SALAD to 100.0),
            listOf("Sambar" to 200.0, RICE to 150.0, "Cabbage sabzi" to 100.0, CURD to 100.0),
        ),
        MealType.EVENING_SNACK to listOf(
            listOf("Protein shake (1 scoop whey + 250 ml toned milk)" to 280.0),
            listOf("Sprouts chaat" to 150.0),
            listOf("Masala chai (milk, 2 tsp sugar)" to 150.0, "Roasted chana" to 30.0),
            listOf("Dhokla (khaman)" to 100.0),
            listOf("Banana" to 100.0, "Peanut butter" to 15.0),
        ),
        MealType.DINNER to listOf(
            listOf(ROTI to 80.0, "Matar paneer" to 150.0, "Moong dal (yellow, cooked)" to 150.0),
            listOf("Masala khichdi (with vegetables)" to 250.0, CURD to 100.0),
            listOf(ROTI to 80.0, "Paneer bhurji (homemade)" to 150.0, SALAD to 100.0),
            listOf(ROTI to 80.0, "Tofu bhurji" to 150.0, "Lauki chana dal" to 150.0),
            listOf(ROTI to 80.0, "Egg curry (2 eggs)" to 200.0, SALAD to 100.0),
            listOf("Chicken breast (cooked)" to 150.0, "Rice, brown (cooked)" to 150.0, "Green beans" to 100.0),
            listOf(ROTI to 80.0, "Fish curry" to 200.0, SALAD to 100.0),
            listOf(ROTI to 80.0, "Toor dal / arhar (cooked)" to 150.0, "Aloo gobi" to 150.0),
        ),
    )

    /** Templates for [type] whose foods all exist and fit the diet. */
    fun options(type: MealType, foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean): List<List<PlanItem>> =
        TEMPLATES[type].orEmpty().mapNotNull { t ->
            val items = t.map { (name, g) -> foods[name.lowercase()]?.takeIf(fits)?.let { PlanItem(it, g) } ?: return@mapNotNull null }
            items
        }

    /** Scales a template so it lands near [budgetKcal] (portions 0.6×–1.8×, rounded to 5 g). */
    fun scale(items: List<PlanItem>, budgetKcal: Double): List<PlanItem> {
        val k = items.sumOf { it.kcal }
        if (k <= 0) return items
        val f = (budgetKcal / k).coerceIn(0.6, 1.8)
        return items.map { it.copy(grams = ((it.grams * f) / 5).roundToInt().coerceAtLeast(1) * 5.0) }
    }

    /** [seed] rotates through options so "Shuffle" gives a different day. Meals with no fitting template are skipped. */
    fun plan(foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean, targetKcal: Int, seed: Int): List<PlanMeal> =
        SPLIT.mapNotNull { (type, share) ->
            val opts = options(type, foods, fits)
            if (opts.isEmpty()) null
            else PlanMeal(type, scale(opts[Math.floorMod(seed * 7 + type.ordinal * 3, opts.size)], targetKcal * share))
        }
}
