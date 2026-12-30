package com.fitdecoded.india

import com.fitdecoded.india.domain.TreadmillMath
import org.junit.Assert.*
import org.junit.Test

class TreadmillMathTest {
    @Test fun `half an hour at 5 km an hour`() {
        val r = TreadmillMath.estimate(5.0, 30, weightKg = 70.0, heightCm = 170.0)!!
        assertEquals(2.5, r.distanceKm, 0.001)
        assertEquals(88, r.activeKcal) // 0.1 x 83.3 m/min x 70 kg / 200 x 30 min
        assertTrue("steps ${r.steps}", r.steps!! in 3200..3700)
    }

    @Test fun `incline and speed burn more, but incline adds no distance`() {
        val flat = TreadmillMath.estimate(5.0, 30, 0.0, 70.0, 170.0)!!
        val hill = TreadmillMath.estimate(5.0, 30, 6.0, 70.0, 170.0)!!
        val run = TreadmillMath.estimate(10.0, 30, 0.0, 70.0, 170.0)!!
        assertTrue(hill.activeKcal!! > flat.activeKcal!!)
        assertEquals(flat.distanceKm, hill.distanceKm, 0.0)
        assertEquals(350, run.activeKcal)
        assertTrue("steps ${run.steps}", run.steps!! in 4500..5100)
    }

    @Test fun `walking pace gives a natural number of steps a minute`() {
        listOf(3.0 to 80..105, 5.0 to 105..125, 6.5 to 120..145).forEach { (v, range) ->
            assertTrue("$v", TreadmillMath.estimate(v, 1, heightCm = 170.0)!!.steps!! in range)
        }
    }

    @Test fun `only what can be known is filled in`() {
        val r = TreadmillMath.estimate(5.0, 60)!!
        assertEquals(5.0, r.distanceKm, 0.001); assertNull(r.steps); assertNull(r.activeKcal)
        assertNull(TreadmillMath.estimate(0.0, 30)); assertNull(TreadmillMath.estimate(60.0, 30))
        assertNull(TreadmillMath.estimate(5.0, 0)); assertNull(TreadmillMath.estimate(5.0, 30, 90.0))
    }
}
