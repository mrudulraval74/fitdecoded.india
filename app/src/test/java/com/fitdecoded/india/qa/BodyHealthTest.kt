package com.fitdecoded.india.qa

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.data.db.BiomarkerEntry
import com.fitdecoded.india.data.db.CycleLog
import com.fitdecoded.india.data.db.FastingSession
import com.fitdecoded.india.data.db.MedicalProfile
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.data.db.SleepEntry
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.FitRepository.SaveResult
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.CycleTracker
import com.fitdecoded.india.domain.Fasting
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.notify.AlertReceiver
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.notify.MedBootReceiver
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalTime
import java.util.zip.ZipFile

/** FIT-88 and FIT-99 on the simulated phone: weight, photos, exports, water, sleep, fasts, vitals and cycle. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BodyHealthTest {
    private val r get() = Phone.repo
    private val t get() = Phone.today
    private val now get() = System.currentTimeMillis()

    @Before fun setUp() = Phone.setUp()

    private fun weight(kg: Double, day: Long = t, at: Long = now) = WeightEntry(weightKg = kg, epochDay = day, timestamp = at)

    @Test fun weightChecks() = runBlocking {
        r.weightDao.all().forEach { r.weightDao.delete(it) }
        r.addWeight(weight(70.0, t - 10, now - 240 * Phone.HOUR), true); val before = r.profileDao.targets()!!.calories
        assertTrue(r.addWeight(weight(69.0)) is SaveResult.Saved)
        assertEquals(69.0, r.weightDao.latest()!!.weightKg, 0.0)
        assertNotEquals("targets follow the weight", before, r.profileDao.targets()!!.calories)
        assertTrue("same weight within 2 minutes asks", r.addWeight(weight(69.0)) is SaveResult.PossibleDuplicate)
        assertTrue("80 kg after 69 kg asks", r.addWeight(weight(80.0)) is SaveResult.BigChange)
        val n = r.weightDao.all().size
        for (kg in listOf(24.0, 24.9, 300.1, 301.0)) Phone.refused("$kg kg") { r.addWeight(weight(kg), true) }
        Phone.refused("tomorrow") { r.addWeight(weight(69.0, t + 1), true) }
        Phone.refused("edit to 301 kg") { r.updateWeight(r.weightDao.latest()!!.copy(weightKg = 301.0)) }
        assertEquals(n, r.weightDao.all().size)
        r.deleteWeight(r.weightDao.latest()!!); assertEquals(70.0, r.weightDao.latest()!!.weightKg, 0.0)
        assertEquals("targets go back", before, r.profileDao.targets()!!.calories)
    }

    @Test fun poundsAndInches() {
        for (u in listOf("metric", "imperial")) for (kg in listOf(25.0, 69.4, 300.0)) assertEquals(kg, Units.displayToKg(Units.kgToDisplay(kg, u), u), 1e-9)
        assertEquals("152.1 lb", Units.fmtWeight(69.0, "imperial")); assertEquals("69.0 kg", Units.fmtWeight(69.0, "metric"))
        assertEquals("31.5 in", Units.fmtCircumference(80.0, "imperial"))
    }

    @Test fun photosStayInTheApp() = runBlocking {
        val src = File(Phone.app.cacheDir, "gallery.jpg"); src.outputStream().use { Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val path = Phone.c.images.importToPrivate(Uri.fromFile(src), "progress")
        assertNotNull(path); assertTrue("photo is outside the app: $path", path!!.startsWith(Phone.app.filesDir.absolutePath)); assertTrue(File(path).exists())
        val id = r.bodyDao.insertPhoto(ProgressPhoto(epochDay = t, pose = "front", filePath = path))
        r.deletePhoto(r.bodyDao.photos().first { it.id == id })
        assertTrue(r.bodyDao.photos().none { it.id == id }); assertFalse("the picture file is gone too", File(path).exists())
        assertTrue("the gallery copy isn't touched", src.exists())
    }

    @Test fun csvOpensInASpreadsheet() = runBlocking {
        r.addWeight(weight(69.0).copy(notes = "after run, \"empty\" stomach"), true)
        // FileProvider remembers the folders of the first simulated phone in this run; each test has a new one.
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            .let { (it.get(null) as MutableMap<*, *>).clear() }
        Exporter(Phone.app, r).exportCsv()
        val zip = File(Phone.app.cacheDir, "exports").listFiles()!!.first { it.name.endsWith(".zip") }
        ZipFile(zip).use { z ->
            val w = z.getInputStream(z.getEntry("weight.csv")).bufferedReader().readLines()
            assertEquals("date,time,weight_kg,source,notes", w.first())
            assertTrue(w.last(), w.last().contains("69.0") && w.last().endsWith("\"after run, \"\"empty\"\" stomach\""))
        }
        val rep = Analytics(r).report(t - 6, t); assertEquals(t - 6, rep.from); assertEquals(t, rep.to)
    }

    @Test fun waterAndSleep() = runBlocking {
        r.addWater(250); r.addWater(250); assertEquals(500, r.lifestyleDao.waterTotal(t))
        Phone.refused("0 ml") { r.addWater(0) }; Phone.refused("5,001 ml") { r.addWater(5001) }
        fun night(q: Int, day: Long = t - 1) = SleepEntry(epochDay = day, quality = q,
            sleepStart = Dates.date(day - 1).atTime(LocalTime.of(23, 0)).atZone(Dates.zone).toInstant().toEpochMilli(),
            sleepEnd = Dates.date(day).atTime(LocalTime.of(6, 30)).atZone(Dates.zone).toInstant().toEpochMilli())
        r.saveSleep(night(2)); r.saveSleep(night(4))
        val s = r.lifestyleDao.sleepRange(t - 1, t - 1).single()
        assertEquals(4, s.quality); assertEquals(450, (s.sleepEnd - s.sleepStart) / 60_000)
        Phone.refused("waking before sleeping") { r.saveSleep(s.copy(id = 0, sleepEnd = s.sleepStart - 1)) }
        Phone.refused("waking in the future") { r.saveSleep(SleepEntry(epochDay = t, sleepStart = now - Phone.HOUR, sleepEnd = now + 2 * Phone.HOUR, quality = 3)) }
    }

    private val shown get() = shadowOf(Phone.app.getSystemService(NotificationManager::class.java))
    private fun fire() = AlertReceiver().onReceive(Phone.app, Intent().putExtra("id", Alerts.FAST).putExtra("title", "Fast complete").putExtra("text", "x"))
    private suspend fun rings(what: String, yes: Boolean, f: () -> Unit) {
        shown.setNotificationsEnabled(true); Phone.app.getSystemService(NotificationManager::class.java).cancelAll(); f()
        if (yes) Phone.waitUntil { shown.getNotification(Alerts.FAST) != null } else { delay(700); assertNull(what, shown.getNotification(Alerts.FAST)) }
    }

    @Test fun fastRingsOnceAndOnlyWhenReached() = runBlocking {
        shadowOf(Phone.app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        r.fastingDao.insert(FastingSession(startAt = now - 16 * Phone.HOUR - 1000, targetHours = 16)); val fast = r.fastingDao.active()!!
        rings("goal reached", true) { fire() }
        rings("the same fast again", false) { fire() }
        // A restart used to show "Fast complete" again for a fast that had already passed its goal.
        val alarms = shadowOf(Phone.app.getSystemService(android.app.AlarmManager::class.java)); alarms.scheduledAlarms.clear()
        MedBootReceiver().onReceive(Phone.app, Intent(Intent.ACTION_BOOT_COMPLETED)); delay(700)
        assertTrue("alarm for a finished goal", alarms.scheduledAlarms.none { it.triggerAtTime == fast.startAt + 16 * Phone.HOUR })
        r.fastingDao.update(fast.copy(endAt = now))
        // Ended early from "Log anything": the alarm that is still set must stay silent.
        r.fastingDao.insert(FastingSession(startAt = now - 5 * Phone.HOUR, targetHours = 16)); val early = r.fastingDao.active()!!
        r.fastingDao.update(early.copy(endAt = now)); rings("ended early", false) { fire() }
        // Streak: a fast that met its goal on each of the last three days.
        val done = (0..2).map { FastingSession(startAt = now - it * 24 * Phone.HOUR - 17 * Phone.HOUR, endAt = now - it * 24 * Phone.HOUR, targetHours = 16) }
        assertEquals(3, Fasting.streak(done)); assertEquals(0, Fasting.streak(done.map { it.copy(targetHours = 18) }))
    }

    @Test fun vitalsAndConditionsChangeThePlan() = runBlocking {
        assertTrue(HealthScreening.load(r).stopToday.isEmpty())
        r.saveBiomarkers(listOf(BiomarkerEntry(epochDay = t, type = "blood_pressure", value = 185.0, secondaryValue = 115.0, unit = "mmHg")))
        assertTrue("185/115 stops training today", HealthScreening.load(r).stopToday.isNotEmpty())
        r.habitDao.allBiomarkers().forEach { r.habitDao.deleteBiomarker(it) }
        suspend fun with(c: String) = r.saveMedicalProfile((r.medicalDao.profile() ?: MedicalProfile()).copy(conditions = c)).let { HealthScreening.load(r) }
        assertEquals("Rice, brown (cooked)", with("Diabetes").foodSwaps["Rice, white (cooked)"])
        val preg = with("Diabetes, Pregnant"); assertTrue(preg.lowerIntensity || preg.needsDoctorClearance); assertTrue(preg.conditions.size >= 2)
        assertTrue("no extra protein with kidney disease", with("Kidney disease").noProteinBoost)
        assertTrue(with("").conditions.isEmpty())
    }

    @Test fun cycleEstimates() = runBlocking {
        for (start in listOf(t - 58, t - 30)) for (d in 0..4) r.habitDao.upsertCycleLog(CycleLog(epochDay = start + d, flow = "medium", isPeriodStart = d == 0))
        val s = CycleTracker.summarize(r.habitDao.cycleLogs(), t)
        assertEquals(listOf(t - 58, t - 30), s.periodStartDays); assertEquals(28, s.avgCycleLength); assertEquals(t - 2, s.nextPeriodDay)
        assertNull(CycleTracker.summarize(emptyList(), t).phase)
    }
}
