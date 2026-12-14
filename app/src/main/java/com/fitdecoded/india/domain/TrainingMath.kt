package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.PersonalRecord
import com.fitdecoded.india.data.db.SetRow
import kotlin.math.roundToInt

object TrainingMath {
    const val SET_NORMAL = "normal"
    const val SET_WARMUP = "warmup"
    const val SET_DROPSET = "dropset"
    const val SET_FAILURE = "failure"

    fun isWarmupRow(r: SetRow) = r.isWarmup || r.setType == SET_WARMUP

    /** Volume = sum(weight x reps) over completed, non-warm-up, weighted sets. Bodyweight and cardio excluded. */
    fun volume(sets: List<SetRow>): Double =
        sets.filter { !isWarmupRow(it) && it.trackingType == "weight_reps" }
            .sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }

    fun totalReps(sets: List<SetRow>): Int = sets.filter { !isWarmupRow(it) }.sumOf { it.reps ?: 0 }

    /** Epley estimated one-rep max; only meaningful for 1-12 reps. */
    fun estimated1rm(weightKg: Double, reps: Int): Double? {
        if (weightKg <= 0 || reps !in 1..12) return null
        return if (reps == 1) weightKg else weightKg * (1 + reps / 30.0)
    }

    /** RPE-adjusted Epley e1RM (adds reps-in-reserve = 10 - RPE when RPE 6..10 is recorded). */
    fun estimated1rmWithRpe(weightKg: Double, reps: Int, rpe: Double?): Double? {
        if (rpe == null || rpe !in 6.0..10.0) return estimated1rm(weightKg, reps)
        val effReps = (reps + (10.0 - rpe)).roundToInt().coerceIn(1, 15)
        if (weightKg <= 0 || reps <= 0) return null
        return if (effReps == 1) weightKg else weightKg * (1 + effReps / 30.0)
    }

    fun nextSetType(current: String): String = when (current) {
        "normal" -> "warmup"
        "warmup" -> "dropset"
        "dropset" -> "failure"
        else -> "normal"
    }

    /** Recompute all personal records for one exercise from its full completed history. */
    fun personalRecords(exerciseId: Long, history: List<SetRow>): List<PersonalRecord> {
        val work = history.filter { !isWarmupRow(it) }
        if (work.isEmpty()) return emptyList()
        if (Hyrox.isHyroxExercise(work.first().exerciseName)) return Hyrox.records(exerciseId, work)
        val out = mutableListOf<PersonalRecord>()
        fun rec(type: String, row: SetRow, value: Double) = PersonalRecord(
            exerciseId = exerciseId, recordType = type, value = value, weightKg = row.weightKg, reps = row.reps,
            sessionId = row.sessionId, achievedAt = row.startedAt,
        )
        // Ties keep the earliest achievement (first occurrence of the max).
        work.filter { (it.weightKg ?: 0.0) > 0 }.maxByOrNull { it.weightKg!! }?.let { out += rec("max_weight", it, it.weightKg!!) }
        work.filter { (it.reps ?: 0) > 0 }.maxByOrNull { it.reps!! }?.let { out += rec("max_reps", it, it.reps!!.toDouble()) }
        work.mapNotNull { r -> estimated1rm(r.weightKg ?: 0.0, r.reps ?: 0)?.let { r to it } }
            .maxByOrNull { it.second }?.let { out += rec("est_1rm", it.first, it.second) }
        work.groupBy { it.sessionId }.mapValues { (_, s) -> volume(s) }.filterValues { it > 0 }
            .maxByOrNull { it.value }?.let { (sid, v) -> out += rec("max_volume", work.first { it.sessionId == sid }, v) }
        work.filter { (it.durationSec ?: 0) > 0 }.maxByOrNull { it.durationSec!! }?.let { out += rec("longest_duration", it, it.durationSec!!.toDouble()) }
        work.filter { (it.distanceM ?: 0.0) > 0 }.maxByOrNull { it.distanceM!! }?.let { out += rec("longest_distance", it, it.distanceM!!) }
        return out
    }

    data class Progression(val suggestedWeightKg: Double?, val suggestedReps: IntRange, val reason: String)

    /**
     * Double-progression suggestion from the most recent session of an exercise. Never auto-applied:
     * the UI shows it as a hint the user can accept or ignore.
     *  - All working sets hit the top of the rep range -> add the smallest sensible increment.
     *  - Reps fell below the bottom of the range -> keep (or reduce) the load.
     *  - Otherwise -> same weight, aim for more reps.
     */
    fun progression(lastSession: List<SetRow>, repMin: Int, repMax: Int, isLowerBody: Boolean, unitSys: String? = null): Progression? {
        val work = lastSession.filter { !it.isWarmup && (it.reps ?: 0) > 0 }
        if (work.isEmpty()) return null
        val imp = Units.isImperial(unitSys)
        val unitLabel = Units.weightUnit(unitSys)
        val topWeight = work.maxOf { it.weightKg ?: 0.0 }
        val atTop = work.filter { (it.weightKg ?: 0.0) == topWeight }
        val minReps = atTop.minOf { it.reps!! }
        if (topWeight <= 0) {
            return if (minReps >= repMax) Progression(null, (repMax)..(repMax + 2), "You hit $repMax+ reps on every set last time. Try adding reps or a harder variation.")
            else Progression(null, repMin..repMax, "Aim to beat last session's reps ($minReps on your weakest set).")
        }
        val topDisp = Units.kgToDisplay(topWeight, unitSys)
        val nextDisp = if (imp) {
            val step = if (isLowerBody) 10.0 else 5.0
            roundTo(topDisp + step, 2.5)
        } else {
            val step = if (isLowerBody) 5.0 else 2.5
            roundTo(topWeight + step, 1.25)
        }
        val nextKg = if (imp) Units.displayToKg(nextDisp, unitSys) else nextDisp
        return when {
            minReps >= repMax -> Progression(nextKg, repMin..repMax,
                "Last time every set at ${fmt(topDisp)} $unitLabel reached $repMax reps. You can try ${fmt(nextDisp)} $unitLabel.")
            minReps < repMin -> Progression(topWeight, repMin..repMax,
                "Some sets fell below $repMin reps at ${fmt(topDisp)} $unitLabel. Keep this weight until all sets reach $repMin+.")
            else -> Progression(topWeight, (minReps + 1).coerceAtMost(repMax)..repMax,
                "Stay at ${fmt(topDisp)} $unitLabel and aim for ${(minReps + 1).coerceAtMost(repMax)}+ reps per set.")
        }
    }

    private fun roundTo(v: Double, step: Double = 1.25) = (v / step).roundToInt() * step
    fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

    val LOWER_BODY = setOf("Quadriceps", "Hamstrings", "Glutes", "Calves")

    val STANDARD_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /**
     * Plates to load on EACH side to reach [target] kg on a [bar] kg bar (greedy, standard plates).
     * Returns the plates per side and the weight actually achievable (≤ target).
     */
    fun plates(target: Double, bar: Double = 20.0, available: List<Double> = STANDARD_PLATES): Pair<List<Double>, Double> {
        if (target <= bar) return emptyList<Double>() to bar
        var perSide = (target - bar) / 2
        val out = mutableListOf<Double>()
        for (p in available.sortedDescending()) {
            while (perSide + 1e-9 >= p) { out += p; perSide -= p }
        }
        return out to bar + out.sum() * 2
    }

    /** Evidence-based weekly hypertrophy range: about 10–20 hard sets per muscle. */
    fun weeklySetsVerdict(sets: Int) = when {
        sets < 6 -> "low"
        sets < 10 -> "maintenance"
        sets <= 20 -> "growth range"
        else -> "very high"
    }
}

