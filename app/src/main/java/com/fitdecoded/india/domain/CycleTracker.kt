package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.CycleLog
import kotlin.math.roundToInt

/**
 * Opt-in menstrual cycle & symptom phase estimator (general wellness tracking, not contraception/medical advice).
 */
object CycleTracker {
    enum class Phase(val label: String, val trainingTip: String, val nutritionTip: String) {
        MENSTRUAL("Menstrual", "Listen to energy levels; lighter loads, walking or yoga work well if cramps or fatigue are high.", "Focus on iron-rich foods (dal, spinach, dates, eggs/meat) with vitamin C and steady hydration."),
        FOLLICULAR("Follicular", "Energy and insulin sensitivity often rise; great window for progressive overload and harder sets.", "Fuel strength sessions with balanced carbs and adequate protein."),
        OVULATORY("Ovulatory", "Peak force output for many lifters; warm up joints thoroughly before heavy lifts.", "Maintain hydration, electrolytes and protein targets."),
        LUTEAL("Luteal", "Core temperature and fatigue may feel higher late in this phase; keep RPE honest.", "Higher fibre, magnesium-rich nuts/seeds and steady protein help manage cravings."),
    }

    data class Summary(
        val periodStartDays: List<Long>,
        val avgCycleLength: Int,
        val currentCycleDay: Int?,
        val phase: Phase?,
        val nextPeriodDay: Long?,
        val daysUntilNext: Long?,
    )

    val SYMPTOMS = listOf("Cramps", "Fatigue", "Bloating", "Headache", "Mood swing", "High energy", "Cravings", "Backache")
    val FLOWS = listOf("none", "spotting", "light", "medium", "heavy")

    /** Detects cycle Day 1s: explicit [isPeriodStart] or start of a bleeding cluster after ≥10 non-bleeding days. */
    fun periodStarts(logs: List<CycleLog>): List<Long> {
        val sorted = logs.sortedBy { it.epochDay }
        val starts = mutableListOf<Long>()
        var lastBleedDay = Long.MIN_VALUE
        for (l in sorted) {
            val bleeding = l.flow in setOf("light", "medium", "heavy")
            if (l.isPeriodStart || (bleeding && (l.epochDay - lastBleedDay) >= 10)) {
                if (starts.lastOrNull()?.let { l.epochDay - it >= 10 } != false) starts += l.epochDay
            }
            if (bleeding || l.isPeriodStart) lastBleedDay = l.epochDay
        }
        return starts
    }

    fun summarize(logs: List<CycleLog>, today: Long): Summary {
        val starts = periodStarts(logs)
        if (starts.isEmpty()) return Summary(emptyList(), 28, null, null, null, null)
        val diffs = starts.zipWithNext { a, b -> (b - a).toInt() }.filter { it in 21..45 }
        val avg = if (diffs.isEmpty()) 28 else diffs.average().roundToInt()
        val lastStart = starts.last()
        val cycleDay = (today - lastStart + 1).toInt().coerceAtLeast(1)
        val phase = when {
            cycleDay <= 5 -> Phase.MENSTRUAL
            cycleDay <= (avg - 16).coerceAtLeast(10) -> Phase.FOLLICULAR
            cycleDay <= (avg - 12).coerceAtLeast(14) -> Phase.OVULATORY
            else -> Phase.LUTEAL
        }
        val next = lastStart + avg
        return Summary(starts, avg, cycleDay, phase, next, next - today)
    }
}
