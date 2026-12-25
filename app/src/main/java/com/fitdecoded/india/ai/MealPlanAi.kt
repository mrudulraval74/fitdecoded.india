package com.fitdecoded.india.ai

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMeals
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.domain.MealType
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * AI meal plan rules. The app never makes a meal plan by itself: the AI writes all 7 days when the user asks.
 * It may only use foods from [candidates], and its answer is checked again here, so a food that doesn't fit the
 * user's diet, allergies or health conditions can't get in. Pure Kotlin (unit tested).
 */
object MealPlanAi {
    const val DAYS = 7
    private val MEALS = MealType.entries.filter { it != MealType.CUSTOM }
    private val MAIN_MEALS = setOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER)

    private val everyday by lazy {
        (FoodSeed.foods + FoodSeedAdded.foods + FoodSeedExtra.foods + FoodSeedMeals.foods + FoodSeedRegional.foods).map { it.name.lowercase() }.toSet()
    }

    /**
     * The foods offered to the AI: what the user cooks or likes (own and favourite foods) first, then everyday home
     * foods. The long list of rarer foods is left out, because the server refuses very long requests.
     */
    fun candidates(foods: Collection<FoodItem>, fits: (FoodItem) -> Boolean, max: Int = 650): List<FoodItem> =
        foods.filter { it.kcalPer100 > 0 && (it.isCustom || it.isFavourite || it.name.lowercase() in everyday) && fits(it) }
            .sortedByDescending { it.isCustom || it.isFavourite }
            .distinctBy { it.name.trim().lowercase() }.take(max)

    fun system(diet: DietType) =
        "You are an Indian sports dietitian writing a 7-day meal plan for a fitness app. " +
            "Use ONLY food names copied exactly from the ALLOWED FOODS list, with realistic grams for one person. " +
            "The user's diet is ${diet.label}: every food must fit it. Plan ordinary Indian home meals that go together, vary them across the week, " +
            "keep each day close to the calorie and protein targets, and follow the user's request and meal preferences. " +
            "Return ONLY compact JSON without spaces or line breaks: {\"days\":[{\"BREAKFAST\":[[\"food name\",grams]],\"MORNING_SNACK\":[],\"LUNCH\":[],\"EVENING_SNACK\":[],\"DINNER\":[]}]}. " +
            "Give exactly 7 days, 2-4 foods in each main meal and 1-2 in each snack."

    fun prompt(request: String, kcal: Int, proteinG: Int?, notes: List<String>, allowed: List<FoodItem>) = buildString {
        appendLine("TARGET PER DAY: $kcal kcal" + (proteinG?.let { ", $it g protein" } ?: ""))
        if (request.isNotBlank()) appendLine("REQUEST: ${request.trim().take(300)}")
        if (notes.isNotEmpty()) appendLine("HEALTH NOTES: ${notes.joinToString(" ")}")
        appendLine("ALLOWED FOODS (name | kcal per 100 g | protein per 100 g):")
        allowed.forEach { appendLine("${it.name} | ${it.kcalPer100.toInt()} | ${it.proteinPer100.toInt()}") }
    }

    /** Reads and checks the AI's answer. Returns null unless it has 7 days, each with breakfast, lunch and dinner. */
    fun parse(raw: String, allowed: List<FoodItem>, targetKcal: Int, today: Long, request: String = ""): MealPlanner.SavedPlan? = runCatching {
        val byName = allowed.associateBy { it.name.trim().lowercase() }
        val root = lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject
        val days = root["days"]!!.jsonArray.take(DAYS).map { el ->
            val d = el.jsonObject
            val meals = MEALS.mapNotNull { type ->
                val items = d[type.name]?.jsonArray.orEmpty().mapNotNull { i ->
                    val pair = i.jsonArray
                    val food = byName[pair[0].jsonPrimitive.contentOrNull?.trim()?.lowercase()] ?: return@mapNotNull null
                    val grams = pair[1].jsonPrimitive.doubleOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
                    MealPlanner.PlanItem(food, grams.coerceIn(5.0, 500.0))
                }.distinctBy { it.food.name.lowercase() }.take(6)
                if (items.isEmpty()) null else MealPlanner.PlanMeal(type, items)
            }
            if (!meals.map { it.type }.containsAll(MAIN_MEALS)) return@runCatching null
            MealPlanner.fitToTarget(meals, targetKcal)
        }
        if (days.size != DAYS) null else MealPlanner.SavedPlan.of(days, today, request.trim().take(300))
    }.getOrNull()
}
