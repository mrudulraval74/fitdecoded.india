package com.fitdecoded.india

import com.fitdecoded.india.data.seed.ExerciseSeed
import com.fitdecoded.india.data.seed.ExerciseSeedExtra
import com.fitdecoded.india.data.seed.OpenExercises
import com.fitdecoded.india.data.seed.Seeder
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.ui.screens.train.youtubeTutorialUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLibraryTest {
    private val open = OpenExercises.parse(java.io.File("src/main/assets/${OpenExercises.ASSET}").readText())
    private val all = Seeder.builtInExercises(open.map { it.exercise })

    @Test fun namesAreUnique() {
        assertEquals("duplicate exercise names", all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.size >= 900)
    }

    @Test fun openLibraryIsLargeWithCardioAndDemoPhotos() {
        assertTrue(open.size >= 850)
        assertTrue(all.count { it.primaryMuscle == "Cardio" } >= 40)
        assertTrue(open.count { it.images.size == 2 } >= 800)
        open.flatMap { it.images }.forEach { assertTrue(it, it.startsWith("https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/") && it.endsWith(".jpg")) }
    }

    @Test fun planBuilderStillPrefersCuratedExercisesWithTheFullLibrary() {
        val lib = all.mapIndexed { i, e -> e.copy(id = i + 1L) }
        val c = PlanBuilder.Choices(setOf(Goal.MUSCLE_GAIN), "intermediate", 4, 60, "gym", emptySet())
        val plan = PlanBuilder.rulesPlan(c, lib)
        assertEquals(4, plan.days.size)
        val items = plan.days.flatMap { it.items }
        assertTrue(items.none { it.exercise.trackingType == "distance_duration" })
        assertTrue(items.count { it.exercise.name.lowercase() in Seeder.curatedNames } * 10 >= items.size * 8)
        assertTrue(PlanBuilder.aiCandidates(lib).size <= 260)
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

    @Test fun everyListedStretchIsInTheLibraryAndTimed() {
        val S = com.fitdecoded.india.domain.Stretches
        val byName = all.associateBy { it.name }
        (S.STRETCHES + S.FLOWS + S.LIBRARY_STRETCHES + S.LIBRARY_MOBILITY).forEach { n -> assertTrue("missing $n", n in byName) }
        (S.STRETCHES + S.LIBRARY_STRETCHES - S.WARMUPS.toSet()).forEach { n -> assertEquals(n, "duration", byName.getValue(n).trackingType) }
    }

    @Test fun cooldownsUseLibraryStretchesToo() {
        val S = com.fitdecoded.india.domain.Stretches
        val lib = all.mapIndexed { i, e -> e.copy(id = i + 1L) }
        val worked = lib.filter { it.name in setOf("Barbell Curl", "Hammer Curl", "Wrist Curl") }
        val picks = S.forWorkout(worked, lib, 4)
        assertEquals(4, picks.size)
        assertTrue(picks.toString(), picks.all { S.isYogaOrStretch(it) && it.name !in S.LIBRARY_MOBILITY })
        // Library stretches never land in a strength slot of a built plan.
        val plan = PlanBuilder.rulesPlan(PlanBuilder.Choices(setOf(Goal.MUSCLE_GAIN), "intermediate", 4, 60, "gym", emptySet()), lib)
        plan.days.forEach { d -> assertTrue(d.items.drop(1).dropLast(3).none { S.isYogaOrStretch(it.exercise) }) }
    }

    @Test fun youtubeLinkIsAnEncodedSearch() {
        assertEquals("https://www.youtube.com/results?search_query=Farmer%27s+Walk+exercise+proper+form+tutorial", youtubeTutorialUrl("Farmer's Walk"))
    }
}
