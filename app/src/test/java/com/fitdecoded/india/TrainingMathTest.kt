package com.fitdecoded.india

import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.data.repo.hasRecordedSetData
import com.fitdecoded.india.domain.NutritionMath
import com.fitdecoded.india.domain.TrainingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingMathTest {
    private fun row(w: Double?, r: Int?, session: Long = 1, warm: Boolean = false, type: String = "weight_reps", dur: Int? = null, dist: Double? = null) =
        SetRow(session, 0, session * 1000, 7, "Bench", "Chest", type, w, r, dur, dist, warm)

    @Test fun volumeIsSumOfWeightTimesReps() {
        val sets = listOf(row(100.0, 5), row(100.0, 5), row(90.0, 8))
        assertEquals(1720.0, TrainingMath.volume(sets), 0.001)
    }

    @Test fun volumeExcludesWarmupsBodyweightAndCardio() {
        val sets = listOf(
            row(40.0, 10, warm = true), row(100.0, 5),
            row(null, 15, type = "bodyweight_reps"), row(null, null, type = "distance_duration", dur = 600, dist = 2000.0),
        )
        assertEquals(500.0, TrainingMath.volume(sets), 0.001)
    }

    @Test fun epley1rm() {
        assertEquals(116.67, TrainingMath.estimated1rm(100.0, 5)!!, 0.01)
        assertEquals(100.0, TrainingMath.estimated1rm(100.0, 1)!!, 0.001)
        assertNull(TrainingMath.estimated1rm(100.0, 20))
        assertNull(TrainingMath.estimated1rm(0.0, 5))
    }

    @Test fun personalRecordsFromHistory() {
        val history = listOf(row(80.0, 10, 1), row(100.0, 3, 2), row(90.0, 6, 2))
        val prs = TrainingMath.personalRecords(7, history).associateBy { it.recordType }
        assertEquals(100.0, prs["max_weight"]!!.value, 0.0)
        assertEquals(10.0, prs["max_reps"]!!.value, 0.0)
        assertEquals(setOf("max_weight", "max_reps", "est_1rm", "max_volume"), prs.keys)
    }

    @Test fun estimatedOneRepMaxPicksBestSet() {
        val history = listOf(row(80.0, 10, 1), row(100.0, 3, 2), row(90.0, 6, 2))
        val e1rm = TrainingMath.personalRecords(7, history).first { it.recordType == "est_1rm" }
        // 80*(1+10/30)=106.67, 100*(1+3/30)=110, 90*(1+6/30)=108 -> 110
        assertEquals(110.0, e1rm.value, 0.01)
        assertEquals(2L, e1rm.sessionId)
    }

    @Test fun maxVolumeSessionIdentified() {
        val history = listOf(row(80.0, 10, 1), row(100.0, 3, 2), row(90.0, 6, 2))
        val v = TrainingMath.personalRecords(7, history).first { it.recordType == "max_volume" }
        assertEquals(840.0, v.value, 0.001) // session 2: 300 + 540
        assertEquals(2L, v.sessionId)
    }

    @Test fun progressionAddsWeightWhenAllSetsHitTop() {
        val p = TrainingMath.progression(listOf(row(60.0, 12), row(60.0, 12), row(60.0, 12)), 8, 12, isLowerBody = false)!!
        assertEquals(62.5, p.suggestedWeightKg!!, 0.001)
    }

    @Test fun progressionLowerBodyUsesBiggerJump() {
        val p = TrainingMath.progression(listOf(row(100.0, 8), row(100.0, 8)), 5, 8, isLowerBody = true)!!
        assertEquals(105.0, p.suggestedWeightKg!!, 0.001)
    }

    @Test fun progressionHoldsWeightWhenRepsBelowRange() {
        val p = TrainingMath.progression(listOf(row(60.0, 8), row(60.0, 6)), 8, 12, isLowerBody = false)!!
        assertEquals(60.0, p.suggestedWeightKg!!, 0.001)
        assertTrue(p.reason.contains("Keep this weight"))
    }

    @Test fun progressionAimsForMoreRepsInRange() {
        val p = TrainingMath.progression(listOf(row(60.0, 10), row(60.0, 9)), 8, 12, isLowerBody = false)!!
        assertEquals(60.0, p.suggestedWeightKg!!, 0.001)
        assertEquals(10, p.suggestedReps.first)
    }

    @Test fun noProgressionWithoutHistory() {
        assertNull(TrainingMath.progression(emptyList(), 8, 12, false))
    }

    @Test fun portionScaling() {
        val m = NutritionMath.forPortion(150.0, 130.0, 2.7, 28.2, 0.3, 0.4)
        assertEquals(195.0, m.kcal, 0.001)
        assertEquals(4.05, m.protein, 0.001)
    }

    @Test fun recipePerServing() {
        val paneer = 200.0 to NutritionMath.forPortion(200.0, 265.0, 18.3, 1.2, 20.8, 0.0)
        val peas = 100.0 to NutritionMath.forPortion(100.0, 81.0, 5.4, 14.5, 0.4, 5.7)
        val r = NutritionMath.recipe(listOf(paneer, peas), 2.0)
        assertEquals(611.0, r.total.kcal, 0.001)
        assertEquals(305.5, r.perServing.kcal, 0.001)
        assertEquals(150.0, r.gramsPerServing, 0.001)
    }

    @Test(expected = IllegalArgumentException::class) fun recipeRejectsZeroServings() {
        NutritionMath.recipe(emptyList(), 0.0)
    }

    @Test fun macroSplitSumsToOne() {
        val (p, c, f) = NutritionMath.macroSplit(NutritionMath.Macros(500.0, 25.0, 50.0, 20.0, 5.0))
        assertEquals(1.0, p + c + f, 0.0001)
        assertEquals(100.0 / 480.0, p, 0.0001)
    }

    @Test fun recordedSetDataRejectsBlankSets() {
        assertFalse(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, completed = true)))
        assertFalse(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, weightKg = 0.0, reps = 0, completed = true)))
        assertTrue(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, weightKg = 60.0, reps = 10, completed = true)))
        assertTrue(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, reps = 15, completed = true)))
        assertTrue(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, durationSec = 45, completed = true)))
        assertTrue(hasRecordedSetData(WorkoutSet(workoutExerciseId = 1, setIndex = 1, distanceM = 500.0, completed = true)))
    }

    @Test fun progressionSupportsImperialLbIncrements() {
        val lastLb135 = 135.0 * 0.45359237
        val upperImp = TrainingMath.progression(listOf(row(lastLb135, 10), row(lastLb135, 10)), 8, 10, isLowerBody = false, unitSys = "imperial")!!
        assertTrue(upperImp.reason.contains("140 lb"))
        assertEquals(140.0 * 0.45359237, upperImp.suggestedWeightKg!!, 0.2)

        val lowerImp = TrainingMath.progression(listOf(row(lastLb135, 8)), 5, 8, isLowerBody = true, unitSys = "imperial")!!
        assertTrue(lowerImp.reason.contains("145 lb"))
    }
}
