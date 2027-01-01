package com.fitdecoded.india.qa

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fitdecoded.india.ui.components.LocalSnackbar
import com.fitdecoded.india.ui.screens.fuel.AiRecipeScreen
import com.fitdecoded.india.ui.theme.FitDecodedTheme
import com.fitdecoded.india.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** FIT-113, J-17: with AI off, "Create recipe" asks for consent on the same page and sends nothing before the answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h1600dp-mdpi")
class AiRecipeConsentTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun step(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(250); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20) }
    private fun shows(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes(false).isNotEmpty()
    private fun consent() = runBlocking { Seed.c.settings.settings.first().cloudAiConsent }

    @Test fun createRecipeAsksForConsentWhenAiIsOff() {
        Seed.wm(); Seed.base()
        runBlocking { Seed.c.settings.setCloudConsent(false) }
        rule.mainClock.autoAdvance = false
        // The test build has no AI server, so "AI is there but not allowed yet" comes from the setting alone.
        rule.setContent {
            CompositionLocalProvider(LocalSnackbar provides remember { SnackbarHostState() }) {
                FitDecodedTheme(ThemeMode.LIGHT) { AiRecipeScreen({}, needsConsent = { !consent() }) }
            }
        }
        step(6)
        rule.onNode(hasText("Create recipe") and hasClickAction()).performClick(); step(10)
        assertTrue("no consent question", shows("Turn on AI features?"))
        assertFalse("consent saved before the answer", consent())
        rule.onNodeWithText("I agree").performClick(); step(10)
        assertTrue("consent not saved", consent())
        assertFalse("question still open", shows("Turn on AI features?"))
    }
}
