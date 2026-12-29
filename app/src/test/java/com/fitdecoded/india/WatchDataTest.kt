package com.fitdecoded.india

import com.fitdecoded.india.health.MetricCheck
import com.fitdecoded.india.health.MetricCheck.State
import com.fitdecoded.india.health.SleepSpan
import com.fitdecoded.india.health.WatchData
import com.fitdecoded.india.health.WatchMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchDataTest {
    private val zepp = "com.huami.watch.hmwatchmanager"
    private fun min(m: Int) = m * 60_000L

    @Test fun sameNightFromTwoAppsIsCountedOnce() =
        assertEquals(480.0, WatchData.sleepMinutes(listOf(SleepSpan(0, min(470)), SleepSpan(min(10), min(480)))), 0.001)

    @Test fun nightAndNapAddUp() =
        assertEquals(450.0, WatchData.sleepMinutes(listOf(SleepSpan(min(900), min(930)), SleepSpan(0, min(420)))), 0.001)

    @Test fun awakeTimeIsNotSleep() {
        assertEquals(440.0, WatchData.sleepMinutes(listOf(SleepSpan(0, min(480), listOf(min(200) to min(230), 0L to min(10))))), 0.001)
        assertEquals(0.0, WatchData.sleepMinutes(listOf(SleepSpan(0, min(30), listOf(0L to min(30))))), 0.001)
        assertEquals(0.0, WatchData.sleepMinutes(emptyList()), 0.001)
    }

    @Test fun everyEmptyBoxSaysWhy() {
        State.entries.forEach { assertTrue(WatchData.emptyNote(MetricCheck(it))!!.isNotBlank()) }
        assertNull(WatchData.emptyNote(null))
    }

    @Test fun missingListsOnlyTypesNobodyShares() {
        val checks = mapOf(
            WatchMetric.STEPS to MetricCheck(State.FOUND, setOf("android")), WatchMetric.HRV to MetricCheck(State.EMPTY),
            WatchMetric.SLEEP to MetricCheck(State.NOT_ALLOWED), WatchMetric.HEART_RATE to MetricCheck(State.EMPTY),
        )
        assertEquals("heart rate and HRV", WatchData.joinWords(WatchData.missing(checks).map { it.label }))
    }

    @Test fun phoneStepsAreNotTakenForAWatch() {
        val phone = MetricCheck(State.FOUND, setOf("android", "com.android.healthconnect.phone.jd5bdd37e"))
        assertTrue(WatchData.onlyPhone(listOf(phone, MetricCheck(State.EMPTY))))
        assertFalse(WatchData.onlyPhone(listOf(phone, MetricCheck(State.FOUND, setOf(zepp)))))
        assertFalse(WatchData.onlyPhone(listOf(MetricCheck(State.EMPTY))))
    }

    @Test fun anyWatchAppCountsEvenWithoutAKnownName() {
        val checks = listOf(MetricCheck(State.FOUND, setOf("com.some.newwatch", "android")), MetricCheck(State.FOUND, setOf(zepp)))
        assertEquals("Zepp, another app and this phone", WatchData.sourceNames(checks))
        assertFalse(WatchData.onlyPhone(listOf(MetricCheck(State.FOUND, setOf("com.some.newwatch")))))
    }
}
