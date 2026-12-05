package com.fitdecoded.india

import com.fitdecoded.india.data.seed.ExerciseSeed
import com.fitdecoded.india.data.seed.ExerciseSeedExtra
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.ui.screens.train.youtubeTutorialUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLibraryTest {
    private val all = ExerciseSeed.all + ExerciseSeedExtra.all

    @Test fun namesAreUnique() {
        assertEquals("duplicate exercise names", all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.size >= 120)
    }

    @Test fun everyExerciseIsWellFormed() {
        val tracking = setOf("weight_reps", "bodyweight_reps", "duration", "distance_duration")
        all.forEach { e ->
            assertTrue(e.name, e.primaryMuscle in MUSCLE_GROUPS)
            e.secondaryMuscles.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { assertTrue("${e.name}: $it", it in MUSCLE_GROUPS) }
            assertTrue(e.name, e.difficulty in setOf("beginner", "intermediate", "advanced"))
            assertTrue(e.name, e.trackingType in tracking)
            assertTrue(e.name, e.repRangeMin in 1..e.repRangeMax && e.defaultSets > 0 && e.restSeconds >= 0)
            assertTrue(e.name, e.instructions.isNotBlank() && e.safetyTips.isNotBlank() && e.description.isNotBlank())
        }
    }

    @Test fun youtubeLinkIsAnEncodedSearch() {
        assertEquals("https://www.youtube.com/results?search_query=Farmer%27s+Walk+exercise+proper+form+tutorial", youtubeTutorialUrl("Farmer's Walk"))
    }
}
