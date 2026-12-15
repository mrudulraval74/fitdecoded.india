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

    /**
     * Templates for [type] whose foods all exist and fit the diet. [swaps] replaces a food by name first (for example
     * white rice with brown rice for blood sugar, see [HealthScreening]); the original is kept if the swap isn't found.
     */
    fun options(type: MealType, foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean, swaps: Map<String, String> = emptyMap()): List<List<PlanItem>> =
        TEMPLATES[type].orEmpty().mapNotNull { t ->
            val items = t.map { (name, g) ->
                val food = swaps[name]?.let { foods[it.lowercase()] } ?: foods[name.lowercase()]
                food?.takeIf(fits)?.let { PlanItem(it, g) } ?: return@mapNotNull null
            }
            items
        }

    /** Scales a template so it lands near [budgetKcal] (portions 0.6×–1.8×, rounded to 5 g). */
    fun scale(items: List<PlanItem>, budgetKcal: Double): List<PlanItem> {
        val k = items.sumOf { it.kcal }
        if (k <= 0) return items
        val f = (budgetKcal / k).coerceIn(0.6, 1.8)
        return items.map { it.copy(grams = ((it.grams * f) / 5).roundToInt().coerceAtLeast(1) * 5.0) }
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

    /** [seed] rotates through options so "Shuffle" gives a different day. Meals with no fitting template are skipped. */
    fun plan(foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean, targetKcal: Int, seed: Int, targetProteinG: Int? = null, swaps: Map<String, String> = emptyMap()): List<PlanMeal> {
        val meals = SPLIT.mapNotNull { (type, share) ->
            val opts = options(type, foods, fits, swaps)
            if (opts.isEmpty()) null
            else PlanMeal(type, scale(opts[Math.floorMod(seed * 7 + type.ordinal * 3, opts.size)], targetKcal * share))
        }.toMutableList()

        // If protein falls short of 85% of target, suggest adding a diet-safe high-protein booster to Evening snack or Dinner.
        if (targetProteinG != null && meals.sumOf { it.protein } < targetProteinG * 0.85) {
            val boosters = listOf(
                "Whey protein (generic)" to 30.0,
                "Plant protein powder (pea)" to 30.0,
                "Egg white (boiled)" to 100.0,
                "Hung curd" to 120.0,
                "Tofu (firm)" to 100.0,
                "Roasted chana" to 40.0,
            )
            val pick = boosters.firstNotNullOfOrNull { (name, g) -> foods[name.lowercase()]?.takeIf(fits)?.let { PlanItem(it, g) } }
            if (pick != null) {
                val idx = meals.indexOfFirst { it.type == MealType.EVENING_SNACK }.takeIf { it >= 0 } ?: meals.lastIndex
                if (idx >= 0 && meals[idx].items.none { it.food.id == pick.food.id }) {
                    meals[idx] = meals[idx].copy(items = meals[idx].items + pick)
                }
            }
        }
        return meals
    }

    /** 7-day plan using consecutive seeds. */
    fun planWeek(foods: Map<String, FoodItem>, fits: (FoodItem) -> Boolean, targetKcal: Int, startSeed: Int, targetProteinG: Int? = null, swaps: Map<String, String> = emptyMap()): List<List<PlanMeal>> =
        (0..6).map { offset -> plan(foods, fits, targetKcal, startSeed + offset, targetProteinG, swaps) }

    data class GroceryEntry(val name: String, val grams: Double)

    /** Aggregates all ingredients across one or more planned days into a combined shopping list. */
    fun groceryList(days: List<List<PlanMeal>>): List<GroceryEntry> =
        days.flatten().flatMap { it.items }
            .groupBy { it.food.name }
            .map { (name, list) -> GroceryEntry(name, list.sumOf { it.grams }) }
            .sortedBy { it.name }
}
