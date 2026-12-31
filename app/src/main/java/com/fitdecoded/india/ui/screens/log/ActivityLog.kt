package com.fitdecoded.india.ui.screens.log

import com.fitdecoded.india.util.exact
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.nav.R
import kotlinx.coroutines.flow.first

/** The kinds of entry in the activity log, which are also its filter chips. */
enum class LogKind(val label: String) { FOOD("Food"), WATER("Water"), TRAINING("Training"), BODY("Body"), HEALTH("Health") }

/**
 * One line in the activity log. [remove] deletes the entry and [restore] puts it back (for Undo); both
 * are null for entries that are edited on their own page instead (meals, workouts, weight with a photo).
 */
data class LogEntry(
    val key: String,
    val kind: LogKind,
    val epochDay: Long,
    val time: Long,
    val title: String,
    val detail: String,
    val route: String?,
    val remove: (suspend () -> Unit)? = null,
    val restore: (suspend () -> Unit)? = null,
)

/**
 * Everything logged between [from] and [to] (epoch days, inclusive), newest first. Built from the tables
 * the app already keeps, so nothing new is stored: the log is a view across water, meals, workouts,
 * cardio, weight, measurements, photos, sleep, recovery, fasting, supplements, medicines and vitals.
 */
suspend fun loadActivityLog(repo: FitRepository, from: Long, to: Long, units: String?): List<LogEntry> {
    val out = mutableListOf<LogEntry>()
    val lifestyle = repo.lifestyleDao

    lifestyle.waterRange(from, to).forEach { w ->
        out += LogEntry("w${w.id}", LogKind.WATER, w.epochDay, w.timestamp, "Water +${Units.fmtWater(w.amountMl, units)}", "Water", R.WATER,
            remove = { lifestyle.deleteWater(w) }, restore = { lifestyle.insertWater(w) })
    }

    val meals = repo.mealDao.mealsInRange(from, to)
    val itemsByMeal = repo.mealDao.itemsInRange(from, to).groupBy { it.mealId }
    meals.forEach { m ->
        val items = itemsByMeal[m.id].orEmpty()
        if (items.isEmpty()) return@forEach
        val name = m.customName.ifBlank { MealType.of(m.mealType).label }
        val kcal = items.sumOf { it.kcal }
        val what = items.joinToString(", ") { it.name }.let { if (it.length > 60) it.take(57) + "…" else it }
        val how = when {
            m.isAiEstimated -> "AI photo"
            m.photoPath != null -> "With photo"
            else -> "Logged"
        }
        out += LogEntry("m${m.id}", LogKind.FOOD, m.epochDay, m.timestamp, "$name · ${"%,d".format(kotlin.math.round(kcal).toInt())} kcal", "$what · $how", R.FUEL)
    }

    repo.sessionDao.completedInRange(from, to).forEach { s ->
        val min = (s.accumulatedActiveMs / 60_000).toInt()
        out += LogEntry("s${s.id}", LogKind.TRAINING, s.epochDay, s.startedAt, s.name, if (min > 0) "Workout · $min min" else "Workout", R.sessionDetail(s.id))
    }

    lifestyle.activityRange(from, to).forEach { a ->
        val what = when {
            a.steps != null && a.type == "steps" -> "%,d steps".format(a.steps)
            else -> a.type.replaceFirstChar { it.uppercase() } + (a.durationMin?.let { " · $it min" } ?: "") +
                (a.distanceKm?.let { " · " + Units.fmtDistance(it, units) } ?: "")
        }
        val src = if (a.source == "manual") "Logged" else "Health Connect"
        val deletable = a.source == "manual"
        val rm: suspend () -> Unit = { lifestyle.deleteActivity(a) }
        val put: suspend () -> Unit = { lifestyle.insertActivity(a) }
        out += LogEntry("a${a.id}", LogKind.TRAINING, a.epochDay, a.timestamp, what, src, R.ACTIVITY,
            remove = if (deletable) rm else null, restore = if (deletable) put else null)
    }

    repo.weightDao.range(from, to).forEach { e ->
        out += LogEntry("kg${e.id}", LogKind.BODY, e.epochDay, e.timestamp, "Weight ${Units.fmtWeight(e.weightKg, units)}",
            if (e.source == "ocr") "Scale photo" else "Logged", R.WEIGHT)
    }

    repo.bodyDao.measurements().filter { it.epochDay in from..to }.forEach { m ->
        val parts = listOfNotNull(
            m.waist?.let { "waist " + Units.fmtCircumference(it, units) },
            m.chest?.let { "chest " + Units.fmtCircumference(it, units) },
        )
        out += LogEntry("bm${m.id}", LogKind.BODY, m.epochDay, m.timestamp, "Body measurements", parts.joinToString(" · ").ifBlank { "Saved" }, R.MEASUREMENTS)
    }

    repo.bodyDao.photos().filter { it.epochDay in from..to }.forEach { p ->
        out += LogEntry("ph${p.id}", LogKind.BODY, p.epochDay, p.timestamp, "Progress photo", p.pose.replaceFirstChar { it.uppercase() }, R.photo(p.id))
    }

    lifestyle.sleepRange(from, to).forEach { s ->
        val mins = ((s.sleepEnd - s.sleepStart) / 60_000).toInt().coerceAtLeast(0)
        out += LogEntry("sl${s.id}", LogKind.HEALTH, s.epochDay, s.sleepEnd, "Sleep ${mins / 60} h ${mins % 60} m", "Quality ${s.quality}/5", R.SLEEP,
            remove = { lifestyle.deleteSleep(s) }, restore = { lifestyle.insertSleep(s) })
    }

    lifestyle.recoveryRange(from, to).forEach { r ->
        out += LogEntry("rc${r.id}", LogKind.HEALTH, r.epochDay, r.timestamp, "Recovery check-in", "Overall ${r.overall}/5" + (if (r.isRestDay) " · rest day" else ""), R.RECOVERY,
            remove = { lifestyle.deleteRecovery(r) }, restore = { lifestyle.insertRecovery(r) })
    }

    val supNames = repo.supplementDao.observeAll().first().associate { it.id to (it.name to it.servingUnit) }
    repo.supplementDao.intakeRange(from, to).forEach { i ->
        val (name, unit) = supNames[i.supplementId] ?: ("Supplement" to "")
        out += LogEntry("si${i.id}", LogKind.HEALTH, i.epochDay, i.timestamp, "$name taken", "${i.amount.exact()} $unit".trim(), R.SUPPLEMENTS,
            remove = { repo.deleteIntake(i) }, restore = { repo.logIntake(i.copy(id = 0), again = true) })
    }

    val medNames = repo.medicalDao.observeMedications().first().associate { it.id to it.name }
    repo.medicalDao.intakeRange(from, to).forEach { i ->
        val name = medNames[i.medicationId] ?: "Medicine"
        out += LogEntry("mi${i.id}", LogKind.HEALTH, i.epochDay, i.timestamp, if (i.status == "skipped") "$name skipped" else "$name taken",
            i.doseLabel.ifBlank { "Dose" }, R.MEDICATIONS,
            remove = { repo.deleteMedicationIntake(i) }, restore = { repo.restoreMedicationIntake(i) })
    }

    repo.habitDao.allBiomarkers().filter { it.epochDay in from..to }.forEach { b ->
        val spec = Biomarkers.byKey(b.type)
        val value = if (b.secondaryValue != null) "${b.value.exact()}/${b.secondaryValue.exact()}" else b.value.exact()
        out += LogEntry("bk${b.id}", LogKind.HEALTH, b.epochDay, b.timestamp, "${spec?.label ?: b.type} $value ${b.unit}".trim(),
            if (b.source == "manual") "Logged" else "Health Connect", R.BIOMARKERS)
    }

    repo.fastingDao.all().forEach { f ->
        val end = f.endAt
        val at = end ?: f.startAt
        val day = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        if (day !in from..to) return@forEach
        val title = if (end == null) "Fast started · ${f.targetHours} h plan" else {
            val mins = ((end - f.startAt) / 60_000).toInt().coerceAtLeast(0)
            "Fast finished · ${mins / 60} h ${mins % 60} m"
        }
        out += LogEntry("f${f.id}", LogKind.HEALTH, day, at, title, "Fasting", R.FASTING)
    }

    // Entries of features hidden for now stay saved, but would open pages that aren't in the app yet.
    return out.filterNot { com.fitdecoded.india.LaunchFeatures.hides(it.route) }.sortedByDescending { it.time }
}
