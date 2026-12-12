package com.fitdecoded.india

import com.fitdecoded.india.domain.WorkoutNaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutNamingTest {
    @Test fun emptyStaysGeneric() = assertEquals("Workout", WorkoutNaming.suggest(emptyList()))
    @Test fun singleMuscle() = assertEquals("Chest", WorkoutNaming.suggest(listOf("Chest", "Chest")))
    @Test fun mostTrainedFirst() = assertEquals("Chest & Triceps", WorkoutNaming.suggest(listOf("Triceps", "Chest", "Chest")))
    @Test fun threeMuscles() = assertEquals("Back, Biceps & Abs", WorkoutNaming.suggest(listOf("Back", "Biceps", "Abs")))
    @Test fun manyIsFullBody() = assertEquals("Full body", WorkoutNaming.suggest(listOf("Chest", "Back", "Quadriceps", "Shoulders")))
    @Test fun genericDetection() {
        assertTrue(WorkoutNaming.isGeneric("Workout"))
        assertTrue(WorkoutNaming.isGeneric(" workout "))
        assertTrue(WorkoutNaming.isGeneric(""))
        assertFalse(WorkoutNaming.isGeneric("Push day"))
    }
}

class ExerciseMusclesTest {
    @Test fun primaryFullSecondaryHalf() {
        val s = com.fitdecoded.india.domain.ExerciseMuscles.scores("Chest", "Triceps, Shoulders")
        assertEquals(1f, s["Chest"])
        assertEquals(0.5f, s["Triceps"])
        assertEquals(0.5f, s["Shoulders"])
        assertEquals(3, s.size)
    }
    @Test fun cardioHasNoRegions() = assertTrue(com.fitdecoded.india.domain.ExerciseMuscles.scores("Cardio", "").isEmpty())
    @Test fun fullBodyLightsAll() = assertEquals(11, com.fitdecoded.india.domain.ExerciseMuscles.scores("Full body", "").size)
}
