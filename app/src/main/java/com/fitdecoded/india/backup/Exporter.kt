package com.fitdecoded.india.backup

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** CSV and PDF exports generated from real database records, written to a private cache shared via FileProvider. */
class Exporter(private val context: Context, private val repo: FitRepository) {
    private val dir get() = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun uri(f: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)

    private fun csv(vararg v: Any?): String = v.joinToString(",") { x ->
        val s = x?.toString() ?: ""
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    /** All personal records as a ZIP of CSV files. */
    suspend fun exportCsv(): Uri = withContext(Dispatchers.IO) {
        val far = 0L; val now = Dates.today()
        val files = linkedMapOf<String, List<String>>()
        files["weight.csv"] = listOf(csv("date", "time", "weight_kg", "source", "notes")) +
            repo.weightDao.all().map { csv(Dates.date(it.epochDay), Dates.fmtTime(it.timestamp), it.weightKg, it.source, it.notes) }
        val meals = repo.mealDao.mealsInRange(far, now).associateBy { it.id }
        files["food_log.csv"] = listOf(csv("date", "meal", "food", "grams", "serving", "kcal", "protein_g", "carbs_g", "fat_g", "fibre_g", "estimate")) +
            repo.mealDao.itemsInRange(far, now).mapNotNull { i -> meals[i.mealId]?.let { m ->
                csv(Dates.date(m.epochDay), m.customName.ifBlank { m.mealType }, i.name, i.grams.fmt1(), i.servingLabel, i.kcal.fmt1(), i.protein.fmt1(), i.carbs.fmt1(), i.fat.fmt1(), i.fibre.fmt1(), i.isEstimate)
            } }
        files["workout_sets.csv"] = listOf(csv("date", "session_id", "exercise", "muscle", "weight_kg", "reps", "duration_s", "distance_m", "warmup")) +
            repo.sessionDao.completedSets(far, now).map { csv(Dates.date(it.epochDay), it.sessionId, it.exerciseName, it.primaryMuscle, it.weightKg, it.reps, it.durationSec, it.distanceM, it.isWarmup) }
        files["workout_sessions.csv"] = listOf(csv("date", "name", "active_minutes", "effort", "notes")) +
            repo.sessionDao.completedInRange(far, now).map { csv(Dates.date(it.epochDay), it.name, it.accumulatedActiveMs / 60000, it.perceivedEffort, it.notes) }
        files["personal_records.csv"] = listOf(csv("exercise_id", "exercise", "type", "value", "weight_kg", "reps", "date")) +
            repo.sessionDao.allRecords().map { r -> csv(r.exerciseId, repo.exerciseDao.get(r.exerciseId)?.name, r.recordType, r.value.fmt1(), r.weightKg, r.reps, Dates.date(Dates.dayOf(r.achievedAt))) }
        files["measurements.csv"] = listOf(csv("date", *Analytics.MEASUREMENT_FIELDS.map { it.first + " (cm)" }.toTypedArray(), "notes")) +
            repo.bodyDao.measurements().map { m -> csv(Dates.date(m.epochDay), *Analytics.MEASUREMENT_FIELDS.map { it.second(m) }.toTypedArray(), m.notes) }
        val dailySets = repo.sessionDao.completedSets(far, now)
        files["daily_summary.csv"] = listOf(csv("date", "meals", "kcal", "protein_g", "carbs_g", "fat_g", "fibre_g", "workouts", "exercises", "working_sets", "active_minutes", "volume_kg")) +
            com.fitdecoded.india.domain.DailyLog.build(meals.values.toList(), repo.mealDao.itemsInRange(far, now), repo.sessionDao.completedInRange(far, now), dailySets)
                .sortedBy { it.epochDay }.map { d ->
                    csv(Dates.date(d.epochDay), d.meals.size, d.totals.kcal.fmt1(), d.totals.protein.fmt1(), d.totals.carbs.fmt1(), d.totals.fat.fmt1(), d.totals.fibre.fmt1(),
                        d.workouts.size, d.exerciseCount, d.workouts.sumOf { it.totalSets }, d.workouts.sumOf { it.activeMinutes }, d.workouts.sumOf { it.totalVolumeKg }.fmt1())
                }
        files["water.csv"] = listOf(csv("date", "total_ml")) + repo.lifestyleDao.waterByDay(far, now).map { csv(Dates.date(it.epochDay), it.amount.fmt0()) }
        files["sleep.csv"] = listOf(csv("wake_date", "sleep_start", "wake_up", "hours", "quality", "notes")) +
            repo.lifestyleDao.sleepRange(far, now).map { csv(Dates.date(it.epochDay), Dates.dateTime(it.sleepStart), Dates.dateTime(it.sleepEnd), ((it.sleepEnd - it.sleepStart) / 3_600_000.0).fmt1(), it.quality, it.notes) }
        files["recovery.csv"] = listOf(csv("date", "soreness", "fatigue", "energy", "motivation", "overall", "sore_muscles", "rest_day")) +
            repo.lifestyleDao.recoveryRange(far, now).map { csv(Dates.date(it.epochDay), it.soreness, it.fatigue, it.energy, it.motivation, it.overall, it.soreMuscles, it.isRestDay) }
        files["activity.csv"] = listOf(csv("date", "type", "steps", "distance_km", "duration_min", "active_kcal", "source")) +
            repo.lifestyleDao.activityRange(far, now).map { csv(Dates.date(it.epochDay), it.type, it.steps, it.distanceKm, it.durationMin, it.activeKcal, it.source) }
        val supps = repo.supplementDao.active().associateBy { it.id }
        files["supplement_intake.csv"] = listOf(csv("date", "supplement", "amount", "unit")) +
            repo.supplementDao.intakeRange(far, now).map { i -> csv(Dates.date(i.epochDay), supps[i.supplementId]?.name ?: i.supplementId, i.amount, supps[i.supplementId]?.servingUnit) }
        repo.medicalDao.profile()?.let { mp ->
            files["medical_profile.csv"] = listOf(
                csv("blood_group", "conditions", "drug_allergies", "vaccinations", "past_surgeries", "doctor_name", "doctor_phone", "ice_name", "ice_relation", "ice_phone", "insurance", "notes"),
                csv(mp.bloodGroup, mp.conditions, mp.drugAllergies, mp.vaccinations, mp.pastSurgeries, mp.doctorName, mp.doctorPhone, mp.emergencyContactName, mp.emergencyContactRelation, mp.emergencyContactPhone, mp.insuranceInfo, mp.notes),
            )
        }
        val allMeds = repo.medicalDao.activeMedications().associateBy { it.id }
        files["medications.csv"] = listOf(csv("name", "dosage", "form", "instructions", "prescribed_by", "stock", "unit", "as_needed")) +
            allMeds.values.map { m -> csv(m.name, m.dosage, m.form, m.instructions, m.prescribedBy, m.stockCount, m.unitLabel, m.isAsNeeded) }
        files["medication_intake.csv"] = listOf(csv("date", "time", "medication", "status", "dose")) +
            repo.medicalDao.intakeRange(far, now).map { i -> csv(Dates.date(i.epochDay), Dates.fmtTime(i.timestamp), allMeds[i.medicationId]?.name ?: i.medicationId, i.status, i.doseLabel) }
        files["biomarkers.csv"] = listOf(csv("date", "time", "type", "value", "secondary_value", "unit", "source", "notes")) +
            repo.habitDao.allBiomarkers().map { b -> csv(Dates.date(b.epochDay), Dates.fmtTime(b.timestamp), b.type, b.value, b.secondaryValue, b.unit, b.source, b.notes) }
        files["cycle_logs.csv"] = listOf(csv("date", "flow", "period_start", "symptoms", "notes")) +
            repo.habitDao.cycleLogs().map { c -> csv(Dates.date(c.epochDay), c.flow, c.isPeriodStart, c.symptoms, c.notes) }
        files["health_metrics.csv"] = listOf(csv("date", "type", "value")) +
            repo.healthDao.range(far, now).map { h -> csv(Dates.date(h.epochDay), h.type, h.value) }
        files["fasting_sessions.csv"] = listOf(csv("start_date", "start_time", "end_time", "target_hours", "notes")) +
            repo.fastingDao.all().map { f -> csv(Dates.date(Dates.dayOf(f.startAt)), Dates.dateTime(f.startAt), f.endAt?.let { Dates.dateTime(it) }, f.targetHours, f.notes) }
        files["item_schedules.csv"] = listOf(csv("item_type", "item_id", "hour", "minute", "days_mask", "label", "enabled")) +
            repo.medicalDao.allSchedules().map { s -> csv(s.itemType, s.itemId, s.hour, s.minute, s.daysMask, s.label, s.enabled) }

        val out = File(dir, "FitDecoded_export_${Dates.date(now)}.zip")
        ZipOutputStream(out.outputStream()).use { z -> files.forEach { (n, lines) -> z.putNextEntry(ZipEntry(n)); z.write(lines.joinToString("\n").toByteArray()); z.closeEntry() } }
        uri(out)
    }

    /** A paginated A4 PDF report for the chosen period, respecting the user's metric or imperial unit setting. */
    suspend fun exportPdf(r: Analytics.Report, title: String, unitSys: String? = null): Uri = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val w = 595; val h = 842; val margin = 40f
        val titleP = Paint().apply { textSize = 22f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.BLACK }
        val headP = Paint().apply { textSize = 14f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.rgb(60, 110, 20) }
        val bodyP = Paint().apply { textSize = 11f; color = Color.DKGRAY }
        val footP = Paint().apply { textSize = 9f; color = Color.GRAY }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun newPage() {
            page?.let { p -> p.canvas.drawText("FITDECODED · Developed by VERIQON TECHNOLOGIES · page $pageNo", margin, h - 20f, footP); doc.finishPage(p) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = margin + 10
        }
        fun line(text: String, p: Paint = bodyP, gap: Float = 16f) { if (y > h - 60) newPage(); page!!.canvas.drawText(text, margin, y, p); y += gap }
        fun head(text: String) { y += 8; line(text, headP, 20f) }

        newPage()
        line("FITDECODED", titleP, 26f)
        line(title, bodyP.apply { textSize = 12f }, 16f); bodyP.textSize = 11f
        line("Period: ${Dates.fmtDay(r.from)} – ${Dates.fmtDay(r.to)} · Generated ${Dates.fmtDay(Dates.today())}")
        line("All figures come from your recorded data. Nutrition values may include estimates. Not medical advice.", footP, 14f)

        head("Weight")
        val wUnit = com.fitdecoded.india.domain.Units.weightUnit(unitSys)
        r.weight.start?.let { line("Starting weight: ${com.fitdecoded.india.domain.Units.fmtWeight(it.weightKg, unitSys)} (${Dates.fmtDay(it.epochDay)})") }
        r.weight.current?.let { line("Current weight: ${com.fitdecoded.india.domain.Units.fmtWeight(it.weightKg, unitSys)} (${Dates.fmtDay(it.epochDay)})") }
        r.weight.target?.let { line("Target weight: ${com.fitdecoded.india.domain.Units.fmtWeight(it, unitSys)}") }
        line("Change in period: " + (r.weight.netChange?.let { com.fitdecoded.india.domain.Units.fmtSignedWeight(it, unitSys) } ?: "not enough entries"))
        r.weight.weeklyRate?.let { line("Trend: ${com.fitdecoded.india.domain.Units.fmtSignedWeight(it, unitSys)}/week") }
        if (r.weight.lowest != null) line("Lowest ${com.fitdecoded.india.domain.Units.fmtWeight(r.weight.lowest.weightKg, unitSys)} · Highest ${com.fitdecoded.india.domain.Units.fmtWeight(r.weight.highest!!.weightKg, unitSys)} · ${r.weight.entries.size} entries")

        head("Nutrition")
        if (r.nutrition.daysLogged == 0) line("No food logged in this period.") else {
            line("Days logged: ${r.nutrition.daysLogged}")
            line("Average: ${r.nutrition.avgKcal!!.fmt0()} kcal · P ${r.nutrition.avgProtein!!.fmt0()} g · C ${r.nutrition.avgCarbs!!.fmt0()} g · F ${r.nutrition.avgFat!!.fmt0()} g · fibre ${r.nutrition.avgFibre!!.fmt0()} g")
            line("Calorie target met on ${r.nutrition.calorieTargetDays} day(s); protein target met on ${r.nutrition.proteinTargetDays} day(s)")
        }

        head("Training")
        if (r.workouts.sessions == 0) line("No completed workouts in this period.") else {
            line("Sessions: ${r.workouts.sessions} · Active time: ${r.workouts.totalMinutes} min")
            line("Working sets: ${r.workouts.totalSets} · Reps: ${r.workouts.totalReps} · Volume: ${com.fitdecoded.india.domain.Units.kgToDisplay(r.workouts.totalVolume, unitSys).fmt0()} $wUnit")
            line("Sets by muscle: " + r.workouts.muscleSets.entries.joinToString { "${it.key} ${it.value}" })
            line("Personal records set: ${r.workouts.newRecords.size}")
        }

        head("Lifestyle")
        line("Water: " + (r.lifestyle.avgWaterMl?.let { "avg ${com.fitdecoded.india.domain.Units.fmtWater(it.toInt(), unitSys)}/day over ${r.lifestyle.waterDays} days" } ?: "no data"))
        line("Sleep: " + (r.lifestyle.avgSleepHours?.let { "avg ${it.fmt1()} h, quality ${r.lifestyle.avgSleepQuality!!.fmt1()}/5 over ${r.lifestyle.sleepDays} nights" } ?: "no data"))
        line("Activity: " + listOfNotNull(r.lifestyle.totalSteps?.let { "$it steps" }, r.lifestyle.activeMinutes?.let { "$it active min" }).joinToString(" · ").ifBlank { "no data" })
        line("Recovery: " + (r.lifestyle.avgRecovery?.let { "avg ${it.fmt1()}/5 over ${r.lifestyle.recoveryDays} check-ins" } ?: "no data"))

        head("Body measurements")
        val lUnit = com.fitdecoded.india.domain.Units.lengthUnit(unitSys)
        if (r.measurements.isEmpty()) line("Fewer than two measurement entries in this period.")
        r.measurements.forEach {
            val a = com.fitdecoded.india.domain.Units.cmToDisplay(it.first, unitSys)
            val b = com.fitdecoded.india.domain.Units.cmToDisplay(it.last, unitSys)
            val d = b - a
            line("${it.label}: ${a.fmt1()} → ${b.fmt1()} $lUnit (${if (d > 0) "+" else ""}${d.fmt1()})")
        }
        line("Progress photos taken: ${r.photoCount} (photos stay private on your device and are not included in this report)")

        head("Day-by-day log")
        if (r.daily.isEmpty()) line("No meals, workouts or activity logged in this period.")
        val dayP = Paint().apply { textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.BLACK }
        val fmtW: (Double) -> String = { "${com.fitdecoded.india.domain.Units.kgToDisplay(it, unitSys).fmt1().removeSuffix(".0")} $wUnit" }
        fun clip(t: String) = if (t.length > 100) t.take(97) + "..." else t
        r.daily.forEach { d ->
            if (y > h - 120) newPage()
            y += 4; line(Dates.fmtDay(d.epochDay), dayP, 16f)
            if (d.hasFood) {
                line("Total: ${d.totals.kcal.fmt0()} kcal · Protein ${d.totals.protein.fmt0()} g · Carbs ${d.totals.carbs.fmt0()} g · Fat ${d.totals.fat.fmt0()} g · Fibre ${d.totals.fibre.fmt0()} g")
                d.meals.forEach { m ->
                    line(clip("  ${m.label}: ${m.totals.kcal.fmt0()} kcal · P ${m.totals.protein.fmt0()} g · C ${m.totals.carbs.fmt0()} g · F ${m.totals.fat.fmt0()} g"))
                    m.foods.forEach { f -> line(clip("      ${f.name}${if (f.serving.isNotBlank()) " (${f.serving})" else ""}: ${f.macros.kcal.fmt0()} kcal, P ${f.macros.protein.fmt0()} g${if (f.isEstimate) " (estimate)" else ""}"), footP, 13f) }
                }
            } else line("No food logged.")
            d.workouts.forEach { w ->
                line(clip("  Workout: ${w.name} · ${w.activeMinutes} min" + (if (w.totalVolumeKg > 0) " · volume ${com.fitdecoded.india.domain.Units.kgToDisplay(w.totalVolumeKg, unitSys).fmt0()} $wUnit" else "")))
                w.exercises.forEach { e -> line(clip("      ${e.name}: ${com.fitdecoded.india.domain.DailyLog.exerciseSummary(e, fmtW)}"), footP, 13f) }
            }
            d.activities.forEach { a -> line(clip("  Activity: ${a.type} ${com.fitdecoded.india.domain.DailyLog.activitySummary(a)}")) }
        }

        page?.let { p -> p.canvas.drawText("FITDECODED · Developed by VERIQON TECHNOLOGIES · page $pageNo", margin, h - 20f, footP); doc.finishPage(p) }
        val out = File(dir, "FitDecoded_report_${Dates.date(r.from)}_${Dates.date(r.to)}.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        uri(out)
    }
}
