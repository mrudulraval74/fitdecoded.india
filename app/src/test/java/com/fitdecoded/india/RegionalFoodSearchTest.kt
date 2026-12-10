package com.fitdecoded.india

import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.domain.MealTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionalFoodSearchTest {
    private val all = FoodSeed.foods + FoodSeedExtra.foods + FoodSeedRegional.foods

    private fun find(q: String): List<String> {
        val variants = MealTextParser.expandSearchQueries(q)
        val exact = all.filter { f -> variants.any { f.name.contains(it, true) } }
        return (exact.ifEmpty { all.filter { MealTextParser.fuzzyMatches(q, it.name) } }).map { it.name }
    }

    @Test fun gujaratiFarsanIsFound() {
        listOf("fafda", "jalebi", "bhajiya", "gathiya", "khandvi", "patra", "khichu", "dabeli", "undhiyu", "basundi", "mohanthal")
            .forEach { assertTrue("no result for $it", find(it).isNotEmpty()) }
    }

    @Test fun spellingVariantsAndTyposAreFound() {
        assertTrue(find("jalebo").any { it.contains("Jalebi") })
        assertTrue(find("bhajia").any { it.contains("bhajiya", true) })
        assertTrue(find("pakora").any { it.contains("pakoda", true) || it.contains("bhajiya", true) })
        assertTrue(find("ganthiya").any { it.contains("gathiya", true) })
        assertTrue(find("dhoklaa").any { it.contains("Dhokla") })
    }

    @Test fun fuzzyDoesNotMatchUnrelatedFoods() {
        assertFalse(MealTextParser.fuzzyMatches("jalebi", "Paneer tikka"))
        assertFalse(MealTextParser.fuzzyMatches("fafda", "Banana"))
        assertEquals(1, MealTextParser.editDistance("jalebo", "jalebi"))
    }

    @Test fun noDuplicateNamesAndSaneValues() {
        val names = all.map { it.name.lowercase() }
        assertEquals("duplicate food names", names.size, names.toSet().size)
        FoodSeedRegional.foods.forEach { f ->
            val calc = 4 * f.protein + 4 * f.carbs + 9 * f.fat
            assertTrue("${f.name}: kcal ${f.kcal} vs macros $calc", kotlin.math.abs(calc - f.kcal) / f.kcal < 0.15)
            assertTrue(f.servingGrams > 0)
        }
    }
}
