package com.fitdecoded.india

import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.ui.components.regroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/** Editing one set must only redraw its own exercise card, which relies on the other groups keeping their List instance. */
class SmoothLoggingTest {
    private fun set(id: Long, exercise: Long, kg: Double) = WorkoutSet(id = id, workoutExerciseId = exercise, setIndex = 0, weightKg = kg)

    @Test fun `only the changed group gets a new list`() {
        val first = regroup(emptyMap(), listOf(set(1, 10, 40.0), set(2, 10, 40.0), set(3, 20, 60.0))) { it.workoutExerciseId }
        val second = regroup(first, listOf(set(1, 10, 42.5), set(2, 10, 40.0), set(3, 20, 60.0))) { it.workoutExerciseId }
        assertNotSame(first[10L], second[10L])
        assertEquals(42.5, second[10L]!!.first().weightKg!!, 0.0)
        assertSame(first[20L], second[20L])
    }

    @Test fun `added and removed rows are picked up`() {
        val first = regroup(emptyMap(), listOf(set(1, 10, 40.0), set(2, 20, 40.0))) { it.workoutExerciseId }
        val second = regroup(first, listOf(set(1, 10, 40.0), set(4, 10, 40.0))) { it.workoutExerciseId }
        assertEquals(listOf(1L, 4L), second[10L]!!.map { it.id })
        assertEquals(setOf(10L), second.keys)
    }
}
