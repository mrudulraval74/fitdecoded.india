package com.fitdecoded.india

import com.fitdecoded.india.ui.screens.home.greeting
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test fun greetingFollowsTimeOfDay() {
        assertEquals("Good evening", greeting(4))
        assertEquals("Good morning", greeting(5))
        assertEquals("Good morning", greeting(11))
        assertEquals("Good afternoon", greeting(12))
        assertEquals("Good afternoon", greeting(16))
        assertEquals("Good evening", greeting(17))
        assertEquals("Good evening", greeting(23))
        assertEquals("Good evening", greeting(0))
    }
}
