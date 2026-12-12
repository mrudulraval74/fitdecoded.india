package com.fitdecoded.india

import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.billing.ProPlans.Plan
import com.fitdecoded.india.ui.nav.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProPlansTest {
    private val m = 1_000_000L

    @Test fun fourPlansStartingAt79() {
        assertEquals(listOf(1, 3, 6, 12), Plan.entries.map { it.months })
        assertEquals(79, Plan.MONTHLY.suggestedInr)
        assertEquals("₹79", ProPlans.suggestedPrice(Plan.MONTHLY))
    }

    @Test fun longerPlansAreCheaperPerMonth() {
        val perMonth = Plan.entries.map { it.suggestedInr.toDouble() / it.months }
        assertEquals(perMonth.sortedDescending(), perMonth)
    }

    @Test fun savingsVersusMonthly() {
        assertEquals(0, ProPlans.savingPercent(79 * m, Plan.MONTHLY, 79 * m))
        assertEquals(16, ProPlans.savingPercent(199 * m, Plan.QUARTERLY, 79 * m))
        assertEquals(26, ProPlans.savingPercent(349 * m, Plan.HALF_YEARLY, 79 * m))
        assertEquals(36, ProPlans.savingPercent(599 * m, Plan.YEARLY, 79 * m))
        assertEquals(0, ProPlans.savingPercent(1000 * m, Plan.YEARLY, 0))
    }

    @Test fun formatsPrices() {
        assertEquals("₹49", ProPlans.formatMicros(ProPlans.perMonthMicros(588 * m, Plan.YEARLY), "INR"))
        assertEquals("USD 4.99", ProPlans.formatMicros(4_990_000, "USD"))
    }

    @Test fun trialLabels() {
        assertEquals("7-day free trial", ProPlans.trialLabel("P7D"))
        assertEquals("14-day free trial", ProPlans.trialLabel("P2W"))
        assertEquals("1-month free trial", ProPlans.trialLabel("P1M"))
        assertNull(ProPlans.trialLabel("garbage"))
    }

    @Test fun basePlanIdsRoundTrip() {
        Plan.entries.forEach { assertEquals(it, ProPlans.fromBasePlanId(it.basePlanId)) }
        assertEquals(Plan.YEARLY, ProPlans.planFromPurchaseJson("{\"productId\":\"fitdecoded_pro\",\"basePlanId\": \"yearly\"}"))
        assertNull(ProPlans.planFromPurchaseJson("{}"))
    }

    @Test fun coreLoggingAndSafetyStayFree() {
        listOf(R.HOME, R.TRAIN, R.FUEL, R.FOOD_ADD, R.SESSION, R.HISTORY, R.EXERCISES, R.WEIGHT, R.WEIGHT_ADD, R.WATER, R.SLEEP, R.RECOVERY,
            R.CARE, R.CARE_TOPIC, R.MEDICAL_PROFILE, R.MEDICATIONS, R.BACKUP, R.PRIVACY, R.ACCOUNT, R.AUTH, R.PAYWALL)
            .forEach { assertNull("$it should be free", ProPlans.featureFor(it)) }
    }

    @Test fun premiumScreensAreLocked() {
        listOf(R.COACH_CHAT, R.FOOD_PHOTO, R.BARCODE, R.PLAN_BUILDER, R.MEAL_PLAN, R.RECIPE_AI, R.REPORTS, R.PHOTOS, R.HEALTH, R.BIOMARKERS,
            R.RECORDS, R.EXERCISE_EDIT, R.MEASUREMENTS, R.FASTING, R.CHALLENGES)
            .forEach { assertTrue("$it should need Pro", ProPlans.featureFor(it) != null) }
    }
}
