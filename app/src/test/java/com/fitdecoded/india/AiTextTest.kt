package com.fitdecoded.india

import com.fitdecoded.india.domain.AiText
import org.junit.Assert.assertEquals
import org.junit.Test

class AiTextTest {
    @Test fun `marks from a real coach answer are not shown`() {
        val s = AiText.parse("Log your meals.\n\n**Today's Guidance:**\n*   **Readiness:** low (25/100).\n\n*Disclaimer: I am an AI, not a doctor.*")
        assertEquals("Log your meals.\n\nToday's Guidance:\n• Readiness: low (25/100).\n\nDisclaimer: I am an AI, not a doctor.", s.text)
        assertEquals(listOf("Today's Guidance:", "Readiness:"), s.bold.map { s.text.substring(it) })
    }

    @Test fun `headings turn bold and lines of dashes go`() {
        val s = AiText.parse("## Warm-up\n---\n- 5 min walk\n1. Squat")
        assertEquals("Warm-up\n• 5 min walk\n1. Squat", s.text)
        assertEquals("Warm-up", s.text.substring(s.bold.single()))
    }

    @Test fun `sums, ranges and plain text stay as they are`() {
        listOf("60 kg * 5 reps * 3 sets", "8-12 reps", "2*3*4 = 24", "• already a bullet", "snake_case_name", "-5 kg").forEach { assertEquals(it, AiText.plain(it)) }
    }
}
