package com.fitdecoded.india

import com.fitdecoded.india.ui.screens.home.BackupReminderPrefs
import com.fitdecoded.india.ui.screens.home.shouldShowBackupReminder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun show(
        syncOn: Boolean = false, driveAuto: Boolean = false, lastDrive: Long = 0L,
        loggedDays: Int = 5, snoozedUntil: Long = 0L,
    ) = shouldShowBackupReminder(syncOn, driveAuto, lastDrive, loggedDays, snoozedUntil, now)

    @Test fun showsWhenDataIsUnprotected() = assertTrue(show())

    @Test fun hiddenWhenCloudSyncOn() = assertFalse(show(syncOn = true))

    @Test fun hiddenWhenNightlyDriveBackupOn() = assertFalse(show(driveAuto = true))

    @Test fun hiddenAfterRecentDriveBackup() = assertFalse(show(lastDrive = now - 2 * day))

    @Test fun showsAgainWhenDriveBackupIsOld() = assertTrue(show(lastDrive = now - 8 * day))

    @Test fun hiddenUntilEnoughIsLogged() {
        assertFalse(show(loggedDays = BackupReminderPrefs.MIN_LOGGED_DAYS - 1))
        assertTrue(show(loggedDays = BackupReminderPrefs.MIN_LOGGED_DAYS))
    }

    @Test fun notNowHidesItForAWeek() {
        assertFalse(show(snoozedUntil = now + 3 * day))
        assertTrue(show(snoozedUntil = now - 1))
    }
}
