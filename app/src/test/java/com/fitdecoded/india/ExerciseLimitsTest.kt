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
}
