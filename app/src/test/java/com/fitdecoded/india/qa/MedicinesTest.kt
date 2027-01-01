package com.fitdecoded.india.qa

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.fitdecoded.india.data.db.ItemSchedule
import com.fitdecoded.india.data.db.MedicalProfile
import com.fitdecoded.india.data.db.Medication
import com.fitdecoded.india.data.db.Supplement
import com.fitdecoded.india.data.repo.RepeatDoseException
import com.fitdecoded.india.notify.MedBootReceiver
import com.fitdecoded.india.notify.MedReminderReceiver
import com.fitdecoded.india.notify.MedReminders
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** FIT-105 and FIT-106: dose reminders, doses and stock. Each name starts with the case number in FIT-106. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MedicinesTest {
    private val r get() = Phone.repo
    private val t get() = Phone.today
    private val alarms get() = shadowOf(Phone.app.getSystemService(AlarmManager::class.java))
    private val notices get() = shadowOf(Phone.app.getSystemService(NotificationManager::class.java))

    @Before fun setUp() {
        shadowOf(Phone.app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Phone.setUp()
    }

    private suspend fun med(name: String = "Metformin", stock: Double? = 10.0, dose: Double = 1.0) =
        r.saveMedication(Medication(name = name, dosage = "500 mg", stockCount = stock, dosePerTake = dose))
    private suspend fun remind(item: Long, hour: Int = 8, type: String = "medication", days: String = "1,2,3,4,5,6,7") =
        r.saveItemSchedule(ItemSchedule(itemType = type, itemId = item, hour = hour, minute = 0, daysMask = days))
    private suspend fun stock(id: Long) = r.medicalDao.getMedication(id)!!.stockCount!!
    private fun intent(action: String, s: Long, item: Long, type: String = "medication", title: String = "") =
        Intent(action).putExtra("schedule_id", s).putExtra("item_type", type).putExtra("item_id", item).putExtra("title", title)
    private suspend fun send(i: Intent) { MedReminderReceiver().onReceive(Phone.app, i); delay(700) }
    private fun shown(s: Long) = notices.getNotification(MedReminders.notifId(s))?.extras?.getString("android.title")
    private fun alarmsFor(s: Long) = alarms.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.let { i -> i.action == MedReminders.ACTION_FIRE && i.getLongExtra("schedule_id", 0) == s } }

    @Test fun case01_nameIsNeeded() = runBlocking {
        Phone.refused("no name") { r.saveMedication(Medication(name = " ")) }
        assertTrue(med() > 0)
    }

    @Test fun case03to06_stockFollowsEachDose() = runBlocking {
        val m = med()
        r.logMedicationIntake(m)
        assertEquals(9.0, stock(m), 0.0)
        val again = runCatching { r.logMedicationIntake(m) }.exceptionOrNull() as RepeatDoseException
        assertEquals("the second tap must ask first", 9.0, stock(m), 0.0)
        again.logAnyway()
        assertEquals(8.0, stock(m), 0.0)
        val dose = r.medicalDao.intakeRange(t, t).first { it.medicationId == m }
        r.deleteMedicationIntake(dose)
        assertEquals(9.0, stock(m), 0.0)
        r.restoreMedicationIntake(dose)
        assertEquals(8.0, stock(m), 0.0)
        val quarter = med("Thyroxine", dose = 0.25)
        r.logMedicationIntake(quarter)
        assertEquals(9.75, stock(quarter), 0.0)
    }

    @Test fun case08_alarmsReturnAfterARestartAndATimeChange() = runBlocking {
        val s = remind(med())
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            MedReminders.cancel(Phone.app, s)
            assertEquals(0, alarmsFor(s).size)
            MedBootReceiver().onReceive(Phone.app, Intent(action))
            Phone.waitUntil { alarmsFor(s).isNotEmpty() }
            assertEquals(action, 1, alarmsFor(s).size)
        }
    }

    @Test fun aDoseDueWhileThePhoneWasOffIsShownAfterTheRestart() = runBlocking {
        val m = med(); val s = remind(m, hour = 8); val night = remind(m, hour = 21)
        val noon = Dates.date(t).atStartOfDay(Dates.zone)
        MedReminders.showDosesMissedWhileOff(Phone.app, noon.withHour(12))
        assertNull("four hours old is too late to suggest", shown(s))
        MedReminders.showDosesMissedWhileOff(Phone.app, noon.withHour(9))
        assertEquals("Take Metformin · 500 mg", shown(s))
        assertNull("not due yet", shown(night))
        Phone.app.getSystemService(NotificationManager::class.java).cancelAll()
        r.logMedicationIntake(m, scheduleId = s)
        MedReminders.showDosesMissedWhileOff(Phone.app, noon.withHour(9))
        assertNull("already taken", shown(s))
    }

    @Test fun case09_markTakenCountsOnce() = runBlocking {
        val m = med(); val s = remind(m)
        repeat(2) { send(intent(MedReminders.ACTION_MARK_TAKEN, s, m)) }
        assertEquals(1, r.medicalDao.intakeRange(t, t).count { it.medicationId == m })
        assertEquals(9.0, stock(m), 0.0)
    }

    @Test fun case10_snoozeComesBackAfter15Minutes() = runBlocking {
        val m = med(); val s = remind(m)
        send(intent(MedReminders.ACTION_FIRE, s, m))
        assertEquals("Take Metformin · 500 mg", shown(s))
        val before = System.currentTimeMillis()
        MedReminders.cancel(Phone.app, s)
        send(intent(MedReminders.ACTION_SNOOZE, s, m))
        assertNull(shown(s))
        assertEquals(15.0, (alarmsFor(s).single().triggerAtTime - before) / 60_000.0, 0.2)
    }

    @Test fun case11_onlyTheChosenDays() = runBlocking {
        val tomorrow = Dates.date(t + 1).dayOfWeek.value
        val s = remind(med(), days = "$tomorrow")
        MedReminders.syncAll(Phone.app)
        val at = java.time.Instant.ofEpochMilli(alarmsFor(s).single().triggerAtTime).atZone(Dates.zone)
        assertEquals(tomorrow, at.dayOfWeek.value)
    }

    @Test fun case12_nothingRingsWhenPausedOrDeleted() = runBlocking {
        val m = med(); val s = remind(m)
        send(intent(MedReminders.ACTION_SNOOZE, s, m))
        r.saveMedication(r.medicalDao.getMedication(m)!!.copy(isActive = false))
        // The snooze alarm was already on its way.
        send(intent(MedReminders.ACTION_FIRE, s, m, title = "Take Metformin"))
        assertNull("rang although paused", shown(s))
        MedReminders.syncAll(Phone.app)
        assertEquals("alarms left after pausing", 0, alarmsFor(s).size)
        r.deleteMedication(r.medicalDao.getMedication(m)!!)
        send(intent(MedReminders.ACTION_FIRE, s, m, title = "Take Metformin"))
        assertNull("rang although deleted", shown(s))
    }

    @Test fun anOldAlarmShowsWhatIsSavedNow() = runBlocking {
        val m = med("Amlodipine"); val s = remind(m)
        send(intent(MedReminders.ACTION_FIRE, s, m, title = "Take Metformin · 1000 mg"))
        assertEquals("Take Amlodipine · 500 mg", shown(s))
    }

    @Test fun aDoseAlreadyTakenDoesNotRing() = runBlocking {
        val m = med(); val s = remind(m); val evening = remind(m, hour = 20)
        r.logMedicationIntake(m, scheduleId = s)
        send(intent(MedReminders.ACTION_FIRE, s, m))
        assertNull(shown(s))
        send(intent(MedReminders.ACTION_FIRE, evening, m))
        assertEquals("the evening dose is still due", "Take Metformin · 500 mg", shown(evening))
    }

    @Test fun case14_supplementDosesAreCountedByReminder() = runBlocking {
        val sup = r.saveSupplement(Supplement(name = "Creatine", category = "other", servingSize = 5.0, servingUnit = "g"))
        val evening = remind(sup, hour = 20, type = "supplement"); val morning = remind(sup, type = "supplement")
        send(intent(MedReminders.ACTION_MARK_TAKEN, morning, sup, "supplement"))
        for (s in listOf(morning, evening)) send(intent(MedReminders.ACTION_FIRE, s, sup, "supplement"))
        assertNull(shown(morning))
        assertEquals("Take Creatine", shown(evening))
    }

    @Test fun case16_medicalIdIsReadWithoutInternet() = runBlocking {
        r.saveMedicalProfile(MedicalProfile(bloodGroup = "B+", conditions = "Asthma", emergencyContactName = "Ravi", emergencyContactPhone = "9999999999"))
        val p = r.medicalDao.profile()!!
        assertEquals(listOf("B+", "Asthma", "Ravi", "9999999999"), listOf(p.bloodGroup, p.conditions, p.emergencyContactName, p.emergencyContactPhone))
    }
}
