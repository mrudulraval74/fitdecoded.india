package com.fitdecoded.india

import com.fitdecoded.india.ai.CoachEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachRoutingTest {
    @Test fun `progress questions are not taken for personal records`() {
        listOf("Summarise my fitness progress.", "Am I progressing in weight?", "How was April?").forEach { assertFalse(it, CoachEngine.asksForRecords(it)) }
    }

    @Test fun `record questions still are`() {
        listOf("What are my personal records / bench PR?", "my PRs", "best deadlift").forEach { assertTrue(it, CoachEngine.asksForRecords(it)) }
    }

    @Test fun `water questions are answered from today's log`() {
        assertTrue(CoachEngine.asksForWater("How much water did I drink today"))
        assertTrue(CoachEngine.asksForWater("Am I hydrated?"))
        assertFalse(CoachEngine.asksForWater("Suggest a watermelon recipe"))
    }
}
