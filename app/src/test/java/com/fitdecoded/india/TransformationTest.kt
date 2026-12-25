package com.fitdecoded.india

import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.domain.Transformation.PlanDayInfo
import com.fitdecoded.india.domain.Transformation.Status
import com.fitdecoded.india.domain.Transformation.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TransformationTest {
    // 2026-12-14 is a Monday.
    private val monday = LocalDate.of(2026, 12, 14).toEpochDay()
    private fun program(len: Int = 100, goal: Goal = Goal.FAT_LOSS, start: Double = 80.0, target: Double? = 72.0) =
        Transformation.Program(monday, len, goal, planId = 7, challengeId = 9, startWeightKg = start, targetWeightKg = target)

    private val upperLower = listOf(
        PlanDayInfo(1, "Upper A", setOf(1), 6), PlanDayInfo(2, "Lower A", setOf(2), 5),
        PlanDayInfo(3, "Upper B", setOf(4), 6), PlanDayInfo(4, "Lower B", setOf(5), 5),
    )

    @Test fun encodeDecodeRoundTrip() {
        val p = program()
        assertEquals(p, Transformation.decode(Transformation.encode(p)))
        val noTarget = program(target = null)
        assertEquals(noTarget, Transformation.decode(Transformation.encode(noTarget)))
        assertNull(Transformation.decode(null))
        assertNull(Transformation.decode("garbage"))
        assertNull(Transformation.decode("v1|x|100|FAT_LOSS|1|2|80.0|"))
    }

    @Test fun phasesCoverEveryDayWithoutGaps() {
        Transformation.LENGTHS.forEach { len ->
            val ph = Transformation.phases(len)
            assertEquals(1, ph.first().firstDay)
            assertEquals(len, ph.last().lastDay)
            ph.zipWithNext().forEach { (a, b) -> assertEquals(a.lastDay + 1, b.firstDay) }
            assertNull("final phase has no deload", ph.last().deloadFromDay)
        }
    }

    @Test fun phaseCountsByLength() {
        assertEquals(listOf("Foundation", "Peak & finish"), Transformation.phases(30).map { it.name })
        assertEquals(2, Transformation.phases(60).size)
        assertEquals(listOf("Foundation", "Build", "Peak & finish"), Transformation.phases(90).map { it.name })
        assertEquals(listOf("Foundation", "Build", "Push", "Peak & finish"), Transformation.phases(100).map { it.name })
        assertEquals(listOf(25, 25, 25, 25), Transformation.phases(100).map { it.days })
    }

    @Test fun deloadIsLastWeekOfLongPhases() {
        val ph = Transformation.phases(100)
        assertEquals(19, ph[0].deloadFromDay) // days 19-25
        assertEquals(44, ph[1].deloadFromDay)
        // 30 days: 15-day phases are too short for a deload.
        assertTrue(Transformation.phases(30).all { it.deloadFromDay == null })
    }

    @Test fun isoWeekday() {
        assertEquals(1, Transformation.isoWeekday(monday))
        assertEquals(7, Transformation.isoWeekday(monday + 6))
        assertEquals(4, Transformation.isoWeekday(0)) // 1970-01-01 was a Thursday
    }

    @Test fun dayFindsTodaysSessionOrRest() {
        val p = program()
        val d1 = Transformation.day(p, monday, upperLower)
        assertEquals(1, d1.dayNumber)
        assertEquals(Status.ACTIVE, d1.status)
        assertEquals("Upper A", d1.session?.name)
        assertTrue(d1.milestones.any { "before" in it })
        val wed = Transformation.day(p, monday + 2, upperLower)
        assertNull(wed.session)
        assertNull(Transformation.workoutReminder(wed, 100))
    }

    @Test fun statusBeforeAndAfter() {
        val p = program(len = 30)
        assertEquals(Status.NOT_STARTED, Transformation.day(p, monday - 1, upperLower).status)
        val after = Transformation.day(p, monday + 40, upperLower)
        assertEquals(Status.FINISHED, after.status)
        assertEquals(30, after.dayNumber)
        assertNull(after.session)
    }

    @Test fun deloadReminderSaysGoLighter() {
        val p = program()
        // Day 19 = monday + 18 = a Friday (Lower B), first deload day of phase 1.
        val d = Transformation.day(p, monday + 18, upperLower)
        assertTrue(d.isDeload)
        val msg = Transformation.workoutReminder(d, 100)!!
        assertTrue(msg, msg.startsWith("Day 19 of 100 · Lower B (5 exercises)"))
        assertTrue(msg.contains("Deload"))
        assertFalse(Transformation.day(p, monday + 25, upperLower).isDeload) // phase 2 starts fresh
    }

    @Test fun plannedSessionsCountsTrainingDays() {
        val p = program()
        assertEquals(4, Transformation.plannedSessions(p, monday + 6, upperLower))
        assertEquals(0, Transformation.plannedSessions(p, monday - 1, upperLower))
        // Never counts past the end of the program.
        val short = program(len = 7)
        assertEquals(4, Transformation.plannedSessions(short, monday + 60, upperLower))
    }

    @Test fun expectedWeightFollowsSafeRateAndStopsAtTarget() {
        val p = program(start = 80.0, target = 78.0)
        assertEquals(80.0, Transformation.expectedWeight(p, 1), 1e-9)
        assertEquals(79.6, Transformation.expectedWeight(p, 8), 1e-9) // -0.5 % after one week
        assertEquals(78.0, Transformation.expectedWeight(p, 100), 1e-9) // capped at target
        val gain = program(goal = Goal.MUSCLE_GAIN, start = 60.0, target = null)
        assertEquals(60.15, Transformation.expectedWeight(gain, 8), 1e-9)
        val hold = program(goal = Goal.MAINTENANCE, target = null)
        assertEquals(80.0, Transformation.expectedWeight(hold, 50), 1e-9)
    }

    @Test fun trackComparesWithExpectedPath() {
        val p = program(start = 80.0, target = 70.0)
        // Day 29: expected 80 * (1 - 0.005 * 4) = 78.4
        assertEquals(Track.ON_TRACK, Transformation.track(p, 29, 78.6))
        assertEquals(Track.AHEAD, Transformation.track(p, 29, 77.0))
        assertEquals(Track.BEHIND, Transformation.track(p, 29, 80.0))
        assertEquals(Track.NO_DATA, Transformation.track(p, 29, null))
    }

    @Test fun weekdaysSpreadTrainingDays() {
        assertEquals(listOf(setOf(1), setOf(3), setOf(5)), Transformation.weekdaysFor(3))
        assertEquals(6, Transformation.weekdaysFor(6).size)
        assertEquals(7, Transformation.weekdaysFor(9).size)
        assertNotNull(Transformation.weekdaysFor(0).firstOrNull())
    }

    @Test fun weeklyCheckInMilestones() {
        val ph = Transformation.phases(100)
        assertTrue(Transformation.milestones(8, 100, ph).any { "Weekly check-in" in it })
        assertTrue(Transformation.milestones(26, 100, ph).any { "New phase: Build" in it })
        assertTrue(Transformation.milestones(50, 100, ph).any { "Halfway" in it })
        assertTrue(Transformation.milestones(100, 100, ph).any { "Final day" in it })
        assertTrue(Transformation.milestones(3, 100, ph).isEmpty())
    }

    @Test fun daysLeftInAChallengeCountToday() {
        assertEquals(100, Transformation.daysLeft(1000, 100, 1000))
        assertEquals(61, Transformation.daysLeft(1000, 100, 1039))
        assertEquals(1, Transformation.daysLeft(1000, 100, 1099))
        assertEquals(0, Transformation.daysLeft(1000, 100, 1100))
        assertEquals(0, Transformation.daysLeft(1000, 100, 5000))
        assertEquals("a challenge that starts later has all its days", 30, Transformation.daysLeft(1010, 30, 1000))
    }

    @Test fun phasesCoverAnyChallengeLength() {
        (Transformation.MIN_DAYS..365).forEach { n ->
            val ph = Transformation.phases(n)
            assertEquals(1, ph.first().firstDay); assertEquals(n, ph.last().lastDay)
            ph.zipWithNext().forEach { (a, b) -> assertEquals(a.lastDay + 1, b.firstDay) }
        }
    }
}
