package com.fitdecoded.india

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.HealthScreening.Input
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthScreeningTest {
    private fun screen(i: Input) = HealthScreening.screen(i)

    @Test fun nothingEnteredMeansNoRules() {
        val r = screen(Input(age = 30, bmi = 23.0))
        assertTrue(r.isClear)
        assertFalse(r.lowerIntensity)
        assertTrue(r.exerciseOk("Barbell Deadlift"))
        assertTrue(r.foodNameOk("Gulab jamun"))
    }

    @Test fun crisisBloodPressureStopsTrainingToday() {
        val r = screen(Input(vitals = mapOf("blood_pressure" to (185.0 to 112.0))))
        assertEquals(1, r.stopToday.size)
    }

    @Test fun stageTwoBloodPressureKeepsEffortModerateAndCutsSalt() {
        val r = screen(Input(vitals = mapOf("blood_pressure" to (150.0 to 95.0))))
        assertTrue(r.stopToday.isEmpty())
        assertTrue(r.lowerIntensity)
        assertTrue(HealthScreening.Condition.HIGH_BP in r.conditions)
        assertFalse(r.exerciseOk("Conventional Deadlift"))
        assertFalse(r.exerciseOk("Decline Bench Press"))
        assertTrue(r.exerciseOk("Dumbbell Bench Press"))
        assertFalse(r.foodNameOk("Mango pickle (achar)"))
    }

    @Test fun diabetesFromLabsSwapsRiceAndDropsSweets() {
        val r = screen(Input(vitals = mapOf("hba1c" to (7.1 to null))))
        assertTrue(HealthScreening.Condition.DIABETES in r.conditions)
        assertEquals("Rice, brown (cooked)", r.foodSwaps["Rice, white (cooked)"])
        assertFalse(r.foodNameOk("Masala chai (milk, 2 tsp sugar)"))
        assertTrue(r.foodNameOk("Masala chai (milk, no sugar)"))
        assertFalse(r.foodNameOk("Jalebi"))
    }

    @Test fun veryHighOrLowSugarStopsTraining() {
        assertTrue(screen(Input(vitals = mapOf("fasting_glucose" to (280.0 to null)))).stopToday.isNotEmpty())
        assertTrue(screen(Input(vitals = mapOf("fasting_glucose" to (62.0 to null)))).stopToday.isNotEmpty())
        assertTrue(screen(Input(vitals = mapOf("fasting_glucose" to (110.0 to null)))).stopToday.isEmpty())
    }

    @Test fun heartConditionNeedsDoctorAndRemovesHighImpact() {
        val r = screen(Input(conditions = "Heart condition, had a stent in 2023"))
        assertTrue(r.needsDoctorClearance)
        assertTrue(r.lowerIntensity)
        assertFalse(r.exerciseOk("Burpee"))
        assertFalse(r.exerciseOk("Box Jump"))
    }

    @Test fun kidneyDiseaseSkipsProteinPowders() {
        val r = screen(Input(conditions = "chronic kidney disease"))
        assertTrue(r.noProteinBoost)
        assertFalse(r.foodNameOk("Whey protein (generic)"))
    }

    @Test fun pregnancyAvoidsJumpingAndCrunchesButKeepsRawNuts() {
        val r = screen(Input(conditions = "Pregnant (2nd trimester)"))
        assertTrue(r.needsDoctorClearance)
        assertFalse(r.exerciseOk("Crunches"))
        assertFalse(r.exerciseOk("Jump Squat"))
        assertTrue(r.foodNameOk("Peanuts (raw)"))
        assertFalse(r.foodNameOk("Sushi"))
    }

    @Test fun injuriesInNotesUseThePlanBuilderWords() {
        val r = screen(Input(conditions = "Injuries: bad left knee"))
        assertFalse(r.exerciseOk("Walking Lunge"))
        assertTrue(r.exerciseOk("Lat Pulldown"))
    }

    @Test fun lowOxygenOrRacingHeartStopsTraining() {
        assertTrue(screen(Input(spo2 = 90.0)).stopToday.isNotEmpty())
        assertTrue(screen(Input(restingHr = 125.0)).stopToday.isNotEmpty())
        val mild = screen(Input(restingHr = 105.0))
        assertTrue(mild.stopToday.isEmpty() && mild.lowerIntensity)
    }

    @Test fun medicinesAddPlainCautions() {
        val r = screen(Input(medicines = listOf("Metoprolol 25 mg", "Insulin glargine")))
        assertEquals(2, r.cautions.size)
    }

    @Test fun lowHemoglobinAddsIronAdviceAndVeryLowStops() {
        assertTrue(screen(Input(vitals = mapOf("hemoglobin" to (11.0 to null)))).mealNotes.any { "iron" in it })
        assertTrue(screen(Input(vitals = mapOf("hemoglobin" to (7.5 to null)))).stopToday.isNotEmpty())
    }

    @Test fun mealPlannerAppliesSwapsAndHealthFilter() {
        fun food(id: Long, name: String, kcal: Double) = FoodItem(id = id, name = name, categoryId = null, kcalPer100 = kcal, proteinPer100 = 3.0, carbsPer100 = 20.0, fatPer100 = 2.0, fibrePer100 = 1.0, source = "test")
        val foods = listOf(
            food(1, "Rajma curry", 120.0), food(2, "Rice, white (cooked)", 130.0), food(3, "Rice, brown (cooked)", 112.0),
            food(4, "Green salad (cucumber, tomato, onion)", 20.0),
        ).associateBy { it.name.lowercase() }
        val r = screen(Input(conditions = "type 2 diabetes"))
        val opts = MealPlanner.options(MealType.LUNCH, foods, { r.foodOk(it) }, r.foodSwaps)
        assertEquals(1, opts.size)
        assertTrue(opts.first().any { it.food.name == "Rice, brown (cooked)" })
        assertTrue(opts.first().none { it.food.name == "Rice, white (cooked)" })
    }

    private fun ex(id: Long, name: String, equipment: String) = com.fitdecoded.india.data.db.Exercise(
        id = id, name = name, description = "", primaryMuscle = "Quadriceps", secondaryMuscles = "", equipment = equipment,
        difficulty = "beginner", instructions = "", safetyTips = "")

    @Test fun planBuilderLeavesOutHealthAvoidedExercises() {
        val lib = listOf(
            ex(1, "Box Jump", "Box"),
            ex(2, "Leg Press", "Machine"),
        )
        val c = PlanBuilder.Choices(setOf(Goal.GENERAL_FITNESS), "beginner", 3, 45, "gym", emptySet(),
            healthAvoid = screen(Input(conditions = "heart condition")).exerciseAvoid)
        assertEquals(listOf("Leg Press"), PlanBuilder.allowedExercises(c, lib).map { it.name })
    }
}
