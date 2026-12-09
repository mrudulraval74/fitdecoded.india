package com.fitdecoded.india

import com.fitdecoded.india.domain.ReportPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReportPeriodTest {
    private val today = LocalDate.of(2026, 12, 9).toEpochDay()  // a Wednesday
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day).toEpochDay()

    @Test fun dailySteppingBack() {
        assertEquals(today to today, ReportPeriod.range(ReportPeriod.DAY, today))
        assertEquals(d(2026, 12, 7) to d(2026, 12, 7), ReportPeriod.range(ReportPeriod.DAY, today, -2))
    }

    @Test fun weeklyStartsMondayAndNeverPassesToday() {
        assertEquals(d(2026, 12, 7) to today, ReportPeriod.range(ReportPeriod.WEEK, today))
        assertEquals(d(2026, 11, 30) to d(2026, 12, 6), ReportPeriod.range(ReportPeriod.WEEK, today, -1))
    }

    @Test fun monthlyAndYearlyUseCalendarBoundaries() {
        assertEquals(d(2026, 12, 1) to today, ReportPeriod.range(ReportPeriod.MONTH, today))
        assertEquals(d(2026, 2, 1) to d(2026, 2, 28), ReportPeriod.range(ReportPeriod.MONTH, today, -10))
        assertEquals(d(2025, 1, 1) to d(2025, 12, 31), ReportPeriod.range(ReportPeriod.YEAR, today, -1))
    }

    @Test fun allTimeStartsAtEarliestData() {
        assertEquals(d(2026, 3, 15) to today, ReportPeriod.range(ReportPeriod.ALL, today, earliest = d(2026, 3, 15)))
        assertEquals(today to today, ReportPeriod.range(ReportPeriod.ALL, today))
    }
}
