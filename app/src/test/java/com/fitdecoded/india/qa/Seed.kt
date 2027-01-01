package com.fitdecoded.india.qa
import com.fitdecoded.india.*
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.domain.*
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.*
import org.robolectric.RuntimeEnvironment
object Seed {
    val app get() = RuntimeEnvironment.getApplication() as FitDecodedApp
    val c get() = app.container
    val t get() = Dates.today()
    const val H = 3_600_000L
    fun wm() { runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) } }
    fun base(units: String = "metric", pro: Boolean = true) = runBlocking(Dispatchers.IO) {
        val r = c.repo
        withTimeout(90_000) { while (app.getSharedPreferences("fd_flags", 0).getInt("food_seed_version", 0) == 0) delay(50) }
        r.completeOnboarding(UserProfile(name = "Asha", dateOfBirthEpochDay = Dates.today() - 30 * 365L, gender = "female", heightCm = 162.0, startWeightKg = 70.0, targetWeightKg = 62.0, units = units, activityLevel = ActivityLevel.LIGHT.name, experience = "beginner", fitnessLevel = "beginner", trainingLocation = "gym", workoutDaysPerWeek = 4, preferredWorkoutMinutes = 45, equipment = "Full gym", trainingPreferences = "", dietType = "vegetarian"), setOf(Goal.FAT_LOSS))
        c.settings.acceptPolicy(true); c.settings.setTourSeen(true); c.settings.setUnitSystem(units); c.settings.setOnboarded(true); c.settings.setCycleTrackingEnabled(true)
        if (pro) c.billing.setDebugPro(true)
    }
    fun full() = runBlocking(Dispatchers.IO) {
        val r = c.repo; val now = System.currentTimeMillis(); val t = t
        val foods = r.foodDao.allFoods()
        val roti = foods.first { it.name.contains("roti", true) }; val dal = foods.first { it.name.contains("dal", true) }
        for (d in 0..20) {
            val day = t - d
            r.addToMeal(day, "BREAKFAST", "", listOf(r.itemFor(roti, 80.0, "2 roti"), r.itemFor(dal, 150.0, "1 katori")))
            r.addToMeal(day, "LUNCH", "", listOf(r.itemFor(dal, 200.0, "200 g")))
            r.addWater(500, day); r.addWater(250, day)
            if (d > 0) r.addWeight(WeightEntry(weightKg = 70.0 - (20 - d) * 0.1, epochDay = day, timestamp = now - d * 24 * H, notes = ""), allowDuplicate = true)
            val e = Dates.date(day).atTime(0, 5).atZone(Dates.zone).toInstant().toEpochMilli()
            r.saveSleep(SleepEntry(epochDay = day, sleepStart = e - 7 * H, sleepEnd = e, quality = 1 + d % 5))
            r.saveRecovery(RecoveryEntry(epochDay = day, soreness = 2, fatigue = 2, energy = 4, motivation = 4, overall = 4, soreMuscles = "Chest"))
            r.saveActivity(ActivityEntry(epochDay = day, type = "steps", steps = 6000 + d * 200))
        }
        r.saveActivity(ActivityEntry(epochDay = t, type = "running", distanceKm = 5.0, durationMin = 30, activeKcal = 300.0))
        for (d in listOf(0, 30)) r.saveMeasurement(BodyMeasurement(epochDay = t - d, chest = 90.0, waist = 80.0 + d / 10.0, leftArm = 28.0))
        val f = java.io.File(app.filesDir, "images/progress").apply { mkdirs() }
        listOf("front" to 0, "front" to 30, "back" to 1).forEachIndexed { i, (p, d) ->
            val file = java.io.File(f, "p$i.jpg"); android.graphics.Bitmap.createBitmap(60, 80, android.graphics.Bitmap.Config.ARGB_8888).let { b -> file.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) } }
            r.bodyDao.insertPhoto(ProgressPhoto(epochDay = t - d, pose = p, filePath = file.absolutePath))
        }
        val ex = r.exerciseDao.byName("Bench Press") ?: r.exerciseDao.byName("Barbell Bench Press") ?: r.exerciseDao.get(1)!!
        for (d in listOf(10, 6, 2)) {
            val sid = r.startSession("Push day", null); r.addExerciseToSession(sid, ex.id)
            val we = r.sessionDao.exercises(sid).first()
            if (r.sessionDao.sets(we.id).isEmpty()) r.addSet(we.id)
            r.sessionDao.sets(we.id).forEach { s -> r.updateSet(s.copy(weightKg = 40.0 + 10 - d, reps = 10, completed = true, completedAt = now - d * 24 * H)) }
            r.finishSession(sid, "ok", 7); r.sessionDao.get(sid)?.let { r.sessionDao.update(it.copy(epochDay = t - d, startedAt = now - d * 24 * H - H, endedAt = now - d * 24 * H)) }
        }
        val sup = r.saveSupplement(Supplement(name = "Creatine", category = "creatine", servingSize = 5.0, servingUnit = "g"))
        r.addPurchase(SupplementPurchase(supplementId = sup, purchaseEpochDay = t, cost = 900.0, quantity = 250.0, expiryEpochDay = t + 200)); r.logIntake(SupplementIntake(supplementId = sup, epochDay = t, amount = 5.0))
        val med = r.saveMedication(Medication(name = "Metformin", dosage = "500 mg", stockCount = 30.0)); r.logMedicationIntake(med)
        r.saveItemSchedule(ItemSchedule(itemType = "medication", itemId = med, hour = 8, minute = 0)); r.saveItemSchedule(ItemSchedule(itemType = "supplement", itemId = sup, hour = 21, minute = 0))
        r.saveMedicalProfile(MedicalProfile(bloodGroup = "B+", conditions = "Asthma", emergencyContactName = "Ravi", emergencyContactPhone = "9999999999"))
        for ((k, v) in listOf("blood_pressure" to 118.0, "fasting_glucose" to 92.0, "hba1c" to 5.4, "vit_d" to 22.0)) for (d in listOf(0, 40)) r.habitDao.upsertBiomarker(BiomarkerEntry(epochDay = t - d, type = k, value = v, secondaryValue = if (k == "blood_pressure") 76.0 else null, unit = Biomarkers.byKey(k)!!.unit))
        for (d in listOf(5, 33, 61)) r.habitDao.upsertCycleLog(CycleLog(epochDay = t - d, flow = "medium", isPeriodStart = true, symptoms = "cramps"))
        r.fastingDao.insert(FastingSession(startAt = now - 40 * H, endAt = now - 24 * H, targetHours = 16)); r.fastingDao.insert(FastingSession(startAt = now - 3 * H, targetHours = 16))
        r.saveMealCombo("My breakfast", "BREAKFAST", listOf(r.itemFor(roti, 80.0, "2 roti")))
        r.saveRecipe(Recipe(name = "Dal rice", servings = 2.0), listOf(RecipeIngredient(recipeId = 0, foodId = dal.id, name = dal.name, grams = 200.0, kcalPer100 = dal.kcalPer100, proteinPer100 = dal.proteinPer100, carbsPer100 = dal.carbsPer100, fatPer100 = dal.fatPer100, fibrePer100 = dal.fibrePer100)))
        r.addGroceryItems(listOf("Paneer" to 200.0, "Rice" to 500.0))
        r.saveExercise(Exercise(name = "QA curl", description = "", primaryMuscle = "Biceps", secondaryMuscles = "", equipment = "Dumbbell", difficulty = "beginner", instructions = "", safetyTips = "", isCustom = true))
        for (h in listOf("resting_hr" to 62.0, "hrv_ms" to 45.0)) for (d in 0..9) r.healthDao.upsert(HealthMetric(epochDay = t - d, type = h.first, value = h.second + d % 3))
        r.habitDao.insertCoachMessage(CoachMessage(isUser = true, text = "log 500ml water")); r.habitDao.insertCoachMessage(CoachMessage(isUser = false, text = "Prepared", source = "rules"))
    }
}
