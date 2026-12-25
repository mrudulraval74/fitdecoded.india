package com.fitdecoded.india

import com.fitdecoded.india.data.repo.PlanTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTemplatesTest {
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
