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
}
