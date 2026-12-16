package com.fitdecoded.india

import com.fitdecoded.india.domain.FoodSearchRank
import org.junit.Assert.assertEquals
import org.junit.Test

/** QA 2026-12-16: searching "roti" listed Missi / Rumali roti before plain roti. */
class FoodSearchRankTest {
    private fun rank(query: String, vararg names: String) =
        names.sortedWith(compareByDescending<String> { FoodSearchRank.score(it, query) }.thenBy { it.length })

    @Test fun plainRotiFirst() = assertEquals("Roti / Chapati (plain, whole wheat)",
        rank("roti", "Missi roti", "Rumali roti", "Tandoori roti", "Roti / Chapati (plain, whole wheat)").first())

    @Test fun alternativeNameCounts() = assertEquals("Roti / Chapati (plain, whole wheat)",
        rank("chapati", "Chapati with ghee (Maharashtrian poli)", "Roti / Chapati (plain, whole wheat)").first())

    @Test fun plainDalTadkaFirst() = assertEquals("Dal tadka (homemade)",
        rank("dal tadka", "Jain dal tadka", "Chana dal tadka", "Masoor dal tadka", "Dal tadka (homemade)").first())

    @Test fun prefixBeatsInside() = assertEquals("Paneer tikka",
        rank("pane", "Saag paneer", "Palak paneer", "Paneer tikka").first())

    @Test fun caseAndSpacesIgnored() = assertEquals(3, FoodSearchRank.score("Dal tadka (homemade)", "  DAL   tadka "))

    @Test fun emptyQueryIsNeutral() = assertEquals(1, FoodSearchRank.score("Roti", " "))
}
