package com.fitdecoded.india

import com.fitdecoded.india.owner.OwnerSync
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerRemoteStateTest {
    private fun state(config: String, granted: Long? = null) =
        OwnerSync.RemoteState(config = Json.parseToJsonElement(config).jsonObject, grantedProUntil = granted, syncedAt = 1)

    @Test fun defaultsWhenOwnerHasNotSetAnything() {
        val s = OwnerSync.RemoteState()
        assertTrue(s.aiEnabled); assertTrue(s.referralsEnabled); assertNull(s.paymentsMode); assertNull(s.announcement)
        assertTrue(s.plans.isEmpty()); assertNull(s.planConfig("monthly"))
        assertTrue(s.aiFeatureEnabled("coach"))
    }

    @Test fun readsConsoleSettings() {
        val s = state("""{"ai.enabled":false,"payments.mode":"play","ai.features":{"coach":false},
            "plans":{"monthly":{"price_inr":99,"months":1,"enabled":true},"yearly":{"price_inr":599,"enabled":false}},
            "announcement":{"enabled":true,"title":"Diwali offer","message":"","url":"http://insecure"}}""")
        assertFalse(s.aiEnabled); assertEquals("play", s.paymentsMode)
        assertFalse(s.aiFeatureEnabled("coach")); assertTrue(s.aiFeatureEnabled("food_photo"))
        assertEquals(99.0, s.planConfig("monthly")?.priceInr); assertEquals(true, s.planConfig("monthly")?.shown)
        assertEquals(false, s.planConfig("yearly")?.shown); assertEquals("P1M", s.planConfig("monthly")?.period)
        assertEquals("Diwali offer", s.announcement?.title)
        assertNull("only https links are opened", s.announcement?.url)
    }

    @Test fun readsPlansTheOwnerAdded() {
        val s = state("""{"plans":{"weekly":{"price_inr":29,"period":"P1W","label":"Weekly","enabled":true}}}""")
        val w = s.planConfig("weekly")!!
        assertEquals("P1W", w.period); assertEquals("Weekly", w.label); assertEquals(29.0, w.priceInr)
    }

    @Test fun grantExpires() {
        val now = System.currentTimeMillis()
        assertTrue(state("{}", now + 60_000).grantActiveAt(now))
        assertFalse(state("{}", now - 1).grantActiveAt(now))
    }

    @Test fun planKeyMatchesConsole() {
        assertEquals("half_yearly", OwnerSync.planKey("half-yearly"))
        assertEquals("monthly", OwnerSync.planKey("monthly"))
    }
}
