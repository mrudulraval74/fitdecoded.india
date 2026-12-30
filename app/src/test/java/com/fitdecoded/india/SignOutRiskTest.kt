package com.fitdecoded.india

import com.fitdecoded.india.auth.CloudSync.State
import com.fitdecoded.india.ui.screens.account.SignOutRisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignOutRiskTest {
    @Test fun syncedDataHasNoWarning() {
        assertEquals(SignOutRisk.NONE, SignOutRisk.of(State.IDLE, pending = false))
        // A failed check of the cloud doesn't mean this phone has anything left to upload.
        assertEquals(SignOutRisk.NONE, SignOutRisk.of(State.ERROR, pending = false))
    }

    @Test fun changesNotInTheCloudAreCaught() {
        assertEquals(SignOutRisk.NOT_UPLOADED, SignOutRisk.of(State.IDLE, pending = true))
        assertEquals(SignOutRisk.NOT_UPLOADED, SignOutRisk.of(State.ERROR, pending = true))
        assertEquals(SignOutRisk.NOT_UPLOADED, SignOutRisk.of(State.SYNCING, pending = false))
    }

    @Test fun copiesThatWereNotCombinedWinOverEverythingElse() {
        for (pending in listOf(true, false)) {
            assertEquals(SignOutRisk.NOT_COMBINED, SignOutRisk.of(State.CONFLICT, pending))
            assertEquals(SignOutRisk.NOT_COMBINED, SignOutRisk.of(State.UPDATE_AVAILABLE, pending))
        }
        assertTrue(SignOutRisk.entries.all { it <= SignOutRisk.NOT_COMBINED })
    }

    @Test fun syncOffSaysThePhoneHasTheOnlyCopy() =
        assertEquals(SignOutRisk.NO_CLOUD_COPY, SignOutRisk.of(State.OFF, pending = true))
}
