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
        assertEquals(null to true, s.plan("monthly"))
        assertTrue(s.aiFeatureEnabled("coach"))
    }

    @Test fun readsConsoleSettings() {
        val s = state("""{"ai.enabled":false,"payments.mode":"play","ai.features":{"coach":false},
            "plans":{"monthly":{"price_inr":99,"months":1,"enabled":true},"yearly":{"price_inr":599,"enabled":false}},
            "announcement":{"enabled":true,"title":"Diwali offer","message":"","url":"http://insecure"}}""")
        assertFalse(s.aiEnabled); assertEquals("play", s.paymentsMode)
        assertFalse(s.aiFeatureEnabled("coach")); assertTrue(s.aiFeatureEnabled("food_photo"))
        assertEquals(99 to true, s.plan("monthly")); assertEquals(599 to false, s.plan("yearly"))
        assertEquals("Diwali offer", s.announcement?.title)
        assertNull("only https links are opened", s.announcement?.url)
    }

    @Test fun grantExpires() {
        assertTrue(state("{}", System.currentTimeMillis() + 60_000).grantActive)
        assertFalse(state("{}", System.currentTimeMillis() - 1).grantActive)
    }

    @Test fun planKeyMatchesConsole() {
        assertEquals("half_yearly", OwnerSync.planKey("half-yearly"))
        assertEquals("monthly", OwnerSync.planKey("monthly"))
    }
}
