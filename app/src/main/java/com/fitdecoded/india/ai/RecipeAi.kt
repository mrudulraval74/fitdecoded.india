package com.fitdecoded.india.ai

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMore
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.data.seed.RecipeLibrary
import com.fitdecoded.india.domain.DietType
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * AI recipe generator rules. The AI may only use foods from the user's food database that fit their diet;
 * whatever it returns is checked again here, so a vegan never gets dairy, egg or meat, and a vegetarian
 * never gets egg or meat, even if the AI makes a mistake. Pure Kotlin (unit tested).
 */
object RecipeAi {
    data class Generated(
        val name: String, val meal: String, val minutes: Int, val items: List<Pair<FoodItem, Double>>,
        val steps: List<String>, val tip: String, val diet: RecipeLibrary.Diet,
    ) {
        fun total(f: (FoodItem) -> Double) = items.sumOf { (food, g) -> f(food) * g / 100 }
    }

    /** Foods the AI may use for this diet. Only single ingredients and simple dishes, no junk food. */
    fun allowedFoods(foods: List<FoodItem>, diet: DietType): List<FoodItem> = foods.filter { f ->
        when (diet) {
            DietType.VEGAN -> f.isVegan
            DietType.VEGETARIAN -> f.isVegetarian && !f.containsEgg
            DietType.EGGETARIAN -> f.isVegetarian || f.containsEgg
            DietType.NON_VEGETARIAN, DietType.CUSTOM -> true
        }
    }.distinctBy { it.name.lowercase() }

    /** The server refuses requests over 60,000 characters; the health context and rules need part of that. */
    private const val MAX_LIST_CHARS = 45_000

    private val everyday by lazy {
        // FoodSeedExtra also contains the large FoodSeedMore batch, which holds the rarer foods.
        (FoodSeed.foods + FoodSeedAdded.foods + (FoodSeedExtra.foods - FoodSeedMore.foods.toSet()) + FoodSeedRegional.foods).map { it.name.lowercase() }.toSet()
    }

    /**
     * The part of [allowed] that fits in one request: the user's own and favourite foods, then foods named in the
     * request, then everyday foods, then as many of the rarer ones as there is room for.
     */
    fun offered(allowed: List<FoodItem>, request: String): List<FoodItem> {
        // Three letters so "dal" and "egg" count; a plural also finds the singular ("eggs" finds "Boiled egg").
        val words = wordsOf(request).filter { it.length >= 3 && it !in FILLER }.map { if (it.length > 3) it.removeSuffix("s") else it }
        var room = MAX_LIST_CHARS
        return allowed.sortedBy { f ->
            val name = f.name.lowercase()
            when {
                f.isCustom || f.isFavourite -> 0
                wordsOf(name).any { w -> words.any { w.startsWith(it) } } -> 1
                name in everyday -> 2
                else -> 3
            }
        }.takeWhile { room -= line(it).length + 1; room >= 0 }
    }

    /** Request words that aren't foods but start or match words in food names. */
    private val FILLER = setOf("and", "the", "for", "with", "without", "under", "high", "low", "protein", "calorie", "calories", "quick", "min", "post", "workout", "indian", "healthy")

    private fun wordsOf(s: String) = s.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }

    private fun line(f: FoodItem) = "${f.name} | ${f.kcalPer100.toInt()} | ${"%.1f".format(f.proteinPer100)}"

    fun system(diet: DietType) =
        "You are an Indian sports dietitian and home cook creating ONE healthy recipe for a fitness app. " +
            "Use ONLY ingredient names copied exactly from the ALLOWED FOODS list, with realistic grams for ONE serving (salt, spices, herbs, lemon and water may be mentioned in the steps without listing them). " +
            "The user's diet is ${diet.label}: every ingredient must fit it. Prefer simple Indian home cooking, high protein, minimal oil, and match the user's request. " +
            "Return ONLY JSON: {\"name\":string,\"meal\":\"Breakfast|Lunch|Dinner|Snack|Drink\",\"minutes\":int,\"ingredients\":[{\"food\":string,\"grams\":number}],\"steps\":[string],\"tip\":string}. " +
            "Use 2-8 ingredients and 3-7 short steps."

    fun prompt(request: String, meal: String?, allowed: List<FoodItem>) = buildString {
        appendLine("REQUEST: ${request.ifBlank { "a healthy high-protein Indian recipe" }.take(300)}")
        if (meal != null) appendLine("MEAL: $meal")
        appendLine("ALLOWED FOODS (name | kcal per 100 g | protein per 100 g):")
        allowed.forEach { appendLine(line(it)) }
    }

    /** Parses and checks the AI answer. Returns null if it isn't a usable recipe for [diet]. */
    fun parse(raw: String, allowed: List<FoodItem>, diet: DietType, meal: String?): Generated? = runCatching {
        val o = lenientJson.parseToJsonElement(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).jsonObject
        val byName = allowed.associateBy { it.name.trim().lowercase() }
        val items = o["ingredients"]!!.jsonArray.mapNotNull { el ->
            val i = el.jsonObject
            val f = byName[i["food"]?.jsonPrimitive?.content?.trim()?.lowercase()] ?: return@mapNotNull null
            val g = i["grams"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            f to g.coerceIn(1.0, 600.0)
        }.distinctBy { it.first.id to it.first.name }.take(10)
        if (items.isEmpty()) return@runCatching null
        val d = RecipeLibrary.dietOf(items.map { (f, _) -> Triple(f.isVegetarian, f.isVegan, f.containsEgg) })
        if (!RecipeLibrary.fits(d, diet)) return@runCatching null
        val steps = o["steps"]!!.jsonArray.map { it.jsonPrimitive.content.trim() }.filter { it.isNotEmpty() }.take(10)
        if (steps.isEmpty()) return@runCatching null
        val m = o["meal"]?.jsonPrimitive?.content?.let { s -> RecipeLibrary.MEALS.firstOrNull { it.equals(s, true) } } ?: meal ?: "Lunch"
        Generated(
            name = o["name"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "My recipe" }.take(60),
            meal = m, minutes = (o["minutes"]?.jsonPrimitive?.intOrNull ?: 20).coerceIn(1, 240),
            items = items, steps = steps, tip = o["tip"]?.jsonPrimitive?.content?.trim().orEmpty().take(200), diet = d,
        )
    }.getOrNull()
}
