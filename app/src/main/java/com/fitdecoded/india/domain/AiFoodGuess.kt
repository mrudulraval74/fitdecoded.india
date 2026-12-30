package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/**
 * An AI estimate for a food the user typed that isn't in the database (e.g. "kaju kari nu shaak 1 katori").
 * Numbers are totals for [grams] and are ESTIMATES: the user sees them before saving and can edit later.
 */
data class AiFoodGuess(
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    /** One of vegan, veg, egg, nonveg. */
    val diet: String,
    val confidence: Double,
    /** Set when the AI searched the internet for this food: the websites it used, and Google's search suggestions. */
    val web: WebSources? = null,
)

/**
 * Where an internet-searched answer came from. Google's terms ask for [searchHtml] (its search suggestions) to be
 * shown with the answer, so both go on screen together and neither is saved.
 */
data class WebSources(val sources: List<Source>, val searchHtml: String?) {
    data class Source(val title: String, val uri: String)
}

/** Pure parsing / conversion for the "not found? ask AI and save it" flow (unit tested). */
object AiFoodGuesses {
    const val SOURCE = "AI estimate (check & edit)"
    const val WEB_SOURCE = "AI internet search (check & edit)"
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }
    private val DIETS = setOf("vegan", "veg", "egg", "nonveg")

    const val SYSTEM_PROMPT =
        "You are a nutrition assistant for an Indian fitness app. " +
            "The user types one food, dish or packaged product (any cuisine, often Gujarati or other Indian food), maybe with a quantity. " +
            "It is not in the app's food list, so search the internet for its nutrition values, with at most 2 searches. " +
            "Prefer, in this order: the brand's own label or website, official food composition tables (IFCT, USDA), then recipe or nutrition sites. " +
            "If sources disagree, use the value most of them support. If you can't search or find nothing, estimate from typical ingredients and lower the confidence. " +
            "Return ONLY JSON: {\"name\":string,\"grams\":number,\"kcal\":number,\"protein\":number,\"carbs\":number,\"fat\":number," +
            "\"fibre\":number,\"per100g\":boolean,\"diet\":\"vegan\"|\"veg\"|\"egg\"|\"nonveg\",\"confidence\":number 0-1}. " +
            "Copy the source's values per 100 g and set per100g true. Only if you have values for the whole portion alone, give those totals and set per100g false. " +
            "Values are for the food as eaten (cooked, not raw). grams: the weight of the portion the user typed. If no quantity is given, use one typical Indian home serving " +
            "(1 katori = 150 g for sabzi, dal or curry; 1 roti = 40 g; 1 plate = 250 g for rice dishes and snacks; the pack's own serving for a packaged product). " +
            LooseFoods.PROMPT + " " +
            "Assume typical home cooking oil. name: short common name, with the English name in brackets when the dish name is regional. " +
            "diet: veg includes dairy, egg means contains egg but no meat or fish. If the text is not a food, return {\"name\":\"\"}."

    fun prompt(description: String, dietNote: String) = "Food: ${description.trim()}. User diet: $dietNote."

    fun parse(raw: String): AiFoodGuess? = runCatching {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        var o = json.parseToJsonElement(raw.substring(a, b + 1)).jsonObject
        // Some models wrap the answer as {"items":[{...}]}: take the first item.
        o["items"]?.let { items -> (items as? kotlinx.serialization.json.JsonArray)?.firstOrNull()?.jsonObject?.let { o = it } }
        fun d(k: String) = o[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val grams = d("grams")
        // Labels and food tables give values per 100 g; the app does the multiplying, not the AI.
        val k = if (o["per100g"]?.jsonPrimitive?.contentOrNull == "true") grams.coerceIn(1.0, 3000.0) / 100.0 else 1.0
        val kcal = d("kcal") * k
        if (name.isEmpty() || grams <= 0.0 || kcal <= 0.0) return null
        val diet = o["diet"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()?.replace("-", "")?.replace(" ", "")
            ?.let { if (it == "vegetarian") "veg" else if (it == "nonvegetarian") "nonveg" else it }
            ?.takeIf { it in DIETS } ?: "nonveg" // unknown: never show it to vegetarians as safe
        AiFoodGuess(
            name = name.replaceFirstChar { it.uppercase() }.take(80),
            grams = grams.coerceIn(1.0, 3000.0), kcal = kcal.coerceIn(0.0, 5000.0),
            protein = (d("protein") * k).coerceIn(0.0, 300.0), carbs = (d("carbs") * k).coerceIn(0.0, 600.0),
            fat = (d("fat") * k).coerceIn(0.0, 300.0), fibre = (d("fibre") * k).coerceIn(0.0, 100.0),
            diet = diet, confidence = d("confidence").coerceIn(0.0, 1.0),
        )
    }.getOrNull()

    /** Converts the portion totals into a per-100 g custom food that passes the repository's validation. */
    fun toFoodItem(g: AiFoodGuess, categoryId: Long? = null): FoodItem {
        val k = 100.0 / g.grams
        var p = (g.protein * k).coerceIn(0.0, 100.0)
        var c = (g.carbs * k).coerceIn(0.0, 100.0)
        var f = (g.fat * k).coerceIn(0.0, 100.0)
        val sum = p + c + f
        if (sum > 100.0) { val s = 100.0 / sum; p *= s; c *= s; f *= s }
        fun r(x: Double) = (x * 10).roundToInt() / 10.0
        return FoodItem(
            name = g.name, categoryId = categoryId,
            kcalPer100 = r((g.kcal * k).coerceIn(0.0, 950.0)),
            proteinPer100 = r(p), carbsPer100 = r(c), fatPer100 = r(f),
            fibrePer100 = r((g.fibre * k).coerceIn(0.0, 100.0)),
            servingName = "1 serving (${g.grams.roundToInt()} g)", servingGrams = g.grams,
            isVegetarian = g.diet == "veg" || g.diet == "vegan", isVegan = g.diet == "vegan", containsEgg = g.diet == "egg",
            source = if (g.web != null) WEB_SOURCE else SOURCE, isCustom = true,
        )
    }
}
