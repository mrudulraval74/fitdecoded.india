package com.fitdecoded.india

import com.fitdecoded.india.ui.components.GymQuotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GymQuotesTest {
    @Test fun quotesAreUniqueAndPlenty() {
        val all = GymQuotes.ALL
        assertEquals("duplicate quotes", all.size, all.map { it.lowercase().trim() }.toSet().size)
        assertTrue("only ${all.size}", all.size >= 150)
        all.forEach { assertTrue(it, it.length in 10..120) }
    }

    @Test fun deckShowsEveryQuoteOnceBeforeAnyRepeat() {
        val deck = GymQuotes.newDeck(GymQuotes.ALL.size, null, Random(7))
        assertEquals(GymQuotes.ALL.indices.toSet(), deck.toSet())
        assertEquals(GymQuotes.ALL.size, deck.size)
    }

    @Test fun newDeckNeverStartsWithTheLastQuote() {
        repeat(200) { seed ->
            val last = seed % 10
            assertNotEquals(last, GymQuotes.newDeck(10, last, Random(seed)).first())
        }
    }
}
