package com.fitdecoded.india

import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedSupplements
import com.fitdecoded.india.data.seed.Seeder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupplementFoodsTest {
    private val all = FoodSeed.foods + FoodSeedExtra.foods + FoodSeedSupplements.foods

    @Test fun commonGymSupplementsCanBeLogged() {
        val names = all.filter { it.category == FoodSeedSupplements.CATEGORY }.map { it.name.lowercase() }
        listOf("creatine", "mass gainer", "whey protein", "plant protein", "protein bar", "bcaa", "fish oil").forEach { want ->
            assertTrue("missing $want", names.any { want in it })
        }
    }

    @Test fun supplementCategoryIsSeededAndNamesStayUnique() {
        assertTrue(FoodSeedSupplements.CATEGORY in FoodSeed.categories + FoodSeedExtra.categories)
        assertEquals(all.size, all.map { it.name.lowercase() }.toSet().size)
        FoodSeedSupplements.movedFromOtherCategories.forEach { n -> assertTrue(n, all.any { it.name == n && it.category == FoodSeedSupplements.CATEGORY }) }
    }

    @Test fun supplementServingsAreSaneAndDietFlagsConsistent() {
        all.filter { it.category == FoodSeedSupplements.CATEGORY }.forEach { s ->
            assertTrue(s.name, s.servingGrams > 0 && s.kcal >= 0 && s.protein >= 0)
            assertTrue(s.name, s.protein + s.carbs + s.fat <= 100.5)
            if (s.vegan) assertTrue(s.name, s.veg)
        }
        val creatine = all.first { it.name == "Creatine monohydrate" }
        assertEquals(5.0, creatine.servingGrams, 0.0)
        assertFalse(all.first { it.name.startsWith("Fish oil") }.veg)
    }

    @Test fun seedVersionBumpedSoExistingInstallsGetSupplements() {
        assertTrue(Seeder.FOOD_SEED_VERSION >= 6)
    }

    @Test fun supplementsMealOpensSupplementsTab() {
        assertTrue(FoodSeedSupplements.isSupplementMealName("Supplements"))
        assertTrue(FoodSeedSupplements.isSupplementMealName("Morning supplement"))
        assertFalse(FoodSeedSupplements.isSupplementMealName("Pre-workout"))
    }
}
