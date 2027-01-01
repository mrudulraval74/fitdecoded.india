package com.fitdecoded.india.backup

import android.content.Context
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
        val supps = repo.supplementDao.all().associateBy { it.id }
        files["supplement_intake.csv"] = listOf(csv("date", "supplement", "amount", "unit")) +
            repo.supplementDao.intakeRange(far, now).map { i -> csv(Dates.date(i.epochDay), supps[i.supplementId]?.name ?: i.supplementId, i.amount, supps[i.supplementId]?.servingUnit) }
        repo.medicalDao.profile()?.let { mp ->
            files["medical_profile.csv"] = listOf(
                csv("blood_group", "conditions", "drug_allergies", "vaccinations", "past_surgeries", "doctor_name", "doctor_phone", "ice_name", "ice_relation", "ice_phone", "insurance", "notes"),
                csv(mp.bloodGroup, mp.conditions, mp.drugAllergies, mp.vaccinations, mp.pastSurgeries, mp.doctorName, mp.doctorPhone, mp.emergencyContactName, mp.emergencyContactRelation, mp.emergencyContactPhone, mp.insuranceInfo, mp.notes),
            )
        }
        val allMeds = repo.medicalDao.allMedications().associateBy { it.id }
        files["medications.csv"] = listOf(csv("name", "dosage", "form", "instructions", "prescribed_by", "stock", "unit", "as_needed", "active", "used_for", "used_for_is_common_use")) +
            allMeds.values.map { m -> csv(m.name, m.dosage, m.form, m.instructions, m.prescribedBy, m.stockCount, m.unitLabel, m.isAsNeeded, m.isActive, m.usedFor, m.usedForIsCommon) }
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

        files += otherTables()

        val out = File(dir, "FitDecoded_export_${Dates.date(now)}.zip")
        ZipOutputStream(out.outputStream()).use { z -> files.forEach { (n, lines) -> z.putNextEntry(ZipEntry(n)); z.write(lines.joinToString("\n").toByteArray()); z.closeEntry() } }
        uri(out)
    }

    /**
     * Everything typed in that has no file of its own above, one CSV for each table. The built-in exercise and food lists
     * aren't the person's data, so only what they added or changed is written.
     */
    private fun otherTables(): Map<String, List<String>> = OTHER_TABLES.mapValues { (_, sql) ->
        repo.db.openHelper.readableDatabase.query(sql).use { c ->
            buildList {
                add(csv(*c.columnNames.map { if (it.endsWith("EpochDay") || it == "epochDay") it.removeSuffix("EpochDay").replace("epochDay", "date") else it }.toTypedArray()))
                while (c.moveToNext()) add(csv(*Array(c.columnCount) { i ->
                    val n = c.getColumnName(i)
                    when {
                        c.isNull(i) -> ""
                        n == "epochDay" || n.endsWith("EpochDay") -> Dates.date(c.getLong(i))
                        n.endsWith("At") && c.getLong(i) > 0 -> Dates.dateTime(c.getLong(i))
                        else -> c.getString(i)
                    }
                }))
            }
        }
    }

    /** A designed A4 PDF report for the chosen period (see [ReportPdf]), respecting the user's metric or imperial unit setting. */
    suspend fun exportPdf(r: Analytics.Report, title: String, unitSys: String? = null): Uri = withContext(Dispatchers.IO) {
        val out = File(dir, "FitDecoded_report_${Dates.date(r.from)}_${Dates.date(r.to)}.pdf")
        out.outputStream().use { ReportPdf(r, title, unitSys).write(it) }
        uri(out)
    }

    companion object {
        internal val OTHER_TABLES = linkedMapOf(
            "profile.csv" to "SELECT * FROM user_profile",
            "goals.csv" to "SELECT * FROM fitness_goals",
            "targets.csv" to "SELECT * FROM nutrition_targets",
            "my_foods.csv" to "SELECT * FROM food_items WHERE isCustom = 1",
            "my_exercises.csv" to "SELECT * FROM exercises WHERE isCustom = 1",
            "recipes.csv" to "SELECT * FROM recipes",
            "recipe_ingredients.csv" to "SELECT r.name AS recipe, i.* FROM recipe_ingredients i JOIN recipes r ON r.id = i.recipeId",
            "saved_meals.csv" to "SELECT m.name AS saved_meal, i.* FROM saved_meal_items i JOIN saved_meals m ON m.id = i.savedMealId",
            "grocery_list.csv" to "SELECT * FROM grocery_items",
            "workout_plans.csv" to "SELECT p.name AS plan, d.name AS day, d.orderIndex AS day_number, e.name AS exercise, x.* FROM plan_day_exercises x " +
                "JOIN plan_days d ON d.id = x.planDayId JOIN workout_plans p ON p.id = d.planId LEFT JOIN exercises e ON e.id = x.exerciseId ORDER BY p.id, d.orderIndex, x.orderIndex",
            "supplements.csv" to "SELECT * FROM supplements",
            "supplement_purchases.csv" to "SELECT s.name AS supplement, p.* FROM supplement_purchases p JOIN supplements s ON s.id = p.supplementId",
            "challenges.csv" to "SELECT * FROM challenges",
            "habits.csv" to "SELECT * FROM habit_logs",
            "daily_reminders.csv" to "SELECT * FROM reminders",
            "coach_chat.csv" to "SELECT * FROM coach_messages",
            "ai_suggestions.csv" to "SELECT * FROM ai_recommendations",
            "progress_photos.csv" to "SELECT * FROM progress_photos",
        )
    }
}
