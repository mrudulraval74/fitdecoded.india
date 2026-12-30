package com.fitdecoded.india.domain

/**
 * Weights for loose dry foods: mamra, chana, sev, chevdo, nuts, popcorn... (pure Kotlin, unit tested).
 *
 * A bowl of these weighs far less than a bowl of dal, and very differently from each other: 1 katori (150 ml) is about
 * 12 g of mamra, 45 g of sev or 90 g of peanuts. So amounts given as a measure (handful, katori, cup), and photo
 * portions, are worked out as volume × how heavy that food is per ml, not from one fixed weight per katori.
 *
 * Nuts, raisins, seeds, popcorn and corn flakes use USDA cup weights ÷ 237 ml. The Indian snacks have no official cup
 * weight; theirs are estimates in line with the serving sizes in the food database.
 */
object LooseFoods {
    /** [gPerMl]: grams per ml when loosely filled. [pieceG]: weight of one piece, for foods people count. */
    data class Loose(val gPerMl: Double, val pieceG: Double? = null)

    /** First match wins, so mixes and light versions come before the plain ingredient ("sev mamra" before "sev"). */
    private val TABLE: List<Pair<Regex, Loose>> = listOf(
        w("popcorn") to Loose(0.035),
        w("makhana|fox ?nuts?|lotus seeds?") to Loose(0.065),
        w("(sev|vaghareli|vagharela|masala|bhadang|spicy).*(mamra|murmura|kurmura|puffed rice)|(mamra|murmura|kurmura).*(sev|chivda|chevdo|namkeen)|bhadang") to Loose(0.13),
        w("mamra|murmura|murmure|kurmura|puffed (rice|jowar|bajra)") to Loose(0.08),
        w("corn ?flakes?") to Loose(0.12),
        w("dry bhel|sukh[ai] bhel") to Loose(0.15),
        w("chevdo|chevda|chivda|chiwda") to Loose(0.22),
        w("gathiya|ganthiya|gathia|ganthia") to Loose(0.25),
        w("(chana|moong|mung|masoor) dal namkeen|masala chana dal|(fried|salted) (moong|chana) dal") to Loose(0.60),
        w("namkeen|mixture|farsan|bombay mix") to Loose(0.35),
        w("trail mix") to Loose(0.60),
        w("chana jor|jor garam") to Loose(0.30),
        w("(roasted|bhuna|sekela|shekela|bhujia|futana|phutana).*(chana|chickpeas?|gram)|(chana|chickpeas?).*(roasted|phutana|futana)") to Loose(0.50),
        w("sev|bhujia|shev") to Loose(0.30),
        w("peanuts?|moongfali|sing|shing|groundnuts?") to Loose(0.62),
        w("almonds?|badam") to Loose(0.60, 1.2),
        w("cashews?|kaju") to Loose(0.58, 1.5),
        w("pistachios?|pista") to Loose(0.52, 0.8),
        w("walnuts?|akhrot") to Loose(0.42),
        w("raisins?|kishmish|draksh") to Loose(0.61, 0.5),
        w("(sunflower|pumpkin) seeds?") to Loose(0.57),
        w("(kala|kabuli|kali)? ?chana \\(?dry\\)?|dry (chana|chickpeas?)") to Loose(0.84),
    )

    /** Cooked, wet, sweet or ground foods that only share a word with a loose one ("sev tameta nu shaak", "peanut butter"). */
    private val NOT_LOOSE = w(
        "shaak|sabzi|sabji|sak|curry|kari|gravy|masala gravy|usal|kheer|halwa|ladoo|laddu|ladu|chikki|pak|katli|barfi|burfi|butter|milk|oil|" +
            "chutney|raita|salad|chaat|puri|poori|khamani|khamni|khaman|tameta|dungri|rotla|bhakhri|paratha|roti|soup|smoothie|shake|" +
            "boiled|cooked|sprouts?|sprouted|raw banana|cakes?|chicken|paneer|bread|biscuits?|cookies?|bars?|laddoo|flour|atta|besan|" +
            "khichdi|pulao|biryani|with|oats|ice ?cream|kulfi|shrikhand|curd|dahi|yogurt|lassi|muesli|granola|sauce|dressing|tea|coffee|juice|kahwa|dabeli|samosa|kachori|dal tadka|chai|jalebi|kadhi|ghugni|athanu|pickle|powder|plate|platter|" +
            "chocolate|sweet corn|karela|bhaji|kaju masala|\\(dry potato\\)|ghari|shell|lapsi|upma|chaas|fresh|green|lila",
    )

