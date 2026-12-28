package com.fitdecoded.india

import com.fitdecoded.india.ui.screens.onboarding.ProfileForm
import com.fitdecoded.india.ui.screens.train.TrainingLevelState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Experience and fitness level: not asked in setup, asked once in Generate with AI (FIT-375). */
class TrainingLevelTest {
    @Test fun setupSavesNoLevelTheUserDidNotPick() {
        val p = ProfileForm().apply { name = "Asha"; height = "162"; weight = "70" }.toProfile()
        assertEquals("", p.experience)
        assertEquals("", p.fitnessLevel)
    }

    @Test fun newUserIsAskedWithNothingPicked() {
        val s = TrainingLevelState().apply { load("", "") }
        assertTrue(s.asking)
        assertFalse(s.answered)
        s.experience = "beginner"
        assertFalse(s.answered)
        s.fitness = "average"
        assertTrue(s.answered)
        assertTrue("The questions stay open while the user picks", s.asking)
    }

    @Test fun savedAnswersAreNotAskedAgain() {
        val s = TrainingLevelState().apply { load("intermediate", "good") }
        assertFalse(s.asking)
        assertTrue(s.answered)
    }
}
