package com.fitdecoded.india

import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.screens.home.RightNow
import com.fitdecoded.india.ui.screens.home.defaultPinnedFor
import com.fitdecoded.india.ui.screens.home.rightNow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EasierUiTest {
    @Test fun morningAsksForBreakfastUntilItIsLogged() {
        assertEquals(MealType.BREAKFAST, rightNow(8, emptySet(), false, "Push day")?.meal)
        assertNull(rightNow(8, setOf(MealType.BREAKFAST), false, "Push day"))
    }

    @Test fun eveningOffersTheWorkoutThenDinner() {
        val w = rightNow(18, setOf(MealType.BREAKFAST, MealType.LUNCH), false, "Push day")
        assertEquals(RightNow.Kind.WORKOUT, w?.kind)
        assertEquals("Start Push day", w?.title)
        assertEquals(MealType.DINNER, rightNow(20, emptySet(), true, "Push day")?.meal)
        assertNull(rightNow(17, emptySet(), false, null))
    }

    @Test fun nightShowsTheDailyReport() {
        assertEquals(RightNow.Kind.REPORT, rightNow(23, MealType.entries.toSet(), true, null)?.kind)
    }

    @Test fun shortcutsFollowTheGoalAndAreRealTools() {
        assertTrue("fasting" in defaultPinnedFor(Goal.FAT_LOSS.name))
        assertTrue("records" in defaultPinnedFor(Goal.MUSCLE_GAIN.name))
        val ids = setOf("weight", "activity", "fasting", "reports", "records", "supplements", "measurements", "plans", "recovery", "water", "sleep")
        Goal.entries.forEach { g -> assertTrue(defaultPinnedFor(g.name).all { it in ids }) }
        assertEquals(defaultPinnedFor(Goal.GENERAL_FITNESS.name), defaultPinnedFor(null))
    }

    @Test fun driveBackupCarriesSettingsAndKeepsTheBackupEntries() {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("manifest.json")); z.write("{}".toByteArray()); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("db/fit.db")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
        }
        val once = DriveBackup.withPrefs(bos.toByteArray(), "old".toByteArray())
        val twice = DriveBackup.withPrefs(once, "new".toByteArray())
        assertEquals("new", DriveBackup.prefsOf(twice)?.decodeToString())
        val names = java.util.zip.ZipInputStream(twice.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
        assertEquals(listOf("manifest.json", "db/fit.db", "prefs.json"), names)
    }
}
