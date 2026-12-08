package com.fitdecoded.india

import com.fitdecoded.india.data.seed.ExerciseSeed
import com.fitdecoded.india.data.seed.ExerciseSeedExtra
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.PlanBuilder.Choices
import com.fitdecoded.india.domain.PlanBuilder.RawItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanBuilderTest {
    private val library = (ExerciseSeed.all + ExerciseSeedExtra.all).mapIndexed { i, e -> e.copy(id = i + 1L) }
    private fun gym(days: Int, exp: String = "intermediate", goals: Set<Goal> = setOf(Goal.MUSCLE_GAIN), minutes: Int = 60) =
        Choices(goals, exp, days, minutes, "gym", emptySet())

    @Test fun buildsTheRequestedNumberOfDaysForEverySchedule() {
        for (d in 2..6) for (exp in listOf("beginner", "intermediate", "advanced")) {
            val p = PlanBuilder.rulesPlan(gym(d, exp), library)
            assertEquals("$d days $exp", d, p.days.size)
            p.days.forEach { day -> assertTrue("${day.name} has ${day.items.size}", day.items.size >= 3) }
        }
    }

    @Test fun sessionLengthControlsExerciseCount() {
        val short = PlanBuilder.rulesPlan(gym(4, minutes = 30), library).days.first().items.size
        val long = PlanBuilder.rulesPlan(gym(4, minutes = 90), library).days.first().items.size
        assertTrue("$short vs $long", short < long)
    }

    @Test fun beginnersGetNoAdvancedExercises() {
        PlanBuilder.rulesPlan(gym(3, "beginner"), library).days.flatMap { it.items }.forEach {
            assertEquals(it.exercise.name, "beginner", it.exercise.difficulty)
        }
    }

    @Test fun homeBodyweightUsesOnlyBodyweightMoves() {
        val c = Choices(setOf(Goal.FAT_LOSS), "beginner", 3, 45, "home", setOf("Bodyweight only"))
        val items = PlanBuilder.rulesPlan(c, library).days.flatMap { it.items }
        assertTrue(items.isNotEmpty())
        items.forEach { assertTrue(it.exercise.name, it.exercise.equipment in setOf("Bodyweight", "None", "Box")) }
        assertTrue(items.none { "Pull-up" in it.exercise.name || "Chin-up" in it.exercise.name })
    }

    @Test fun kneeLimitationRemovesSquatsAndLunges() {
        val c = gym(4).copy(limitations = "bad knee")
        PlanBuilder.rulesPlan(c, library).days.flatMap { it.items }.forEach {
            val n = it.exercise.name.lowercase()
            assertTrue(n, listOf("squat", "lunge", "jump").none { w -> w in n })
        }
    }

    @Test fun strengthGoalUsesLowRepsOnCompounds() {
        val first = PlanBuilder.rulesPlan(gym(4, goals = setOf(Goal.STRENGTH)), library).days.first().items.first()
        assertEquals(4, first.repMin); assertEquals(6, first.repMax)
    }

    @Test fun focusMuscleGetsExtraWork() {
        val base = PlanBuilder.rulesPlan(gym(4), library).days.flatMap { it.items }.count { it.exercise.primaryMuscle == "Biceps" }
        val focused = PlanBuilder.rulesPlan(gym(4).copy(focus = setOf("Biceps")), library).days.flatMap { it.items }.count { it.exercise.primaryMuscle == "Biceps" }
        assertTrue("$base vs $focused", focused > base)
    }

    @Test fun validateKeepsOnlyLibraryExercisesAndClampsNumbers() {
        val c = gym(2)
        val days = listOf(
            "Day A" to listOf(RawItem("Barbell Bench Press", 9, 0, 500, 5), RawItem("Made-up Exercise", 3, 8, 12, 90), RawItem("pull-up", 3, 6, 10, 120)),
            "Day B" to listOf(RawItem("Deadlift", 3, 5, 5, 180), RawItem("Plank", 3, 30, 60, 60)),
        )
        val d = PlanBuilder.validate(c, "My plan", days, listOf("ok"), library, "AI")
        assertNotNull(d)
        val a = d!!.days.first().items
        assertEquals(listOf("Barbell Bench Press", "Pull-up"), a.map { it.exercise.name })
        assertEquals(6, a.first().sets); assertEquals(1, a.first().repMin); assertEquals(100, a.first().repMax); assertEquals(30, a.first().restSeconds)
    }

    @Test fun validateRejectsPlansWithTooFewDays() {
        val days = listOf("Only" to listOf(RawItem("Deadlift", 3, 5, 5, 180), RawItem("Plank", 3, 30, 60, 60)))
        assertNull(PlanBuilder.validate(gym(5), "x", days, emptyList(), library, "AI"))
    }

    @Test fun nextNonEmptyPlanDaySkipsRestAndEmptyDays() {
        val days = listOf(
            com.fitdecoded.india.data.db.PlanDay(id = 1, planId = 1, name = "Push", orderIndex = 0, isRestDay = true),
            com.fitdecoded.india.data.db.PlanDay(id = 2, planId = 1, name = "Empty Day", orderIndex = 1, isRestDay = false),
            com.fitdecoded.india.data.db.PlanDay(id = 3, planId = 1, name = "Pull", orderIndex = 2, isRestDay = false),
        )
        assertNull(com.fitdecoded.india.domain.WorkoutRecommender.nextNonEmptyPlanDay(days, { 0 }, emptyList()))
        val picked = com.fitdecoded.india.domain.WorkoutRecommender.nextNonEmptyPlanDay(days, { if (it == 3L) 4 else 0 }, emptyList())
        assertEquals(3L, picked?.id)
    }

    @Test fun curatedResistanceExercisesBeatStretchesInPicker() {
        val mixed = library + listOf(
            com.fitdecoded.india.data.db.Exercise(id = 900L, name = "Ankle Circles", description = "Ankle mobility stretch", primaryMuscle = "Calves", secondaryMuscles = "", equipment = "Bodyweight", difficulty = "beginner", instructions = "", safetyTips = "", trackingType = "weight_reps"),
            com.fitdecoded.india.data.db.Exercise(id = 901L, name = "90/90 Hamstring", description = "Static stretch", primaryMuscle = "Hamstrings", secondaryMuscles = "", equipment = "Bodyweight", difficulty = "beginner", instructions = "", safetyTips = "", trackingType = "weight_reps"),
        )
        val curated = com.fitdecoded.india.data.seed.Seeder.curatedNames
        val sorted = mixed.filter { it.primaryMuscle == "Hamstrings" }
            .sortedWith(compareByDescending<com.fitdecoded.india.data.db.Exercise> { it.name.lowercase() in curated })
        assertTrue(sorted.first().name != "90/90 Hamstring")
    }

    @Test fun defaultTemplateWeekdaysDistributeAcrossWeek() {
        assertEquals(listOf("1", "3", "5"), (0 until 3).map { com.fitdecoded.india.data.repo.defaultWeekdaysFor(3, it) })
        assertEquals(listOf("1", "2", "4", "5"), (0 until 4).map { com.fitdecoded.india.data.repo.defaultWeekdaysFor(4, it) })
        assertEquals(listOf("1", "4"), (0 until 2).map { com.fitdecoded.india.data.repo.defaultWeekdaysFor(2, it) })
    }
}
