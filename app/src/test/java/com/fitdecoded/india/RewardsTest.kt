package com.fitdecoded.india

import com.fitdecoded.india.domain.Rewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardsTest {
    private val today = 20_000L
    private fun run(from: Long, to: Long) = (from..to).toSet()

    @Test fun streakCountsFromTodayOrYesterday() {
        assertEquals(3, Rewards.streak(setOf(today, today - 1, today - 2, today - 4), today).current)
        assertEquals(2, Rewards.streak(setOf(today - 1, today - 2), today).current)
        assertEquals(0, Rewards.streak(setOf(today - 2, today - 3), today).current)
        assertEquals(0, Rewards.streak(emptySet(), today).current)
    }

    @Test fun sevenActiveDaysEarnAShieldThatCoversOneMissedDay() {
        // 7 days in a row, one missed day, then 3 more up to today.
        val days = run(today - 10, today - 4) + run(today - 2, today)
        val s = Rewards.streak(days, today)
        assertEquals(10, s.current)
        assertEquals(0, s.shields)
        assertEquals(setOf(today - 3), s.shieldedDays)
        assertEquals(10, s.best)
    }

    @Test fun withoutAShieldAMissedDayEndsTheStreak() {
        val days = run(today - 8, today - 4) + run(today - 2, today)
        val s = Rewards.streak(days, today)
        assertEquals(3, s.current)
        assertEquals(5, s.best)
        assertTrue(s.shieldedDays.isEmpty())
    }

    @Test fun shieldsCapAtTwo() {
        val s = Rewards.streak(run(today - 29, today), today)
        assertEquals(30, s.current)
        assertEquals(Rewards.MAX_SHIELDS, s.shields)
        assertEquals(0, s.daysToNextShield)
    }

    @Test fun twoShieldsCoverTwoMissedDaysButNotThree() {
        val base = run(today - 30, today - 17) // 14 days: 2 shields
        val covered = Rewards.streak(base + run(today - 14, today), today) // 2 missed days
        assertEquals(14 + 15, covered.current)
        assertEquals(setOf(today - 16, today - 15), covered.shieldedDays)
        val broken = Rewards.streak(base + run(today - 13, today), today) // 3 missed days
        assertEquals(14, broken.current)
        assertEquals(14, broken.best)
    }

    @Test fun todayNotLoggedYetDoesNotUseAShield() {
        val s = Rewards.streak(run(today - 7, today - 1), today)
        assertEquals(7, s.current)
        assertEquals(1, s.shields)
    }

    @Test fun levelsNeedSteadilyMoreXp() {
        assertEquals(0, Rewards.xpToReach(1))
        assertEquals(150, Rewards.xpToReach(2))
        assertEquals(450, Rewards.xpToReach(3))
        assertEquals(1, Rewards.levelFor(0))
        assertEquals(1, Rewards.levelFor(149))
        assertEquals(2, Rewards.levelFor(150))
        assertEquals(5, Rewards.levelFor(1500))
        assertEquals("Rookie", Rewards.titleFor(4))
        assertEquals("Regular", Rewards.titleFor(5))
        assertEquals("Icon", Rewards.titleFor(99))
    }

    @Test fun workoutXpGrowsWithSetsUpToACap() {
        assertEquals(50, Rewards.workoutXp(Rewards.Workout(today, 0)))
        assertEquals(70, Rewards.workoutXp(Rewards.Workout(today, 10)))
        assertEquals(110, Rewards.workoutXp(Rewards.Workout(today, 500)))
    }

    @Test fun summaryAddsWorkoutChallengeAndMilestoneXp() {
        val active = run(today - 6, today) // 7-day streak: Spark (30) + One week strong (75)
        val workouts = (0 until 7).map { Rewards.Workout(today - it, 10) } // 7 × 70 = 490
        val challenges = listOf(
            Rewards.ChallengeResult(1, "30-day challenge", 30, 30), // finished: +300
            Rewards.ChallengeResult(2, "60-day challenge", 60, 59), // not finished
        )
        val s = Rewards.summarize(active, workouts, dailyChallengeXp = 40, challenges = challenges, today = today)
        assertEquals(490 + 40 + 30 + 75 + 300, s.xp)
        assertEquals(Rewards.levelFor(s.xp), s.level)
        assertEquals(4, s.level) // 935 XP; level 4 starts at 900
        assertEquals("Rookie", s.title)
        assertEquals(s.xp - Rewards.xpToReach(4), s.xpIntoLevel)
        assertEquals(Rewards.xpToReach(5) - Rewards.xpToReach(4), s.xpForNextLevel)
        assertEquals(14, s.nextStreakMilestone?.days)
        assertEquals(5, s.nextTitle?.fromLevel)
        val ids = s.rewards.map { it.id }
        assertTrue("streak_3" in ids && "streak_7" in ids)
        assertTrue("challenge_1" in ids)
        assertFalse("challenge_2" in ids)
        assertTrue("level_2" in ids && "level_4" in ids && "level_5" !in ids)
        assertFalse(Rewards.isTitle(s.rewards.first { it.id == "level_2" }))
    }

    @Test fun milestonesStayEarnedAfterAStreakBreaks() {
        val active = run(today - 40, today - 20) // best 21, broken since
        val s = Rewards.summarize(active, emptyList(), 0, emptyList(), today)
        assertEquals(0, s.streak.current)
        assertEquals(21, s.streak.best)
        assertTrue(s.rewards.any { it.id == "streak_21" })
        assertEquals(30, s.nextStreakMilestone?.days)
    }

    @Test fun nothingLoggedMeansLevelOneAndNoRewards() {
        val s = Rewards.summarize(emptySet(), emptyList(), 0, emptyList(), today)
        assertEquals(1, s.level)
        assertEquals(0, s.xp)
        assertTrue(s.rewards.isEmpty())
        assertEquals(3, s.nextStreakMilestone?.days)
        assertNull(Rewards.nextStreakMilestone(10_000))
    }

    @Test fun proRewardsPickTheSmallestUnclaimedReachedMilestone() {
        val table = mapOf(7 to 3, 30 to 7, 100 to 30)
        assertNull(Rewards.proRewardToClaim(table, emptySet(), 6))
        assertEquals(Rewards.ProReward(7, 3), Rewards.proRewardToClaim(table, emptySet(), 7))
        assertEquals(Rewards.ProReward(7, 3), Rewards.proRewardToClaim(table, emptySet(), 45))
        assertEquals(Rewards.ProReward(30, 7), Rewards.proRewardToClaim(table, setOf(7), 45))
        assertNull(Rewards.proRewardToClaim(table, setOf(7, 30), 45))
        assertEquals(Rewards.ProReward(100, 30), Rewards.nextProReward(table, setOf(7, 30), 45))
        assertEquals(Rewards.ProReward(30, 7), Rewards.nextProReward(table, setOf(7), 10))
        assertNull(Rewards.nextProReward(emptyMap(), emptySet(), 10))
    }
}
