package com.fitdecoded.india

import androidx.health.connect.client.records.MealType
import com.fitdecoded.india.ai.OllamaClient
import com.fitdecoded.india.backup.ShareCardExporter
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.health.mapHcMealType
import com.fitdecoded.india.health.mealEpochMillis
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.nav.R as Routes
import com.fitdecoded.india.ui.screens.home.computeActiveStreak
import com.fitdecoded.india.ui.screens.home.formatRemainingMacrosSummary
import com.fitdecoded.india.ui.screens.train.isScheduledToday
import com.fitdecoded.india.util.Dates
import org.junit.Assert.*
import org.junit.Test

class AuditFixesTest {

    @Test fun unitsRoundTripWaterDistanceWeightLength() {
        val ml = 500.0
        val oz = Units.mlToDisplay(ml.toInt(), "imperial")
        assertEquals(ml, Units.displayToMl(oz, "imperial"), 0.5)
        assertEquals("500 ml", Units.fmtWater(500, "metric"))
        assertEquals("17 fl oz", Units.fmtWater(500, "imperial"))

        val km = 5.0
        val mi = Units.kmToDisplay(km, "imperial")
        assertEquals(km, Units.displayToKm(mi, "imperial"), 0.01)
        assertEquals("3.1 mi", Units.fmtDistance(5.0, "imperial"))

        assertEquals(100.0, Units.displayToCm(Units.cmToDisplay(100.0, "imperial"), "imperial"), 0.01)
        assertEquals(80.0, Units.displayToKg(Units.kgToDisplay(80.0, "imperial"), "imperial"), 0.01)
    }

    @Test fun healthConnectMealTypeIsCaseInsensitive() {
        assertEquals(MealType.MEAL_TYPE_BREAKFAST, mapHcMealType("BREAKFAST"))
        assertEquals(MealType.MEAL_TYPE_BREAKFAST, mapHcMealType("breakfast"))
        assertEquals(MealType.MEAL_TYPE_LUNCH, mapHcMealType("Lunch"))
        assertEquals(MealType.MEAL_TYPE_DINNER, mapHcMealType("DINNER"))
        assertEquals(MealType.MEAL_TYPE_SNACK, mapHcMealType("MORNING_SNACK"))
        assertEquals(MealType.MEAL_TYPE_SNACK, mapHcMealType("evening_snack"))
        assertEquals(MealType.MEAL_TYPE_UNKNOWN, mapHcMealType("custom_brunch"))
    }

    @Test fun healthConnectMealTimestampRespectsEpochDay() {
        val today = Dates.today()
        val yesterday = today - 1
        val nowMs = System.currentTimeMillis()
        // Same-day meal preserves logged clock time.
        assertEquals(nowMs, mealEpochMillis(today, "LUNCH", nowMs))
        // Retroactive meal uses target epochDay instead of today's clock.
        val retroMs = mealEpochMillis(yesterday, "BREAKFAST", nowMs)
        assertEquals(yesterday, Dates.dayOf(retroMs))
        assertEquals(8, Dates.dateTime(retroMs).hour)
    }

    @Test fun shareCardDimensionsAndPrHeadlinesMatchFormat() {
        assertEquals(1080 to 1350, ShareCardExporter.dimensionsForStyle(ShareCardExporter.CardStyle.FEED_4_5))
        assertEquals(1080 to 1920, ShareCardExporter.dimensionsForStyle(ShareCardExporter.CardStyle.STORY_9_16))
        assertEquals(1080 to 1080, ShareCardExporter.dimensionsForStyle(ShareCardExporter.CardStyle.STICKER_TRANSPARENT))

        assertEquals("★ 2 NEW PRS · Squat 120 kg", ShareCardExporter.prHeadline(2, "Squat 120 kg"))
        assertEquals("★ 1 NEW PR · Bench 90 kg", ShareCardExporter.prHeadline(1, "Bench 90 kg"))
        assertEquals("★ TOP ESTIMATE · Deadlift 160 kg", ShareCardExporter.prHeadline(0, "Deadlift 160 kg"))
        assertNull(ShareCardExporter.prHeadline(0, null))
    }

    @Test fun remindersMapToDeepLinkRoutes() {
        assertEquals(Routes.WATER, Reminders.routeForType("water"))
        assertEquals(Routes.TRAIN, Reminders.routeForType("workout"))
        assertEquals(Routes.FUEL, Reminders.routeForType("meals"))
        assertEquals(Routes.SUPPLEMENTS, Reminders.routeForType("supplements"))
        assertEquals(Routes.SLEEP, Reminders.routeForType("sleep"))
        assertEquals(Routes.WEIGHT, Reminders.routeForType("weight"))
        assertEquals(Routes.MEASUREMENTS, Reminders.routeForType("measurements"))
        assertEquals(Routes.CHALLENGES, Reminders.routeForType("challenges"))
        assertEquals(Routes.HOME, Reminders.routeForType("unknown"))
    }

    @Test fun onboardingStarterPlanMatchesLocationAndDays() {
        assertEquals("home", FitRepository.starterPlanKey("home", 5))
        assertEquals("full_body", FitRepository.starterPlanKey("gym", 3))
        assertEquals("upper_lower", FitRepository.starterPlanKey("gym", 4))
        assertEquals("ppl", FitRepository.starterPlanKey("gym", 6))
    }

    @Test fun activeStreakCountsConsecutiveDaysFromTodayOrYesterday() {
        val today = 20_000L
        assertEquals(3, computeActiveStreak(today, setOf(today, today - 1, today - 2, today - 4)))
        assertEquals(2, computeActiveStreak(today, setOf(today - 1, today - 2)))
        assertEquals(0, computeActiveStreak(today, setOf(today - 2, today - 3)))
        assertEquals(0, computeActiveStreak(today, emptySet()))
    }

    @Test fun ollamaUrlValidationIsCaseInsensitiveAndBlocksPublicHttp() {
        assertTrue(OllamaClient.isAllowedUrl("HTTP://192.168.1.42:11434"))
        assertTrue(OllamaClient.isAllowedUrl("http://LOCALHOST:11434"))
        assertTrue(OllamaClient.isAllowedUrl("HTTPS://my-ollama.example.com"))
        assertFalse(OllamaClient.isAllowedUrl("http://evil.example.com:11434"))
        assertFalse(OllamaClient.isAllowedUrl("ftp://192.168.1.2"))
    }

    @Test fun dailyUsabilityHelpersWorkCleanly() {
        assertEquals("P 42g left · C +12g · F 8g left", formatRemainingMacrosSummary(42, -12, 8))
        assertTrue(isScheduledToday("1,3,5", 3))
        assertFalse(isScheduledToday("1,3,5", 7))
        assertFalse(isScheduledToday("", 1))
        assertEquals(115_000L, Alerts.extendRestEndMs(10_000L, 100_000L, 15))
        assertEquals(85_000L, Alerts.extendRestEndMs(10_000L, 100_000L, -15))
    }

    @Test fun launchStageAlwaysRequiresLoginWhenAuthConfigured() {
        assertEquals(0, resolveLaunchStage(splashDone = false, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = false, onboarded = false))
        assertEquals(1, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = true, unlocked = false, authConfigured = true, signedIn = false, onboarded = false))
        // Must always gate on Auth (stage 4) when authConfigured && !signedIn, regardless of onboarded.
        assertEquals(4, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = false, onboarded = false))
        assertEquals(4, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = false, onboarded = true))
        // Once signed in, route to onboarding (2) or Home (3).
        assertEquals(2, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = true, onboarded = false))
        assertEquals(3, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = true, onboarded = true))
    }
}
