package com.fitdecoded.india.qa

import com.fitdecoded.india.backup.WorkoutImporter
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.Challenge
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.PlanTemplates
import com.fitdecoded.india.data.repo.addMatchingStretches
import com.fitdecoded.india.data.repo.createPlanFromTemplate
import com.fitdecoded.india.data.repo.enableProgramReminders
import com.fitdecoded.india.data.repo.endTransformation
import com.fitdecoded.india.data.repo.programPlanDays
import com.fitdecoded.india.data.repo.recentAverageWeight
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.Hyrox
import com.fitdecoded.india.domain.Stretches
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.health.HealthConnectSync
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** FIT-73 and FIT-79 on the simulated phone: workouts, plans, programs, HYROX, stretches and cardio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrainingTest {
    private val r get() = Phone.repo
    private val t get() = Phone.today

    @Before fun setUp() = Phone.setUp()

    /** Starts the first day of a 3-day plan that has exercises; returns (session, plan day). */
    private suspend fun start(): Pair<Long, Long> {
        if (r.planDao.active() == null) r.createPlanFromTemplate(PlanTemplates.all.first(), 3)
        val d = r.planDao.days(r.planDao.active()!!.id).first { r.planDao.dayExercises(it.id).isNotEmpty() }
        return r.startSession(d.name, d.id) to d.id
    }

    @Test fun workoutFromPlanWithLastValues() = runBlocking {
        val (s, day) = start()
        assertEquals(r.planDao.dayExercises(day).map { it.exerciseId }, r.sessionDao.exercises(s).map { it.exerciseId })
        val we = r.sessionDao.exercises(s).first(); val set = r.sessionDao.sets(we.id).first()
        r.editSet(set.id) { it.copy(weightKg = 40.0, reps = 10, completed = true, completedAt = 1) }
        // A second workout can't be started over the first.
        Phone.refused("second workout") { r.startSession("Other", null) }
        r.finishSession(s, "", 6)
        assertEquals("sets that weren't ticked are left out", 1, r.sessionDao.sessionSets(s).size)
        val again = r.startSession("Again", day)
        val first = r.sessionDao.sets(r.sessionDao.exercises(again).first().id).first()
        assertEquals("last time's values are filled in", 40.0 to 10, first.weightKg to first.reps)
        assertFalse(first.completed)
    }

    @Test fun swapKeepsThePlanAndDiscardSavesNothing() = runBlocking {
        val (s, day) = start(); val plan = r.planDao.dayExercises(day).map { it.exerciseId }
        val we = r.sessionDao.exercises(s).first()
        val other = r.exerciseDao.all().first { it.id !in plan }
        r.swapSessionExercise(we, other.id)
        val now = r.sessionDao.exercises(s).first()
        assertEquals(other.id, now.exerciseId); assertEquals(we.orderIndex, now.orderIndex)
        assertEquals("plan unchanged", plan, r.planDao.dayExercises(day).map { it.exerciseId })
        Phone.refused("finish with nothing ticked") { r.finishSession(s, "", null) }
        assertTrue("the refused finish kept the sets", r.sessionDao.exercises(s).isNotEmpty())
        r.discardSession(s); assertNull(r.sessionDao.get(s)); assertNull(r.sessionDao.open())
        assertEquals(0, r.sessionDao.completedInRange(t, t).size)
    }

    @Test fun pauseAndAppClosed() = runBlocking {
        val (s, _) = start(); val x = r.sessionDao.get(s)!!
        // 20 minutes pass with the app closed.
        r.sessionDao.update(x.copy(startedAt = x.startedAt - 1_200_000, lastResumedAt = x.lastResumedAt!! - 1_200_000))
        val open = r.sessionDao.open()!!; assertEquals(s, open.id); assertEquals(20, r.activeMs(open) / 60_000)
        r.pauseSession(open); val paused = r.sessionDao.get(s)!!
        assertEquals("a pause doesn't count", r.activeMs(paused), r.activeMs(paused, System.currentTimeMillis() + Phone.HOUR))
        r.resumeSession(paused); assertEquals("in_progress", r.sessionDao.get(s)!!.status)
    }

    @Test fun loweringARecordSetRecalculatesIt() = runBlocking {
        val (s, _) = start(); val we = r.sessionDao.exercises(s).first(); val sets = r.sessionDao.sets(we.id)
        r.editSet(sets[0].id) { it.copy(weightKg = 100.0, reps = 5, completed = true, completedAt = 1) }
        r.editSet(sets[1].id) { it.copy(weightKg = 60.0, reps = 8, completed = true, completedAt = 2) }
        r.finishSession(s, "", 7)
        suspend fun best() = r.sessionDao.records(we.exerciseId).first { it.recordType == "max_weight" }.value
        assertEquals(100.0, best(), 0.0)
        val typo = r.sessionDao.sets(we.id).first { it.weightKg == 100.0 }
        r.updateCompletedSet(we, typo.copy(weightKg = 50.0)); assertEquals(60.0, best(), 0.0)
        Phone.refused("99,999 kg") { r.updateCompletedSet(we, typo.copy(weightKg = 99_999.0)) }
        Phone.refused("1,001 reps") { r.updateCompletedSet(we, typo.copy(reps = 1001)) }
        assertEquals(60.0, best(), 0.0)
    }

    @Test fun planWithWarmUpShowsInTrain() = runBlocking {
        val id = r.createPlanFromTemplate(PlanTemplates.all.first(), 3)
        assertEquals(id, r.planDao.active()!!.id)
        val day = r.planDao.days(id).first { r.planDao.dayExercises(it.id).isNotEmpty() }
        val before = r.planDao.dayExercises(day.id).size
        r.addMatchingStretches(day)
        assertTrue(r.planDao.dayExercises(day.id).size >= before)
        val second = r.createPlanFromTemplate(PlanTemplates.all.last(), 4)
        assertEquals("one active plan", second, r.planDao.active()!!.id)
    }

    @Test fun importsStrongAndHevy() = runBlocking {
        val strong = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE\n" +
            "2026-11-02 08:00:00,\"Push\",45m,\"Bench Press (Barbell)\",1,60,8,0,0,\"\",\"\",\n" +
            "2026-11-02 08:00:00,\"Push\",45m,\"Bench Press (Barbell)\",2,60,7,0,0,\"\",\"\",\n" +
            "2026-11-04 08:00:00,\"Legs\",50m,\"Squat (Barbell)\",1,80,5,0,0,\"\",\"\",\n"
        val hevy = "\"title\",\"start_time\",\"end_time\",\"description\",\"exercise_title\",\"superset_id\",\"exercise_notes\",\"set_index\",\"set_type\",\"weight_kg\",\"reps\",\"distance_km\",\"duration_seconds\",\"rpe\"\n" +
            "\"Pull\",\"6 Nov 2026, 07:30\",\"6 Nov 2026, 08:20\",\"\",\"Lat Pulldown (Cable)\",,\"\",0,\"warmup\",30,12,,,\n" +
            "\"Pull\",\"6 Nov 2026, 07:30\",\"6 Nov 2026, 08:20\",\"\",\"Lat Pulldown (Cable)\",,\"\",1,\"normal\",50,10,,,8\n"
        WorkoutImporter.importWorkouts(r, strong); WorkoutImporter.importWorkouts(r, hevy)
        WorkoutImporter.importWorkouts(r, strong) // the same file again adds nothing
        val done = r.sessionDao.completedInRange(0, t)
        assertEquals(listOf("Legs", "Pull", "Push"), done.map { it.name }.sorted())
        assertEquals(5, done.sumOf { r.sessionDao.sessionSets(it.id).size })
        assertEquals(50, done.first { it.name == "Pull" }.accumulatedActiveMs / 60_000)
    }

    @Test fun thirtyDayProgram() = runBlocking {
        val plan = r.createPlanFromTemplate(PlanTemplates.all.first(), 3)
        r.startChallenge(Challenge(name = "30-day transformation", durationDays = 30, startEpochDay = t, habits = "WATER_TARGET"))
        val ch = r.habitDao.activeChallenges().last()
        val p = Transformation.Program(t, 30, Goal.FAT_LOSS, plan, ch.id, 70.0, 62.0)
        Phone.c.settings.setProgram(p); Phone.c.enableProgramReminders(18, 30)
        assertEquals(p, Phone.c.settings.current().transformation)
        assertEquals(18 to 30, r.habitDao.reminders().first { it.type == "workout" }.let { it.hour to it.minute })
        assertTrue(r.habitDao.reminders().count { it.enabled } >= 3)

        val days = r.programPlanDays(plan)
        fun day(n: Int) = Transformation.day(p, t + n - 1, days)
        assertEquals(1, day(1).dayNumber); assertTrue(day(1).milestones.any { "before" in it })
        assertTrue(day(8).milestones.any { "Weekly check-in" in it }); assertTrue(day(15).milestones.any { "Halfway" in it })
        assertTrue("phases of a 30-day program are too short for a deload week", (1..30).none { day(it).isDeload })
        val long = p.copy(lengthDays = 90)
        val deload = (1..90).filter { Transformation.day(long, t + it - 1, days).isDeload }; assertEquals(14, deload.size)
        assertTrue(Transformation.day(long, t + deload.first() - 1, days).milestones.any { "Deload" in it })
        assertTrue(day(30).milestones.any { "Final day" in it })
        assertEquals(Transformation.Status.FINISHED, day(31).status); assertNull(day(31).session)
        assertEquals(listOf(30, 1, 0), listOf(1, 30, 31).map { Transformation.daysLeft(t, 30, t + it - 1) })

        val expected = Transformation.expectedWeight(p, 15)
        assertTrue(expected < 70.0)
        assertEquals(Transformation.Track.AHEAD, Transformation.track(p, 15, expected - 1.5))
        assertEquals(Transformation.Track.ON_TRACK, Transformation.track(p, 15, expected + 0.3))
        assertEquals(Transformation.Track.BEHIND, Transformation.track(p, 15, expected + 1.5))
        assertEquals(Transformation.Track.NO_DATA, Transformation.track(p, 15, null))

        r.addWeight(WeightEntry(weightKg = 69.5, epochDay = t, timestamp = System.currentTimeMillis()), true)
        assertNotNull(r.recentAverageWeight(t)); val weights = r.weightDao.all().size
        Phone.c.endTransformation()
        assertNull(Phone.c.settings.current().transformation)
        assertTrue("the challenge stops", r.habitDao.activeChallenges().none { it.id == ch.id })
        assertEquals("logs stay", weights, r.weightDao.all().size); assertNotNull("plan stays", r.planDao.get(plan))
    }

    /** Moves the race clock forward, as if [sec] seconds passed, also while the phone is locked. */
    private suspend fun pass(sid: Long, sec: Int) { val s = r.sessionDao.get(sid)!!; r.sessionDao.update(s.copy(startedAt = s.startedAt - sec * 1000L, lastResumedAt = s.lastResumedAt!! - sec * 1000L)) }

    @Test fun hyroxRaces() = runBlocking {
        val a = r.startHyroxSession()
        assertEquals(16, r.hyroxSegmentSets(a).size)
        repeat(3) { pass(a, 60); r.hyroxLap(a) }
        // Undo the third split: its time goes back into the running part.
        r.hyroxUndoLap(a); assertEquals(2, r.hyroxSegmentSets(a).count { it.completed })
        pass(a, 300); r.hyroxLap(a) // phone locked for five minutes
        assertTrue("part 3 is ${r.hyroxSegmentSets(a)[2].durationSec}", r.hyroxSegmentSets(a)[2].durationSec!! in 360..363)
        repeat(13) { pass(a, 30); r.hyroxLap(a) }
        assertTrue(r.hyroxSegmentSets(a).all { it.completed })
        Phone.refused("a split of 0") { r.hyroxSetSplit(r.hyroxSegmentSets(a)[0], 0) }
        val first = r.hyroxSegmentSets(a)[0]; val total = r.hyroxSegmentSets(a).sumOf { it.durationSec!! }
        r.hyroxSetSplit(first, 90)
        assertEquals("the total follows a corrected split", total - first.durationSec!! + 90, r.hyroxSegmentSets(a).sumOf { it.durationSec!! })
        r.finishSession(a, "", 9)
        val full = r.hyroxRaces().single(); assertTrue(full.isComplete); assertEquals(16, full.segmentsDone)
        assertEquals(full.total, full.runTotal + full.stationTotal)

        val b = r.startHyroxSession()
        repeat(10) { pass(b, 10); r.hyroxLap(b) }
        r.finishSession(b, "", 5)
        val races = r.hyroxRaces(); assertEquals(2, races.size)
        assertEquals(10, races.first { it.sessionId == b }.segmentsDone)
        assertEquals("a half race is never the best", a, Hyrox.bestRace(races)!!.sessionId)
    }

    @Test fun chestCooldown() = runBlocking {
        val all = r.exerciseDao.all()
        val chest = all.filter { it.primaryMuscle.equals("Chest", true) && !Stretches.isYogaOrStretch(it) }.take(3)
        val cool = Stretches.forWorkout(chest, all, 3)
        assertEquals(3, cool.size)
        assertTrue(cool.map { it.name }.toString(), cool.any { s -> listOf("chest", "shoulder").any { it in (s.primaryMuscle + s.secondaryMuscles + s.name).lowercase() } })
    }

    @Test fun cardioAndSteps() = runBlocking {
        r.saveActivity(ActivityEntry(epochDay = t, type = "running", durationMin = 30, distanceKm = 5.0, steps = 6000))
        r.saveActivity(ActivityEntry(epochDay = t, type = "steps", steps = 2000))
        suspend fun steps() = HealthConnectSync.effectiveSteps(r.lifestyleDao.activityRange(t, t))
        assertEquals(8000, steps())
        // Health Connect's total for the day already has the run in it.
        r.lifestyleDao.insertActivity(ActivityEntry(epochDay = t, type = "steps", steps = 9100, source = "health_connect"))
        assertEquals("steps of the run aren't added twice", 9100, steps())
        Phone.refused("150,001 steps") { r.saveActivity(ActivityEntry(epochDay = t - 1, type = "steps", steps = 150_001)) }
        r.saveActivity(ActivityEntry(epochDay = t - 1, type = "steps", steps = 150_000))
        Phone.refused("one step more that day") { r.saveActivity(ActivityEntry(epochDay = t - 1, type = "steps", steps = 1)) }
        assertNotEquals(0, r.lifestyleDao.activityRange(t - 1, t - 1).size)
    }
}
