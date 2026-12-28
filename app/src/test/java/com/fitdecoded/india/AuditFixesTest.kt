package com.fitdecoded.india

import com.fitdecoded.india.auth.SupabaseAuth
import com.fitdecoded.india.ui.nav.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditFixesTest {
    @Test fun onlyARejectedRefreshTokenSignsTheUserOut() {
        assertTrue(SupabaseAuth.refreshRejected(400, """{"error":"invalid_grant","error_description":"Invalid Refresh Token: Refresh Token Not Found"}"""))
        assertTrue(SupabaseAuth.refreshRejected(400, """{"code":"refresh_token_already_used"}"""))
        assertTrue(SupabaseAuth.refreshRejected(401, ""))
        // Server trouble or rate limits keep the session; the next try refreshes it.
        assertFalse(SupabaseAuth.refreshRejected(500, "Internal error"))
        assertFalse(SupabaseAuth.refreshRejected(502, ""))
        assertFalse(SupabaseAuth.refreshRejected(429, """{"error":"over_request_rate_limit"}"""))
        assertFalse(SupabaseAuth.refreshRejected(400, """{"error":"bad_json"}"""))
    }

    @Test fun launchIntentsOpenOnlyTheAppsOwnEntryScreens() {
        listOf(R.HOME, R.TRAIN, R.SESSION, R.FASTING, R.WATER, R.MEDICATIONS, R.PAYWALL, R.supplement(12)).forEach { assertTrue(it, R.isExternalEntry(it, anyScreen = false)) }
        listOf("coach/chat?q=spend my AI", R.SETTINGS, R.BACKUP, R.ACCOUNT, "food/add?meal=x&day=1", "supplement/1/x", "").forEach { assertFalse(it, R.isExternalEntry(it, anyScreen = false)) }
    }
}
