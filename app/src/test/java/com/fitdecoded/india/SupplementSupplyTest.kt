package com.fitdecoded.india

import com.fitdecoded.india.data.db.SupplementStock
import com.fitdecoded.india.domain.SupplementSupply
import com.fitdecoded.india.domain.SupplementSupply.Level
import com.fitdecoded.india.util.exact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupplementSupplyTest {
    @Test fun unknownStockIsNotZero() {
        assertNull(SupplementStock(1, 0.0, 0.0, packs = 0).left)
        assertEquals(80.0, SupplementStock(1, 83.0, 3.0, packs = 1).left!!, 0.0)
    }

    @Test fun warnsAtTheReorderLevelAndWhenFinished() {
        assertEquals(Level.OK, SupplementSupply.level(8.0, 7.0))
        assertEquals(Level.LOW, SupplementSupply.level(7.0, 7.0))
        assertEquals(Level.OUT, SupplementSupply.level(0.0, 7.0))
        assertEquals(Level.OUT, SupplementSupply.level(-2.0, 0.0))
        // Ten doses of 0.1 from 1.0 leave a rounding speck, which is still finished.
        assertEquals(Level.OUT, SupplementSupply.level((1..10).fold(1.0) { a, _ -> a - 0.1 }, 0.0))
    }

    @Test fun daysFollowTheReminders() {
        assertEquals(83, SupplementSupply.daysLeft(249.0, 3.0, 7))
        assertEquals(41, SupplementSupply.daysLeft(249.0, 3.0, 14))
        assertEquals(28, SupplementSupply.daysLeft(12.0, 1.0, 3))
        assertNull(SupplementSupply.daysLeft(249.0, 3.0, 0))
        assertEquals(0, SupplementSupply.daysLeft(-1.0, 3.0, 7))
    }

    @Test fun suggestsAWeekButNotMostOfASmallPack() {
        assertEquals(21.0, SupplementSupply.suggestedReorder(3.0, 249.0), 0.0)
        assertEquals(7.0, SupplementSupply.suggestedReorder(1.0, null), 0.0)
        assertEquals(2.5, SupplementSupply.suggestedReorder(1.0, 5.0), 0.0)
    }

    @Test fun summaryText() {
        assertEquals("82 scoop left · 82 doses", SupplementSupply.summary(82.0, 1.0, "scoop", 0, Double::exact))
        assertEquals("82 scoop left · about 82 days", SupplementSupply.summary(82.0, 1.0, "scoop", 7, Double::exact))
        assertEquals("Finished", SupplementSupply.summary(0.0, 1.0, "scoop", 7, Double::exact))
    }
}
