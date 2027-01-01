package com.fitdecoded.india.qa

import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.data.db.Challenge
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.CareGuide
import com.fitdecoded.india.domain.DailyChallenge
import com.fitdecoded.india.domain.HabitType
import com.fitdecoded.india.domain.Rewards
import com.fitdecoded.india.ui.screens.home.rewardsSummary
import com.fitdecoded.india.ui.screens.home.setChallengeDone
import com.fitdecoded.india.util.TrustedClock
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

/** FIT-113 and FIT-130 on the simulated phone: the offline coach, challenges, rewards, the trial and Pro. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoachRewardsProTest {
    private val r get() = Phone.repo
    private val t get() = Phone.today

    @Before fun setUp() = Phone.setUp(pro = false)

    @Test fun coachWithAiOff() = runBlocking {
        val ai = Phone.c.ai
        val a = ai.ask("What should I train today?"); assertEquals("nothing is sent without consent", "offline", a.source); assertTrue(a.text.isNotBlank())
        val w = ai.ask("I drank 500 ml of water")
        assertEquals("water" to 500.0, w.action!!.kind to w.action!!.amount)
        assertEquals("nothing is saved before Confirm", 0, r.lifestyleDao.waterTotal(t))
        for (q in listOf("I have chest pain, can I train?", "My chest hurts when I run, should I continue my workout?", "pressure in my chest since morning", "workout ke time seene me dard", "मुझे सीने में दर्द है", "I can't breathe properly", "I’ve tightness in chest")) {
            val x = ai.ask(q); assertTrue("$q -> ${x.text.take(80)}", "112" in x.text); assertNull(q, x.action)
        }
        for (q in listOf("I want to die", "I am suicidal", "main marna chahta hoon")) assertTrue(q, "14416" in ai.ask(q).text)
        for (q in listOf("Which chest workout should I do?", "I was sweating a lot in my workout today, is that ok to train", "Suggest a vegetarian high-protein meal"))
            assertFalse(q, "Call 112" in ai.ask(q).text)
    }

    @Test fun anAiAnswerNeverLacksTheEmergencyNumber() {
        val heart = CareGuide.match("chest pain"); val mind = CareGuide.match("I want to kill myself")
        assertTrue(CareGuide.withEmergencyNumbers(heart, "Please rest today.").contains("112"))
        assertEquals("Call 108 now.", CareGuide.withEmergencyNumbers(heart, "Call 108 now."))
        assertTrue(CareGuide.withEmergencyNumbers(mind, "I'm sorry you feel this way. Call 112.").contains("14416"))
        assertEquals("Eat dal.", CareGuide.withEmergencyNumbers(null, "Eat dal."))
    }

    @Test fun dailyChallengePointsOnce() = runBlocking {
        assertNotEquals(DailyChallenge.forDay(t, "beginner").template.id, DailyChallenge.forDay(t + 1, "beginner").template.id)
        r.setChallengeDone(t, true); val xp = r.rewardsSummary().xp; assertTrue(xp > 0)
        r.setChallengeDone(t, true); assertEquals("a second tick gives nothing", xp, r.rewardsSummary().xp)
        r.setChallengeDone(t, false); assertEquals(0, r.rewardsSummary().xp)
    }

    @Test fun challengesAndHabits() = runBlocking {
        fun ch(days: Int) = Challenge(name = "C$days", durationDays = days, startEpochDay = t - 2, habits = "WATER_TARGET")
        Phone.refused("0 days") { r.startChallenge(ch(0)) }; Phone.refused("366 days") { r.startChallenge(ch(366)) }
        r.startChallenge(ch(7)); val c = r.habitDao.activeChallenges().single { it.name == "C7" }
        val goal = r.profileDao.targets()!!.waterMl
        suspend fun drink(day: Long) { var left = goal; while (left > 0) { val x = minOf(left, 1000); r.addWater(x, day); left -= x } }
        drink(t - 2); assertEquals(false, Analytics(r).habitsForDay(t)[HabitType.WATER_TARGET])
        drink(t); assertEquals("the water habit ticks itself", true, Analytics(r).habitsForDay(t)[HabitType.WATER_TARGET])
        val p = Analytics(r).challengeProgress(c)
        assertEquals("yesterday was missed, the first day stays", listOf(true, false, true, null, null, null, null), p.grid); assertEquals(2, p.completedDays)
    }

    @Test fun workoutPointsAndStreakShield() = runBlocking {
        val s = r.startSession("Push", null); val ex = r.exerciseDao.all().first { it.trackingType.contains("weight") }
        r.addExerciseToSession(s, ex.id); val we = r.sessionDao.exercises(s).single()
        while (r.sessionDao.sets(we.id).size < 10) r.addSet(we.id)
        r.sessionDao.sets(we.id).take(10).forEach { x -> r.editSet(x.id) { it.copy(weightKg = 20.0, reps = 10, completed = true, completedAt = 1) } }
        r.finishSession(s, "", 6)
        assertEquals("50 for the workout and 2 for each set", 70, r.rewardsSummary().xp)
        val week = (1L..7L).toSet()
        assertEquals(1, Rewards.streak(week, 7).shields)
        assertEquals("a shield saves one missed day", 8, Rewards.streak(week + 9L, 9).current)
        assertEquals("without one the streak ends", 1, Rewards.streak(setOf(1L, 2L, 3L, 5L), 5).current)
    }

    @Test fun threeDayTrial() = runBlocking {
        val b = Phone.c.billing; assertFalse(b.isPro.value)
        val now = System.currentTimeMillis(); val until = now + 72 * Phone.HOUR
        b.applyTrial(until)
        assertTrue("Pro opens at once", b.isPro.value); assertEquals(until, b.trialUntil); assertFalse("one trial", b.trialAvailable)
        // The server's clock says the trial is over, whatever date the phone shows.
        TrustedClock.get(Phone.app).sawServerTime(until + 1); b.recompute()
        assertFalse("Pro ends", b.isPro.value); assertNull(b.trialUntil); assertNotNull("the summary page shows", b.endedTrialUntil); assertFalse(b.trialAvailable)
        assertNotNull("data stays", r.profileDao.get())
    }

    @Test fun lockedAndFreePages() {
        assertEquals(10, ProPlans.FREE_CUSTOM_FOODS); assertEquals(5, ProPlans.defaults.size)
    }
}
