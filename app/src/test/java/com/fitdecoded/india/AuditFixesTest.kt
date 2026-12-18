package com.fitdecoded.india

import androidx.health.connect.client.records.MealType
import com.fitdecoded.india.ai.OllamaClient
import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.backup.ShareCardExporter
import com.fitdecoded.india.data.db.ItemSchedule
import com.fitdecoded.india.data.db.Medication
import com.fitdecoded.india.data.db.MedicationIntake
import com.fitdecoded.india.data.db.Supplement
import com.fitdecoded.india.data.db.SupplementIntake
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.health.mapHcMealType
import com.fitdecoded.india.health.mealEpochMillis
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.notify.MedReminders
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.nav.R as Routes
import com.fitdecoded.india.ui.screens.home.computeActiveStreak
import com.fitdecoded.india.ui.screens.home.formatRemainingMacrosSummary
import com.fitdecoded.india.ui.screens.lifestyle.buildTodayDoseList
import com.fitdecoded.india.ui.screens.lifestyle.formatScheduleTime
import com.fitdecoded.india.ui.screens.train.isScheduledToday
import com.fitdecoded.india.ui.theme.DarkPalette
import com.fitdecoded.india.ui.theme.FDBrand
import com.fitdecoded.india.ui.theme.LightPalette
import com.fitdecoded.india.util.Dates
import androidx.compose.ui.graphics.luminance
import java.time.ZoneId
import java.time.ZonedDateTime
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

    @Test fun medRemindersNextTriggerAndDailyScheduleSortCorrectly() {
        assertEquals(setOf(1, 3, 5), MedReminders.parseDaysMask("1, 3, 5, 9"))
        assertEquals("Daily", MedReminders.formatDaysMask("1,2,3,4,5,6,7"))
        assertEquals("Weekdays", MedReminders.formatDaysMask("1,2,3,4,5"))
        assertEquals("08:30", formatScheduleTime(8, 30))
        assertEquals(900_000L, MedReminders.snoozeTriggerMs(0L, 15))

        // Monday 2026-12-07 10:00 AM -> Wed (3) 08:30 trigger should land on 2026-12-09 08:30
        val now = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, ZoneId.of("UTC"))
        val nextWed = MedReminders.nextTriggerZdt(8, 30, "3", now)!!
        assertEquals(9, nextWed.dayOfMonth)
        assertEquals(8, nextWed.hour)

        val meds = listOf(Medication(id = 1, name = "Metformin", dosage = "500 mg", instructions = "After dinner"))
        val sups = listOf(Supplement(id = 2, name = "Vitamin D3", category = "vitamins", servingSize = 1.0, servingUnit = "capsule", userDirectedDose = "Morning"))
        val scheds = listOf(
            ItemSchedule(id = 10, itemType = "medication", itemId = 1, label = "Night", hour = 21, minute = 0, daysMask = "1,2,3,4,5,6,7"),
            ItemSchedule(id = 11, itemType = "supplement", itemId = 2, label = "Morning", hour = 8, minute = 30, daysMask = "1,2,3,4,5,6,7"),
        )
        val medTakes = listOf(MedicationIntake(id = 1, medicationId = 1, epochDay = 100L, scheduleId = 10, status = "taken", timestamp = 12345L))
        val todayList = buildTodayDoseList(dayOfWeek = 1, schedules = scheds, meds = meds, sups = sups, medIntakeToday = medTakes, supIntakeToday = emptyList())
        assertEquals(2, todayList.size)
        // Sorted chronologically: 08:30 supplement first, 21:00 medication second
        assertEquals("supplement", todayList[0].itemType)
        assertNull(todayList[0].takenAtMs)
        assertEquals("medication", todayList[1].itemType)
        assertEquals(12345L, todayList[1].takenAtMs)
    }

    @Test
    fun syncReconcileAndPlanAutoFillSlotsWorkCleanly() {
        assertEquals(
            CloudSync.State.CONFLICT,
            CloudSync.reconcileDecision(cloudChanged = true, hasCloudInfo = true, isDirty = true),
        )
        assertEquals(
            CloudSync.State.UPDATE_AVAILABLE,
            CloudSync.reconcileDecision(cloudChanged = true, hasCloudInfo = true, isDirty = false),
        )
        assertEquals(
            CloudSync.State.SYNCING,
            CloudSync.reconcileDecision(cloudChanged = false, hasCloudInfo = true, isDirty = true),
        )
        assertEquals(
            CloudSync.State.SYNCING,
            CloudSync.reconcileDecision(cloudChanged = false, hasCloudInfo = false, isDirty = false),
        )
        assertEquals(
            CloudSync.State.IDLE,
            CloudSync.reconcileDecision(cloudChanged = false, hasCloudInfo = true, isDirty = false),
        )

        assertTrue(PlanBuilder.slotsForDayName("Push A").containsAll(listOf("Chest", "Shoulders", "Triceps")))
        assertTrue(PlanBuilder.slotsForDayName("Pull B").containsAll(listOf("Back", "Biceps")))
        assertTrue(PlanBuilder.slotsForDayName("Legs A").containsAll(listOf("Quadriceps", "Hamstrings", "Glutes")))
        assertTrue(PlanBuilder.slotsForDayName("Upper").containsAll(listOf("Chest", "Back", "Shoulders")))
    }

    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val l1 = a.luminance().toDouble(); val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun brandPaletteWcagContrastAndEncodedRoutesWork() {
        // Modern redesign: a deeper charcoal ground than the brand Charcoal, never lighter.
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0C1214), DarkPalette.bg)
        assertTrue(DarkPalette.bg.luminance() <= FDBrand.Charcoal.luminance())
        assertEquals(FDBrand.NeonLime, DarkPalette.accent)
        assertEquals(FDBrand.White, DarkPalette.text)
        assertEquals(FDBrand.NeonLime, LightPalette.accentFill)
        assertEquals(FDBrand.Charcoal, LightPalette.onAccentFill)

        assertTrue(contrast(DarkPalette.text, DarkPalette.bg) >= 15.0)
        assertTrue(contrast(DarkPalette.accent, DarkPalette.bg) >= 10.0)
        assertTrue(contrast(DarkPalette.error, DarkPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.text, LightPalette.card) >= 15.0)
        assertTrue(contrast(LightPalette.accent, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.accent2, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.textFaint, LightPalette.tileBottom) >= 4.5)
        assertTrue(contrast(LightPalette.warning, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.carbs, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.fat, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.water, LightPalette.card) >= 4.5)
        assertTrue(contrast(LightPalette.onAccentFill, LightPalette.accentFill) >= 10.0)

        val custom = "CUSTOM:Pre & Post / 100%"
        val route = Routes.foodAdd(custom, 42L)
        assertFalse(route.contains("CUSTOM:Pre &"))
        val encoded = route.substringAfter("meal=").substringBefore("&")
        assertEquals(custom, Routes.decodeArg(encoded))

        val autoPhoto = Routes.foodPhoto("auto", 0L)
        assertEquals("food/photo?meal=auto&day=0&cam=false", autoPhoto)
        // The Snap button, widget and app shortcut open the camera straight away.
        assertEquals("food/photo?meal=auto&day=0&cam=true", Routes.SNAP)
    }

    @Test
    fun onboardingProfileFormSaverAndUnitSwitchingWork() {
        val form = com.fitdecoded.india.ui.screens.onboarding.ProfileForm().apply {
            name = "Aarav"
            dob = java.time.LocalDate.of(1998, 5, 14).toEpochDay()
            gender = "male"
            height = "175"
            weight = "76.5"
            target = "72"
            goals = setOf(com.fitdecoded.india.domain.Goal.FAT_LOSS, com.fitdecoded.india.domain.Goal.MUSCLE_GAIN)
            location = "home"
            days = 5
            minutes = 45
            equipment = setOf("Dumbbell", "Resistance bands")
            activity = com.fitdecoded.india.domain.ActivityLevel.MODERATE
            diet = com.fitdecoded.india.domain.DietType.VEGETARIAN
            allergies = "Peanuts"
        }

        // Unit toggle preserves physical values accurately.
        form.switchUnits("imperial")
        assertEquals("imperial", form.units)
        assertEquals(175.0, form.heightCm!!, 0.5)
        assertEquals(76.5, form.weightKg!!, 0.3)
        form.switchUnits("metric")
        assertEquals("metric", form.units)
        assertEquals(175.0, form.heightCm!!, 0.5)

        // Saver round-trip preserves personal info & equipment across process kill.
        val scope = androidx.compose.runtime.saveable.SaverScope { true }
        val saved = with(com.fitdecoded.india.ui.screens.onboarding.ProfileForm.Saver) { scope.save(form) }
        val restored = com.fitdecoded.india.ui.screens.onboarding.ProfileForm.Saver.restore(saved!!)!!
        assertEquals("Aarav", restored.name)
        assertEquals(form.dob, restored.dob)
        assertEquals("home", restored.location)
        assertEquals(5, restored.days)
        assertEquals(45, restored.minutes)
        assertEquals(setOf("Dumbbell", "Resistance bands"), restored.equipment)
        assertEquals(com.fitdecoded.india.domain.DietType.VEGETARIAN, restored.diet)
        assertEquals("Peanuts", restored.allergies)
        assertEquals(2, restored.goals.size)
        val profile = restored.toProfile()
        assertEquals("Dumbbell,Resistance bands", profile.equipment)
    }

    @Test
    fun settingsMesocycleLookupAndMedReminderMasksWork() {
        val st = com.fitdecoded.india.data.prefs.Settings(planMesoWeeks = "10:6,14:8")
        assertEquals(6, st.mesocycleWeeksFor(10L))
        assertEquals(8, st.mesocycleWeeksFor(14L))
        assertEquals(null, st.mesocycleWeeksFor(99L))

        val days = com.fitdecoded.india.notify.MedReminders.parseDaysMask("1,3,5,9")
        assertEquals(setOf(1, 3, 5), days)
        assertEquals(10_000L + 15_000L, com.fitdecoded.india.notify.Alerts.extendRestEndMs(1_000L, 10_000L, 15))
        assertEquals(10_000L - 5_000L, com.fitdecoded.india.notify.Alerts.extendRestEndMs(1_000L, 10_000L, -5))
    }

    @Test fun anotherAccountCannotOpenThisPhonesData() {
        // Signed in, set up, but the data on the phone belongs to a different account: blocked (stage 5), not the app (3).
        assertEquals(5, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = true, onboarded = true, otherAccountsData = true))
        assertEquals(3, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = true, onboarded = true, otherAccountsData = false))
        // Signed out still shows sign-in first; the app lock still comes before everything.
        assertEquals(4, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = false, unlocked = false, authConfigured = true, signedIn = false, onboarded = true, otherAccountsData = true))
        assertEquals(1, resolveLaunchStage(splashDone = true, hasSettings = true, biometricLocked = true, unlocked = false, authConfigured = true, signedIn = true, onboarded = true, otherAccountsData = true))
    }
}
