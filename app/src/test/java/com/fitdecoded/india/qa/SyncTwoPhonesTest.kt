package com.fitdecoded.india.qa

import com.fitdecoded.india.auth.AuthException
import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.ItemSchedule
import com.fitdecoded.india.data.db.Medication
import com.fitdecoded.india.data.db.SleepEntry
import com.fitdecoded.india.data.db.WaterEntry
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.PlanTemplates
import com.fitdecoded.india.data.repo.createPlanFromTemplate
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.notify.MedReminders
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.Security
import java.util.zip.ZipFile

/** FIT-172 and FIT-124: two phones on one account, against a stand-in server. Names start with the case number in FIT-172. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncTwoPhonesTest {
    private val cloud = FakeCloud()
    private val t get() = Phone.today

    @Before fun setUp() { Security.addProvider(TestKeyStoreProvider()); Phone.setUp() }
    @After fun tearDown() = Security.removeProvider("AndroidKeyStore")

    private suspend fun pair(): Pair<FakeCloud.Device, FakeCloud.Device> {
        val a = cloud.Device("a"); val b = cloud.Device("b")
        a.repo.foodDao.insertFood(food("Poha")); a.repo.addWeight(WeightEntry(weightKg = 70.0, epochDay = t - 2, timestamp = 1), true)
        assertEquals(CloudSync.State.IDLE, a.join().state)
        assertEquals(CloudSync.State.IDLE, b.join().state)
        same(a, b)
        return a to b
    }
    private fun food(n: String) = FoodItem(name = n, categoryId = null, kcalPer100 = 130.0, proteinPer100 = 3.0, carbsPer100 = 25.0, fatPer100 = 2.0, fibrePer100 = 1.0, source = "User", isCustom = true)
    private fun same(a: FakeCloud.Device, b: FakeCloud.Device) = assertEquals(a.counts(), b.counts())
    private suspend fun both(a: FakeCloud.Device, b: FakeCloud.Device) {
        a.online = true; b.online = true
        for (p in listOf(a, b, a)) p.sync.syncNow().let { assertEquals("${p.name}: $it", CloudSync.State.IDLE, it.state) }
        same(a, b)
    }

    @Test fun case01and02_entriesTravelBothWays() = runBlocking {
        val (a, b) = pair()
        a.change { it.addWater(250, t) }; a.sync.syncNow(); b.sync.syncNow()
        assertEquals(1, b.count("water_entries"))
        b.change { it.addWater(500, t) }; b.sync.syncNow(); a.sync.syncNow()
        assertEquals(listOf(250, 500), a.repo.lifestyleDao.waterRange(t, t).map { it.amountMl }.sorted())
        same(a, b)
    }

    @Test fun case03_changesMadeOfflineOnBothAreKeptOnce() = runBlocking {
        val (a, b) = pair()
        a.online = false; b.online = false
        a.change { it.saveMealCombo("Breakfast", "BREAKFAST", listOf(it.itemFor(it.foodDao.allFoods().first { f -> f.name == "Poha" }, 100.0, "100 g"))) }
        b.change { it.addWeight(WeightEntry(weightKg = 69.5, epochDay = t, timestamp = 5), true) }
        assertEquals(CloudSync.State.ERROR, a.sync.syncNow().state)
        both(a, b)
        assertEquals(1, b.count("saved_meals")); assertEquals(1, b.count("saved_meal_items")); assertEquals(2, a.count("weight_entries"))
    }

    @Test fun case04and05_editsOfOneEntryAreCombined() = runBlocking {
        val (a, b) = pair()
        a.online = false; b.online = false
        a.change { r -> r.foodDao.updateFood(r.foodDao.allFoods().first { it.name == "Poha" }.copy(name = "Poha with peas")) }
        b.change { r -> r.foodDao.updateFood(r.foodDao.allFoods().first { it.name == "Poha" }.copy(kcalPer100 = 180.0)) }
        both(a, b)
        for (p in listOf(a, b)) assertEquals(180.0, p.repo.foodDao.allFoods().single { it.name == "Poha with peas" }.kcalPer100, 0.0)
        a.online = false; b.online = false
        a.change { r -> r.foodDao.updateFood(r.foodDao.allFoods().first { it.isCustom }.copy(kcalPer100 = 200.0)) }
        b.change { r -> r.foodDao.updateFood(r.foodDao.allFoods().first { it.isCustom }.copy(kcalPer100 = 210.0)) }
        both(a, b)
        assertEquals(a.repo.foodDao.allFoods().first { it.isCustom }.kcalPer100, b.repo.foodDao.allFoods().first { it.isCustom }.kcalPer100, 0.0)
    }

    @Test fun case06_deletedHereEditedThereKeepsTheEdit() = runBlocking {
        val (a, b) = pair()
        a.change { it.weightDao.delete(it.weightDao.all().single()) }
        b.change { it.weightDao.update(it.weightDao.all().single().copy(weightKg = 71.2)) }
        both(a, b)
        assertEquals(71.2, a.repo.weightDao.all().single().weightKg, 0.0)
        a.change { it.weightDao.delete(it.weightDao.all().single()) }
        both(a, b)
        assertEquals("a plain deletion reaches the other phone", 0, b.count("weight_entries"))
    }

    @Test fun case07_aWrongPassphraseChangesNothing() = runBlocking {
        val (a, _) = pair()
        val c = cloud.Device("c"); c.repo.addWater(100, t); val before = cloud.file; val counts = c.counts()
        assertTrue(c.join("something else").needsPassphrase)
        assertTrue(runCatching { c.sync.unlock("still wrong") }.exceptionOrNull() is AuthException)
        assertSame(before, cloud.file); assertEquals(counts, c.counts())
        assertEquals(CloudSync.State.IDLE, c.sync.unlock("correct horse").state)
        a.sync.syncNow(); same(a, c)
    }

    @Test fun case08_anUploadThatBreaksOffIsRepeated() = runBlocking {
        val (a, b) = pair()
        a.change { it.addWater(300, t) }
        cloud.dropNextUpload = true
        assertEquals(CloudSync.State.ERROR, a.sync.syncNow().state)
        assertTrue("still marked as waiting", a.sync.pending.value)
        both(a, b)
        assertEquals(1, b.count("water_entries"))
    }

    @Test fun case09_aThousandEntries() = runBlocking {
        val (a, b) = pair()
        a.change { r -> repeat(1000) { r.lifestyleDao.insertWater(WaterEntry(amountMl = 100 + it, epochDay = t - it % 300, timestamp = it.toLong())) } }
        val start = System.currentTimeMillis()
        both(a, b)
        assertEquals(1000, b.count("water_entries"))
        assertTrue("took ${System.currentTimeMillis() - start} ms", System.currentTimeMillis() - start < 60_000)
    }

    @Test fun case10_aNewerAppOnTheOtherPhoneIsExplained() = runBlocking {
        val (a, b) = pair()
        a.change { it.addWater(300, t) }; a.sync.syncNow()
        // The same file as if the other phone ran a later database version.
        val zip = com.fitdecoded.india.backup.BackupCrypto.decrypt(cloud.file!!, "correct horse")
        val manifest = DriveBackup.entryOf(zip, "manifest.json")!!.decodeToString().replace(Regex("\"schemaVersion\": ?\\d+"), "\"schemaVersion\": 99")
        cloud.file = com.fitdecoded.india.backup.BackupCrypto.encrypt(DriveBackup.withEntries(zip, mapOf("manifest.json" to manifest.toByteArray())), "correct horse"); cloud.stamp++
        val before = b.counts(); val file = cloud.file
        val s = b.sync.syncNow()
        assertTrue("$s", "newer" in s.message.orEmpty() || "Update" in s.message.orEmpty())
        assertEquals(before, b.counts()); assertSame(file, cloud.file)
    }

    @Test fun aReminderFromTheOtherPhoneRingsHereToo() = runBlocking {
        val (a, _) = pair()
        val mine = cloud.Device("legacy") // the phone whose alarms can be seen
        assertEquals(CloudSync.State.IDLE, mine.join().state)
        fun alarms() = org.robolectric.Shadows.shadowOf(Phone.app.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms
            .count { org.robolectric.Shadows.shadowOf(it.operation).savedIntent.action == MedReminders.ACTION_FIRE }
        assertEquals(0, alarms())
        a.change { r -> val m = r.saveMedication(Medication(name = "Metformin")); r.saveItemSchedule(ItemSchedule(itemType = "medication", itemId = m, hour = 8, minute = 0)) }
        a.sync.syncNow()
        assertEquals(CloudSync.State.IDLE, mine.sync.syncNow().state)
        assertEquals(1, alarms())
    }

    // ---------- FIT-124 and FIT-123: backup file and what each copy carries ----------

    private suspend fun fill() = with(Phone.repo) {
        addWater(250, t); addWeight(WeightEntry(weightKg = 69.0, epochDay = t, timestamp = System.currentTimeMillis()), true)
        val e = System.currentTimeMillis() - Phone.HOUR; saveSleep(SleepEntry(epochDay = t, sleepStart = e - 7 * Phone.HOUR, sleepEnd = e, quality = 4))
        foodDao.insertFood(food("Poha, home style")); saveMedication(Medication(name = "Metformin"))
    }

    @Test fun backupFileBringsBackEveryRowAndTheSettings() = runBlocking {
        fill()
        val st = Phone.c.settings
        val plan = Phone.repo.createPlanFromTemplate(PlanTemplates.all.first(), 3)
        st.setProgram(Transformation.Program(startEpochDay = t, lengthDays = 30, goal = Goal.FAT_LOSS, planId = plan, challengeId = 0, startWeightKg = 70.0, targetWeightKg = 65.0))
        st.setMealPlan("saved meal plan"); st.setStepGoal(12_000); st.setUnitSystem("imperial")
        val zip = Phone.c.backup.snapshotBytes()
        for (locked in listOf(null, "password1")) {
            val raw = if (locked == null) zip else Phone.c.backup.encrypt(zip, locked)
            if (locked != null) assertTrue(runCatching { Phone.c.backup.inspectBytes(raw, "password2") }.exceptionOrNull() is BackupException)
            val b = cloud.Device("restore${locked != null}")
            b.backup.restore(b.backup.inspectBytes(raw, locked))
            val again = cloud.Device("restore${locked != null}")
            assertEquals(Phone.repo.lifestyleDao.waterRange(t, t).size, again.count("water_entries"))
            assertEquals(Phone.repo.weightDao.all().size, again.count("weight_entries")); assertEquals(1, again.count("sleep_entries")); assertEquals(1, again.count("medications"))
        }
        st.setProgram(null); st.setMealPlan(null); st.setStepGoal(8000); st.setUnitSystem("metric")
        DriveBackup.applyPrefs(Phone.app, zip)
        val s = st.current()
        assertEquals(plan, s.transformation?.planId); assertEquals("saved meal plan", s.mealPlan); assertEquals(12_000, s.stepGoal); assertEquals("imperial", s.unitSystem)
    }

    @Test fun joiningACloudCopyFillsOnlyWhatIsMissing() = runBlocking {
        val st = Phone.c.settings
        st.setMealPlan("from the cloud"); st.setStepGoal(12_000)
        val zip = Phone.c.backup.snapshotBytes()
        st.setMealPlan("made here"); st.setStepGoal(9000)
        DriveBackup.applyPrefs(Phone.app, zip, onlyMissing = true)
        assertEquals("made here", st.current().mealPlan); assertEquals(9000, st.current().stepGoal)
        st.setMealPlan(null)
        DriveBackup.applyPrefs(Phone.app, zip, onlyMissing = true)
        assertEquals("from the cloud", st.current().mealPlan)
    }

    @Test fun aDamagedBackupIsRefused() = runBlocking {
        fill()
        val zip = Phone.c.backup.snapshotBytes()
        val damaged = zip.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        assertNotNull(runCatching { Phone.c.backup.inspectBytes(damaged, null) }.exceptionOrNull())
        assertNotNull(runCatching { Phone.c.backup.inspectBytes("hello".toByteArray(), null) }.exceptionOrNull())
        assertEquals(1, Phone.repo.lifestyleDao.waterRange(t, t).size)
    }

    @Test fun csvHasAFileForEveryTable() = runBlocking {
        fill()
        // FileProvider remembers the folders of the first simulated phone in this run; each test has a new one.
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            .let { (it.get(null) as MutableMap<*, *>).clear() }
        Exporter(Phone.app, Phone.repo).exportCsv()
        val f = File(Phone.app.cacheDir, "exports").listFiles()!!.single { it.name.endsWith(".zip") }
        ZipFile(f).use { z ->
            val text = z.entries().asSequence().associate { it.name to z.getInputStream(it).bufferedReader().readText() }
            assertTrue("\"Poha, home style\"" in text.getValue("my_foods.csv"))
            assertTrue("no built-in foods in the export", text.getValue("my_foods.csv").lines().size == 2)
            assertTrue("Asha" in text.getValue("profile.csv"))
            for (n in Exporter.OTHER_TABLES.keys) assertTrue(n, n in text)
            assertNull(text.keys.firstOrNull { it.isBlank() })
        }
    }
}
