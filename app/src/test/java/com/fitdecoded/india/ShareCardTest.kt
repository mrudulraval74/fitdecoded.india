package com.fitdecoded.india

import com.fitdecoded.india.backup.ShareCard
import com.fitdecoded.india.backup.ShareCardFactory
import com.fitdecoded.india.backup.ShareLinks
import com.fitdecoded.india.backup.ShareQuotes
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.DayNutrition
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.PersonalRecord
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.ui.components.GymQuotes
import com.fitdecoded.india.util.Dates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ShareCardTest {
    private val today = LocalDate.of(2026, 7, 26).toEpochDay()

    private fun set(day: Long, kg: Double?, reps: Int = 10, warmup: Boolean = false, exercise: Long = 1) =
        SetRow(1, day, 0, exercise, "Barbell Bench Press", "chest", "weight_reps", kg, reps, null, null, warmup, if (warmup) "warmup" else "normal")

    private fun session(day: Long, minutes: Int, name: String = "Push day") =
        WorkoutSession(name = name, epochDay = day, startedAt = 0, status = "completed", accumulatedActiveMs = minutes * 60_000L)

    private fun record(type: String, value: Double, day: Long = today) = PersonalRecord(
        exerciseId = 1, recordType = type, value = value, sessionId = 1,
        achievedAt = Dates.date(day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    )

    private fun item(name: String, kcal: Double, protein: Double = 5.0) =
        MealItem(mealId = 1, foodId = null, name = name, grams = 100.0, servingLabel = "", kcal = kcal, protein = protein, carbs = 1.0, fat = 1.0, fibre = 1.0)

    @Test fun quotesComeFromTheAppsOwnListAndStayReadable() {
        ShareQuotes.Theme.entries.forEach { theme ->
            val list = ShareQuotes.ALL.getValue(theme)
            assertTrue("$theme needs a second quote", list.size > 1)
            list.forEach {
                assertTrue("not in GymQuotes: $it", it in GymQuotes.ALL)
                assertTrue("too long to read: $it", it.length <= ShareQuotes.MAX_LENGTH)
            }
        }
    }

    @Test fun anotherQuoteGoesRoundAndNeverRunsOut() {
        val size = ShareQuotes.ALL.getValue(ShareQuotes.Theme.FOOD).size
        assertEquals(ShareQuotes.at(ShareQuotes.Theme.FOOD, 0), ShareQuotes.at(ShareQuotes.Theme.FOOD, size))
        assertEquals(ShareQuotes.at(ShareQuotes.Theme.FOOD, size - 1), ShareQuotes.at(ShareQuotes.Theme.FOOD, -1))
    }

    @Test fun captionCarriesTheStoreAndBothAccounts() {
        val text = ShareLinks.caption("Push day done.")
        assertTrue(text.startsWith("Push day done.\n"))
        assertTrue("https://play.google.com/store/apps/details?id=com.fitdecoded.india" in text)
        assertTrue("https://www.instagram.com/fitdecoded.india" in text)
        assertTrue("https://www.facebook.com/" in text)
    }

    @Test fun workoutCardLeadsWithTheBestSetAndNeverATotal() {
        val sets = listOf(set(today, 90.0, warmup = true), set(today, 60.0, reps = 6), set(today, 60.0, reps = 8), set(today, 50.0, reps = 12))
        val card = ShareCardFactory.workout(session(today, 52), sets, 1, null)
        assertEquals("Push", card.title)
        assertEquals("60 kg × 8", card.bigWithUnit)
        assertEquals("best set, barbell bench press", card.label)
        assertEquals("Push day done in 52 min. Best set: 60 kg × 8, barbell bench press.", card.caption)
        assertEquals(listOf(ShareCard.Stat("52 min", "Time"), ShareCard.Stat("3", "Sets"), ShareCard.Stat("1", "New record")), card.stats)
    }

    @Test fun bestSetReadsWellInPounds() {
        val card = ShareCardFactory.workout(session(today, 52), listOf(set(today, 135 / 2.2046226218)), 0, "imperial")
        assertEquals("135 lb × 10", card.bigWithUnit)
    }

    @Test fun setsWithoutRepsOrWeightAreNotTheBestSet() {
        assertNull(ShareCardFactory.bestSet(listOf(set(today, 80.0, reps = 0), set(today, 0.0), set(today, null))))
        assertNull(ShareCardFactory.bestSet(listOf(set(today, 80.0).copy(trackingType = "bodyweight_reps"))))
    }

    @Test fun workoutWithoutWeightsLeadsWithTime() {
        val card = ShareCardFactory.workout(session(today, 30, "Yoga session"), listOf(set(today, null)), 0, null)
        assertEquals("Yoga", card.title)
        assertEquals("30 min", card.bigWithUnit)
        assertEquals("Yoga session done in 30 min.", card.caption)
        assertFalse(card.stats.any { it.label == "Time" })
        assertEquals("Workout", ShareCardFactory.workoutWord("  "))
    }

    @Test fun recordCardPrefersTheHeaviestWeightAndShowsTheGain() {
        val history = listOf(set(today - 40, 60.0), set(today, 80.0))
        val card = ShareCardFactory.record("Barbell Bench Press (Flat)", listOf(record("est_1rm", 95.0), record("max_weight", 80.0)), history, null)!!
        assertEquals("80", card.big)
        assertEquals("kg barbell bench press", card.title)
        assertEquals("+20 kg since June", card.pill)
    }

    @Test fun gainIsLeftOutWhenItSaysNothing() {
        assertNull(ShareCardFactory.gainSince(record("max_weight", 60.0), listOf(set(today - 40, 60.0)), null))
        assertNull("one week is needed", ShareCardFactory.gainSince(record("max_weight", 80.0), listOf(set(today - 3, 60.0)), null))
        assertNull(ShareCardFactory.gainSince(record("max_reps", 20.0), listOf(set(today - 40, 60.0)), null))
        assertNull(ShareCardFactory.record("Squat", emptyList(), emptyList(), null))
    }

    @Test fun exerciseNamesKeepTheirCapitals() {
        assertEquals("T-Bar row", ShareCardFactory.exerciseWords("T-Bar Row"))
        assertEquals("HYROX sled push", ShareCardFactory.exerciseWords("HYROX Sled Push (50 m)"))
    }

    @Test fun mealIsNamedAfterItsBiggestFoods() {
        assertEquals("Paneer bhurji & roti", ShareCardFactory.dishName(listOf(item("Roti (whole wheat)", 120.0), item("Paneer bhurji", 300.0))))
        assertEquals("Chole masala with extra onions", ShareCardFactory.dishName(listOf(item("Chole masala with extra onions", 300.0), item("Bhature", 200.0))))
        assertEquals("My meal", ShareCardFactory.dishName(emptyList()))
    }

    @Test fun weekCountsDaysAndAveragesOnlyLoggedFood() {
        val card = ShareCardFactory.week(
            today, listOf(session(today, 40), session(today, 20), session(today - 2, 60), session(today - 9, 60)),
            listOf(DayNutrition(today, 2000.0, 100.0, 0.0, 0.0, 0.0, 3), DayNutrition(today - 1, 1800.0, 80.0, 0.0, 0.0, 0.0, 3)),
            listOf(ActivityEntry(epochDay = today, type = "steps", steps = 6000)),
        )!!
        assertEquals("2", card.big)
        assertEquals("Two strong days", card.title)
        assertEquals(listOf(ShareCard.Stat("90 g", "protein a day"), ShareCard.Stat("6,000", "steps")), card.stats)
        assertEquals(7, card.week.size)
        assertEquals(1f, card.week.last().second)
        assertEquals("20 to ${Dates.fmtShort(today)}", card.date)
    }

    @Test fun emptyWeekHasNoCard() = assertNull(ShareCardFactory.week(today, emptyList(), emptyList(), emptyList()))

    @Test fun streakWordsFitOneAndManyDays() {
        assertEquals("day done, many to come", ShareCardFactory.streak(1).label)
        assertEquals("days in a row, still going", ShareCardFactory.streak(21).label)
    }

    @Test fun privateNumbersAreNotOnTheCardUntilSwitchedOn() {
        val full = ShareCardFactory.streak(1).copy(big = "−4.2 kg", caption = "−4.2 kg in 60 days")
        val card = ShareCardFactory.progress(60, "of tracking my progress", 0, ShareCard.PrivateVersion("Show my weight", full), "fitdecoded_weight")
        assertNotNull(card.private)
        assertFalse("kg" in card.spoken(emptySet(), null))
        assertFalse("kg" in card.caption)
    }

    @Test fun hiddenDetailsAreNotReadOut() {
        val card = ShareCardFactory.meal("Lunch", listOf(item("Dal", 300.0, 18.0)), null)
        assertTrue("Carbs" in card.spoken(emptySet(), null))
        assertFalse("Carbs" in card.spoken(setOf("Carbs"), null))
    }
}
