package com.fitdecoded.india

import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.ai.FoodJson
import com.fitdecoded.india.ai.OllamaClient
import com.fitdecoded.india.ai.ScaleParser
import com.fitdecoded.india.ai.ScaleReading
import com.fitdecoded.india.ai.SevenSegmentScaleReader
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

    @Test fun scaleSupportsTwoDecimalsSpacedDotsImpliedAndLbs() {
        assertEquals(76.65, ScaleParser.best(listOf("76.65" to 100))!!.weightKg, 0.001)
        assertEquals(76.55, ScaleParser.best(listOf("76 . 55 kg" to 100))!!.weightKg, 0.001)
        assertEquals(76.65, ScaleParser.best(listOf("7665" to 100))!!.weightKg, 0.001)
        assertEquals(168.4 * 0.453592, ScaleParser.best(listOf("168.4" to 100), "168.4 lb")!!.weightKg, 0.05)
    }

    @Test fun scaleIgnoresPrintedCapacityLabel() {
        // Black-digit scale: ML Kit misses the LCD digits but reads "MAX 180kg" printed on the glass.
        assertNull(ScaleParser.best(listOf("MAX 180kg" to 30, "MAX" to 30, "180kg" to 30), "MAX 180kg"))
        assertNull(ScaleParser.best(listOf("Capacity: 150 kg" to 30), "Capacity: 150 kg"))
        assertEquals(76.8, ScaleParser.best(listOf("MAX 180kg" to 60, "180kg" to 60, "76.8" to 40), "MAX 180kg\n76.8")!!.weightKg, 0.001)
        // A bare capacity-like whole number loses to a real reading even when it is printed bigger.
        assertEquals(76.8, ScaleParser.best(listOf("180" to 80, "76.8" to 50))!!.weightKg, 0.001)
        assertTrue(ScaleParser.best(listOf("180" to 80))!!.confidence <= 0.35)
    }

    @Test fun scaleChoicePrefersReadingNearLastWeighIn() {
        val wrong = ScaleReading(180.0, 0.9, "180", "ocr")
        val right = ScaleReading(76.8, 0.8, "76.8", "7seg")
        val pick = ScaleParser.choose(listOf(wrong, right), recentKg = 77.2)!!
        assertEquals(76.8, pick.reading.weightKg, 0.001)
        assertFalse(pick.farFromRecent)

        val onlyWrong = ScaleParser.choose(listOf(wrong), recentKg = 77.2)!!
        assertTrue(onlyWrong.farFromRecent)
        assertTrue(onlyWrong.reading.confidence <= 0.4)

        // With no history every reading is believable.
        assertFalse(ScaleParser.choose(listOf(wrong), recentKg = null)!!.farFromRecent)
        // Agreement between the 7-segment reader and ML Kit still boosts confidence.
        val agreed = ScaleParser.choose(listOf(right, ScaleReading(76.8, 0.7, "76.8", "ocr")), 77.0)!!
        assertTrue(agreed.reading.confidence >= 0.94)
    }

    private fun drawSegs(mask: IntArray, w: Int, x: Int, y: Int, dw: Int, dh: Int, segBits: Int, fg: Int) {
        val t = maxOf(3, dh / 11)
        val gap = 1
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int) {
            for (yy in y0..y1) for (xx in x0..x1) mask[yy * w + xx] = fg
        }
        if ((segBits and 1) != 0) fill(x + t, y, x + dw - t, y + t - 1)                 // a
        if ((segBits and 2) != 0) fill(x + dw - t + 1, y + t + gap, x + dw, y + dh / 2 - gap) // b
        if ((segBits and 4) != 0) fill(x + dw - t + 1, y + dh / 2 + gap, x + dw, y + dh - t)   // c
        if ((segBits and 8) != 0) fill(x + t, y + dh - t + 1, x + dw - t, y + dh)              // d
        if ((segBits and 16) != 0) fill(x, y + dh / 2 + gap, x + t - 1, y + dh - t)            // e
        if ((segBits and 32) != 0) fill(x, y + t + gap, x + t - 1, y + dh / 2 - gap)           // f
        if ((segBits and 64) != 0) fill(x + t, y + dh / 2 - t / 2, x + dw - t, y + dh / 2 + t / 2) // g
    }

    @Test fun sevenSegmentReaderHandlesSidewaysAndUpsideDownPhotos() {
        val w = 320; val h = 140
        // Black-digit LCD showing "76.8"
        val lcd = IntArray(w * h) { 0xFFD0D8CC.toInt() }
        val black = 0xFF101010.toInt()
        drawSegs(lcd, w, 40, 20, 44, 90, 0b0000111, black)   // 7
        drawSegs(lcd, w, 102, 20, 44, 90, 0b1111101, black)  // 6
        for (yy in 102..110) for (xx in 154..162) lcd[yy * w + xx] = black // '.'
        drawSegs(lcd, w, 172, 20, 44, 90, 0b1111111, black)  // 8
        assertEquals(76.8, SevenSegmentScaleReader.readPixels(lcd, w, h)!!.weightKg, 0.001)
        for (turns in 1..3) {
            val (p, rw, rh) = SevenSegmentScaleReader.rotatePixels(lcd, w, h, turns)
            val r = SevenSegmentScaleReader.readPixels(p, rw, rh)
            assertEquals("photo turned ${turns * 90}°", 76.8, r!!.weightKg, 0.001)
        }
    }

    @Test fun sevenSegmentReaderDecodesBrightLedAndDarkLcdDigits() {
        val w = 320; val h = 140
        // Pass 1: Glowing LED white-on-blue showing "76.55" (using 4-segment hooked '7': 0b0100111)
        val led = IntArray(w * h) { 0xFF0A1E60.toInt() }
        val white = 0xFFFFFFFF.toInt()
        drawSegs(led, w, 30, 20, 44, 90, 0b0100111, white)   // 7 (hooked)
        drawSegs(led, w, 92, 20, 44, 90, 0b1111101, white)   // 6
        for (yy in 102..110) for (xx in 144..152) led[yy * w + xx] = white // '.'
        drawSegs(led, w, 162, 20, 44, 90, 0b1101101, white)  // 5
        drawSegs(led, w, 224, 20, 44, 90, 0b1101101, white)  // 5
        val ledRes = SevenSegmentScaleReader.decodePixels(led, w, h, brightForeground = true)!!
        assertEquals(76.55, ledRes.weightKg, 0.001)

        // Pass 2: Dark LCD black-on-grey showing "76.5"
        val lcd = IntArray(w * h) { 0xFFD0D8CC.toInt() }
        val black = 0xFF101010.toInt()
        drawSegs(lcd, w, 40, 20, 44, 90, 0b0000111, black)   // 7
        drawSegs(lcd, w, 102, 20, 44, 90, 0b1111101, black)  // 6
        for (yy in 102..110) for (xx in 154..162) lcd[yy * w + xx] = black // '.'
        drawSegs(lcd, w, 172, 20, 44, 90, 0b1101101, black)  // 5
        val lcdRes = SevenSegmentScaleReader.decodePixels(lcd, w, h, brightForeground = false)!!
        assertEquals(76.5, lcdRes.weightKg, 0.001)
    }

    /** A glowing white screen with pale blue, narrow digits, a dark frame close above them and a dim photo around it. */
    private fun paleGlowingDisplay(last: Int, w: Int = 400, h: Int = 480): IntArray {
        val px = IntArray(w * h) { 0xFF6E6A62.toInt() }
        for (y in 150..260) for (x in 90..320) px[y * w + x] = 0xFFD8F0FF.toInt()
        for (y in 0 until h) for (x in 0..50) px[y * w + x] = 0xFF101018.toInt()  // a dark sock
        val pale = 0xFF86B0D8.toInt()
        drawSegs(px, w, 140, 156, 32, 92, 0b0100111, pale)  // 7 (hooked)
        drawSegs(px, w, 184, 156, 32, 92, 0b1111111, pale)  // 8
        for (y in 243..248) for (x in 221..226) px[y * w + x] = pale  // '.'
        drawSegs(px, w, 232, 156, 32, 92, last, pale)
        return px
    }

    @Test fun sevenSegmentReaderReadsPaleDigitsOnAGlowingScreen() {
        // This kind of display showed 78.4 and was read as 86; 78.7 was read as 78.1.
        for ((bits, kg) in listOf(0b1100110 to 78.4, 0b0100111 to 78.7, 0b0000111 to 78.7, 0b0000110 to 78.1, 0b0111111 to 78.0)) {
            val r = SevenSegmentScaleReader.readPixels(paleGlowingDisplay(bits), 400, 480)!!
            assertEquals(kg, r.weightKg, 0.001)
            assertTrue("$kg should be a clear reading, was ${r.confidence}", r.confidence >= ScaleParser.CLEAR)
        }
    }

    @Test fun scaleIgnoresPrintedDivisionLabel() {
        // "Max 180 kg d=100 g" above a display showing Err, 0.0 or 0.1 was saved as 100 kg.
        val print = listOf("Max 180 kg d=100 g" to 20, "Max" to 20, "180" to 20, "kg" to 20, "d=100" to 20, "g" to 20, "Eagle" to 40)
        assertNull(ScaleParser.best(print, "Max 180 kg d=100 g\nEagle"))
        assertNull(ScaleParser.best(listOf("Mox 180 kg d=1O0 g" to 20, "180" to 20, "d=1O0" to 20, "100" to 20), "Mox 180 kg d=1O0 g"))
        assertNull(ScaleParser.best(listOf("d = 100g" to 20, "100g" to 20), "d = 100g"))
        // Real readings next to that print still come through, 100.0 kg included.
        assertEquals(74.95, ScaleParser.best(print + ("74.95" to 90), "Max 180 kg d=100 g\n74.95 kg")!!.weightKg, 0.001)
        assertEquals(100.0, ScaleParser.best(print + ("100.0" to 90), "Max 180 kg d=100 g\n100.0 kg")!!.weightKg, 0.001)
    }

    @Test fun printedWholeNumbersAreNotOfferedAsAWeight() {
        fun ocr(kg: Double, recent: Double?, text: String = "$kg") = ScaleParser.choose(listOf(ScaleReading(kg, 0.66, text, "ocr")), recent)!!
        assertTrue(ScaleParser.isPrintedNumber(ocr(100.0, 78.4, "Eagle 100")))
        assertFalse(ScaleParser.isPrintedNumber(ocr(100.0, 78.4, "100.0 kg")))
        assertFalse(ScaleParser.isPrintedNumber(ocr(78.0, 78.4)))
        assertFalse(ScaleParser.isPrintedNumber(ocr(95.4, 78.4)))
        assertFalse(ScaleParser.isPrintedNumber(ocr(100.0, null)))
    }

    @Test fun recognisesDisplaysWithoutAWeight() {
        for (s in listOf("Err", "0.0", "0.1 kg", "--", "0,0")) assertTrue(s, ScaleParser.isIdleDisplay(s))
        for (s in listOf("74.95", "", null, "78.4 kg", "abc")) assertFalse("$s", ScaleParser.isIdleDisplay(s))
        assertFalse(ScaleParser.showsError(listOf("Eagle", "Max", "kg")))
        // A real weight is never reported as an empty scale.
        assertNull(SevenSegmentScaleReader.readIdlePixels(paleGlowingDisplay(0b1100110), 400, 480))
    }

    @Test fun sevenSegmentReaderNeverSkipsAnUnreadableDigit() {
        // The last digit shows a pattern that is no digit: 78 must not come out as a clear weight.
        val r = SevenSegmentScaleReader.readPixels(paleGlowingDisplay(0b1010101), 400, 480)
        assertTrue("$r", r == null || r.confidence < ScaleParser.CLEAR)
    }

    @Test fun scaleChoicePrefersSegmentReaderOverTextRecognition() {
        val seg = ScaleReading(78.7, 0.82, "78.7", "7seg")
        val ocr = ScaleReading(78.1, 0.88, "78.1", "ocr")
        assertEquals(78.7, ScaleParser.choose(listOf(ocr, seg), 78.4)!!.reading.weightKg, 0.001)
        // Text recognition alone is kept but not presented as certain.
        val alone = ScaleParser.choose(listOf(ocr), 78.4)!!
        assertEquals(78.1, alone.reading.weightKg, 0.001)
        assertTrue(alone.reading.confidence < ScaleParser.CLEAR)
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

    @Test fun foodJsonDerivesMissingCaloriesAndReadsVariantKeys() {
        val f = FoodJson.parse("{\"items\":[{\"name\":\"Poha\",\"grams\":\"180 g\",\"calories\":0,\"protein_g\":5,\"carbs\":40,\"fat\":6,\"portion\":\"1 plate\",\"db_name\":\"Poha\"}]}").single()
        assertEquals(180.0, f.grams, 0.0)
        assertEquals(5 * 4 + 40 * 4 + 6 * 9.0, f.kcal, 0.001)
        assertEquals("1 plate", f.portion)
        assertEquals("Poha", f.dbName)
    }

    @Test fun foodJsonUsesDatabaseValuesForMatchedItems() {
        val roti = com.fitdecoded.india.data.db.FoodItem(id = 7, name = "Roti / Chapati (plain, whole wheat)", categoryId = null,
            kcalPer100 = 264.0, proteinPer100 = 8.7, carbsPer100 = 49.0, fatPer100 = 3.7, fibrePer100 = 4.9, source = "test")
        val ai = FoodJson.parse("{\"items\":[{\"name\":\"Chapati\",\"db_name\":\"roti / chapati (plain, whole wheat)\",\"grams\":80,\"kcal\":500,\"protein\":1,\"carbs\":1,\"fat\":1},{\"name\":\"Mystery curry\",\"db_name\":null,\"grams\":150,\"kcal\":220}]}")
        val out = FoodJson.withDatabase(ai, listOf(roti))
        assertEquals(7L, out[0].foodId)
        assertEquals(264.0 * 0.8, out[0].kcal, 0.001)
        assertEquals(roti.name, out[0].name)
        assertEquals(null, out[1].foodId)
        assertEquals(220.0, out[1].kcal, 0.0)
    }

    // ---- Backup encryption ----
    @Test fun backupEncryptionRoundTrip() {
        val data = ByteArray(5000) { (it % 251).toByte() }
        val enc = BackupCrypto.encrypt(data, "correct horse")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(data))
        assertArrayEquals(data, BackupCrypto.decrypt(enc, "correct horse"))
    }

    @Test fun backupEncryptionKeepsTheFileLayoutOlderVersionsRead() {
        // "FDENC1" + salt(16) + iv(12) + AES-GCM(ciphertext + 16-byte tag): backups and cloud copies made before
        // the memory fix must still open, and older app versions must open new ones.
        val data = ByteArray(70_000) { (it * 7 % 256).toByte() }
        val enc = BackupCrypto.encrypt(data, "pw123456")
        assertEquals(6 + 16 + 12 + data.size + 16, enc.size)
        val salt = enc.copyOfRange(6, 22); val iv = enc.copyOfRange(22, 34)
        val key = javax.crypto.spec.SecretKeySpec(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(javax.crypto.spec.PBEKeySpec("pw123456".toCharArray(), salt, 210_000, 256)).encoded, "AES",
        )
        val plain = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv)) }
            .doFinal(enc.copyOfRange(34, enc.size))
        assertArrayEquals(data, plain)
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
