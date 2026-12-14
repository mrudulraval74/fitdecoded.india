package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.PersonalRecord
import com.fitdecoded.india.data.db.SetRow
import java.util.Locale

/**
 * HYROX race simulation: 8 × 1 km runs, each followed by one of the 8 standard stations.
 *
 * A race is stored as an ordinary workout session (one exercise row per segment, one set per row, the split
 * in [com.fitdecoded.india.data.db.WorkoutSet.durationSec]), so history, backup and cloud sync work unchanged.
 * HYROX exercises keep "fastest time" records instead of the usual heaviest / longest records.
 */
object Hyrox {
    /** Name of every race session; how the app tells a HYROX race from a normal workout. */
    const val SESSION_NAME = "HYROX race sim"
    const val PREFIX = "HYROX "
    const val FASTEST = "fastest_time"

    data class Station(
        val exerciseName: String,
        val label: String,
        val target: String,
        val distanceM: Double? = null,
        val reps: Int? = null,
        val muscle: String,
        val secondary: String,
        val equipment: String,
        val description: String,
        val steps: List<String>,
        val safety: String,
    ) {
        val isRun: Boolean get() = this === RUN
    }

    val RUN = Station(
        "HYROX Run 1 km", "Run", "1 km", distanceM = 1000.0, muscle = "Cardio", secondary = "Quadriceps, Hamstrings, Calves",
        equipment = "Running", description = "The 1 km run that comes before every HYROX station.",
        steps = listOf("Settle into a pace you can hold for all 8 runs.", "Keep the first run controlled; most people go out too fast.", "Use the run to bring your breathing down before the next station."),
        safety = "Warm up before race pace. Ease off if you feel chest pain, dizziness or sharp joint pain.",
    )

    val STATIONS: List<Station> = listOf(
        Station("HYROX SkiErg 1000 m", "SkiErg", "1000 m", distanceM = 1000.0, muscle = "Cardio", secondary = "Back, Shoulders, Triceps, Abs",
            equipment = "SkiErg", description = "1000 m on the ski machine.",
            steps = listOf("Reach tall, then drive the handles down by hinging and bracing your core.", "Let the arms finish the pull past the hips.", "Find a steady stroke rate rather than sprinting the start."),
            safety = "Keep the back neutral as you hinge; don't round under fatigue."),
        Station("HYROX Sled Push 50 m", "Sled push", "50 m", distanceM = 50.0, muscle = "Quadriceps", secondary = "Glutes, Calves, Shoulders",
            equipment = "Sled", description = "Push a weighted sled 50 m (4 × 12.5 m in a race).",
            steps = listOf("Grip the poles with arms locked or bent, body at about 45°.", "Take short, powerful steps driving through the balls of the feet.", "Keep the sled moving; restarting from a stop costs the most."),
            safety = "Load for your division. Keep the head neutral and stop if your lower back takes the strain."),
        Station("HYROX Sled Pull 50 m", "Sled pull", "50 m", distanceM = 50.0, muscle = "Back", secondary = "Biceps, Forearms, Hamstrings, Glutes",
            equipment = "Sled", description = "Pull a weighted sled 50 m with a rope, hand over hand.",
            steps = listOf("Stand in the pulling box, feet planted, slight squat.", "Pull hand over hand, using hips and legs as well as arms.", "Lay the rope out to the side so it doesn't tangle."),
            safety = "Keep a strong back; step back with your legs instead of yanking with a rounded spine."),
        Station("HYROX Burpee Broad Jumps 80 m", "Burpee broad jumps", "80 m", distanceM = 80.0, muscle = "Full body", secondary = "Chest, Quadriceps, Glutes, Calves",
            equipment = "Bodyweight", description = "80 m of burpees, each followed by a two-footed broad jump.",
            steps = listOf("Chest to the floor, then step or jump the feet up.", "Jump forward with both feet together.", "Land softly and go straight into the next burpee."),
            safety = "Land with soft knees. Stepping the feet back and forward is fine and saves energy."),
        Station("HYROX Row 1000 m", "Row", "1000 m", distanceM = 1000.0, muscle = "Cardio", secondary = "Back, Quadriceps, Biceps",
            equipment = "Rower", description = "1000 m on the rowing machine.",
            steps = listOf("Drive with the legs first, then lean back, then pull with the arms.", "Return in reverse order: arms, body, then legs.", "Hold a pace you can repeat after the row."),
            safety = "Keep the back straight at the catch; don't over-reach."),
        Station("HYROX Farmers Carry 200 m", "Farmers carry", "200 m", distanceM = 200.0, muscle = "Forearms", secondary = "Full body, Shoulders, Abs",
            equipment = "Kettlebell", description = "Carry two kettlebells for 200 m.",
            steps = listOf("Pick up the kettlebells with a flat back, like a deadlift.", "Stand tall with shoulders down and walk with short, quick steps.", "Put them down before your grip fails, not after."),
            safety = "Lift and set down with the legs, not a rounded back."),
        Station("HYROX Sandbag Lunges 100 m", "Sandbag lunges", "100 m", distanceM = 100.0, muscle = "Quadriceps", secondary = "Glutes, Hamstrings, Abs",
            equipment = "Sandbag", description = "100 m of walking lunges with a sandbag on your shoulders.",
            steps = listOf("Rest the sandbag across your upper back and shoulders.", "Step forward until the back knee touches the ground.", "Stand up through the front foot and alternate legs."),
            safety = "Keep the torso upright and the front knee tracking over the toes."),
        Station("HYROX Wall Balls 100 reps", "Wall balls", "100 reps", reps = 100, muscle = "Full body", secondary = "Quadriceps, Glutes, Shoulders",
            equipment = "Medicine ball", description = "100 wall balls to the target: squat, then throw the ball to the line.",
            steps = listOf("Hold the ball at chest height, feet shoulder width apart.", "Squat below parallel, then drive up and throw to the target.", "Catch and go straight into the next squat; break into sets early."),
            safety = "Squat to a depth you can control and keep the heels down."),
    )

