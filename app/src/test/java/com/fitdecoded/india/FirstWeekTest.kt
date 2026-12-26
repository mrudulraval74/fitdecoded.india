package com.fitdecoded.india

import com.fitdecoded.india.domain.FirstWeek
import com.fitdecoded.india.domain.FirstWeek.Facts
import com.fitdecoded.india.domain.FirstWeek.Show
import com.fitdecoded.india.domain.FirstWeek.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstWeekTest {
    private val start = 20_000L

    @Test fun newUserHighlightsFirstStep() {
        val (s, save) = FirstWeek.highlight(Facts(), start, 0L, null)
        assertEquals(Step.MEAL, s); assertTrue(save)
    }

    @Test fun stepsAlreadyDoneAreTickedAndSkipped() {
        val f = Facts(mealLogged = true, reminderOn = true)
        val (s, _) = FirstWeek.highlight(f, start, 0L, null)
        assertEquals(Step.WATER, s)
        val v = FirstWeek.view(f, start, start, s)
        assertEquals(setOf(Step.MEAL, Step.REMINDER), v.done)
        assertEquals("2 of 7 done", v.countLabel)
    }

    @Test fun onlyOneNewStepPerDay() {
        // Meal was today's step and is now done: it stays today's step, marked done, until tomorrow.
        val f = Facts(mealLogged = true, waterLogged = true)
        val (s, save) = FirstWeek.highlight(f, start, start, Step.MEAL.key)
        assertEquals(Step.MEAL, s); assertFalse(save)
        assertTrue(FirstWeek.view(f, start, start, s).todayDone)
        // Next day the first unfinished step is picked.
        assertEquals(Step.WORKOUT, FirstWeek.highlight(f, start + 1, start, Step.MEAL.key).first)
    }

    @Test fun healthLimitLeavesOutWorkout() {
        val f = Facts(healthLimit = true, mealLogged = true, waterLogged = true)
        assertFalse(Step.WORKOUT in FirstWeek.steps(f))
        assertEquals(Step.WEIGHT, FirstWeek.highlight(f, start, 0L, null).first)
        assertEquals(6, FirstWeek.view(f, start, start, null).total)
        // A saved workout pick is dropped when the limit appears.
        assertEquals(Step.WEIGHT, FirstWeek.highlight(f, start, start, Step.WORKOUT.key).first)
    }

    @Test fun allDoneHasNoHighlightAndShowsEnd() {
        val f = Facts(true, true, true, true, true, true, true)
        assertNull(FirstWeek.highlight(f, start, 0L, null).first)
        val v = FirstWeek.view(f, start, start, null)
        assertTrue(v.allDone)
        assertEquals(Show.END, FirstWeek.show(start, start + 2, v.allDone, false, false, 0L, true))
        assertEquals(Show.END, FirstWeek.show(start, start + 2, v.allDone, false, false, start + 2, true))
        assertEquals(Show.NONE, FirstWeek.show(start, start + 3, v.allDone, false, false, start + 2, true))
    }

    @Test fun cardEndsAfterFourteenDays() {
        assertEquals(Show.CARD, FirstWeek.show(start, start + 13, false, false, false, 0L, true)) // day 14
        assertEquals(Show.END, FirstWeek.show(start, start + 14, false, false, false, 0L, true))  // day 15: well done once
        assertEquals(Show.NONE, FirstWeek.show(start, start + 15, false, false, false, start + 14, true))
    }

    @Test fun existingUsersHiddenFinishedAndTourNeverShow() {
        assertEquals(Show.NONE, FirstWeek.show(0L, start, false, false, false, 0L, true))
        assertEquals(Show.NONE, FirstWeek.show(start, start, false, true, false, 0L, true))
        assertEquals(Show.NONE, FirstWeek.show(start, start, false, false, true, 0L, true))
        assertEquals(Show.NONE, FirstWeek.show(start, start, false, false, false, 0L, false))
    }

    @Test fun stepTitlesAreShort() {
        Step.entries.forEach { assertTrue(it.title, it.title.split(' ').size <= 6) }
    }
}
