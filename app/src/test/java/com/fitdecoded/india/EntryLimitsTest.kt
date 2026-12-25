package com.fitdecoded.india

import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.util.exact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EntryLimitsTest {
    @Test fun `editing keeps a quarter tablet`() {
        assertEquals("0.25", 0.25.exact())
        assertEquals("61.25", 61.25.exact())
        assertEquals("10", 10.0.exact())
        assertEquals("100", 100.0.exact())
        assertEquals("0.1", (0.3 - 0.2).exact())
    }

    @Test fun `blood pressure typing mistakes are refused`() {
        assertNull(Biomarkers.problem("blood_pressure", 118.0, 76.0))
        assertNull(Biomarkers.problem("blood_pressure", 200.0, 120.0))
        assertNotNull(Biomarkers.problem("blood_pressure", 99_999.0, 1.0))
        assertNotNull(Biomarkers.problem("blood_pressure", 80.0, 120.0))
        assertNotNull(Biomarkers.problem("blood_pressure", 120.0, null))
    }

    @Test fun `every lab test accepts its typical range and refuses nonsense`() {
        Biomarkers.TYPES.filter { it.key != "blood_pressure" }.forEach { t ->
            assertNull(t.key, Biomarkers.problem(t.key, t.minNormal.coerceAtLeast(t.entry.start).coerceAtLeast(0.01), null))
            assertNull(t.key, Biomarkers.problem(t.key, t.maxNormal, null))
            assertNotNull(t.key, Biomarkers.problem(t.key, 99_999.0, null))
            assertNotNull(t.key, Biomarkers.problem(t.key, 0.0, null))
        }
    }
}
