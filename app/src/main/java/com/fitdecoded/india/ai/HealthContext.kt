package com.fitdecoded.india.ai

import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed

/**
 * One health summary that every AI food or exercise suggestion is checked against: body, diet rules, allergies,
 * conditions, medicines, supplements, latest vitals and lab results (flagged when outside the typical range),
 * watch recovery data and today's readiness. Missing data is said to be missing, never shown as normal.
 * No name, email, phone or emergency contacts are included.
 */
object HealthContext {
    /** Added to every system prompt that suggests food or exercise. */
    const val RULES = "Before suggesting any food or exercise, check the HEALTH CONTEXT and adapt to it: " +
        "never suggest foods that break the diet type or contain listed allergies, intolerances or foods to avoid; " +
        "respect medical conditions, medicines and injuries; and adjust for vitals or lab results flagged as outside the typical range " +
        "(for example less salt and no maximal straining lifts with high blood pressure, low-GI carbs, fibre and post-meal walks with high glucose or HbA1c, " +
        "less saturated and fried fat with high LDL or triglycerides, iron-rich foods with vitamin C for low hemoglobin or ferritin, " +
        "lighter training on low-readiness days). When an adaptation applies, say briefly why in one line. " +
        "You are not a doctor: don't diagnose or change medicines, and suggest checking with their doctor when a result is far outside range."

    suspend fun build(repo: FitRepository): String {
        val today = Dates.today()
        val p = repo.profileDao.get()
        val lines = mutableListOf<String>()

        p?.let {
            val w = repo.weightDao.latest()?.weightKg ?: it.startWeightKg
            val bmi = if (it.heightCm > 0) w / ((it.heightCm / 100) * (it.heightCm / 100)) else null
            lines += "Body: age ${Dates.age(it.dateOfBirthEpochDay)}, ${it.gender ?: "gender not set"}, ${it.heightCm.fmt0()} cm, ${w.fmt1()} kg" +
                (bmi?.let { b -> ", BMI ${b.fmt1()}" } ?: "") + ", target ${it.targetWeightKg.fmt1()} kg, activity ${it.activityLevel.lowercase().replace('_', ' ')}" +
                (it.experience.takeIf { s -> s.isNotBlank() }?.let { s -> ", $s" } ?: "") + "."
            lines += "Diet type: ${DietType.of(it.dietType).label}" + (it.customDiet.takeIf { s -> s.isNotBlank() }?.let { s -> " ($s)" } ?: "") + "."
            lines += "Allergies: ${it.allergies.ifBlank { "none recorded" }}. Intolerances: ${it.intolerances.ifBlank { "none recorded" }}. " +
                "Foods to avoid: ${it.foodsToAvoid.ifBlank { "none recorded" }}." +
                (it.mealPreferences.takeIf { s -> s.isNotBlank() }?.let { s -> " Meal preferences: $s." } ?: "")
            it.trainingPreferences.takeIf { s -> s.isNotBlank() }?.let { s -> lines += "Training notes / injuries: $s." }
        } ?: run { lines += "Profile not set up." }

        repo.medicalDao.profile()?.let { mp ->
            lines += "Medical conditions: ${mp.conditions.ifBlank { "none recorded" }}." +
                (mp.drugAllergies.takeIf { it.isNotBlank() }?.let { " Drug allergies: $it." } ?: "") +
                (mp.pastSurgeries.takeIf { it.isNotBlank() }?.let { " Past surgeries: $it." } ?: "")
        } ?: run { lines += "Medical conditions: none recorded." }

        val meds = repo.medicalDao.activeMedications()
        lines += "Medicines: " + (if (meds.isEmpty()) "none recorded" else meds.joinToString { m ->
            listOf(m.name, m.dosage, m.instructions).filter { it.isNotBlank() }.joinToString(" ")
        }) + "."
        val supps = repo.supplementDao.active()
        if (supps.isNotEmpty()) lines += "Supplements: " + supps.joinToString { "${it.name} ${it.servingSize.trimmed()} ${it.servingUnit}" } + "."

        // Latest value of each vital / lab test, flagged against the typical range.
        val vitals = Biomarkers.TYPES.mapNotNull { spec ->
            val last = repo.habitDao.biomarkersByType(spec.key).lastOrNull() ?: return@mapNotNull null
            val v = if (spec.key == "blood_pressure" && last.secondaryValue != null) "${last.value.trimmed()}/${last.secondaryValue.trimmed()}" else last.value.trimmed()
            val status = Biomarkers.status(spec, last.value, last.secondaryValue)
            val flag = if (status.contains("typical range", true)) "normal" else "FLAG: $status"
            "${spec.label} $v ${spec.unit} (${Dates.date(last.epochDay)}, $flag)"
        }
        lines += "Vitals & lab results: " + (if (vitals.isEmpty()) "none recorded" else vitals.joinToString("; ")) + "."

        // Watch / Health Connect recovery signals, 7-day averages.
        val metrics = repo.healthDao.range(today - 6, today)
        fun avg(type: String) = metrics.filter { it.type == type }.map { it.value }.takeIf { it.isNotEmpty() }?.average()
        val watch = listOfNotNull(
            avg("resting_hr")?.let { "resting HR ${it.fmt0()} bpm" },
            avg("hrv_ms")?.let { "HRV ${it.fmt0()} ms" },
            avg("sleep_min")?.let { "sleep ${(it / 60).fmt1()} h" },
            avg("steps")?.let { "steps ${it.fmt0()}/day" },
            avg("spo2")?.let { "SpO2 ${it.fmt0()}%" },
        )
        if (watch.isNotEmpty()) lines += "Watch, 7-day average: ${watch.joinToString(", ")}."

        runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()?.summary()?.takeIf { it.isNotBlank() }?.let {
            lines += "App safety screen (follow it): $it"
        }

        runCatching { repo.computeReadinessToday(today) }.getOrNull()?.let { r ->
            r.score?.let { s -> lines += "Today's readiness: $s/100 (${r.band}). ${r.advice}" + if (com.fitdecoded.india.LaunchFeatures.later()) "" else " The app doesn't show this score: use it to adjust training, but never quote the number." }
        }
        return "HEALTH CONTEXT (from the user's app, today ${java.time.LocalDate.now()}):\n" + lines.joinToString("\n")
    }
}