object NutritionMath {
    data class Macros(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double) {
        operator fun plus(o: Macros) = Macros(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, fibre + o.fibre)
        operator fun div(n: Double) = Macros(kcal / n, protein / n, carbs / n, fat / n, fibre / n)
        companion object { val ZERO = Macros(0.0, 0.0, 0.0, 0.0, 0.0) }
    }

    /** Scales per-100 g values to an actual portion. */
    fun forPortion(grams: Double, kcal100: Double, p100: Double, c100: Double, f100: Double, fi100: Double): Macros {
        val k = grams / 100.0
        return Macros(kcal100 * k, p100 * k, c100 * k, f100 * k, fi100 * k)
    }

    data class RecipeTotals(val total: Macros, val perServing: Macros, val totalGrams: Double, val gramsPerServing: Double)

    fun recipe(ingredients: List<Pair<Double, Macros>>, servings: Double): RecipeTotals {
        require(servings > 0) { "Servings must be greater than zero" }
        val total = ingredients.fold(Macros.ZERO) { acc, (_, m) -> acc + m }
        val grams = ingredients.sumOf { it.first }
        return RecipeTotals(total, total / servings, grams, grams / servings)
    }

    /** Share of calories from each macro (protein, carbs, fat) as fractions summing to ~1. */
    fun macroSplit(m: Macros): Triple<Double, Double, Double> {
        val p = m.protein * 4; val c = m.carbs * 4; val f = m.fat * 9
        val t = p + c + f
        return if (t <= 0) Triple(0.0, 0.0, 0.0) else Triple(p / t, c / t, f / t)
    }
}
