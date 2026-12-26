package com.fitdecoded.india

import com.fitdecoded.india.domain.ExerciseLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseLimitsTest {
    @Test fun addsANewExercise() = assertNull(ExerciseLimits.problem(listOf(1, 2), 3, "Squat", "day"))

    @Test fun neverAddsTheSameOneTwice() =
        assertEquals("Squat is already in this day", ExerciseLimits.problem(listOf(1, 3), 3, "Squat", "day"))

    @Test fun stopsAtTheMaximum() {
        val full = (1L..ExerciseLimits.MAX_ITEMS).toList()
        assertEquals(true, ExerciseLimits.problem(full, 99, "Cat-cow stretch", "workout")!!.contains("${ExerciseLimits.MAX_ITEMS} exercises and stretches"))
        assertNull(ExerciseLimits.problem(full.drop(1), 99, "Cat-cow stretch", "workout"))
    }

    @Test fun stretchesStopAtTheirOwnLimit() {
        val m = ExerciseLimits.MAX_STRETCHES
        assertNull(ExerciseLimits.problem(listOf(1, 2), 3, "Cat Stretch", "day", isStretch = true, stretchesNow = m - 1))
        assertEquals(true, ExerciseLimits.problem(listOf(1, 2), 3, "Cat Stretch", "day", isStretch = true, stretchesNow = m)!!.contains("$m stretches"))
        assertNull(ExerciseLimits.problem(listOf(1, 2), 3, "Squat", "day", isStretch = false, stretchesNow = m))
        assertEquals(0, ExerciseLimits.stretchRoom(items = 10, stretches = m))
        assertEquals(2, ExerciseLimits.stretchRoom(items = ExerciseLimits.MAX_ITEMS - 2, stretches = 0))
        assertEquals(m, ExerciseLimits.stretchRoom(items = 3, stretches = 0))
    }

    @Test fun oldOversizedDaysGetAWarning() {
        assertEquals(true, ExerciseLimits.overLimit(34, 26)!!.contains("34 exercises"))
        assertEquals(true, ExerciseLimits.overLimit(12, 9)!!.contains("9 stretches"))
        assertNull(ExerciseLimits.overLimit(20, 6))
    }

    @Test fun daysPerWeekComesFromTheDays() {
        assertEquals(1, ExerciseLimits.perWeek(listOf(""), 1))
        assertEquals(3, ExerciseLimits.perWeek(listOf("1,3", "5", ""), 3))
        assertEquals(1, ExerciseLimits.perWeek(listOf("1", "1"), 2))
    }

    @Test fun todayOffersTheNextMealNotLogged() {
        val next = com.fitdecoded.india.ui.screens.home.nextMealToLog(com.fitdecoded.india.domain.MealType.BREAKFAST,
            setOf(com.fitdecoded.india.domain.MealType.BREAKFAST))
        assertEquals(com.fitdecoded.india.domain.MealType.MORNING_SNACK, next)
        assertEquals(com.fitdecoded.india.domain.MealType.LUNCH,
            com.fitdecoded.india.ui.screens.home.nextMealToLog(com.fitdecoded.india.domain.MealType.LUNCH, emptySet()))
        val all = com.fitdecoded.india.domain.MealType.entries.toSet()
        assertNull(com.fitdecoded.india.ui.screens.home.nextMealToLog(com.fitdecoded.india.domain.MealType.BREAKFAST, all))
    }

    @Test fun limitMessageShowsTheRealCount() {
        val old = (1L..34L).toList()
        assertEquals(true, ExerciseLimits.problem(old, 99, "Barbell Curl", "day")!!.startsWith("This day already has 34 exercises"))
    }
}
