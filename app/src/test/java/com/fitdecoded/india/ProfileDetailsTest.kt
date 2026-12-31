package com.fitdecoded.india

import com.fitdecoded.india.ui.i18n.Phrases
import com.fitdecoded.india.ui.screens.profile.ProfileDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Name, gender and email shown in the profile. */
class ProfileDetailsTest {
    @Test fun showsAllThreeInOrder() {
        val line = ProfileDetails.summary("Asha", "female", "asha@example.com")!!
        assertEquals("Asha · Female · asha@example.com", Phrases.aroundKept(line) { it })
    }

    @Test fun leavesOutWhatIsMissing() {
        assertEquals("Male", ProfileDetails.summary(" ", "male", null))
        assertNull(ProfileDetails.summary(null, null, ""))
        assertNull(ProfileDetails.gender(null))
    }

    @Test fun onlyTheGenderIsTranslated() {
        val line = ProfileDetails.summary("Rose", "female", "rose@example.com")!!
        assertEquals("Rose · X · rose@example.com", Phrases.aroundKept(line) { "X" })
    }
}
