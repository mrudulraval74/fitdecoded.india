package com.fitdecoded.india.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A guided transformation program: a fixed number of days (30, 60, 90 or 100) that ties together a workout
 * plan, a habit challenge and reminders, and splits the time into training phases.
 *
 * Pure Kotlin (unit tested). The program itself is small, so it is kept in settings ([encode] / [decode]) and
 * points at the workout plan and challenge it created; everything else is worked out from the start day.
 */
object Transformation {
    val LENGTHS = listOf(30, 60, 90, 100)

    /** A challenge must have at least this many days left to get AI plans: one full week of training and meals. */
    const val MIN_DAYS = 7

    /** Days left in a challenge, counting [today]; 0 when it is over. */
    fun daysLeft(startEpochDay: Long, durationDays: Int, today: Long): Int =
        (startEpochDay + durationDays - maxOf(today, startEpochDay)).coerceIn(0L, durationDays.toLong()).toInt()

    data class Program(
        val startEpochDay: Long,
        val lengthDays: Int,
        val goal: Goal,
        val planId: Long,
        val challengeId: Long,
        val startWeightKg: Double,
        val targetWeightKg: Double?,
    ) {
        val endEpochDay: Long get() = startEpochDay + lengthDays - 1
    }

    /** Stored as "v1|start|length|GOAL|planId|challengeId|startKg|targetKg" ("" target = none). */
    fun encode(p: Program): String = listOf(
        "v1", p.startEpochDay, p.lengthDays, p.goal.name, p.planId, p.challengeId, p.startWeightKg, p.targetWeightKg ?: "",
    ).joinToString("|")

    fun decode(raw: String?): Program? {
        val f = raw?.split('|') ?: return null
        if (f.size != 8 || f[0] != "v1") return null
        return runCatching {
            Program(
                startEpochDay = f[1].toLong(), lengthDays = f[2].toInt().coerceIn(7, 365),
                goal = Goal.of(f[3]), planId = f[4].toLong(), challengeId = f[5].toLong(),
                startWeightKg = f[6].toDouble(), targetWeightKg = f[7].takeIf { it.isNotBlank() }?.toDouble(),
            )
        }.getOrNull()
    }

    // ---------------- Phases ----------------

    data class Phase(
        val index: Int,
        val name: String,
        val firstDay: Int,          // 1-based program day
        val lastDay: Int,
        val focus: String,
        val training: String,
        val deloadFromDay: Int?,    // last week of a phase is lighter, except in the final phase
    ) {
        val days: Int get() = lastDay - firstDay + 1
        fun contains(day: Int) = day in firstDay..lastDay
    }

    private data class PhaseText(val name: String, val focus: String, val training: String)

    private val FOUNDATION = PhaseText("Foundation", "Learn the movements, settle into the routine and log every meal.",
        "Leave 3–4 reps in the tank (RPE 6–7). Get every planned session done.")
    private val BUILD = PhaseText("Build", "Add a little each week: one more rep or a small jump in weight.",
        "Work to 2–3 reps short of failure (RPE 7–8). Beat last week's numbers.")
    private val PUSH = PhaseText("Push", "Your hardest weeks. Keep protein high and sleep 7+ hours.",
        "Work to 1–2 reps short of failure (RPE 8–9) on the main lifts.")
    private val PEAK = PhaseText("Peak & finish", "Lock in the habits, retest your lifts and take your final photos.",
        "Keep the weights heavy, then retest your best lifts in the last week.")

    private fun phaseCount(lengthDays: Int) = (lengthDays / 28.0).roundToInt().coerceIn(2, 4)

    /** Splits the program into 2–4 near-equal phases; each one except the last ends with a lighter deload week. */
    fun phases(lengthDays: Int): List<Phase> {
        val n = phaseCount(lengthDays)
        val texts = when (n) {
            2 -> listOf(FOUNDATION, PEAK)
            3 -> listOf(FOUNDATION, BUILD, PEAK)
            else -> listOf(FOUNDATION, BUILD, PUSH, PEAK)
        }
        val base = lengthDays / n
        val extra = lengthDays % n
        var start = 1
        return texts.mapIndexed { i, t ->
            val len = base + if (i < extra) 1 else 0
            val end = start + len - 1
            val deload = if (i < n - 1 && len >= 21) end - 6 else null
            Phase(i, t.name, start, end, t.focus, t.training, deload).also { start = end + 1 }
        }
    }

    // ---------------- Weight path ----------------

    /** Safe weekly change as a share of body weight: lose 0.5 %, gain 0.25 %, hold otherwise. */
    fun weeklyRatePct(goal: Goal): Double = when (goal) {
        Goal.FAT_LOSS -> -0.5
        Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> 0.25
        else -> 0.0
    }

    /** Expected weight on program day [day] (1-based), never past the target weight. */
    fun expectedWeight(p: Program, day: Int): Double {
        val weeks = (day.coerceIn(1, p.lengthDays) - 1) / 7.0
        val raw = p.startWeightKg * (1 + weeklyRatePct(p.goal) / 100 * weeks)
        val t = p.targetWeightKg ?: return raw
        return when {
            raw < p.startWeightKg -> maxOf(raw, minOf(t, p.startWeightKg))
            raw > p.startWeightKg -> minOf(raw, maxOf(t, p.startWeightKg))
            else -> raw
        }
    }

