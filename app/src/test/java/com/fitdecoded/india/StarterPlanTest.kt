package com.fitdecoded.india

import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.data.repo.PlanTemplates
import com.fitdecoded.india.domain.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterPlanTest {
    private fun key(loc: String, eq: String, vararg goals: Goal) = FitRepository.starterPlanKey(loc, 3, eq, goals.toSet())

    @Test fun homeWithoutWeightsGetsBodyweightPlan() {
        assertEquals("home_bodyweight", key("home", "", Goal.MUSCLE_GAIN))
        assertEquals("home_bodyweight", key("home", "Bodyweight only", Goal.FAT_LOSS))
        assertEquals("home_bodyweight", key("home", "Resistance bands,Pull-up bar", Goal.FAT_LOSS))
    }

    @Test fun homeWithDumbbellsKeepsDumbbellPlan() {
        assertEquals("home", key("home", "Dumbbell", Goal.MUSCLE_GAIN))
        assertEquals("home", key("home", "Kettlebell,Bodyweight only", Goal.STRENGTH))
    }

    @Test fun stayingFitGetsFitnessPlanAnywhere() {
        assertEquals("fitness", key("home", "", Goal.GENERAL_FITNESS))
        assertEquals("fitness", key("gym", "Full gym", Goal.GENERAL_FITNESS, Goal.MAINTENANCE))
        assertEquals("fitness", key("home", "Dumbbell", Goal.MAINTENANCE))
    }

    @Test fun weightOrMuscleGoalsKeepNormalPlans() {
        assertEquals("full_body", key("gym", "Full gym", Goal.GENERAL_FITNESS, Goal.FAT_LOSS))
        assertEquals("full_body", FitRepository.starterPlanKey("gym", 3))
    }

    @Test fun newTemplatesUseNoEquipment() {
        val noKit = setOf("Bodyweight", "None")
        val names = PlanTemplates.all.filter { it.key in setOf("home_bodyweight", "fitness") }.flatMap { t -> t.days.flatMap { it.second } }.toSet()
        val lib = (com.fitdecoded.india.data.seed.ExerciseSeed.all + com.fitdecoded.india.data.seed.ExerciseSeedExtra.all).associateBy { it.name }
        names.forEach { n ->
            val e = lib[n]
            assertTrue("$n missing from library", e != null)
            assertTrue("$n needs ${e!!.equipment}", e.equipment in noKit)
        }
    }

    @Test fun planDaysRepeatToFillChosenDays() {
        val w = { n: Int, d: Int -> (0 until n).map { com.fitdecoded.india.data.repo.templateWeekdays(n, d, it) } }
        assertEquals(listOf("1,5", "2", "4"), w(3, 4))          // fitness plan, 4 days a week
        assertEquals(listOf("1,4", "2,5"), w(2, 4))             // home bodyweight A/B, 4 days a week
        assertEquals(listOf("1", "3", "5"), w(3, 3))
        assertEquals(listOf("1", "2", "3", "4", "5"), w(5, 3))  // more template days than chosen: unchanged
    }
}
