package com.fitdecoded.india.domain

/**
 * Keeps the two ways of logging a supplement in step: a dose in the supplement tracker
 * (Health, + Log, Medicines schedule) and a food in the diary's "Supplements" meal.
 * They have no shared ID, so they're matched by name.
 */
object SupplementLink {
    /** Words that describe the form or flavour, not what the supplement is. */
    private val filler = setOf(
        "protein", "powder", "generic", "tablet", "tablets", "capsule", "capsules", "isolate", "concentrate",
        "monohydrate", "chocolate", "vanilla", "strawberry", "unflavoured", "unflavored", "flavour", "flavor",
        "scoop", "sachet", "drink", "iu", "mg", "mcg", "g", "ml", "the", "and", "with", "of",
    )

    /** "Whey protein (chocolate)" -> {whey}; "Vitamin D3 60,000 IU" -> {vitamin, d3}. */
    fun tokens(name: String): Set<String> =
        name.lowercase().split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() && it !in filler && !it.all(Char::isDigit) }
            .toSet()

    /**
     * True when a tracked supplement and a food are the same thing: every meaningful word of one is
     * in the other ("Creatine" ~ "Creatine monohydrate", "Whey protein (chocolate)" ~ "Whey protein isolate"),
     * but "Vitamin C" is not "Vitamin D3".
     */
    fun matches(supplementName: String, foodName: String): Boolean {
        val s = tokens(supplementName); val f = tokens(foodName)
        if (s.isEmpty() || f.isEmpty()) return false
        return f.containsAll(s) || s.containsAll(f)
    }

    /** Grams of the food for one dose: g and ml doses are their amount; scoops, capsules and tablets use the food's serving. */
    fun gramsFor(amount: Double, unit: String, foodServingGrams: Double): Double =
        when (unit.lowercase()) {
            "g", "ml" -> amount
            else -> amount * foodServingGrams
        }
}
