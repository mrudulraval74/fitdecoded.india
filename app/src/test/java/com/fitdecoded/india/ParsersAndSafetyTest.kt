package com.fitdecoded.india

import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.ai.FoodJson
import com.fitdecoded.india.ai.OllamaClient
import com.fitdecoded.india.ai.ScaleParser
import com.fitdecoded.india.backup.BackupCrypto
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.health.HealthConnectSync
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersAndSafetyTest {
    // ---- Scale OCR ----
    @Test fun scalePicksLargestDecimalReading() {
        val r = ScaleParser.best(listOf("72.4" to 120, "kg" to 40, "18" to 30))!!
        assertEquals(72.4, r.weightKg, 0.001)
        assertTrue(r.confidence >= 0.8)
    }

    @Test fun scaleFixesCommonOcrConfusions() {
        assertEquals(80.5, ScaleParser.best(listOf("8O.5" to 100))!!.weightKg, 0.001)
        assertEquals(71.2, ScaleParser.best(listOf("7l,2" to 100))!!.weightKg, 0.001)
    }

    @Test fun scaleRejectsImplausibleValues() {
        assertNull(ScaleParser.best(listOf("12" to 100, "999" to 90)))
        assertNull(ScaleParser.best(emptyList()))
    }

    // ---- AI food JSON ----
    @Test fun foodJsonAcceptsMarkdownFences() {
        val raw = "Here you go:\n```json\n{\"items\":[{\"name\":\"Dal tadka\",\"grams\":200,\"kcal\":240,\"protein\":11,\"carbs\":30,\"fat\":8,\"fibre\":6,\"confidence\":0.7}]}\n```"
        val f = FoodJson.parse(raw).single()
        assertEquals("Dal tadka", f.name)
        assertEquals(240.0, f.kcal, 0.001)
    }

    @Test fun foodJsonClampsAndSkipsNamelessItems() {
        val f = FoodJson.parse("{\"items\":[{\"name\":\"Roti\",\"grams\":99999,\"kcal\":-5,\"confidence\":4},{\"name\":\"\"}]}")
        assertEquals(1, f.size)
        assertEquals(3000.0, f[0].grams, 0.0)
        assertEquals(0.0, f[0].kcal, 0.0)
        assertEquals(1.0, f[0].confidence, 0.0)
    }

    @Test(expected = AiException::class) fun foodJsonGarbageThrowsFriendlyError() { FoodJson.parse("sorry, I can't see food") }

    // ---- Backup encryption ----
    @Test fun backupEncryptionRoundTrip() {
        val data = ByteArray(5000) { (it % 251).toByte() }
        val enc = BackupCrypto.encrypt(data, "correct horse")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(data))
        assertArrayEquals(data, BackupCrypto.decrypt(enc, "correct horse"))
    }

    @Test(expected = BackupException::class) fun backupWrongPasswordRejected() {
        BackupCrypto.decrypt(BackupCrypto.encrypt(byteArrayOf(1, 2, 3), "right"), "wrong")
    }

    @Test(expected = BackupException::class) fun backupTamperingDetected() {
        val enc = BackupCrypto.encrypt(ByteArray(100), "pw")
        enc[enc.size - 1] = (enc[enc.size - 1] + 1).toByte()
        BackupCrypto.decrypt(enc, "pw")
    }

    // ---- Ollama privacy guard ----
    @Test fun ollamaPlainHttpOnlyOnPrivateNetwork() {
        assertTrue(OllamaClient.isAllowedUrl("http://192.168.1.20:11434"))
        assertTrue(OllamaClient.isAllowedUrl("http://10.0.0.5:11434"))
        assertTrue(OllamaClient.isAllowedUrl("http://172.20.1.1:11434"))
        assertTrue(OllamaClient.isAllowedUrl("https://ollama.example.com"))
        assertFalse(OllamaClient.isAllowedUrl("http://ollama.example.com"))
        assertFalse(OllamaClient.isAllowedUrl("http://172.40.1.1:11434"))
        assertFalse(OllamaClient.isAllowedUrl("ftp://192.168.1.2"))
        assertFalse(OllamaClient.isAllowedUrl("not a url"))
    }

    // ---- Steps de-duplication ----
    @Test fun healthConnectStepsAreNotDoubleCounted() {
        val day = 20000L
        val entries = listOf(
            ActivityEntry(epochDay = day, type = "steps", steps = 8000, source = "health_connect", externalId = "a"),
            ActivityEntry(epochDay = day, type = "steps", steps = 3000, source = "manual"),
        )
        assertEquals(8000, HealthConnectSync.effectiveSteps(entries))
    }

    @Test fun manualStepsSumWhenNoHealthConnect() {
        val day = 20000L
        val entries = listOf(
            ActivityEntry(epochDay = day, type = "steps", steps = 3000),
            ActivityEntry(epochDay = day, type = "walking", steps = 2500, durationMin = 25),
        )
        assertEquals(5500, HealthConnectSync.effectiveSteps(entries))
        assertNull(HealthConnectSync.effectiveSteps(emptyList()))
    }
}
