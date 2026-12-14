package com.fitdecoded.india

import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.domain.Hyrox
import com.fitdecoded.india.domain.TrainingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HyroxTest {
    private fun row(sid: Long, name: String, sec: Int?, startedAt: Long = sid) = SetRow(
        sessionId = sid, epochDay = 0, startedAt = startedAt, exerciseId = 1, exerciseName = name, primaryMuscle = "Cardio",
        trackingType = "duration", weightKg = null, reps = null, durationSec = sec, distanceM = null, isWarmup = false,
    )

    @Test fun sixteenSegmentsRunThenStation() {
        assertEquals(16, Hyrox.SEGMENTS.size)
        Hyrox.SEGMENTS.forEachIndexed { i, st -> assertEquals(i % 2 == 0, st.isRun) }
        assertEquals(listOf("SkiErg", "Sled push", "Sled pull", "Burpee broad jumps", "Row", "Farmers carry", "Sandbag lunges", "Wall balls"),
            Hyrox.STATIONS.map { it.label })
        assertEquals("Run 1", Hyrox.segmentLabel(0))
        assertEquals("SkiErg", Hyrox.segmentLabel(1))
        assertEquals("Run 8", Hyrox.segmentLabel(14))
        assertEquals("Wall balls", Hyrox.segmentLabel(15))
    }

    @Test fun exercisesAreUniqueAndTimed() {
        val ex = Hyrox.exercises()
        assertEquals(9, ex.size)
        assertEquals(9, ex.map { it.name.lowercase() }.toSet().size)
        assertTrue(ex.all { Hyrox.isHyroxExercise(it.name) && it.trackingType == "duration" })
        assertFalse(Hyrox.isHyroxExercise("Rowing Machine"))
    }

    @Test fun clockFormatsAndParses() {
        assertEquals("0:00", Hyrox.clock(0))
        assertEquals("4:05", Hyrox.clock(245))
        assertEquals("1:02:03", Hyrox.clock(3723))
        assertEquals(245, Hyrox.parseClock("4:05"))
        assertEquals(3723, Hyrox.parseClock(" 1:02:03 "))
        assertEquals(90, Hyrox.parseClock("90"))
        assertNull(Hyrox.parseClock("4:75"))
        assertNull(Hyrox.parseClock("abc"))
        assertNull(Hyrox.parseClock("0:00"))
        assertNull(Hyrox.parseClock("1::2"))
    }

    @Test fun deltaShowsFasterAndSlower() {
        assertEquals("+0:12", Hyrox.delta(252, 240))
        assertEquals("-0:05", Hyrox.delta(235, 240))
        assertEquals("±0:00", Hyrox.delta(240, 240))
    }

    @Test fun splitIsTimeSinceLastLap() {
        assertEquals(245, Hyrox.splitSeconds(545, 300))
        assertEquals(1, Hyrox.splitSeconds(300, 300))
    }

    @Test fun hyroxRecordsKeepFastestTime() {
        val name = Hyrox.STATIONS[0].exerciseName
        val recs = TrainingMath.personalRecords(1, listOf(row(1, name, 260), row(2, name, 241), row(3, name, 250)))
        assertEquals(1, recs.size)
        assertEquals(Hyrox.FASTEST, recs[0].recordType)
        assertEquals(241.0, recs[0].value, 0.0)
        assertEquals(2L, recs[0].sessionId)
    }

    @Test fun normalExercisesKeepTheirRecords() {
        val recs = TrainingMath.personalRecords(1, listOf(row(1, "Plank", 60), row(2, "Plank", 90)))
        assertEquals("longest_duration", recs.single().recordType)
        assertEquals(90.0, recs.single().value, 0.0)
    }

    @Test fun improvementDirection() {
        assertTrue(Hyrox.isImprovement(Hyrox.FASTEST, 250.0, 240.0))
        assertFalse(Hyrox.isImprovement(Hyrox.FASTEST, 240.0, 250.0))
        assertTrue(Hyrox.isImprovement(Hyrox.FASTEST, null, 250.0))
        assertTrue(Hyrox.isImprovement("max_weight", 100.0, 105.0))
        assertFalse(Hyrox.isImprovement("max_weight", 100.0, 95.0))
        assertTrue(Hyrox.isImprovement("max_weight", null, 20.0))
    }

    @Test fun raceRebuildsSplitsAndTotals() {
        val rows = Hyrox.SEGMENTS.mapIndexed { i, st -> row(7, st.exerciseName, if (st.isRun) 300 else 200 + i) }
        val r = Hyrox.race(7, 0, rows)
        assertTrue(r.isComplete)
        assertEquals(8 * 300, r.runTotal)
        assertEquals((0 until 8).sumOf { 200 + 2 * it + 1 }, r.stationTotal)
        assertEquals(r.runTotal + r.stationTotal, r.total)
    }

    @Test fun partialRaceNeverCountsAsBest() {
        val full = Hyrox.race(1, 0, Hyrox.SEGMENTS.map { row(1, it.exerciseName, 300) })
        val half = Hyrox.race(2, 0, Hyrox.SEGMENTS.take(8).map { row(2, it.exerciseName, 100) })
        assertFalse(half.isComplete)
        assertEquals(8, half.segmentsDone)
        assertNull(half.splits[8])
        assertEquals(1L, Hyrox.bestRace(listOf(full, half))?.sessionId)
        assertNull(Hyrox.bestRace(listOf(half)))
    }
}
