package com.fitdecoded.india.ai

/** One line of text found in a photo, with its box in pixels. */
data class LabelLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
}

/**
 * Works out a supplement's name, brand, type and servings from the text on its label, without AI (pure Kotlin, unit
 * tested). It only returns what is printed: anything it can't find stays empty for the user to fill in.
 */
object SupplementLabelParser {
    /** Product type by the words on the label. A gainer lists whey and creatine as ingredients, so gainers come first. */
    private val TYPES = listOf(
        "mass_gainer" to Regex("""\b(?:mass|weight|muscle|anabolic|lean)?\s*gainer\b""", RegexOption.IGNORE_CASE),
        "creatine" to Regex("""\bcreatine(?:\s+monohydrate)?\b""", RegexOption.IGNORE_CASE),
        "whey" to Regex("""\b(?:whey(?:\s+protein)?(?:\s+isolate|\s+concentrate)?|protein\s+powder|isolate)\b""", RegexOption.IGNORE_CASE),
        "electrolytes" to Regex("""\b(?:electrolytes?|hydration|oral\s+rehydration\s+salts?)\b""", RegexOption.IGNORE_CASE),
        "vitamins" to Regex("""\b(?:multi\s?-?vitamins?|vitamin\s+[a-k]\d{0,2}|biotin|folic\s+acid|zinc|magnesium|calcium)\b""", RegexOption.IGNORE_CASE),
        "other" to Regex("""\b(?:fish\s+oil|omega[\s-]*3|bcaa|eaa|glutamine|pre[\s-]?workout|citrulline|beta[\s-]alanine|collagen|ashwagandha|l-?carnitine|caffeine)\b""", RegexOption.IGNORE_CASE),
    )

    /** Brands sold in India, as printed (compared without spaces or marks) and as shown in the app. */
    private val BRANDS = listOf(
        "Wellcore", "MuscleBlaze", "Optimum Nutrition", "MyProtein", "MuscleTech", "Dymatize", "AS-IT-IS", "Nakpro", "GNC",
        "HK Vitals", "Avvatar", "BigMuscles", "Mora Supplement", "Labrada", "Ultimate Nutrition", "Isopure", "BSN", "Fast&Up",
        "Bolt Nutrition", "Nutrabay", "The Whole Truth", "Atom", "Beast Life", "Carbamide Forte", "TrueBasics", "Himalayan Organics",
        "Healthkart", "Scitron", "One Science", "Kevin Levrone", "Proburst", "Oziva", "Plix", "Boldfit", "Doctor's Choice", "Steadfast",
    )

    private val POWDERS = setOf("mass_gainer", "creatine", "whey", "electrolytes")

