package com.fitdecoded.india.qa

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.fitdecoded.india.ui.nav.AppNav
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FitDecodedTheme
import com.fitdecoded.india.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FIT-173: the pages people use most, opened on a simulated 360 dp phone. Everything that can be tapped must have a
 * name for the screen reader and be at least 48 dp, and no text may be cut at the normal size, 130% or 150%.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h3600dp-mdpi")
class AccessibilityTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private var scale by mutableFloatStateOf(1f)
    private var epoch by mutableIntStateOf(0)
    private var go by mutableStateOf<String?>(null)

    private val pages = listOf(R.HOME, R.FUEL, "food/add?meal=LUNCH&day=0", R.TRAIN, R.SESSION, R.HEALTH_HUB, R.MEDICATIONS, R.CARE, "care/cpr",
        R.PROFILE, R.REMINDERS, R.AI_SETTINGS, R.PAYWALL, R.WATER, R.PHOTOS, R.AUTH, R.WEIGHT, "food/edit?id=1&barcode=&category=")

    private fun step(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(250); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20) }
    private fun nodes(merged: Boolean) = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = !merged).fetchSemanticsNodes(false)
    private fun words(n: SemanticsNode): String = (listOfNotNull(
        n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }, n.config.getOrNull(SemanticsProperties.EditableText)?.text,
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")) + n.children.map(::words)).joinToString(" ").trim()
    private fun start() {
        Seed.wm(); Seed.base(); Seed.full()
        runBlocking { Seed.c.repo.startSession("Push day", null).let { Seed.c.repo.addExerciseToSession(it, 1) } }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                FitDecodedTheme(ThemeMode.LIGHT) { Surface(color = MaterialTheme.colorScheme.background) { key(epoch) { AppNav(go) { go = null } } } }
            }
        }
    }
    private fun open(page: String) { rule.runOnUiThread { epoch++; go = null }; step(3); rule.runOnUiThread { go = page }; step(14) }

    private fun cut(page: String): List<String> = nodes(false).mapNotNull { n ->
        val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() && n.boundsInRoot.width > 0 } ?: return@mapNotNull null
        if (text == "FD") return@mapNotNull null // the drawn logo on the sign-in page
        val r = ArrayList<TextLayoutResult>()
        rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r) }
        r.firstOrNull()?.takeIf { it.lineCount > 0 && it.isLineEllipsized(it.lineCount - 1) || it.didOverflowHeight }?.let { "$page ${(scale * 100).toInt()}%: \"$text\"" }
    }

    @Test fun everyButtonHasANameAndNoTextIsCut() {
        start()
        val problems = ArrayList<String>()
        for (page in pages) {
            scale = 1f; open(page)
            assertTrue("$page is empty", nodes(false).size > 5)
            nodes(true).filter { it.config.getOrNull(SemanticsActions.OnClick) != null }.forEach { n ->
                val name = words(n); val t = n.touchBoundsInRoot
                if (name.isBlank()) problems += "$page: nameless button at ${n.boundsInRoot} in \"${n.parent?.let(::words)?.take(60)}\""
                // Something partly scrolled out of view is not a small button.
                val whole = n.boundsInRoot.width >= n.size.width - 1 && n.boundsInRoot.height >= n.size.height - 1
                if (whole && (t.height < 47.5f || t.width < 47.5f)) problems += "$page: \"$name\" is only ${t.width.toInt()}x${t.height.toInt()} dp"
            }
            problems += cut(page)
            for (s in listOf(1.3f, 1.5f)) { rule.runOnUiThread { scale = s }; step(6); problems += cut(page) }
        }
        // "Developer: unlock Pro" exists only in test builds.
        assertEquals("", problems.filter { "Developer: unlock Pro" !in it }.joinToString("\n"))
    }

    /** Today offers a different meal and action through the day, so its texts are checked at each part of the day. */
    @Test fun todayIsNotCutAtAnyHour() {
        val zone = java.util.TimeZone.getDefault()
        try {
            val problems = ArrayList<String>()
            val utcHour = java.time.LocalTime.now(java.time.ZoneOffset.UTC).hour
            start()
            for (hour in listOf(6, 11, 13, 17, 20, 23)) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT%+d".format((hour - utcHour + 36) % 24 - 12)))
                check(java.time.LocalTime.now().hour in hour..hour + 1) { "the clock did not move to $hour" }
                scale = 1f; open(R.HOME)
                for (s in listOf(1f, 1.3f, 1.5f)) { rule.runOnUiThread { scale = s }; step(6); problems += cut("$hour:00 home") }
            }
            assertEquals("", problems.joinToString("\n"))
        } finally { java.util.TimeZone.setDefault(zone) }
    }

    @Test fun waterCanBeLoggedByNameAlone() = runBlocking {
        start(); open(R.WATER)
        val before = Seed.c.repo.lifestyleDao.waterTotal(Seed.t)
        val add = nodes(true).first { it.config.getOrNull(SemanticsActions.OnClick) != null && "250" in words(it) && "+" in words(it) }
        rule.runOnUiThread { add.config[SemanticsActions.OnClick].action!!.invoke() }; step(6)
        Phone.waitUntil { Seed.c.repo.lifestyleDao.waterTotal(Seed.t) == before + 250 }
    }
}
