package com.fitdecoded.india

import com.fitdecoded.india.ui.i18n.Phrases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhrasesTest {
    @Test fun `calories left never reads as given up`() {
        assertEquals("आज 1,621 kcal बाकी", Phrases.find("hi", "1,621 kcal left today"))
        assertEquals("આજે 1,621 kcal બાકી", Phrases.find("gu", "1,621 kcal left today"))
    }

    @Test fun `two numbers change places where the language needs it`() {
        assertEquals("2,840 में से 1,218 खाया", Phrases.find("hi", "1,218 of 2,840 eaten"))
        assertEquals("2,800 ml માંથી 750 ml", Phrases.find("gu", "750 ml of 2,800 ml"))
    }

    @Test fun `other text and languages go to the translator`() {
        assertNull(Phrases.find("hi", "Weight trend"))
        assertNull(Phrases.find("mr", "1,621 kcal left"))
    }

    @Test fun `a person's name is never translated`() {
        val words = mapOf("Good evening" to "शुभ संध्या", "25 yrs · Vegetarian" to "25 वर्ष · शाकाहारी")
        assertEquals("शुभ संध्या, Test", Phrases.aroundKept("Good evening, ${Phrases.keep("Test")}") { words[it] ?: "?" })
        assertEquals("Hope · 25 वर्ष · शाकाहारी", Phrases.aroundKept("${Phrases.keep("Hope")} · 25 yrs · Vegetarian") { words[it] ?: "?" })
    }

    /** "Read in English" on a first-aid guide: every step comes back word for word, whatever the translator does. */
    @Test fun firstAidStepsCanBeReadInEnglish() {
        for (t in com.fitdecoded.india.domain.CareGuide.topics) for (s in t.steps + t.avoid + t.doctor)
            assertEquals(s, Phrases.aroundKept(Phrases.keep(s)) { "???" })
    }
}