    private fun w(words: String) = Regex("(?<![\\p{L}])(?:$words)(?![\\p{L}])")

    fun of(name: String): Loose? {
        val n = name.lowercase()
        if (NOT_LOOSE.containsMatchIn(n)) return null
        return TABLE.firstOrNull { it.first.containsMatchIn(n) }?.second
    }

    /** Household measures in ml. A handful is one hand, about 30 g (1 oz) of nuts. */
    val MEASURE_ML = linkedMapOf("handful" to 50.0, "katori" to 150.0, "bowl" to 200.0, "cup" to 240.0,
        "tbsp" to 15.0, "tsp" to 5.0, "plate" to 250.0, "glass" to 250.0)

    private val HANDFUL_WORDS = setOf("handful", "handfuls", "mutthi", "muthi", "muthhi", "mutthibhar", "muthibhar", "fistful", "fistfuls")

    /** The [MEASURE_ML] key for a typed unit ("katoris", "mutthi", "vatki"), or null. */
    fun measureOf(unit: String): String? = when (val u = unit.lowercase()) {
        in HANDFUL_WORDS -> "handful"
        "vatki", "vati", "wati", "vadki", "katoris" -> "katori"
        in MEASURE_ML -> u
        else -> u.removeSuffix("s").takeIf { it in MEASURE_ML }
    }

    /** Grams of one [measure] of [name], or null when it isn't a loose food. */
    fun grams(name: String, measure: String): Double? {
        val l = of(name) ?: return null
        val ml = MEASURE_ML[measure] ?: return null
        return round(l.gPerMl * ml)
    }

    /**
     * Quick amounts offered when picking a portion of a loose food: label to grams. Empty for every other food.
     * A measure the food's own [serving] already uses is left out, so "1 handful (30 g)" isn't shown next to another handful.
     */
    fun quickAmounts(name: String, serving: String = ""): List<Pair<String, Double>> =
        if (of(name) == null) emptyList()
        else listOf("handful" to "Handful", "katori" to "Katori", "cup" to "Cup").filter { !serving.contains(it.first, ignoreCase = true) }.map { (k, label) -> label to grams(name, k)!! }

    /**
     * The weight of a loose food seen in a photo, from what the AI can see: the pieces it counted, or the space the pile
     * takes. Null when the food isn't loose or nothing usable was given, and then the AI's own weight stays.
     */
    fun fromPhoto(name: String, volumeMl: Double, count: Double): Double? {
        val l = of(name) ?: return null
        if (l.pieceG != null && count in 1.0..60.0) return round(count * l.pieceG)
        if (volumeMl in 5.0..2000.0) return round(volumeMl * l.gPerMl)
        return null
    }

    private fun round(g: Double) = if (g < 10) kotlin.math.round(g * 2) / 2 else kotlin.math.round(g)

    /** The same weights for the AI, so its own estimates agree with the app's. */
    const val PROMPT = "Loose dry foods weigh very differently for the same space. Grams per 100 ml, loosely filled: " +
        "mamra/murmura (puffed rice) 8, sev mamra 13, popcorn 4, makhana 7, chevdo/chivda 22, gathiya 25, sev/bhujia 30, " +
        "namkeen mixture 35, roasted chana 50, peanuts 62, almonds 60, cashews 58. Work out the space first (1 handful = 50 ml, " +
        "1 katori = 150 ml, 1 cup = 240 ml), then the weight. So 1 katori of mamra is about 12 g, not 150 g."
}
