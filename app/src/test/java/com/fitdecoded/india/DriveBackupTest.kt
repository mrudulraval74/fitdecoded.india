package com.fitdecoded.india

import com.fitdecoded.india.backup.BackupCrypto
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.backup.DriveBackup.DriveMeta
import com.fitdecoded.india.ui.screens.profile.sizeLabel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DriveBackupTest {
    private val me = DriveBackup.ownerHash("user-a")
    private fun meta(version: Int = DriveBackup.FORMAT_VERSION, owner: String = me, app: String = "FitDecoded") =
        DriveMeta(app = app, backupVersion = version, createdAt = 1L, ownerHash = owner)
    private fun msg(block: () -> Unit) = assertThrows(BackupException::class.java) { block() }.message.orEmpty()

    @Test fun ownerHashIsStableAndPrivate() {
        assertEquals(me, DriveBackup.ownerHash("user-a"))
        assertNotEquals(me, DriveBackup.ownerHash("user-b"))
        assertFalse(me.contains("user-a"))
        assertEquals(64, me.length)
    }

    @Test fun acceptsOwnBackup() {
        DriveBackup.checkMeta(meta(), me)
    }

    @Test fun refusesAnotherAccountsBackup() {
        assertTrue(msg { DriveBackup.checkMeta(meta(owner = DriveBackup.ownerHash("user-b")), me) }.contains("different FitDecoded account"))
    }

    @Test fun refusesWhenSignedOut() {
        assertTrue(msg { DriveBackup.checkMeta(meta(), null) }.contains("Sign in"))
    }

    @Test fun refusesNewerUnknownOrMissingFormat() {
        assertTrue(msg { DriveBackup.checkMeta(meta(version = DriveBackup.FORMAT_VERSION + 1), me) }.contains("newer version"))
        assertTrue(msg { DriveBackup.checkMeta(meta(version = 0), me) }.contains("damaged"))
        assertTrue(msg { DriveBackup.checkMeta(null, me) }.contains("can't be checked"))
        assertTrue(msg { DriveBackup.checkMeta(meta(app = "Other"), me) }.contains("isn't a FitDecoded backup"))
    }

    @Test fun driveErrorsHaveClearMessages() {
        assertTrue(DriveBackup.errorText(401).contains("Connect Google Drive again"))
        assertTrue(DriveBackup.errorText(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""").contains("storage is full"))
        assertTrue(DriveBackup.errorText(403, """{"reason":"userRateLimitExceeded"}""").contains("busy"))
        assertTrue(DriveBackup.errorText(403).contains("refused access"))
        assertTrue(DriveBackup.errorText(404).contains("No backup"))
        assertTrue(DriveBackup.errorText(503).contains("isn't available"))
        assertTrue(DriveBackup.DriveException("x", 401).needsReconnect)
        assertFalse(DriveBackup.DriveException("x", 403).needsReconnect)
    }

    @Test fun addsAndReplacesZipEntries() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("manifest.json")); z.write("m".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("drive.json")); z.write("old".toByteArray()); z.closeEntry()
        }
        val out = DriveBackup.withEntries(bos.toByteArray(), mapOf("drive.json" to "new".toByteArray(), "prefs.json" to "p".toByteArray()))
        assertArrayEquals("m".toByteArray(), DriveBackup.entryOf(out, "manifest.json"))
        assertArrayEquals("new".toByteArray(), DriveBackup.entryOf(out, "drive.json"))
        assertArrayEquals("p".toByteArray(), DriveBackup.prefsOf(out))
        assertNull(DriveBackup.entryOf(out, "missing"))
    }

    @Test fun md5MatchesDrivesFormat() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", DriveBackup.md5Hex("abc".toByteArray()))
    }

    @Test fun encryptedBackupNeedsTheRightPassword() {
        val sealed = BackupCrypto.encrypt("data".toByteArray(), "correct horse")
        assertTrue(BackupCrypto.isEncrypted(sealed))
        assertArrayEquals("data".toByteArray(), BackupCrypto.decrypt(sealed, "correct horse"))
        assertTrue(msg { BackupCrypto.decrypt(sealed, "wrong password") }.startsWith("Wrong password"))
        assertTrue(msg { BackupCrypto.decrypt(sealed.copyOf(20), "correct horse") }.contains("truncated"))
    }

    @Test fun sizeLabels() {
        assertEquals("12.4 MB", sizeLabel(12_400_000))
        assertEquals("820 KB", sizeLabel(820_500))
        assertEquals("12 bytes", sizeLabel(12))
    }
}