    /** The 16 race segments in order: run, station, run, station, ... */
    val SEGMENTS: List<Station> = STATIONS.flatMap { listOf(RUN, it) }

    val ALL_STATIONS: List<Station> = listOf(RUN) + STATIONS

    /** "Run 3" for runs, the station name otherwise. [index] counts from 0. */
    fun segmentLabel(index: Int): String {
        val st = SEGMENTS.getOrNull(index) ?: return "Segment ${index + 1}"
        return if (st.isRun) "Run ${index / 2 + 1}" else st.label
    }

    fun isHyroxExercise(name: String?): Boolean = name != null && name.startsWith(PREFIX)

    fun isHyroxSession(sessionName: String?): Boolean = sessionName == SESSION_NAME

    fun exercises(): List<Exercise> = ALL_STATIONS.map { st ->
        Exercise(
            name = st.exerciseName, description = st.description, primaryMuscle = st.muscle, secondaryMuscles = st.secondary,
            equipment = st.equipment, difficulty = "intermediate", instructions = st.steps.joinToString("\n"), safetyTips = st.safety,
            defaultSets = 1, repRangeMin = st.reps ?: 1, repRangeMax = st.reps ?: 1, restSeconds = 0, trackingType = "duration",
        )
    }

    /** Seconds for the segment that just ended: race time so far minus the splits already logged (never below 1 s). */
    fun splitSeconds(elapsedSec: Int, loggedSec: Int): Int = (elapsedSec - loggedSec).coerceAtLeast(1)

    /** 245 -> "4:05", 3723 -> "1:02:03". */
    fun clock(totalSec: Int): String {
        val s = totalSec.coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
    }

    /** "+0:12" (slower) or "-0:05" (faster) against a previous best. */
    fun delta(sec: Int, best: Int): String = (if (sec > best) "+" else if (sec < best) "-" else "±") + clock(kotlin.math.abs(sec - best))

    /** Parses "4:05", "1:02:03" or plain seconds "245". Null when it isn't a time. */
    fun parseClock(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.isEmpty() || parts.size > 3 || parts.any { it.isEmpty() || !it.all(Char::isDigit) || it.length > 5 }) return null
        val nums = parts.map { it.toInt() }
        if (nums.drop(1).any { it >= 60 }) return null
        val total = nums.fold(0) { acc, n -> acc * 60 + n }
        return total.takeIf { it > 0 }
    }

    /** Fastest single segment for one HYROX exercise; replaces the heaviest / longest records for these exercises. */
    fun records(exerciseId: Long, history: List<SetRow>): List<PersonalRecord> {
        val best = history.filter { (it.durationSec ?: 0) > 0 }.minByOrNull { it.durationSec!! } ?: return emptyList()
        return listOf(PersonalRecord(exerciseId = exerciseId, recordType = FASTEST, value = best.durationSec!!.toDouble(), sessionId = best.sessionId, achievedAt = best.startedAt))
    }

    /** Whether [new] beats [old] for this record type (lower is better for times). */
    fun isImprovement(recordType: String, old: Double?, new: Double): Boolean =
        if (recordType == FASTEST) old == null || new < old else (old ?: -1.0) < new

    data class Race(val sessionId: Long, val startedAt: Long, val splits: List<Int?>) {
        val total: Int get() = splits.sumOf { it ?: 0 }
        val runTotal: Int get() = splits.filterIndexed { i, _ -> i % 2 == 0 }.sumOf { it ?: 0 }
        val stationTotal: Int get() = splits.filterIndexed { i, _ -> i % 2 == 1 }.sumOf { it ?: 0 }
        val isComplete: Boolean get() = splits.size == SEGMENTS.size && splits.all { (it ?: 0) > 0 }
        val segmentsDone: Int get() = splits.count { (it ?: 0) > 0 }
    }

    /**
     * Rebuilds a race from one session's completed sets, in segment order. Rows must be ordered as stored
     * (by segment), which [com.fitdecoded.india.data.db.SessionDao.sessionSets] does. Segments that were
     * not finished are null; a segment whose exercise doesn't match its slot also counts as not done.
     */
    fun race(sessionId: Long, startedAt: Long, rows: List<SetRow>): Race {
        val queue = rows.filter { isHyroxExercise(it.exerciseName) }.toMutableList()
        val splits = SEGMENTS.map { st ->
            val i = queue.indexOfFirst { it.exerciseName == st.exerciseName }
            if (i < 0) null else queue.removeAt(i).durationSec
        }
        return Race(sessionId, startedAt, splits)
    }

    /** Best total time among complete races only, so a half simulation never counts as a race PR. */
    fun bestRace(races: List<Race>): Race? = races.filter { it.isComplete }.minByOrNull { it.total }
}
