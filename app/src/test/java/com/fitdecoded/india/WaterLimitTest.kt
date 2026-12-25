package com.fitdecoded.india

import com.fitdecoded.india.domain.WaterLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaterLimitTest {
    @Test fun `water fits up to exactly the daily limit`() {
        assertNull(WaterLimit.refusal(0, 750, null))
        assertNull(WaterLimit.refusal(7250, 750, null))
        assertEquals("Daily water limit is 8,000 ml. You can add 500 ml more today.", WaterLimit.refusal(7500, 750, null))
        assertEquals("Daily water limit of 8,000 ml reached", WaterLimit.refusal(8000, 1, null))
    }

    @Test fun `a day already far over the limit takes no more`() {
        assertEquals(0, WaterLimit.roomMl(57_600))
        assertEquals("Daily water limit of 8,000 ml reached", WaterLimit.refusal(57_600, 150, null))
    }

    @Test fun `the message uses the user's own unit`() {
        assertEquals("Daily water limit of 271 fl oz reached", WaterLimit.refusal(8000, 237, "imperial"))
    }
}
