package com.fitdecoded.india

import com.fitdecoded.india.backup.BackupCrypto
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.backup.WrongPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sync asks for the earlier passphrase only when the cloud copy is locked with another one, so that case must be told apart. */
class BackupPassphraseTest {
    private val data = "meals and weights".toByteArray()

    @Test fun rightPassphraseOpensTheCopy() {
        val locked = BackupCrypto.encrypt(data, "first passphrase")
        assertTrue(BackupCrypto.isEncrypted(locked))
        assertArrayEquals(data, BackupCrypto.decrypt(locked, "first passphrase"))
    }

    @Test fun differentPassphraseIsReportedAsSuch() {
        val locked = BackupCrypto.encrypt(data, "first passphrase")
        assertThrows(WrongPasswordException::class.java) { BackupCrypto.decrypt(locked, "First passphrase") }
    }

    @Test fun cutOffCopyIsNotCalledAWrongPassphrase() {
        val e = assertThrows(BackupException::class.java) { BackupCrypto.decrypt("FDENC1short".toByteArray(), "first passphrase") }
        assertFalse(e is WrongPasswordException)
    }
}
