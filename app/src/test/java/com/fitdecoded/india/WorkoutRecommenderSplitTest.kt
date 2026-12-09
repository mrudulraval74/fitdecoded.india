package com.fitdecoded.india

import com.fitdecoded.india.domain.WorkoutRecommender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WorkoutRecommenderSplitTest {
    private val splits = listOf(
        "Push" to listOf("Chest", "Shoulders", "Triceps"),
        "Pull" to listOf("Back", "Biceps", "Forearms"),
        "Legs" to listOf("Quadriceps", "Hamstrings", "Glutes", "Calves"),
    )

    @Test fun legsDoNotWinJustBecauseTheyHaveMoreMuscles() {
        // Biceps trained yesterday, nothing else logged: Push and Legs are equally fresh, so Legs must not win by count.
        val hours = mapOf("Biceps" to 20.0)
        val pick = WorkoutRecommender.pickSplit(splits, { it != "Biceps" }, { hours[it] }, null)
        assertEquals("Push", pick.first)
    }

    @Test fun recentlyTrainedSplitIsNotSuggestedAgain() {
        val hours = mapOf("Biceps" to 20.0, "Back" to 20.0, "Forearms" to 20.0)
        val pick = WorkoutRecommender.pickSplit(splits, { it !in hours }, { hours[it] }, "Pull")
        assertNotEquals("Pull", pick.first)
    }

    @Test fun leastRecentlyTrainedSplitWins() {
        // Push done 3 days ago, Pull 2 days ago, legs never: legs are now due.
        val hours = mapOf("Chest" to 72.0, "Shoulders" to 72.0, "Triceps" to 72.0, "Back" to 48.0, "Biceps" to 48.0, "Forearms" to 48.0)
        val pick = WorkoutRecommender.pickSplit(splits, { true }, { hours[it] }, "Pull")
        assertEquals("Legs", pick.first)
    }

    @Test fun legsTrainedYesterdayAreNotSuggested() {
        val legs = listOf("Quadriceps", "Hamstrings", "Glutes", "Calves")
        val pick = WorkoutRecommender.pickSplit(splits, { it !in legs }, { if (it in legs) 20.0 else null }, "Legs")
        assertNotEquals("Legs", pick.first)
    }
}
