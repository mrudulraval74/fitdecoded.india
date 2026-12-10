package com.fitdecoded.india.domain

import java.time.LocalDate

/** Date ranges for the Reports filter: daily, weekly (Monday start), monthly, yearly or all time, stepped back by [offset]. */
object ReportPeriod {
    const val DAY = "day"; const val WEEK = "week"; const val MONTH = "month"; const val YEAR = "year"; const val ALL = "all"
    val PERIODS = listOf(DAY, WEEK, MONTH, YEAR, ALL)
    val LABELS = mapOf(DAY to "Daily", WEEK to "Weekly", MONTH to "Monthly", YEAR to "Yearly", ALL to "All time")

    /**
     * Inclusive (from, to) epoch days. [offset] is 0 for the current period and negative for earlier ones.
     * The current period ends today, never in the future. [earliest] is the first day with any data, used by ALL.
     */
    fun range(period: String, today: Long, offset: Int = 0, earliest: Long? = null): Pair<Long, Long> {
        val d = LocalDate.ofEpochDay(today)
        val (from, to) = when (period) {
            DAY -> (today + offset).let { it to it }
            WEEK -> (today - Math.floorMod(today + 3, 7) + 7L * offset).let { it to it + 6 }
            MONTH -> d.withDayOfMonth(1).plusMonths(offset.toLong()).let { it.toEpochDay() to it.plusMonths(1).toEpochDay() - 1 }
            YEAR -> d.withDayOfYear(1).plusYears(offset.toLong()).let { it.toEpochDay() to it.plusYears(1).toEpochDay() - 1 }
            else -> minOf(earliest ?: today, today) to today
        }
        return from to minOf(to, today)
    }
}
