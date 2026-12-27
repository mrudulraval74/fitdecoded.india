package com.fitdecoded.india

import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.TodayLayout
import com.fitdecoded.india.domain.TodayLayout.Card
import com.fitdecoded.india.domain.TodayLayout.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arrange my Today page (FIT-185): standard order by goal, saving, reading old and newer lines, moving and hiding. */
class TodayLayoutTest {

    private fun ids(e: List<Entry>) = e.map { it.card.id }

    @Test fun emptyIsTheStandardOrderForTheGoal() {
        assertEquals(TodayLayout.standard(Goal.FAT_LOSS), TodayLayout.parse("", Goal.FAT_LOSS))
        assertEquals(TodayLayout.standard(Goal.MUSCLE_GAIN), TodayLayout.parse(null, Goal.MUSCLE_GAIN))
    }

    @Test fun muscleGoalsPutProteinUnderTheMainCard() {
        listOf(Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN, Goal.RECOMPOSITION, Goal.STRENGTH).forEach {
            assertEquals(listOf("main", "nutrients", "water_steps"), ids(TodayLayout.standard(it)).take(3))
        }
        listOf(Goal.FAT_LOSS, Goal.GENERAL_FITNESS, Goal.MAINTENANCE, null).forEach {
            assertEquals(listOf("main", "water_steps", "nutrients"), ids(TodayLayout.standard(it)).take(3))
        }
    }

    @Test fun standardShowsEveryCardOnce() {
        val s = TodayLayout.standard(Goal.FAT_LOSS)
        assertEquals(Card.entries.toSet(), s.map { it.card }.toSet())
        assertEquals(Card.entries.size, s.size)
        assertTrue(s.all { it.shown })
    }

    @Test fun savedLineRoundTrips() {
        val e = TodayLayout.setShown(TodayLayout.move(TodayLayout.standard(Goal.FAT_LOSS), 4, 0), Card.REWARDS, false)
        val raw = TodayLayout.encode(e, Goal.FAT_LOSS)
        assertTrue(raw.startsWith("shortcuts,main"))
        assertTrue(raw.contains("-rewards"))
        assertEquals(e, TodayLayout.parse(raw, Goal.FAT_LOSS))
    }

    @Test fun standardOrderIsSavedAsEmptySoItFollowsAGoalChange() {
        assertEquals("", TodayLayout.encode(TodayLayout.standard(Goal.FAT_LOSS), Goal.FAT_LOSS))
        assertEquals(TodayLayout.standard(Goal.MUSCLE_GAIN), TodayLayout.parse("", Goal.MUSCLE_GAIN))
    }

    @Test fun newCardFromALaterVersionGoesAtTheEnd() {
        // A line saved before Rewards and First week existed: they are added after the user's own order, shown.
        val e = TodayLayout.parse("shortcuts,main,-water_steps,nutrients,up_next", Goal.FAT_LOSS)
        assertEquals(listOf("shortcuts", "main", "water_steps", "nutrients", "up_next", "first_week", "rewards"), ids(e))
        assertFalse(e.first { it.card == Card.WATER_STEPS }.shown)
        assertTrue(e.first { it.card == Card.REWARDS }.shown)
    }

    @Test fun unknownAndRepeatedIdsAreSkipped() {
        val e = TodayLayout.parse("main,future_card,-main,nutrients,,  ,-coach_tips", Goal.FAT_LOSS)
        assertEquals("main", e[0].card.id)
        assertTrue(e[0].shown)
        assertEquals("nutrients", e[1].card.id)
        assertEquals(Card.entries.size, e.size)
    }

    @Test fun lineWithNothingKnownFallsBackToStandard() =
        assertEquals(TodayLayout.standard(Goal.FAT_LOSS), TodayLayout.parse("a,b,-c", Goal.FAT_LOSS))

    @Test fun allHiddenIsAllowed() {
        val all = Card.entries.fold(TodayLayout.standard(Goal.FAT_LOSS)) { acc, c -> TodayLayout.setShown(acc, c, false) }
        assertTrue(TodayLayout.parse(TodayLayout.encode(all, Goal.FAT_LOSS), Goal.FAT_LOSS).none { it.shown })
    }

    @Test fun moveUpDownAndOutOfRange() {
        val s = TodayLayout.standard(Goal.FAT_LOSS)
        assertEquals("water_steps", TodayLayout.move(s, 1, 0)[0].card.id)
        assertEquals("main", TodayLayout.move(s, 0, 1)[1].card.id)
        assertEquals("main", TodayLayout.move(s, 0, 99).last().card.id)
        assertEquals(s, TodayLayout.move(s, -1, 2))
        assertEquals(s, TodayLayout.move(s, 3, 3))
    }
}
