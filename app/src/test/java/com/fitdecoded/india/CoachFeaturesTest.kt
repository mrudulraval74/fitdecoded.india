package com.fitdecoded.india

import com.fitdecoded.india.data.seed.ExerciseSeed
import com.fitdecoded.india.data.seed.ExerciseSeedExtra
import com.fitdecoded.india.domain.CareGuide
import com.fitdecoded.india.domain.DailyChallenge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachFeaturesTest {
    @Test fun careGuidesAreCompleteAndUnique() {
        assertEquals(CareGuide.topics.size, CareGuide.topics.map { it.id }.toSet().size)
        assertTrue(CareGuide.topics.size >= 30)
        CareGuide.topics.forEach { t ->
            assertTrue(t.id, t.steps.isNotEmpty() && t.doctor.isNotEmpty() && t.summary.isNotBlank() && t.keywords.isNotEmpty())
        }
        assertTrue(CareGuide.HELPLINES.any { it.number == "112" } && CareGuide.HELPLINES.any { it.number == "108" })
    }

    @Test fun healthQuestionsFindTheRightGuide() {
        assertEquals("fever", CareGuide.match("I have fever and body ache, what should I do?")?.id)
        assertEquals("cold", CareGuide.match("I have a cold. Can I work out?")?.id)
        assertEquals("backstrain", CareGuide.match("My lower back hurts after deadlifts")?.id)
        assertEquals("heart", CareGuide.match("sudden chest pain and sweating")?.id)
        assertEquals("dogbite", CareGuide.match("a dog bite on my leg")?.id)
        assertNull(CareGuide.match("What should I train today?"))
        assertNull(CareGuide.match("How much protein did I eat?"))
        assertTrue(CareGuide.format(CareGuide.byId("heart")!!).contains("112"))
    }

    @Test fun searchPutsMatchesFirstAndBlankShowsAll() {
        assertEquals(CareGuide.topics.size, CareGuide.search("").size)
        assertEquals("burns", CareGuide.search("burn").first().id)
    }

    @Test fun dailyChallengeRotatesWithoutRepeatsInACycle() {
        val n = DailyChallenge.POOL.size
        val start = 20000L - Math.floorMod(20000L, n.toLong())
        val ids = (start until start + n).map { DailyChallenge.forDay(it, "beginner").template.id }
        assertEquals(n, ids.toSet().size)
        assertEquals(DailyChallenge.forDay(20345, "beginner").template, DailyChallenge.forDay(20345, "advanced").template)
        assertTrue(DailyChallenge.forDay(20345, "advanced").amount >= DailyChallenge.forDay(20345, "beginner").amount)
    }

    @Test fun challengeExercisesExistInTheLibrary() {
        val names = (ExerciseSeed.all + ExerciseSeedExtra.all).map { it.name }.toSet()
        DailyChallenge.POOL.forEach { assertTrue(it.exercise, it.exercise in names) }
    }

    @Test fun streaksAndBadges() {
        val today = 1000L
        assertEquals(3, DailyChallenge.streak(setOf(998, 999, 1000), today))
        assertEquals(2, DailyChallenge.streak(setOf(998, 999), today)) // today not done yet: streak still alive
        assertEquals(0, DailyChallenge.streak(setOf(990), today))
        assertEquals(4, DailyChallenge.bestStreak(setOf(1, 2, 3, 4, 10, 11)))
        assertEquals("One week strong", DailyChallenge.badges(7).last().name)
        assertNotNull(DailyChallenge.nextBadge(7))
    }
}
