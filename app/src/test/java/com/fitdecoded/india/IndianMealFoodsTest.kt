package com.fitdecoded.india

import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMeals
import com.fitdecoded.india.domain.MealTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianMealFoodsTest {
    private val names = (FoodSeed.foods + FoodSeedExtra.foods).map { it.name }

    private fun search(q: String): List<String> {
        val expanded = MealTextParser.expandSearchQueries(q)
        return names.filter { MealTextParser.matchesSearch(it, q, expanded) }
    }

    private fun assertFinds(q: String, expectedPart: String) {
        val hits = search(q)
        assertTrue("'$q' should find '$expectedPart', got $hits", hits.any { it.contains(expectedPart, ignoreCase = true) })
    }

    @Test fun mealFoodsAreSeededInKnownCategories() {
        val cats = (FoodSeed.categories + FoodSeedExtra.categories).toSet()
        assertTrue(FoodSeedMeals.foods.size >= 250)
        FoodSeedMeals.foods.forEach { assertTrue("${it.name} -> ${it.category}", it.category in cats) }
        assertTrue(FoodSeedExtra.foods.containsAll(FoodSeedMeals.foods))
    }

    @Test fun nonVegFlagsAreConsistent() {
        FoodSeedMeals.foods.forEach { f ->
            assertTrue(f.name, !f.vegan || f.veg)
            assertTrue(f.name, !f.egg || !f.veg)
        }
        val meat = listOf("chicken", "mutton", "fish", "prawn", "keema", "crab")
        FoodSeedMeals.foods.filter { f -> meat.any { f.name.contains(it, true) } }.forEach { assertFalse(it.name, it.veg) }
    }

    @Test fun findsWhatGujaratiUsersType() {
        assertFinds("tuver tameta sabji", "Tuver tameta nu shaak")
        assertFinds("mag nu sak", "Mag nu shaak")
        assertFinds("sprouts sabji", "sprouts sabzi")
        assertFinds("papad", "Papad, roasted")
        assertFinds("fryms", "Fryums")
        assertFinds("dal khichdi", "khichdi")
        assertFinds("dal bhat", "Dal bhat")
        assertFinds("rixce", "Rice")
        assertFinds("salad", "Kachumber")
        assertFinds("ringan", "Ringan nu shaak")
        assertFinds("baingan", "Ringan nu shaak")
        assertFinds("bhinda", "Bhindi masala")
        assertFinds("sbaji", "shaak")
        assertFinds("toor dal", "tuver dal")
    }

    @Test fun searchIsNotTooLoose() {
        assertTrue(search("tuver").none { it.contains("Turiya") })
        assertTrue(search("papad").none { it.contains("Fryums") })
        assertTrue(search("xyzzy").isEmpty())
    }

    @Test fun editDistance() {
        assertTrue(MealTextParser.editDistanceAtMostOne("rixce", "rice"))
        assertTrue(MealTextParser.editDistanceAtMostOne("sbaji", "sabji"))
        assertTrue(MealTextParser.editDistanceAtMostOne("fryms", "fryums"))
        assertFalse(MealTextParser.editDistanceAtMostOne("rice", "dice2"))
        assertEquals(false, MealTextParser.editDistanceAtMostOne("abc", "abcde"))
    }
}
