package com.fitdecoded.india.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.TrainingMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Imports workout history from Strong or Hevy CSV exports into FitDecoded's Room database.
 *
 * Parsing is pure Kotlin ([parseCsv]) so unit tests verify Strong & Hevy header variants without Android deps.
 */
class WorkoutImporter(private val context: Context, private val repo: FitRepository) {

    suspend fun importUri(uri: Uri, weightInLbs: Boolean = false): ImportResult = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (text.isBlank()) return@withContext ImportResult(0, 0, 0, 0)
        importWorkouts(repo, text, weightInLbs)
    }

    data class ParsedSet(
        val exerciseName: String,
        val setIndex: Int,
        val setType: String,
        val weightKg: Double?,
        val reps: Int?,
        val durationSec: Int?,
        val distanceM: Double?,
        val rpe: Double?,
        val supersetGroup: Int?,
    )

    data class ParsedWorkout(
        val name: String,
        val epochDay: Long,
        val startedAtMs: Long,
        val durationMin: Int,
        val notes: String,
        val sets: List<ParsedSet>,
    )

    data class ImportResult(
        val sessionsImported: Int,
        val setsImported: Int,
        val createdExercises: Int,
        val skippedDuplicates: Int,
    )

    companion object {
        fun needsUnitConfirmation(csv: String): Boolean {
            val first = csv.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
            val cols = splitCsvRow(first)
            val hasPlainWeight = cols.any { it.trim().equals("weight", ignoreCase = true) }
            val hasExplicitUnit = cols.any { h ->
                h.contains("(kg)", true) || h.contains("_kg", true) || h.contains("(lb", true) || h.contains("_lb", true)
            }
            return hasPlainWeight && !hasExplicitUnit
        }

        /** Parses Strong or Hevy CSV text into normalized workout sessions. Returns empty list if unsupported/blank. */
        fun parseCsv(csv: String, weightInLbs: Boolean = false): List<ParsedWorkout> {
            val lines = csv.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
            if (lines.size < 2) return emptyList()
            val rawHeader = splitCsvRow(lines.first())
            val idx = rawHeader.mapIndexed { i, h -> normalizeHeader(h) to i }.toMap()

            val isHevy = idx.containsKey("exercise_title") || idx.containsKey("start_time")
            val isStrong = idx.containsKey("exercise name") || idx.containsKey("set order")
            if (!isHevy && !isStrong && !idx.containsKey("exercise")) return emptyList()

            val unitScale = if (weightInLbs || rawHeader.any { it.contains("(lbs)", true) || it.contains("(lb)", true) || it.contains("_lb", true) }) 0.45359237 else 1.0

            data class Key(val name: String, val startMs: Long)
            val grouped = linkedMapOf<Key, MutableList<ParsedSet>>()
            val notesMap = mutableMapOf<Key, String>()
            val durMap = mutableMapOf<Key, Int>()

            fun col(row: List<String>, vararg names: String): String {
                for (n in names) {
                    val i = idx[n] ?: continue
                    if (i in row.indices) return row[i].trim()
                }
                return ""
            }

            for (line in lines.drop(1)) {
                val row = splitCsvRow(line)
                if (row.size < 2) continue
                val exName = col(row, "exercise_title", "exercise name", "exercise")
                if (exName.isBlank()) continue
                val workoutName = col(row, "title", "workout name", "workout").ifBlank { "Imported workout" }
                val dateRaw = col(row, "start_time", "date")
                val startMs = parseTimestampMs(dateRaw) ?: continue

                val endMs = parseTimestampMs(col(row, "end_time"))
                val durMin = col(row, "duration").let(::parseDurationMinutes)
                    ?: endMs?.let { ((it - startMs) / 60_000L).toInt().coerceIn(1, 300) }
                    ?: 45

                val key = Key(workoutName, startMs)
                durMap.putIfAbsent(key, durMin)
                val wNotes = col(row, "description", "workout notes", "notes")
                if (wNotes.isNotBlank() && !notesMap.containsKey(key)) notesMap[key] = wNotes

                val setOrderRaw = col(row, "set_type", "set order", "set_index")
                val setType = mapSetType(setOrderRaw)
                val setIndex = col(row, "set_index").toIntOrNull()
                    ?: col(row, "set order").toIntOrNull()?.minus(1)?.coerceAtLeast(0)
                    ?: grouped[key]?.count { it.exerciseName.equals(exName, ignoreCase = true) }
                    ?: 0

                val weightKg = col(row, "weight_kg", "weight").toDoubleOrNull()?.takeIf { it >= 0 }?.times(unitScale)
                val reps = col(row, "reps").toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
                val sec = col(row, "duration_seconds", "seconds").toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
                val distM = col(row, "distance_km").toDoubleOrNull()?.times(1000.0)
                    ?: col(row, "distance_mi").toDoubleOrNull()?.times(1609.344)
                    ?: col(row, "distance").toDoubleOrNull()?.takeIf { it > 0 }?.let { d ->
                        val rawDistHdr = rawHeader.firstOrNull { normalizeHeader(it) == "distance" }.orEmpty()
                        if (rawDistHdr.contains("(mi)", true)) d * 1609.344
                        else if (rawDistHdr.contains("(km)", true)) d * 1000.0
                        else d
                    }
                val rpe = col(row, "rpe").toDoubleOrNull()?.takeIf { it in 1.0..10.0 }
                val superset = col(row, "superset_id").toIntOrNull()?.takeIf { it > 0 }

                grouped.getOrPut(key) { mutableListOf() } += ParsedSet(
                    exerciseName = exName,
                    setIndex = setIndex,
                    setType = setType,
                    weightKg = weightKg,
                    reps = reps,
                    durationSec = sec,
                    distanceM = distM,
                    rpe = rpe,
                    supersetGroup = superset,
                )
            }

            return grouped.entries.map { (k, sets) ->
                val day = Instant.ofEpochMilli(k.startMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
                ParsedWorkout(
                    name = k.name,
                    epochDay = day,
                    startedAtMs = k.startMs,
                    durationMin = durMap[k] ?: 45,
                    notes = notesMap[k].orEmpty(),
                    sets = sets,
                )
            }.sortedBy { it.startedAtMs }
        }

        suspend fun importWorkouts(repo: FitRepository, csv: String, weightInLbs: Boolean = false): ImportResult {
            val parsed = parseCsv(csv, weightInLbs)
            if (parsed.isEmpty()) return ImportResult(0, 0, 0, 0)

            var importedWorkouts = 0
            var importedSets = 0
            var createdExercises = 0
            var skippedDuplicates = 0
            val touchedExercises = mutableSetOf<Long>()

            repo.db.withTransaction {
                val existingExercises = repo.exerciseDao.all().associateBy { it.name.lowercase() }.toMutableMap()
                val minDay = parsed.minOf { it.epochDay }
                val maxDay = parsed.maxOf { it.epochDay }
                val existingList = repo.sessionDao.completedInRange(minDay, maxDay)
                val existingSessions = existingList.map { "${it.epochDay}|${it.name.lowercase()}" }.toMutableSet()
                val existingStartTimes = existingList.map { it.startedAt }.toMutableList()

                for (w in parsed) {
                    val sig = "${w.epochDay}|${w.name.lowercase()}"
                    val dupTime = existingStartTimes.any { kotlin.math.abs(it - w.startedAtMs) < 120_000L }
                    if (sig in existingSessions || dupTime) {
                        skippedDuplicates++
                        continue
                    }
                    existingSessions += sig
                    existingStartTimes += w.startedAtMs
                    val endedAt = w.startedAtMs + w.durationMin * 60_000L
                    val sid = repo.sessionDao.insert(
                        WorkoutSession(
                            planDayId = null,
                            name = w.name,
                            epochDay = w.epochDay,
                            startedAt = w.startedAtMs,
                            endedAt = endedAt,
                            accumulatedActiveMs = w.durationMin * 60_000L,
                            status = "completed",
                            notes = w.notes.ifBlank { "Imported CSV" },
                        ),
                    )
                    val byExercise = w.sets.groupBy { it.exerciseName }
                    var order = 0
                    for ((exName, exSets) in byExercise) {
                        val existing = existingExercises[exName.lowercase()]
                        val ex = existing ?: run {
                            val muscle = inferMuscle(exName)
                            val equip = inferEquipment(exName)
                            val created = Exercise(
                                name = exName,
                                description = "Imported from workout CSV",
                                primaryMuscle = muscle,
                                secondaryMuscles = "",
                                equipment = equip,
                                difficulty = "intermediate",
                                instructions = "",
                                safetyTips = "",
                                trackingType = if (exSets.any { it.reps != null }) "weight_reps" else "duration",
                                isCustom = true,
                            )
                            val newId = repo.exerciseDao.insert(created)
                            created.copy(id = newId).also { existingExercises[exName.lowercase()] = it; createdExercises++ }
                        }
                        val ss = exSets.firstNotNullOfOrNull { it.supersetGroup }
                        val weId = repo.sessionDao.insertExercise(
                            WorkoutExercise(
                                sessionId = sid,
                                exerciseId = ex.id,
                                orderIndex = order++,
                                restSeconds = ex.restSeconds,
                                supersetGroup = ss,
                            ),
                        )
                        val rows = exSets.mapIndexed { i, s ->
                            WorkoutSet(
                                workoutExerciseId = weId,
                                setIndex = i,
                                weightKg = s.weightKg,
                                reps = s.reps,
                                durationSec = s.durationSec,
                                distanceM = s.distanceM,
                                completed = true,
                                completedAt = endedAt,
                                isWarmup = s.setType == "warmup",
                                setType = s.setType,
                                rpe = s.rpe,
                            )
                        }
                        repo.sessionDao.insertSets(rows)
                        importedSets += rows.size
                        touchedExercises += ex.id
                    }
                    importedWorkouts++
                }
                touchedExercises.forEach { exId ->
                    repo.sessionDao.replaceRecords(exId, TrainingMath.personalRecords(exId, repo.sessionDao.exerciseHistory(exId)))
                }
            }
            return ImportResult(importedWorkouts, importedSets, createdExercises, skippedDuplicates)
        }

        internal fun splitCsvRow(line: String): List<String> {
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            sb.append('"'); i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == ',' && !inQuotes -> {
                        out += sb.toString(); sb.clear()
                    }
                    else -> sb.append(ch)
                }
                i++
            }
            out += sb.toString()
            return out
        }

        private fun normalizeHeader(h: String): String =
            h.trim().lowercase(Locale.ROOT).replace(Regex("""\s*\(.*?\)"""), "").trim()

        private fun mapSetType(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
            "w", "warmup", "warm_up" -> "warmup"
            "d", "dropset", "drop" -> "dropset"
            "f", "failure" -> "failure"
            else -> "normal"
        }

        private fun parseDurationMinutes(raw: String): Int? {
            if (raw.isBlank()) return null
            val hMatch = Regex("""(\d+)\s*h""").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val mMatch = Regex("""(\d+)\s*m""").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val total = hMatch * 60 + mMatch
            if (total > 0) return total
            return raw.toIntOrNull()?.takeIf { it in 1..300 }
        }

        internal fun parseTimestampMs(raw: String): Long? {
            if (raw.isBlank()) return null
            val t = raw.trim()
            val zone = ZoneId.systemDefault()
            val formatters = listOf(
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US),
                DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US),
                DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm", Locale.US),
                DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            )
            for (fmt in formatters) {
                runCatching { return LocalDateTime.parse(t, fmt).atZone(zone).toInstant().toEpochMilli() }
            }
            runCatching { return Instant.parse(t).toEpochMilli() }
            runCatching { return LocalDate.parse(t.take(10), DateTimeFormatter.ISO_LOCAL_DATE).atTime(9, 0).atZone(zone).toInstant().toEpochMilli() }
            return null
        }

        private fun inferMuscle(name: String): String {
            val s = name.lowercase(Locale.ROOT)
            return when {
                s.contains("bench") || s.contains("chest") || s.contains("fly") || s.contains("push-up") || s.contains("push up") -> "Chest"
                s.contains("row") || s.contains("pull") || s.contains("lat") || s.contains("deadlift") -> "Back"
                s.contains("press") || s.contains("raise") || s.contains("shoulder") || s.contains("delt") -> "Shoulders"
                s.contains("curl") || s.contains("bicep") -> "Biceps"
                s.contains("tricep") || s.contains("pushdown") || s.contains("dip") || s.contains("skull") -> "Triceps"
                s.contains("squat") || s.contains("lunge") || s.contains("leg press") || s.contains("quad") -> "Quadriceps"
                s.contains("rdl") || s.contains("hamstring") || s.contains("leg curl") -> "Hamstrings"
                s.contains("hip thrust") || s.contains("glute") -> "Glutes"
                s.contains("calf") -> "Calves"
                s.contains("plank") || s.contains("crunch") || s.contains("ab") -> "Abs"
                else -> "Full body"
            }
        }

        private fun inferEquipment(name: String): String {
            val s = name.lowercase(Locale.ROOT)
            return when {
                s.contains("dumbbell") -> "Dumbbell"
                s.contains("barbell") || s.contains("bench press") || s.contains("deadlift") -> "Barbell"
                s.contains("cable") || s.contains("pushdown") || s.contains("lat pull") -> "Cable"
                s.contains("machine") || s.contains("leg press") -> "Machine"
                s.contains("kettlebell") -> "Kettlebell"
                s.contains("band") -> "Band"
                else -> "Bodyweight"
            }
        }
    }
}
