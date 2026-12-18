package com.fitdecoded.india

import com.fitdecoded.india.ai.BarcodeService
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.data.seed.FoodSeedSupplements
import com.fitdecoded.india.ui.components.DietKind
import com.fitdecoded.india.ui.components.dietKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The green / red veg mark beside each food, and the diet tags behind it. */
class DietMarkTest {
    @Test fun kinds() {
        assertEquals(DietKind.VEG, dietKind(isVegetarian = true, isVegan = false, containsEgg = false))
        assertEquals(DietKind.VEGAN, dietKind(isVegetarian = true, isVegan = true, containsEgg = false))
        assertEquals(DietKind.EGG, dietKind(isVegetarian = false, isVegan = false, containsEgg = true))
        assertEquals(DietKind.NON_VEG, dietKind(isVegetarian = false, isVegan = false, containsEgg = false))
    }

    @Test fun onlineProductsGetTaggedFromNameAndLabels() {
        assertEquals(Triple(false, false, false), BarcodeService.offDiet("Chicken nuggets", ""))
        assertEquals(Triple(false, false, true), BarcodeService.offDiet("Egg noodles", ""))
        assertEquals(Triple(true, false, false), BarcodeService.offDiet("Eggless mayonnaise", ""))
        assertEquals(Triple(true, true, false), BarcodeService.offDiet("Soya chunks Meat alternatives", "en:vegan"))
        assertEquals(Triple(false, false, false), BarcodeService.offDiet("Gummy bears", "en:non-vegetarian"))
        assertEquals(Triple(true, false, false), BarcodeService.offDiet("Paneer tikka", ""))
    }

    @Test fun newDishesAreUniqueAndTagged() {
        val older = (FoodSeed.foods + FoodSeedExtra.foods + FoodSeedRegional.foods + FoodSeedSupplements.foods).map { it.name.lowercase() }.toSet()
        val added = FoodSeedAdded.foods
        assertTrue(added.size >= 70)
        assertTrue(added.none { it.name.lowercase() in older })
        assertEquals(added.size, added.map { it.name.lowercase() }.toSet().size)
        added.filter { it.egg }.forEach { assertTrue(it.name, !it.veg) }
        val meat = Regex("\\b(chicken|mutton|fish|prawn|pork|quail|tuna)\\b", RegexOption.IGNORE_CASE)
        added.filter { meat.containsMatchIn(it.name) }.forEach { assertTrue(it.name, !it.veg) }
        added.forEach { assertTrue(it.name, kotlin.math.abs(4 * it.protein + 4 * it.carbs + 9 * it.fat - it.kcal) <= maxOf(15.0, it.kcal * 0.12)) }
    }
}