    enum class Track(val label: String) { AHEAD("Ahead of plan"), ON_TRACK("On track"), BEHIND("Behind plan"), NO_DATA("No recent weigh-in") }

    /** Compares the recent average weight with the expected path (±0.6 kg, or ±0.6 % for heavier people, counts as on track). */
    fun track(p: Program, day: Int, recentAvgKg: Double?): Track {
        recentAvgKg ?: return Track.NO_DATA
        val expected = expectedWeight(p, day)
        val tol = maxOf(0.6, expected * 0.006)
        val diff = recentAvgKg - expected
        val rate = weeklyRatePct(p.goal)
        return when {
            abs(diff) <= tol -> Track.ON_TRACK
            rate < 0 -> if (diff < 0) Track.AHEAD else Track.BEHIND
            rate > 0 -> if (diff > 0) Track.AHEAD else Track.BEHIND
            else -> Track.BEHIND // maintaining: drifting either way is off plan
        }
    }

    // ---------------- One day ----------------

    data class Session(val planDayId: Long, val name: String, val exerciseCount: Int)

    /** A plan day with its ISO weekdays (1 = Monday). Days without weekdays are left out of the calendar. */
    data class PlanDayInfo(val id: Long, val name: String, val weekdays: Set<Int>, val exerciseCount: Int, val isRest: Boolean = false)

    enum class Status { NOT_STARTED, ACTIVE, FINISHED }

    data class Day(
        val epochDay: Long,
        val dayNumber: Int,         // 1..length, clamped
        val status: Status,
        val phase: Phase,
        val isDeload: Boolean,
        val session: Session?,      // null = rest day
        val milestones: List<String>,
    )

    /** ISO weekday (1 = Monday .. 7 = Sunday) of an epoch day; 1970-01-01 was a Thursday. */
    fun isoWeekday(epochDay: Long): Int = Math.floorMod(epochDay + 3, 7L).toInt() + 1

    fun sessionOn(epochDay: Long, days: List<PlanDayInfo>): Session? {
        val wd = isoWeekday(epochDay)
        return days.firstOrNull { !it.isRest && wd in it.weekdays }?.let { Session(it.id, it.name, it.exerciseCount) }
    }

    fun milestones(dayNumber: Int, lengthDays: Int, phases: List<Phase>): List<String> = buildList {
        if (dayNumber == 1) add("Day 1: take your \"before\" photos and measurements")
        if (dayNumber > 1 && (dayNumber - 1) % 7 == 0) add("Weekly check-in: weigh in, measure your waist and review your calories")
        phases.firstOrNull { it.firstDay == dayNumber && it.index > 0 }?.let { add("New phase: ${it.name}") }
        phases.firstOrNull { it.deloadFromDay == dayNumber }?.let { add("Deload week: about half the sets at lighter weights") }
        if (dayNumber == lengthDays / 2 && lengthDays >= 30) add("Halfway: take progress photos and compare them with day 1")
        if (dayNumber == lengthDays) add("Final day: \"after\" photos, measurements and retest your lifts")
    }

    fun day(p: Program, epochDay: Long, planDays: List<PlanDayInfo>): Day {
        val raw = (epochDay - p.startEpochDay + 1).toInt()
        val status = when { raw < 1 -> Status.NOT_STARTED; raw > p.lengthDays -> Status.FINISHED; else -> Status.ACTIVE }
        val n = raw.coerceIn(1, p.lengthDays)
        val ph = phases(p.lengthDays)
        val phase = ph.first { it.contains(n) }
        return Day(
            epochDay = epochDay, dayNumber = n, status = status, phase = phase,
            isDeload = phase.deloadFromDay?.let { n >= it } == true,
            session = if (status == Status.ACTIVE) sessionOn(epochDay, planDays) else null,
            milestones = if (status == Status.ACTIVE) milestones(n, p.lengthDays, ph) else emptyList(),
        )
    }

    /** Planned training days from the start up to [throughEpochDay] (inclusive). */
    fun plannedSessions(p: Program, throughEpochDay: Long, planDays: List<PlanDayInfo>): Int {
        val last = minOf(throughEpochDay, p.endEpochDay)
        if (last < p.startEpochDay) return 0
        return (p.startEpochDay..last).count { sessionOn(it, planDays) != null }
    }

    /** Workout reminder text for today, or null on a rest day or outside the program. */
    fun workoutReminder(d: Day, lengthDays: Int): String? {
        val s = d.session ?: return null
        val base = "Day ${d.dayNumber} of $lengthDays · ${s.name}"
        val detail = if (s.exerciseCount > 0) " (${s.exerciseCount} exercises)" else ""
        return base + detail + if (d.isDeload) ". Deload week: go lighter today." else ". Your session is ready in TRAIN."
    }

    /** Training days spread across the week for [daysPerWeek] sessions (ISO weekdays). */
    fun weekdaysFor(daysPerWeek: Int): List<Set<Int>> = when (daysPerWeek.coerceIn(1, 7)) {
        1 -> listOf(1)
        2 -> listOf(1, 4)
        3 -> listOf(1, 3, 5)
        4 -> listOf(1, 2, 4, 5)
        5 -> listOf(1, 2, 3, 5, 6)
        6 -> listOf(1, 2, 3, 4, 5, 6)
        else -> (1..7).toList()
    }.map { setOf(it) }
}
