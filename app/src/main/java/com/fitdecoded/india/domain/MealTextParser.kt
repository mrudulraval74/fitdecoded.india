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
        "suji" to "rava", "sooji" to "rava", "semolina" to "rava",
        "batata" to "potato", "aloo" to "potato",
        "doodhi" to "bottle gourd", "lauki" to "bottle gourd", "ghiya" to "bottle gourd",
        "taak" to "chaas", "mattha" to "chaas", "buttermilk" to "chaas",
        "ragi" to "nachni", "nachni" to "ragi",
        "gobhi" to "cauliflower", "gobi" to "cauliflower",
        "chhole" to "chole", "pesarattu" to "moong", "bhakri" to "jowar",
        "avalakki" to "poha", "murgh" to "chicken", "jhinga" to "prawns", "prawn" to "prawns",
        "besan" to "gram flour", "til" to "sesame", "methi" to "fenugreek",
        "palak" to "spinach", "bhindi" to "okra", "matar" to "peas", "jeera" to "cumin",
        "bhat" to "rice", "bhaat" to "rice", "rotli" to "roti", "rotlis" to "roti",
        "kurmura" to "mamra", "murmure" to "murmura", "mudhi" to "mamra",
    )

    private val REGIONAL_SEARCH_ALIASES = mapOf(
        "suji" to listOf("rava", "semolina"), "sooji" to listOf("rava", "semolina"),
        "rava" to listOf("suji", "semolina", "upma"),
        "batata" to listOf("aloo", "potato"), "aloo" to listOf("potato", "batata"),
        "doodhi" to listOf("lauki", "bottle gourd"), "lauki" to listOf("bottle gourd", "doodhi"),
        "ghiya" to listOf("bottle gourd", "lauki"),
        "taak" to listOf("chaas", "buttermilk"), "mattha" to listOf("chaas", "buttermilk"),
        "buttermilk" to listOf("chaas", "taak"),
        "ragi" to listOf("nachni", "finger millet"), "nachni" to listOf("ragi", "finger millet"),
        "gobhi" to listOf("gobi", "cauliflower"), "gobi" to listOf("gobhi", "cauliflower"),
        "chhole" to listOf("chole", "chickpea"), "chole" to listOf("chickpea", "chana"),
        "pesarattu" to listOf("moong", "dosa"), "bhakri" to listOf("jowar", "bajra"),
        "avalakki" to listOf("poha", "flattened rice"),
        "murgh" to listOf("chicken"), "jhinga" to listOf("prawn", "shrimp"),
        "dahi" to listOf("curd", "yogurt"), "curd" to listOf("dahi", "yogurt"),
        "chawal" to listOf("rice"), "anda" to listOf("egg"), "doodh" to listOf("milk"),
        "badam" to listOf("almond"), "akhrot" to listOf("walnut"), "moongfali" to listOf("peanut"),
        "besan" to listOf("chickpea flour", "gram flour"), "palak" to listOf("spinach"),
        "bhindi" to listOf("okra", "lady finger"), "matar" to listOf("peas"),
        // Gujarati / regional spellings of the same dish
        "bhajiya" to listOf("bhajia", "pakoda", "pakora"), "bhajia" to listOf("bhajiya", "pakoda", "pakora"),
        "bhajji" to listOf("bhajiya", "pakoda"), "pakoda" to listOf("pakora", "bhajiya"), "pakora" to listOf("pakoda", "bhajiya"),
        "pakode" to listOf("pakoda", "pakora"), "ganthiya" to listOf("gathiya"), "gathia" to listOf("gathiya"), "ganthia" to listOf("gathiya"),
        "bataka" to listOf("batata", "potato", "aloo"), "bateta" to listOf("bataka", "potato", "aloo"),
        "ringan" to listOf("baingan", "brinjal"), "baingan" to listOf("ringan", "brinjal"),
        "shaak" to listOf("sabzi", "nu shaak"), "sabzi" to listOf("shaak"), "rotli" to listOf("roti", "chapati"),
        "bhaat" to listOf("rice"), "muthia" to listOf("muthiya"), "muthiya" to listOf("muthia"),
        "khichu" to listOf("papdi no lot"), "dhokra" to listOf("dhokla"), "khakra" to listOf("khakhra"),
        "peda" to listOf("penda"), "penda" to listOf("peda"), "ladoo" to listOf("laddu", "ladu"), "laddu" to listOf("ladoo"),
        "barfi" to listOf("burfi"), "burfi" to listOf("barfi"), "chivda" to listOf("chevdo", "chiwda"), "chevdo" to listOf("chivda"),
        "chakri" to listOf("chakli", "murukku"), "murukku" to listOf("chakli"), "gughra" to listOf("ghughra"), "gujiya" to listOf("ghughra"),
        "patra" to listOf("patrode", "alu vadi"), "vada" to listOf("vadas", "wada"), "wada" to listOf("vada"),
    )

    // Compiled once: the search functions below run for every food on every search.
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val NON_LETTERS = Regex("[^a-z]+")
    private val SPACES = Regex("\\s+")

    /**
     * Typo-tolerant match for search ("jalebo" finds "Jalebi", "dhoklaa" finds "Dhokla"). Every query word of
     * 3+ letters must be within a small edit distance of the start of some word in [name].
     */
    fun fuzzyMatches(query: String, name: String): Boolean {
        val q = query.lowercase().split(NON_WORD).filter { it.length >= 3 }
        if (q.isEmpty()) return false
        val words = name.lowercase().split(NON_WORD).filter { it.isNotEmpty() }
        return q.all { t ->
            val allowed = if (t.length <= 4) 1 else 2
            words.any { w -> w.startsWith(t) || editDistance(t, w.take(t.length + 1)) <= allowed || editDistance(t, w) <= allowed }
        }
    }

    /** Optimal string alignment distance (Levenshtein + adjacent swaps). */
    fun editDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /**
     * Spellings people type for the same thing (Gujarati / Hindi / English). Any word in a group
     * also finds foods named with another word of that group: "mag nu sak" finds "Mag nu shaak",
     * "tuver tameta sabji" finds "Tuver tameta nu shaak".
     */
    private val SPELLING_GROUPS = listOf(
        listOf("sabzi", "sabji", "subzi", "shaak", "shak", "sak", "saak", "bhaji"),
        listOf("mag", "moong", "mung", "green gram"),
        listOf("tuver", "tuvar", "toor", "arhar", "pigeon"),
        listOf("tameta", "tamatar", "tomato"),
        listOf("bhat", "rice", "chawal", "chaval", "bhaat"),
        listOf("dal", "daal", "dhal"),
        listOf("khichdi", "khichadi", "khichri", "khichdee"),
        listOf("rotli", "roti", "chapati", "phulka", "chapatti"),
        listOf("rotlo", "rotla", "bajra"),
        listOf("kobi", "cabbage", "patta gobhi"),
        listOf("flower", "cauliflower", "gobi", "gobhi"),
        listOf("ringan", "ringna", "baingan", "brinjal", "eggplant"),
        listOf("bhinda", "bhindi", "okra"),
        listOf("dudhi", "lauki", "bottle gourd"),
        listOf("turiya", "turai", "ridge gourd"),
        listOf("karela", "bitter gourd"),
        listOf("tindora", "tendli", "ivy gourd"),
        listOf("gavar", "guar", "cluster beans"),
        listOf("fansi", "french beans", "beans"),
        listOf("vatana", "matar", "peas"),
        listOf("batata", "bateta", "aloo", "alu", "potato"),
        listOf("kanda", "pyaz", "pyaaz", "onion"),
        listOf("fangavela", "sprouts", "sprout", "sprouted", "fangaveli"),
        listOf("chana", "chhole", "chole", "chickpea"),
        listOf("chora", "lobia", "chawli"),
        listOf("papad", "papadum", "papar", "papadam"),
        listOf("fryums", "fryms", "fryum", "fryams"),
        listOf("kachumber", "kachumbar", "salad"),
        listOf("chaas", "chhas", "buttermilk", "taak"),
        listOf("athanu", "achar", "achaar", "pickle"),
        listOf("murgh", "chicken"),
        listOf("gosht", "mutton"),
        listOf("machli", "macchi", "fish"),
        listOf("anda", "egg", "eggs", "ande"),
        listOf("kheema", "keema", "qeema"),
        listOf("gathiya", "ganthiya", "gantiya", "gathia", "ganthia", "gathiyaa"),
        listOf("bhajiya", "bhajia", "bhajiyu", "bhajiye", "pakoda", "pakora", "pakode", "pakore", "bajji"),
        listOf("gota", "gote", "bhajiya"),
        listOf("fafda", "fafada", "phafda"),
        listOf("khaman", "dhokla"),
        listOf("muthia", "muthiya", "muthiyu"),
        listOf("thepla", "theplu", "thepala"),
        listOf("khakhra", "khakra", "khakhara"),
        listOf("chevdo", "chevda", "chivda", "chiwda"),
        listOf("namkeen", "farsan", "nasta", "mixture"),
        listOf("kachori", "kachodi", "kachauri"),
        listOf("samosa", "samosu", "samose"),
        listOf("vada", "vado", "wada", "vadu"),
        listOf("puri", "poori", "puri"),
        listOf("paratha", "parotha", "parantha", "parota"),
        listOf("biryani", "biriyani", "biryaani"),
        listOf("paneer", "panir"),
        listOf("dahi", "curd", "yogurt", "yoghurt"),
        listOf("ladoo", "laddu", "ladu", "ladva"),
        listOf("halwa", "halvo", "shiro", "sheera"),
        listOf("chakri", "chakli"),
        listOf("sev", "shev"),
        listOf("mamra", "murmura", "kurmura", "murmure", "mudhi", "puffed rice"),
        listOf("idli", "idly"),
        listOf("upma", "uppuma"),
        listOf("handvo", "handwa"),
        listOf("patra", "patarveliya", "alu vadi", "aluvadi"),
    )
    private val SPELLING_ALIASES: Map<String, List<String>> = buildMap {
        SPELLING_GROUPS.forEach { g -> g.forEach { w -> put(w, (get(w).orEmpty() + g.filter { it != w }).distinct()) } }
    }
    private val FILLER_WORDS = setOf("nu", "ni", "no", "na", "ne", "ka", "ki", "ke", "di", "da", "the", "and", "with", "of", "&", "+")

    /**
     * True when a food name matches what the user typed: the whole query (or a regional variant of it) appears
     * in the name, or every word does, allowing other spellings ("sabji" = "shaak") and one typo per word
     * ("rixce" = "rice", "fryms" = "fryums").
     */
    fun matchesSearch(name: String, rawQuery: String, expanded: List<String> = expandSearchQueries(rawQuery)): Boolean {
        val n = name.lowercase()
        if (expanded.any { n.contains(it) }) return true
        val tokens = rawQuery.trim().lowercase().split(SPACES).filter { it.isNotBlank() && it !in FILLER_WORDS }
        if (tokens.isEmpty()) return false
        val words = n.split(NON_LETTERS).filter { it.isNotBlank() }
        return tokens.all { t -> tokenMatches(t, n, words) }
    }

    private fun tokenMatches(t: String, name: String, words: List<String>): Boolean {
        val options = listOf(t) + SPELLING_ALIASES[t].orEmpty() + REGIONAL_SEARCH_ALIASES[t].orEmpty() + listOfNotNull(SYNONYMS[t])
        if (options.any { o -> if (o.length <= 3) words.any { it == o || it.startsWith(o) } else name.contains(o) }) return true
        // One typo (missing, extra, wrong or swapped letter) for words of 4+ letters, also through spelling aliases.
        if (t.length < 4) return false
        val fuzzyTargets = words.filter { it.length >= 4 }
        return fuzzyTargets.any { w -> editDistanceAtMostOne(t, w) } ||
            SPELLING_ALIASES.entries.any { (k, v) -> k.length >= 4 && editDistanceAtMostOne(t, k) && (listOf(k) + v).any { name.contains(it) } }
    }

    /** Optimal-string-alignment distance <= 1 (insert, delete, substitute or swap two neighbours). */
    internal fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length; val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        if (la == lb) {
            val diff = a.indices.filter { a[it] != b[it] }
            return diff.size == 1 || (diff.size == 2 && diff[1] == diff[0] + 1 && a[diff[0]] == b[diff[1]] && a[diff[1]] == b[diff[0]])
        }
        val (s, l) = if (la < lb) a to b else b to a
        var i = 0
        while (i < s.length && s[i] == l[i]) i++
        return s.substring(i) == l.substring(i + 1)
    }

    /** Expands a user query with Indian regional equivalents for unified offline food search. */
    fun expandSearchQueries(rawQuery: String): List<String> {
        val q = rawQuery.trim().lowercase()
        if (q.isBlank()) return emptyList()
        val variants = linkedSetOf(q)
        val tokens = q.split(SPACES).filter { it.isNotBlank() }
        tokens.forEach { t ->
            REGIONAL_SEARCH_ALIASES[t]?.forEach { alias ->
                variants += alias
                variants += q.replace(t, alias)
            }
            SYNONYMS[t]?.let { syn ->
                variants += syn
                variants += q.replace(t, syn)
            }
        }
        return variants.toList()
    }

    /** Exact grams when a household container/measure word is used without matching the food's default serving unit. */
    private val HOUSEHOLD_UNIT_GRAMS = mapOf(
        "tsp" to 5.0,
        "tbsp" to 15.0,
        "cup" to 180.0, "cups" to 180.0,
        "katori" to 150.0, "katoris" to 150.0,
        "bowl" to 200.0, "bowls" to 200.0,
        "glass" to 250.0, "glasses" to 250.0,
        "plate" to 250.0, "plates" to 250.0,
        "scoop" to 30.0, "scoops" to 30.0,
        "handful" to 30.0,
    )

    private val WEIGHT_UNITS = setOf("g", "gm", "gms", "gram", "grams", "ml", "kg", "l")
    private val HOUSEHOLD_UNITS = setOf(
        "katori", "katoris", "bowl", "bowls", "cup", "cups", "glass", "glasses",
        "roti", "rotis", "chapati", "chapatis", "phulka", "phulkas",
        "paratha", "parathas", "idli", "idlis", "dosa", "dosas",
        "slice", "slices", "piece", "pieces", "pc", "pcs",
        "scoop", "scoops", "tbsp", "tsp", "plate", "plates", "serving", "servings", "bar", "pack",
        "vatki", "vati", "wati", "vadki",
    )
    private fun isHandful(word: String) = LooseFoods.measureOf(word) == "handful"

    fun parse(input: String, foods: List<FoodItem>): Result {
        if (input.isBlank() || foods.isEmpty()) return Result(emptyList(), emptyList())
        val phrases = IndianScriptWords.toLatin(input)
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
        var explicitHouseholdUnit: String? = null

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
                u in HOUSEHOLD_UNITS || isHandful(u) -> {
                    explicitHouseholdUnit = u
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
                if ((unitWord in HOUSEHOLD_UNITS || isHandful(unitWord)) && unitWord !in setOf("roti", "rotis", "paratha", "idli", "dosa")) {
                    explicitHouseholdUnit = unitWord
                    rest = rest.removePrefix(unitWord).trim()
                }
            }
            // "handful of mamra", "mutthi chana": no number means one.
            if (qty == null && isHandful(firstWord)) {
                qty = 1.0
                explicitHouseholdUnit = firstWord
                rest = rest.removePrefix(firstWord).trim()
            }
        }
        val measure = explicitHouseholdUnit?.let { LooseFoods.measureOf(it) }
        if (measure == "handful") rest = rest.removePrefix("bhar ").trim()

        // Remove common filler words.
        val cleanQuery = rest.removePrefix("of ").trim().ifBlank { phrase.lowercase().trim() }
        // Nobody eats a handful of curry: "1 handful chana" means the dry roasted one.
        val food = bestMatch(if (measure == "handful" && cleanQuery == "chana") "roasted chana" else cleanQuery, foods, preferLoose = measure == "handful") ?: return null

        val count = (qty ?: 1.0).coerceIn(0.1, 2000.0)
        val grams: Double
        val label: String
        val qtyStr = if (count % 1.0 == 0.0) count.toInt().toString() else String.format(java.util.Locale.US, "%.1f", count)
        val unitBase = explicitHouseholdUnit?.trimEnd('s')
        // Loose foods (mamra, sev, nuts) by volume; everything else by the usual weight of that measure.
        val hhGrams = measure?.let { LooseFoods.grams(food.name, it) }
            ?: explicitHouseholdUnit?.let { HOUSEHOLD_UNIT_GRAMS[it] ?: HOUSEHOLD_UNIT_GRAMS[measure] }
        if (isGramOrMl) {
            grams = (count * unitScale).coerceIn(1.0, 3000.0)
            label = "${grams.roundToInt()} g"
        } else if (hhGrams != null && unitBase != null && !food.servingName.lowercase().contains(measure ?: unitBase)) {
            grams = (count * hhGrams).coerceIn(1.0, 3000.0)
            label = "$qtyStr $explicitHouseholdUnit (${grams.roundToInt()} g)"
        } else {
            grams = (count * food.servingGrams).coerceIn(1.0, 3000.0)
            label = "$qtyStr × ${food.servingName}"
        }
        return ParsedItem(food, grams, label, phrase)
    }

    /** Classifies nutrition source text into clear 3-tier verification labels. */
    fun nutritionTier(source: String): String = when {
        isEstimatedSource(source) -> "Estimated"
        source.contains("User", true) -> "Custom"
        else -> "Verified"
    }

    fun isEstimatedSource(source: String): Boolean =
        listOf("estimate", "approx", "community", "check label", "quick add", "ai ").any { source.contains(it, ignoreCase = true) }

    private fun bestMatch(query: String, foods: List<FoodItem>, preferLoose: Boolean = false): FoodItem? {
        val rawTokens = query.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
            .map { SYNONYMS[it] ?: it }
        if (rawTokens.isEmpty()) return null
        val normalizedQ = rawTokens.joinToString(" ")

        return foods.mapNotNull { f ->
            val fn = f.name.lowercase()
            var score = 0
            if (fn == normalizedQ) score += 100
            // "mamra" is "Mamra (plain puffed rice)", not "Mamra ladoo".
            else if (fn.substringBefore(" (") == normalizedQ) score += 30
            if (fn.startsWith(normalizedQ)) score += 60
            if (normalizedQ in fn) score += 40
            val tokenHits = rawTokens.count { t -> t in fn }
            if (tokenHits == 0) return@mapNotNull null
            score += tokenHits * 25
            // Prefer shorter exact-feeling names over long compound dishes when token hits tie.
            score -= (fn.length / 8)
            if (f.lastUsedAt != null) score += 3
            if (f.isFavourite) score += 4
            if (preferLoose && LooseFoods.of(f.name) != null) score += 70
            f to score
        }.maxByOrNull { it.second }?.first
    }
}
