package com.fitdecoded.india

import com.fitdecoded.india.ui.help.PageTips
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.nav.SettingsSection
import com.fitdecoded.india.ui.screens.home.toolIdForRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** One Settings page (FIT-369): links to its sections keep working. */
class SettingsPageTest {
    @Test fun everySectionLinkComesBackAsThatSection() {
        SettingsSection.entries.forEach { s ->
            assertEquals(s, SettingsSection.of(R.settings(s).substringAfter("section=")))
        }
    }

    @Test fun noOrUnknownSectionOpensTheTopOfThePage() {
        assertNull(SettingsSection.of(R.settings().substringAfter("section=")))
        assertNull(SettingsSection.of("from-a-newer-version"))
        assertNull(SettingsSection.of(null))
    }

    @Test fun sectionsAreInTheAgreedOrder() {
        assertEquals(
            listOf("Profile", "Preferences", "Reminders", "Privacy & data", "Account & Pro", "Help & about"),
            SettingsSection.entries.map { it.title },
        )
    }

    @Test fun thePageStillCountsAsTheSettingsToolAndHasATip() {
        assertEquals("settings", toolIdForRoute(R.SETTINGS))
        assertNotNull(PageTips[R.SETTINGS])
    }
}
