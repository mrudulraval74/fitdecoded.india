package com.fitdecoded.india

import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.Meal
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.domain.DailyLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyLogTest {
    private fun item(meal: Long, name: String, kcal: Double, p: Double, c: Double = 0.0, f: Double = 0.0) =
        MealItem(mealId = meal, foodId = null, name = name, grams = 100.0, servingLabel = "1 bowl", kcal = kcal, protein = p, carbs = c, fat = f, fibre = 1.0)

    private fun set(session: Long, day: Long, ex: Long, name: String, w: Double?, r: Int?, warm: Boolean = false, type: String = "weight_reps", dur: Int? = null) =
        SetRow(session, day, session * 1000, ex, name, "Chest", type, w, r, dur, null, warm)

    @Test fun groupsMealsAndTotalsPerDayNewestFirst() {
        val meals = listOf(
            Meal(id = 1, epochDay = 10, mealType = "BREAKFAST", timestamp = 1),
            Meal(id = 2, epochDay = 10, mealType = "CUSTOM", customName = "Post-workout", timestamp = 2),
            Meal(id = 3, epochDay = 11, mealType = "DINNER", timestamp = 3),
        )
        val items = listOf(
            item(1, "Poha", 250.0, 6.0, 45.0, 5.0), item(1, "Chai", 90.0, 3.0, 12.0, 3.0),
            item(2, "Whey", 120.0, 24.0, 3.0, 1.5), item(3, "Dal rice", 450.0, 18.0, 70.0, 10.0),
        )
        val days = DailyLog.build(meals, items, emptyList(), emptyList())
        assertEquals(listOf(11L, 10L), days.map { it.epochDay })
        val d10 = days[1]
        assertEquals(listOf("Breakfast", "Post-workout"), d10.meals.map { it.label })
        assertEquals(460.0, d10.totals.kcal, 0.001)
        assertEquals(33.0, d10.totals.protein, 0.001)
        assertEquals(340.0, d10.meals[0].totals.kcal, 0.001)
        assertTrue(d10.workouts.isEmpty())
    }

    @Test fun summarisesExercisesPerWorkoutExcludingWarmups() {
        val sessions = listOf(WorkoutSession(id = 5, name = "Push", epochDay = 20, startedAt = 0, status = "completed", accumulatedActiveMs = 45 * 60_000L))
        val sets = listOf(
            set(5, 20, 1, "Bench", 40.0, 10, warm = true), set(5, 20, 1, "Bench", 60.0, 8), set(5, 20, 1, "Bench", 70.0, 6),
            set(5, 20, 2, "Plank", null, null, type = "duration", dur = 90),
        )
        val day = DailyLog.build(emptyList(), emptyList(), sessions, sets).single()
        assertFalse(day.hasFood)
        val w = day.workouts.single()
        assertEquals(45L, w.activeMinutes)
        val bench = w.exercises.first { it.name == "Bench" }
        assertEquals(2, bench.sets); assertEquals(14, bench.reps)
        assertEquals(70.0, bench.topWeightKg!!, 0.001); assertEquals(900.0, bench.volumeKg, 0.001)
        val plank = w.exercises.first { it.name == "Plank" }
        assertNull(plank.topWeightKg)
        assertEquals("1 set · 1 min 30 s", DailyLog.exerciseSummary(plank))
        assertEquals("2 sets · 14 reps · top 70 kg", DailyLog.exerciseSummary(bench))
    }

    @Test fun skipsEmptyMealsAndKeepsActivityOnlyDays() {
        val meals = listOf(Meal(id = 1, epochDay = 30, mealType = "LUNCH"))
        val acts = listOf(ActivityEntry(epochDay = 31, type = "walking", steps = 8000, activeKcal = 210.0))
        val days = DailyLog.build(meals, emptyList(), emptyList(), emptyList(), acts)
        assertEquals(listOf(31L), days.map { it.epochDay })
        assertEquals(210.0, days.single().activeKcal!!, 0.001)
        assertEquals("8000 steps · 210 kcal", DailyLog.activitySummary(days.single().activities.single()))
    }
}
