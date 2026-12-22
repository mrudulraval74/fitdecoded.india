package com.fitdecoded.india.domain

/**
 * How well a food's name answers a search, so the plain food comes before its variations:
 * "roti" puts "Roti / Chapati (plain, whole wheat)" above "Missi roti", and "dal tadka" puts
 * "Dal tadka (homemade)" above "Jain dal tadka".
 *
 * 3 = the name, or one of its "/" alternatives without the bracketed detail, is the query ("Roti", "Chapati").
 * 2 = the name starts with the query ("Paneer tikka" for "pane").
 * 1 = the query is found somewhere else in the name.
 */
object FoodSearchRank {
    fun score(name: String, query: String): Int {
        val q = norm(query)
        if (q.isEmpty()) return 1
        val n = norm(name)
        if (n == q) return 3
        val alternatives = name.substringBefore(" (").split("/").map(::norm)
        if (alternatives.any { it == q }) return 3
        if (n.startsWith(q) || alternatives.any { it.startsWith(q) }) return 2
        return 1
    }

    private val SPACES = Regex("\\s+")
    private fun norm(s: String) = s.trim().lowercase().replace(SPACES, " ")
}
