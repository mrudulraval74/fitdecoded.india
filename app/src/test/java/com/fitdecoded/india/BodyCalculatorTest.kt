package com.fitdecoded.india

import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyCalculatorTest {
    @Test fun bmiIsWeightOverHeightSquared() {
        assertEquals(22.86, BodyCalculator.bmi(70.0, 175.0)!!, 0.01)
    }

    @Test fun bmiRejectsInvalidInput() {
        assertNull(BodyCalculator.bmi(0.0, 175.0))
        assertNull(BodyCalculator.bmi(70.0, 0.0))
    }

    @Test fun bmiCategoriesUseAsianCutoffs() {
        assertEquals("Underweight", BodyCalculator.bmiCategory(18.0))
        assertEquals("Normal range", BodyCalculator.bmiCategory(22.0))
        assertEquals("Overweight (Asian cut-off)", BodyCalculator.bmiCategory(24.0))
        assertEquals("Obese range", BodyCalculator.bmiCategory(31.0))
    }

    @Test fun mifflinStJeorMale() {
        // 10*70 + 6.25*175 - 5*30 + 5 = 1648.75
        assertEquals(1648.75, BodyCalculator.bmr(70.0, 175.0, 30, "male"), 0.001)
    }

    @Test fun mifflinStJeorFemale() {
        // 10*60 + 6.25*160 - 5*25 - 161 = 1314
        assertEquals(1314.0, BodyCalculator.bmr(60.0, 160.0, 25, "female"), 0.001)
    }

    @Test fun unknownGenderUsesMidpoint() {
        val m = BodyCalculator.bmr(70.0, 175.0, 30, "male")
        val f = BodyCalculator.bmr(70.0, 175.0, 30, "female")
        assertEquals((m + f) / 2, BodyCalculator.bmr(70.0, 175.0, 30, null), 0.001)
    }

    @Test fun maintenanceAppliesActivityFactor() {
        assertEquals(2556, BodyCalculator.maintenanceCalories(70.0, 175.0, 30, "male", ActivityLevel.MODERATE))
    }

    @Test fun fatLossIsModerateDeficit() {
        val t = BodyCalculator.targets(70.0, 175.0, 30, "male", ActivityLevel.MODERATE, Goal.FAT_LOSS)
        assertEquals(2173, t.calories) // 2556 * 0.85
        assertEquals(140, t.proteinG)  // 2.0 g/kg
        assertTrue(t.caloriesMin < t.calories && t.calories < t.caloriesMax)
    }

    @Test fun muscleGainIsLeanSurplus() {
        val t = BodyCalculator.targets(70.0, 175.0, 30, "male", ActivityLevel.MODERATE, Goal.MUSCLE_GAIN)
        assertEquals(2812, t.calories) // 2556 * 1.10
        assertEquals(126, t.proteinG)  // 1.8 g/kg
    }

    @Test fun macrosAddUpToCalories() {
        val t = BodyCalculator.targets(65.0, 170.0, 28, "female", ActivityLevel.LIGHT, Goal.RECOMPOSITION)
        val fromMacros = t.proteinG * 4 + t.carbsG * 4 + t.fatG * 9
        assertEquals(t.calories.toDouble(), fromMacros.toDouble(), 10.0)
    }

    @Test fun calorieFloorPreventsUnsafeIntake() {
        val t = BodyCalculator.targets(40.0, 145.0, 60, "female", ActivityLevel.SEDENTARY, Goal.FAT_LOSS)
        assertTrue(t.calories >= 1200)
    }

    @Test fun waterTargetIsBounded() {
        assertEquals(2000, BodyCalculator.targets(45.0, 155.0, 25, null, ActivityLevel.LIGHT, Goal.MAINTENANCE).waterMl)
        assertEquals(4500, BodyCalculator.targets(150.0, 190.0, 25, "male", ActivityLevel.LIGHT, Goal.MAINTENANCE).waterMl)
    }
}
