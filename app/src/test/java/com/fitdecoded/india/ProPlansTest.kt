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

    @Test fun fivePlansFromWeekly30() {
        assertEquals(listOf(12.0 / 52.0, 1.0, 3.0, 6.0, 12.0), ProPlans.defaults.map { it.months })
        assertEquals(listOf(30, 100, 250, 450, 800), ProPlans.defaults.map { it.suggestedInr })
        assertEquals(Plan.WEEKLY, ProPlans.fromBasePlanId("weekly"))
        assertEquals(0, ProPlans.savingPercent(30 * m, Plan.WEEKLY, 100 * m))
        assertEquals(100, Plan.MONTHLY.suggestedInr)
        assertEquals("₹100", ProPlans.suggestedPrice(Plan.MONTHLY))
    }

    @Test fun longerPlansAreCheaperPerMonth() {
        val perMonth = ProPlans.defaults.map { it.suggestedInr.toDouble() / it.months }
        assertEquals(perMonth.sortedDescending(), perMonth)
    }

    @Test fun savingsVersusMonthly() {
        assertEquals(0, ProPlans.savingPercent(99 * m, Plan.MONTHLY, 99 * m))
        assertEquals(16, ProPlans.savingPercent(249 * m, Plan.QUARTERLY, 99 * m))
        assertEquals(24, ProPlans.savingPercent(449 * m, Plan.HALF_YEARLY, 99 * m))
        assertEquals(33, ProPlans.savingPercent(799 * m, Plan.YEARLY, 99 * m))
        // Play prices: ₹250 for 3 months against ₹100 a month saves 16.7%, shown as 17%.
        assertEquals(17, ProPlans.savingPercent(250 * m, Plan.QUARTERLY, 100 * m))
        assertEquals(0, ProPlans.savingPercent(1000 * m, Plan.YEARLY, 0))
    }

    @Test fun formatsPrices() {
        assertEquals("₹49", ProPlans.formatMicros(ProPlans.perMonthMicros(588 * m, Plan.YEARLY), "INR"))
        assertEquals("USD 4.99", ProPlans.formatMicros(4_990_000, "USD"))
    }

    @Test fun basePlanIdsRoundTrip() {
        ProPlans.defaults.forEach { assertEquals(it, ProPlans.fromBasePlanId(it.basePlanId)) }
        assertEquals(Plan.YEARLY, ProPlans.planFromPurchaseJson("{\"productId\":\"fitdecoded_pro\",\"basePlanId\": \"yearly\"}"))
        assertNull(ProPlans.planFromPurchaseJson("{}"))
    }

    @Test fun plansTheOwnerAdds() {
        val weekly = ProPlans.fromBasePlanId("weekly", "P1W")
        assertEquals("Weekly", weekly.label)
        assertEquals("weekly", weekly.key)
        assertEquals(0, ProPlans.savingPercent(29 * m, weekly, 99 * m))
        val two = ProPlans.fromBasePlanId("2-months", "P2M", "Festive offer")
        assertEquals("Festive offer", two.label)
        assertEquals("2_months", two.key)
        assertEquals(2.0, two.months, 0.0)
        assertEquals("2 months", ProPlans.periodLabel("P2M"))
        assertEquals("Yearly", ProPlans.periodLabel("P1Y"))
        assertEquals("half_yearly", Plan.HALF_YEARLY.key)
    }

    @Test fun addsPeriods() {
        val cal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.JANUARY, 31, 12, 0, 0) }
        val start = cal.timeInMillis
        val week = java.util.Calendar.getInstance().apply { timeInMillis = ProPlans.addPeriod(start, "P1W") }
        assertEquals(java.util.Calendar.FEBRUARY, week.get(java.util.Calendar.MONTH)); assertEquals(7, week.get(java.util.Calendar.DAY_OF_MONTH))
        val year = java.util.Calendar.getInstance().apply { timeInMillis = ProPlans.addPeriod(start, "P1Y") }
        assertEquals(2027, year.get(java.util.Calendar.YEAR))
    }

    @Test fun coreLoggingAndSafetyStayFree() {
        listOf(R.HOME, R.TRAIN, R.FUEL, R.FOOD_ADD, R.SESSION, R.HISTORY, R.EXERCISES, R.WEIGHT, R.WEIGHT_ADD, R.WATER, R.SLEEP, R.RECOVERY,
            R.CARE, R.CARE_TOPIC, R.MEDICAL_PROFILE, R.MEDICATIONS, R.BACKUP, R.PRIVACY, R.ACCOUNT, R.AUTH, R.PAYWALL,
            R.RECORDS, R.CHALLENGES)
            .forEach { assertNull("$it should be free", ProPlans.featureFor(it)) }
    }

    @Test fun premiumScreensAreLocked() {
        listOf(R.COACH_CHAT, R.FOOD_PHOTO, R.BARCODE, R.PLAN_BUILDER, R.MEAL_PLAN, R.RECIPE_AI, R.REPORTS, R.PHOTOS, R.HEALTH, R.BIOMARKERS,
            R.EXERCISE_EDIT, R.MEASUREMENTS, R.HYROX, R.FASTING)
            .forEach { assertTrue("$it should need Pro", ProPlans.featureFor(it) != null) }
    }

    @Test fun postWorkoutCooldownStaysFree() {
        // Standalone yoga is gated in AppNav by sessionId; the route itself and the cool-down link must stay free.
        assertNull(ProPlans.featureFor(R.YOGA))
        assertNull(ProPlans.featureForPath(R.yoga(42, 1)))
        assertEquals(ProPlans.Feature.FASTING, ProPlans.featureForPath(R.FASTING))
        assertEquals(ProPlans.Feature.GUIDED, ProPlans.featureForPath(R.HYROX))
    }

    @Test fun freeKeepsOnePlan() {
        assertTrue(!ProPlans.planLimitReached(0, isPro = false))
        assertTrue(ProPlans.planLimitReached(1, isPro = false))
        assertTrue(ProPlans.planLimitReached(3, isPro = false)) // plans restored from a backup are kept, but no more added
        assertTrue(!ProPlans.planLimitReached(5, isPro = true))
    }

    @Test fun threeAiFoodEstimatesADay() {
        assertEquals(3, ProPlans.aiFoodLeft(0, isPro = false))
        assertEquals(1, ProPlans.aiFoodLeft(2, isPro = false))
        assertEquals(0, ProPlans.aiFoodLeft(3, isPro = false))
        assertEquals(0, ProPlans.aiFoodLeft(9, isPro = false))
        assertNull(ProPlans.aiFoodLeft(50, isPro = true))
    }
}
