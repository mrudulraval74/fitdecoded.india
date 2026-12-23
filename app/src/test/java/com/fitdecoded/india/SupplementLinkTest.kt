package com.fitdecoded.india

import com.fitdecoded.india.domain.SupplementLink
import com.fitdecoded.india.domain.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupplementLinkTest {
    @Test fun sameSupplementMatches() {
        assertTrue(SupplementLink.matches("Creatine monohydrate", "Creatine monohydrate"))
        assertTrue(SupplementLink.matches("Creatine", "Creatine monohydrate"))
        assertTrue(SupplementLink.matches("Whey protein (chocolate)", "Whey protein isolate"))
        assertTrue(SupplementLink.matches("Fish oil", "Fish oil / omega-3 capsule"))
    }

    @Test fun differentThingsDontMatch() {
        assertFalse(SupplementLink.matches("Vitamin C", "Vitamin D3"))
        assertFalse(SupplementLink.matches("Vitamin D3 60,000 IU", "Multivitamin tablet"))
        assertFalse(SupplementLink.matches("Whey protein", "Plant protein powder (pea)"))
        assertFalse(SupplementLink.matches("Protein", "Casein protein")) // nothing meaningful to match on
    }

    @Test fun doseGrams() {
        assertEquals(5.0, SupplementLink.gramsFor(5.0, "g", 30.0), 0.0)
        assertEquals(60.0, SupplementLink.gramsFor(2.0, "scoop", 30.0), 0.0)
        assertEquals(1.5, SupplementLink.gramsFor(1.0, "tablet", 1.5), 0.0)
    }

    @Test fun waterHasThousandsSeparator() {
        assertEquals("2,650 ml", Units.fmtWater(2650, "metric").replace('\u00a0', ' '))
    }
}

class ProPathTest {
    @Test fun linksWithArgumentsFindTheirFeature() {
        val P = com.fitdecoded.india.billing.ProPlans
        assertEquals(com.fitdecoded.india.billing.ProPlans.Feature.SNAP_MEAL, P.featureForPath("food/barcode?meal=LUNCH&day=20000"))
        assertEquals(com.fitdecoded.india.billing.ProPlans.Feature.WELLNESS, P.featureForPath("supplement/4"))
        assertEquals(com.fitdecoded.india.billing.ProPlans.Feature.RECIPES, P.featureForPath("food/saved"))
        assertEquals(null, P.featureForPath("weight"))
        assertEquals(null, P.featureForPath("food/add?meal=LUNCH&day=1"))
    }
}

class FoodServingEditTest {
    private fun item(label: String, grams: Double) = com.fitdecoded.india.data.db.MealItem(mealId = 1, foodId = null, name = "Roti", grams = grams,
        servingLabel = label, kcal = 100.0, protein = 3.0, carbs = 20.0, fat = 1.0, fibre = 1.0)

    @Test fun countsInTheLoggedUnit() {
        val u = com.fitdecoded.india.ui.screens.fuel.servingUnitFor(item("2 × 1 roti (40 g)", 80.0), null)
        assertEquals("1 roti (40 g)", u.label); assertEquals(40.0, u.grams, 0.001)
        assertEquals("3 × 1 roti (40 g)", com.fitdecoded.india.ui.screens.fuel.servingLabelFor(120.0, u))
        assertEquals("1.5 × 1 roti (40 g)", com.fitdecoded.india.ui.screens.fuel.servingLabelFor(60.0, u))
        assertEquals("55 g", com.fitdecoded.india.ui.screens.fuel.servingLabelFor(55.0, u))
    }

    @Test fun gramsOnlyItemCountsAsPortions() {
        val u = com.fitdecoded.india.ui.screens.fuel.servingUnitFor(item("195 g", 195.0), null)
        assertEquals(195.0, u.grams, 0.001)
        assertEquals("2 × portion (195 g)", com.fitdecoded.india.ui.screens.fuel.servingLabelFor(390.0, u))
    }
}

class ServingStepTest {
    private fun step(c: Double, d: Int) = com.fitdecoded.india.ui.screens.fuel.stepServings(c, d)
    @Test fun wholeSteps() {
        assertEquals(2.0, step(1.0, 1), 0.0); assertEquals(3.0, step(2.0, 1), 0.0)
        assertEquals(2.0, step(1.5, 1), 0.0); assertEquals(1.0, step(0.5, 1), 0.0)
        assertEquals(1.0, step(2.0, -1), 0.0); assertEquals(1.0, step(1.5, -1), 0.0)
        assertEquals(0.5, step(1.0, -1), 0.0)
    }
}
