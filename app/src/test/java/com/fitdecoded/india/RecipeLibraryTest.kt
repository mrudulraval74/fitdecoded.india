package com.fitdecoded.india

import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.RecipeLibrary
import com.fitdecoded.india.data.seed.RecipeLibrary.Diet
import com.fitdecoded.india.domain.DietType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeLibraryTest {
    private val foods = (FoodSeed.foods + FoodSeedExtra.foods).associateBy { it.name.lowercase() }
    private fun diet(r: RecipeLibrary.LibRecipe) = RecipeLibrary.dietOf(r.ingredients.map { (n, _) -> foods[n.lowercase()]!!.let { Triple(it.veg, it.vegan, it.egg) } })

    @Test fun everyIngredientIsInTheFoodDatabase() {
        RecipeLibrary.all.forEach { r -> r.ingredients.forEach { (n, g) -> assertNotNull("${r.name}: $n", foods[n.lowercase()]); assertTrue(g > 0) } }
    }

    @Test fun recipesAreUniqueAndComplete() {
        val all = RecipeLibrary.all
        assertEquals(all.size, all.map { it.name.lowercase() }.toSet().size)
        all.forEach { assertTrue(it.name, it.meal in RecipeLibrary.MEALS && it.steps.isNotEmpty() && it.minutes > 0) }
        assertTrue(all.size >= 95)
    }

    @Test fun everyDietHasPlentyOfRecipes() {
        val counts = Diet.entries.associateWith { d -> RecipeLibrary.all.count { diet(it) == d } }
        assertTrue("$counts", counts.getValue(Diet.VEGAN) >= 10)
        assertTrue("$counts", RecipeLibrary.all.count { RecipeLibrary.fits(diet(it), DietType.VEGETARIAN) } >= 20)
        assertTrue("$counts", counts.getValue(Diet.NON_VEG) >= 5 && counts.getValue(Diet.EGG) >= 3)
    }

    @Test fun dietFilterNeverShowsForbiddenFood() {
        RecipeLibrary.all.forEach { r ->
            val d = diet(r)
            val items = r.ingredients.map { foods[it.first.lowercase()]!! }
            if (RecipeLibrary.fits(d, DietType.VEGAN)) assertTrue(r.name, items.all { it.vegan })
            if (RecipeLibrary.fits(d, DietType.VEGETARIAN)) assertTrue(r.name, items.all { it.veg && !it.egg })
            if (RecipeLibrary.fits(d, DietType.EGGETARIAN)) assertTrue(r.name, items.all { it.veg || it.egg })
        }
        assertFalse(RecipeLibrary.fits(Diet.NON_VEG, DietType.VEGETARIAN))
        assertTrue(RecipeLibrary.fits(Diet.NON_VEG, DietType.NON_VEGETARIAN))
    }

    @Test fun recipeNamesMatchTheirDiet() {
        RecipeLibrary.all.forEach { r ->
            val n = r.name.lowercase(); val d = diet(r)
            if (listOf("chicken", "fish", "prawn", "mutton").any { it in n }) assertEquals(r.name, Diet.NON_VEG, d)
            if ("egg" in n || "omelette" in n) assertEquals(r.name, Diet.EGG, d)
            if ("vegan" in n || "Vegan" in r.tags) assertEquals(r.name, Diet.VEGAN, d)
        }
    }
}