    /** Null when no known kind of supplement is named on the label. */
    fun parse(lines: List<LabelLine>): ScannedSupplement? {
        val clean = lines.map { it.copy(text = it.text.replace(Regex("[*®™|]"), " ").replace(Regex("\\s+"), " ").trim()) }.filter { it.text.isNotBlank() }
        if (clean.isEmpty()) return null
        val text = clean.joinToString("\n") { it.text }

        // A type counts most where it is printed biggest: "whey" in a gainer's ingredient list is small print.
        val hits = TYPES.mapNotNull { (type, words) ->
            clean.filter { words.containsMatchIn(it.text) }.maxByOrNull { it.height }?.let { Triple(type, words, it) }
        }
        val tallest = hits.maxOfOrNull { it.third.height } ?: return null
        val (type, words, title) = hits.first { it.third.height >= tallest * 0.6 }

        val name = productName(clean, title, words)
        val pack = Regex("""\b(\d{1,3})\s*(?:servings?|serves)\b""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        // "Serving size: 2 capsules" and "60 capsules" can both be printed; the pack is the larger one.
        val pills = Regex("""\b(\d{1,3})\s*(?:veg(?:etarian)?\s+)?(capsules?|tablets?|soft\s?gels?|sachets?)\b""", RegexOption.IGNORE_CASE)
            .findAll(text).maxByOrNull { it.groupValues[1].toInt() }
        val size = Regex("""serving\s*size\D{0,12}(\d{1,3}(?:\.\d{1,2})?)\s*(g|gm|ml|scoops?|capsules?|tablets?|sachets?)\b""", RegexOption.IGNORE_CASE).find(text)

        val unit = size?.groupValues?.get(2)?.let(::unitName) ?: pills?.groupValues?.get(2)?.let(::unitName) ?: if (type in POWDERS) "scoop" else "serving"
        val servingSize = size?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 }
        // The pack's size in the serving's own unit, as the purchase page counts it: 83 servings of 3 g are 249 g.
        val packQuantity = when {
            pack != null && pack > 0 -> pack * (servingSize ?: 1.0)
            pills != null && unit == unitName(pills.groupValues[2]) && pills.groupValues[1].toDouble() != servingSize -> pills.groupValues[1].toDoubleOrNull()
            else -> null
        }?.takeIf { it > 0 }
        return ScannedSupplement(name, brand(text), type, servingSize, unit, directions(text), packQuantity)
    }

    private fun unitName(printed: String): String = printed.lowercase().replace(" ", "").let {
        when {
            it.startsWith("g") -> "g"
            it == "ml" -> "ml"
            it.startsWith("scoop") -> "scoop"
            it.startsWith("tablet") -> "tablet"
            it.startsWith("sachet") -> "sachet"
            else -> "capsule"
        }
    }

    /** The title line plus the big words stacked right above and below it ("MICRONISED / CREATINE / MONOHYDRATE"). */
    private fun productName(lines: List<LabelLine>, title: LabelLine, words: Regex): String {
        fun partOfTitle(l: LabelLine) = l.height >= title.height * 0.5 && l.height <= title.height * 2 &&
            l.text.split(' ').size <= 3 && l.text.count { it.isLetter() } >= 4 && l.text.none { it.isDigit() } &&
            brand(l.text).isEmpty() && l.left < title.right && l.right > title.left
        val stack = mutableListOf(title)
        val others = lines.filter { it !== title && partOfTitle(it) }
        while (stack.size < 4) {
            val top = stack.first()
            val bottom = stack.last()
            val above = others.filter { it !in stack && top.top - it.bottom in -(title.height / 2)..title.height * 7 / 10 && it.top < top.top }.maxByOrNull { it.bottom }
            val below = others.filter { it !in stack && it.top - bottom.bottom in -(title.height / 2)..title.height * 7 / 10 && it.bottom > bottom.bottom }.minByOrNull { it.top }
            if (above != null) stack.add(0, above)
            if (below != null && stack.size < 4) stack.add(below)
            if (above == null && below == null) break
        }
        val full = stack.joinToString(" ") { it.text }
        // A long line is a sentence that mentions the product, so only the product's own words are used.
        val name = if (title.text.split(' ').size <= 6 && title.text.none { it.isDigit() } || words.pattern.contains("vitamin") && title.text.length <= 40) full
            else words.find(title.text)!!.value
        return name.trim(' ', '-', ':', '.', ',').split(' ').joinToString(" ") { w ->
            if (w.length > 3 && w.all { !it.isLetter() || it.isUpperCase() }) w.lowercase().replaceFirstChar { it.uppercase() } else w
        }
    }

    private fun squash(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun brand(text: String): String {
        val lines = text.lines().map(::squash)
        return BRANDS.firstOrNull { b ->
            val key = squash(b)
            // Short names such as GNC must be the whole line, or they turn up inside other words.
            if (key.length <= 5) lines.any { it == key } else lines.any { key in it } || key in squash(text)
        }.orEmpty()
    }

    private fun directions(text: String): String {
        val flat = text.replace('\n', ' ')
        return Regex("""\b(?:approx\.?\s*)?\d(?:\.\d)?\s*(?:level\s+)?scoops?[^.]{0,25}?\b(?:in|with)\s+\d{2,3}(?:\s*-\s*\d{2,3})?\s*ml(?:\s+(?:of\s+)?(?:cold\s+)?(?:water|milk))?""", RegexOption.IGNORE_CASE)
            .find(flat)?.value?.trim().orEmpty()
    }
}
