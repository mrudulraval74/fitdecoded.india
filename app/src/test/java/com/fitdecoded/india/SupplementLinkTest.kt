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
