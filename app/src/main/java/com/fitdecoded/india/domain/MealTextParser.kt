package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import kotlin.math.roundToInt

/**
 * Offline natural-language & voice meal parser (pure Kotlin, unit tested).
 *
 * Examples:
 *  - "2 roti, 1 katori dal tadka, 100g paneer, 1 glass chaas"
 *  - "3 boiled eggs and 2 slices whole wheat bread"
 *  - "1 scoop whey protein + 250 ml milk"
 */
object MealTextParser {
    data class ParsedItem(
        val food: FoodItem,
        val grams: Double,
        val servingLabel: String,
        val rawPhrase: String,
    )

    data class Result(
        val matched: List<ParsedItem>,
        val unmatched: List<String>,
    )

    private val WORD_NUMBERS = mapOf(
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "ek" to 1.0,
        "two" to 2.0, "do" to 2.0, "three" to 3.0, "teen" to 3.0,
        "four" to 4.0, "char" to 4.0, "five" to 5.0, "six" to 6.0,
        "half" to 0.5, "aadha" to 0.5, "quarter" to 0.25,
    )

    private val SYNONYMS = mapOf(
        "phulka" to "roti", "chapati" to "roti", "chapatis" to "roti", "rotis" to "roti",
        "dahi" to "curd", "chawal" to "rice", "anda" to "egg", "andaa" to "egg", "eggs" to "egg",
        "doodh" to "milk", "chai" to "masala chai", "kela" to "banana", "bananas" to "banana",
        "seb" to "apple", "apples" to "apple", "badam" to "almonds", "akhrot" to "walnuts",
        "moongfali" to "peanuts", "parathas" to "paratha", "idlis" to "idli", "dosas" to "dosa",
        "samosas" to "samosa", "puris" to "puri", "breads" to "bread", "slices" to "bread",
        "chillas" to "chilla", "oats" to "oats", "almonds" to "almonds", "curds" to "curd",
    )

    private val WEIGHT_UNITS = setOf("g", "gm", "gms", "gram", "grams", "ml", "kg", "l")
    private val HOUSEHOLD_UNITS = setOf(
        "katori", "katoris", "bowl", "bowls", "cup", "cups", "glass", "glasses",
        "roti", "rotis", "chapati", "chapatis", "phulka", "phulkas",
        "paratha", "parathas", "idli", "idlis", "dosa", "dosas",
        "slice", "slices", "piece", "pieces", "pc", "pcs",
        "scoop", "scoops", "tbsp", "tsp", "plate", "plates", "serving", "servings", "bar", "pack",
    )

    fun parse(input: String, foods: List<FoodItem>): Result {
        if (input.isBlank() || foods.isEmpty()) return Result(emptyList(), emptyList())
        val phrases = input
            .replace("+", ",")
            .replace(" & ", ",")
            .replace(Regex("\\band\\b", RegexOption.IGNORE_CASE), ",")
            .replace(Regex("\\bwith\\b", RegexOption.IGNORE_CASE), ",")
            .split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val matched = mutableListOf<ParsedItem>()
        val unmatched = mutableListOf<String>()

        for (phrase in phrases) {
            val item = parsePhrase(phrase, foods)
            if (item != null) matched += item else unmatched += phrase
        }
        return Result(matched, unmatched)
    }

    private fun parsePhrase(phrase: String, foods: List<FoodItem>): ParsedItem? {
        var rest = phrase.lowercase().trim()
        var qty: Double? = null
        var isGramOrMl = false
        var unitScale = 1.0

        // 1) Leading numeric quantity e.g. "2", "1.5", "100g", "250 ml", "½"
        rest = rest.replace("½", "0.5").replace("¼", "0.25")
        val numMatch = Regex("^(\\d+(?:\\.\\d+)?)\\s*([a-z]+)?\\b(.*)$").find(rest)
        if (numMatch != null) {
            qty = numMatch.groupValues[1].toDoubleOrNull()
            val u = numMatch.groupValues[2]
            val after = numMatch.groupValues[3].trim()
            when {
                u in WEIGHT_UNITS -> {
                    isGramOrMl = true
                    unitScale = if (u == "kg" || u == "l") 1000.0 else 1.0
                    rest = after
                }
                u in HOUSEHOLD_UNITS -> {
                    // Keep food-like unit words (roti, idli, dosa, paratha) in search query too if needed!
                    rest = if (u in setOf("roti", "rotis", "chapati", "chapatis", "phulka", "phulkas", "paratha", "parathas", "idli", "idlis", "dosa", "dosas")) {
                        "$u $after".trim()
                    } else after
                }
                u.isNotBlank() -> rest = "$u $after".trim()
            }
        } else {
            val firstWord = rest.substringBefore(' ')
            WORD_NUMBERS[firstWord]?.let { wv ->
                qty = wv
                rest = rest.removePrefix(firstWord).trim()
                val unitWord = rest.substringBefore(' ')
                if (unitWord in HOUSEHOLD_UNITS && unitWord !in setOf("roti", "rotis", "paratha", "idli", "dosa")) {
                    rest = rest.removePrefix(unitWord).trim()
                }
            }
        }

        // Remove common filler words.
        val cleanQuery = rest.removePrefix("of ").trim().ifBlank { phrase.lowercase().trim() }
        val food = bestMatch(cleanQuery, foods) ?: return null

        val count = (qty ?: 1.0).coerceIn(0.1, 2000.0)
        val grams: Double
        val label: String
        if (isGramOrMl) {
            grams = (count * unitScale).coerceIn(1.0, 3000.0)
            label = "${grams.roundToInt()} g"
        } else {
            grams = (count * food.servingGrams).coerceIn(1.0, 3000.0)
            val qtyStr = if (count % 1.0 == 0.0) count.toInt().toString() else String.format(java.util.Locale.US, "%.1f", count)
            label = "$qtyStr × ${food.servingName}"
        }
        return ParsedItem(food, grams, label, phrase)
    }

    private fun bestMatch(query: String, foods: List<FoodItem>): FoodItem? {
        val rawTokens = query.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
            .map { SYNONYMS[it] ?: it }
        if (rawTokens.isEmpty()) return null
        val normalizedQ = rawTokens.joinToString(" ")

        return foods.mapNotNull { f ->
            val fn = f.name.lowercase()
            var score = 0
            if (fn == normalizedQ) score += 100
            if (fn.startsWith(normalizedQ)) score += 60
            if (normalizedQ in fn) score += 40
            val tokenHits = rawTokens.count { t -> t in fn }
            if (tokenHits == 0) return@mapNotNull null
            score += tokenHits * 25
            // Prefer shorter exact-feeling names over long compound dishes when token hits tie.
            score -= (fn.length / 8)
            if (f.lastUsedAt != null) score += 3
            if (f.isFavourite) score += 4
            f to score
        }.maxByOrNull { it.second }?.first
    }
}
