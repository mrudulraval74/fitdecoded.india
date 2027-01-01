package com.fitdecoded.india

import com.fitdecoded.india.data.db.NutritionTargets
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.BodyTrends
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.HealthScreening.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FIT-98: the ten example patients in docs/HEALTH_RULES.md, from the health answers to the targets, workouts and food.
 * A doctor's correction to a rule should change that document and the matching test here.
 */
class HealthPatientsTest {
    private fun screen(i: Input) = HealthScreening.screen(i)
    private fun targets(r: HealthScreening.Result, goal: Goal, kg: Double = 70.0, gender: String = "female") =
        BodyCalculator.targets(kg, 162.0, 32, gender, ActivityLevel.LIGHT, goal, r.intake)

    @Test fun patient1_healthyAdultKeepsTheNormalPlan() {
        val r = screen(Input(age = 30, bmi = 24.0))
        val t = targets(r, Goal.FAT_LOSS)
        assertTrue(r.isClear)
        assertTrue(t.calories < t.maintenance)
        assertEquals(140, t.proteinG)
    }

    @Test fun patient2_pregnantWomanWhoPickedFatLossIsNeverInADeficit() {
        val r = screen(Input(age = 30, bmi = 26.0, conditions = HealthScreening.Condition.PREGNANCY.label))
        listOf(Goal.FAT_LOSS, Goal.RECOMPOSITION).forEach { g ->
            val t = targets(r, g)
            assertEquals(t.maintenance, t.calories)
            assertTrue(t.explanation.contains("because of your health details"))
        }
        assertTrue("a surplus goal is kept", targets(r, Goal.MUSCLE_GAIN).let { it.calories > it.maintenance })
        assertTrue(r.needsDoctorClearance)
        assertTrue(r.summary().contains("No calorie deficit"))
    }

    @Test fun patient3_kidneyDiseaseGetsLowProteinAndNoPowder() {
        val r = screen(Input(age = 55, conditions = HealthScreening.Condition.KIDNEY.label))
        val t = targets(r, Goal.MUSCLE_GAIN)
        assertEquals(56, t.proteinG) // 0.8 g x 70 kg, not 126 g
        assertFalse(r.foodNameOk("Whey protein (generic)"))
        assertEquals("the calories still add up", t.calories.toDouble(), t.proteinG * 4.0 + t.carbsG * 4 + t.fatG * 9, 10.0)
    }

    @Test fun patient4_onDialysisProteinIsNotCutAsFar() {
        val t = targets(screen(Input(conditions = "Kidney disease, dialysis 3x a week")), Goal.FAT_LOSS)
        assertEquals(70, t.proteinG)
    }

    @Test fun patient5_underweightIsNeverPutInADeficit() {
        val r = screen(Input(age = 22, bmi = 18.0))
        val t = targets(r, Goal.FAT_LOSS, kg = 47.0)
        assertEquals(t.maintenance, t.calories)
        assertFalse(screen(Input(age = 22, bmi = 18.5)).intake.noDeficit)
    }

    @Test fun patient6_crisisBloodPressureRestsAndSaysWhenToCall112() {
        val r = screen(Input(age = 52, vitals = mapOf("blood_pressure" to (182.0 to 104.0))))
        assertTrue(r.stopToday.single().contains("112"))
        assertEquals("only the bottom number high is enough", 1, screen(Input(vitals = mapOf("blood_pressure" to (150.0 to 110.0)))).stopToday.size)
        assertTrue("179/109 isn't a stop, but effort is moderate", screen(Input(vitals = mapOf("blood_pressure" to (179.0 to 109.0)))).let { it.stopToday.isEmpty() && it.lowerIntensity })
    }

    @Test fun patient7_insulinUserWithLowSugarAfterAMealIsStopped() {
        val r = screen(Input(age = 45, conditions = "Type 2 diabetes", medicines = listOf("Insulin glargine"), vitals = mapOf("postmeal_glucose" to (58.0 to null))))
        assertTrue(r.stopToday.single().contains("sweet"))
        assertTrue(r.stopToday.single().contains("112"))
        assertTrue(r.cautions.any { it.contains("low sugar during exercise") })
        assertTrue(screen(Input(vitals = mapOf("postmeal_glucose" to (70.0 to null)))).stopToday.isEmpty())
    }

    @Test fun patient8_heartPatientOnBetaBlockerAndBloodThinner() {
        val r = screen(Input(age = 66, conditions = "Heart condition, stent", medicines = listOf("Metoprolol 50", "Clopidogrel")))
        assertTrue(r.needsDoctorClearance && r.lowerIntensity)
        assertFalse(r.exerciseOk("Box Jump")); assertFalse(r.exerciseOk("Barbell Deadlift"))
        assertTrue(r.cautions.any { it.contains("beta blocker") } && r.cautions.any { it.contains("Blood thinners") } && r.cautions.any { it.contains("Over 65") })
    }

    @Test fun patient9_goutAndOsteoporosis() {
        val r = screen(Input(age = 62, conditions = "Gout / high uric acid, Osteoporosis"))
        assertFalse(r.foodNameOk("Mutton curry")); assertTrue(r.foodNameOk("Dal tadka"))
        assertFalse(r.exerciseOk("Crunches")); assertFalse(r.exerciseOk("Jump Rope")); assertTrue(r.exerciseOk("Lat Pulldown"))
    }

    @Test fun patient10_lowOxygenOrRacingHeart() {
        assertTrue(screen(Input(spo2 = 91.0)).stopToday.single().contains("112"))
        assertTrue(screen(Input(spo2 = 92.0)).let { it.stopToday.isEmpty() && it.lowerIntensity })
        assertTrue(screen(Input(restingHr = 120.0)).stopToday.single().contains("112"))
        assertTrue(screen(Input(restingHr = 119.0)).let { it.stopToday.isEmpty() && it.lowerIntensity })
    }

    @Test fun weeklyCheckInNeverLowersCaloriesBelowMaintenanceInPregnancy() {
        val now = NutritionTargets(calories = 2000, caloriesMin = 1900, caloriesMax = 2100, proteinG = 98, carbsG = 250, fatG = 60, fibreG = 28, waterMl = 2500, maintenanceCalories = 2000)
        val tdee = BodyTrends.Tdee(2000, 2000, 0.0, 20, 27)
        fun check(safe: Boolean) = AdaptiveCoach.evaluate(Goal.FAT_LOSS, "female", 70.0, now, tdee, 100, 0, noDeficit = safe)
        assertTrue(check(false).suggestedCalories < 2000)
        assertEquals(2000, check(true).suggestedCalories)
    }

    @Test fun noConditionMeansNoLimits() {
        assertNull(screen(Input(conditions = "asthma")).intake.maxProteinPerKg)
        assertEquals(HealthScreening.IntakeLimits(), screen(Input(age = 40, bmi = 27.0, conditions = "Thyroid")).intake)
    }
}
