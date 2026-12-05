package com.fitdecoded.india

import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.Goal.*
import com.fitdecoded.india.domain.GoalMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalMixTest {
    @Test fun singleGoalIsItsOwnPlan() {
        Goal.entries.forEach { assertEquals(it, GoalMix.planGoal(setOf(it))) }
        assertNull(GoalMix.note(setOf(FAT_LOSS)))
    }

    @Test fun muscleAndWeightGainMeansSurplus() {
        assertEquals(MUSCLE_GAIN, GoalMix.planGoal(setOf(MUSCLE_GAIN, WEIGHT_GAIN)))
        assertEquals(MUSCLE_GAIN, GoalMix.planGoal(setOf(MUSCLE_GAIN, WEIGHT_GAIN, GENERAL_FITNESS)))
    }

    @Test fun fatLossWithMuscleOrStrengthIsRecomposition() {
        assertEquals(RECOMPOSITION, GoalMix.planGoal(setOf(FAT_LOSS, MUSCLE_GAIN)))
        assertEquals(RECOMPOSITION, GoalMix.planGoal(setOf(FAT_LOSS, STRENGTH)))
        assertNotNull(GoalMix.note(setOf(FAT_LOSS, MUSCLE_GAIN)))
    }

    @Test fun contradictoryGoalsAreExplained() {
        assertEquals(RECOMPOSITION, GoalMix.planGoal(setOf(FAT_LOSS, WEIGHT_GAIN)))
        assertTrue(GoalMix.note(setOf(FAT_LOSS, WEIGHT_GAIN))!!.contains("opposite"))
    }

    @Test fun fatLossWithFitnessStaysDeficit() {
        assertEquals(FAT_LOSS, GoalMix.planGoal(setOf(FAT_LOSS, GENERAL_FITNESS)))
    }

    @Test fun encodeRoundTrip() {
        val goals = setOf(STRENGTH, MUSCLE_GAIN, WEIGHT_GAIN)
        assertEquals(goals, GoalMix.selected(GoalMix.planGoal(goals).name, GoalMix.encode(goals)))
    }

    @Test fun readsOlderPrimaryPlusSecondaryFormat() {
        assertEquals(setOf(MUSCLE_GAIN, STRENGTH), GoalMix.selected("MUSCLE_GAIN", "STRENGTH"))
        assertEquals(setOf(FAT_LOSS), GoalMix.selected("FAT_LOSS", null))
    }

    @Test fun strengthPlusSizeGetsMixedScheme() {
        assertTrue(GoalMix.strengthAndSize(setOf(STRENGTH, MUSCLE_GAIN)))
        assertFalse(GoalMix.strengthAndSize(setOf(STRENGTH)))
        assertFalse(GoalMix.strengthAndSize(setOf(MUSCLE_GAIN, WEIGHT_GAIN)))
    }
}
