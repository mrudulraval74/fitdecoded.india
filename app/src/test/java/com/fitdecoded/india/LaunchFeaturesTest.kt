package com.fitdecoded.india

import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.home.buildTools
import com.fitdecoded.india.ui.screens.home.defaultPinnedFor
import com.fitdecoded.india.ui.screens.home.searchOnlyTargets
import com.fitdecoded.india.ui.screens.home.searchTools
import com.fitdecoded.india.ui.screens.home.toolIdForRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

/** The features held back for a later phase can't be reached from tools, search, links or the Pro page. */
class LaunchFeaturesTest {
    private val tools = buildTools(0L, "breakfast", accounts = true)
    private val targets = tools + searchOnlyTargets(accounts = true)

    @Before fun onlyWhileHidden() = assumeFalse(LaunchFeatures.later())

    @Test fun noToolOrSearchResultOpensAHiddenPage() {
        assertEquals(emptyList<String>(), targets.filter { LaunchFeatures.hides(it.route) || it.id in LaunchFeatures.laterTools }.map { it.id })
        listOf("hyrox", "yoga", "fasting", "period", "breathwork", "challenge", "readiness").forEach { q ->
            assertTrue(q, searchTools(targets, q).none { LaunchFeatures.hides(it.route) })
        }
        LaunchFeatures.laterTools.forEach { id -> assertTrue(id, Goal.entries.none { id in defaultPinnedFor(it.name) }) }
        assertNull(toolIdForRoute(R.FASTING))
    }

    @Test fun hiddenPagesAreMatchedWithAndWithoutArguments() {
        listOf(R.HYROX, R.CYCLE, R.TRANSFORMATION, R.CHALLENGES, R.CHALLENGE_PLANS, R.challengePlans(3), R.YOGA, R.yoga(5, 1), R.BREATHWORK, R.FASTING, R.RECOVERY)
            .forEach { assertTrue(it, LaunchFeatures.hides(it)) }
        listOf(R.HOME, R.TRAIN, R.SLEEP, R.WATER, R.PLANS, R.PLAN_BUILDER, R.sessionDetail(5, 1), null).forEach { assertFalse("$it", LaunchFeatures.hides(it)) }
    }

    @Test fun aFinishedWorkoutGoesToItsSummary() = assertEquals(R.sessionDetail(7, 2), R.afterWorkout(7, 2))

    @Test fun oldLinksAndRemindersStayAway() {
        assertFalse(R.isExternalEntry(R.CHALLENGES, anyScreen = false))
        // A fast that was already running still ends from its alert.
        assertTrue(R.isExternalEntry(R.FASTING, anyScreen = false))
        assertFalse(Reminders.available("challenges"))
        assertTrue((Reminders.labels.keys - "challenges").all { Reminders.available(it) })
    }

    @Test fun theProPageNamesNoHiddenFeature() {
        val hidden = Regex("readiness|recovery|breath|cycle|yoga|hyrox|fasting|challenge|transformation", RegexOption.IGNORE_CASE)
        ProPlans.Feature.entries.forEach { assertFalse(it.name, hidden.containsMatchIn(it.title + " " + it.blurb)) }
    }
}
