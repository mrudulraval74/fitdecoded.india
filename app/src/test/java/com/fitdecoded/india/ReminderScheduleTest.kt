package com.fitdecoded.india

import com.fitdecoded.india.notify.Reminders
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ReminderScheduleTest {
    private val at1610 = LocalDateTime.of(2026, 12, 23, 16, 10, 30)

    @Test fun dailyLaterToday() = assertEquals(109L, Reminders.firstDelayMinutes(at1610, 18, 0, 24))   // 18:00 today
    @Test fun dailyAlreadyPassedGoesToTomorrow() = assertEquals(20 * 60 + 49L, Reminders.firstDelayMinutes(at1610, 13, 0, 24))
    @Test fun waterPicksNextTwoHourSlot() = assertEquals(49L, Reminders.firstDelayMinutes(at1610, 9, 0, 2))   // 17:00
    @Test fun weeklyStillNextMorning() = assertEquals(15 * 60 + 49L, Reminders.firstDelayMinutes(at1610, 8, 0, 24 * 7))
    @Test fun exactlyNowGoesToNextSlot() = assertEquals(24 * 60L, Reminders.firstDelayMinutes(LocalDateTime.of(2026, 12, 23, 18, 0), 18, 0, 24))
}
