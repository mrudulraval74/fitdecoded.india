package com.fitdecoded.india

import com.fitdecoded.india.notify.TrialReminder
import com.fitdecoded.india.owner.OwnerSync.AiAllowance
import com.fitdecoded.india.ui.screens.pro.TrialRecap
import com.fitdecoded.india.ui.screens.pro.aiUseNote
import com.fitdecoded.india.ui.screens.pro.allowanceAmounts
import com.fitdecoded.india.ui.screens.pro.allowanceNote
import com.fitdecoded.india.ui.screens.pro.allowancePerk
import com.fitdecoded.india.ui.screens.pro.creditNote
import com.fitdecoded.india.ui.screens.pro.planName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAllowanceTest {
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun readsTheServersAllowance() {
        val a = AiAllowance.from(obj("""{"tier":"paid","period":"month","limit_inr":40,"left_inr":12.5,"resets_at":"2027-01-01T00:00:00+05:30","cheap_mode":false}"""))!!
        assertEquals("paid", a.tier)
        assertEquals(40.0, a.limitInr, 0.0)
        assertEquals(0.3125f, a.fractionLeft, 0.0001f)
        assertEquals("₹12.50 AI left this month", a.label)
        assertEquals(java.time.Instant.parse("2026-12-31T18:30:00Z").toEpochMilli(), a.resetsAt)
        assertFalse(a.cheapMode)
    }

    @Test fun labelsPerPeriod() {
        assertEquals("₹8 AI left this week", AiAllowance("weekly", "week", 10.0, 8.0, null, false).label)
        assertEquals("₹3 AI left in your trial", AiAllowance("trial", "trial", 3.0, 3.0, null, false).label)
    }

    @Test fun missingOrBrokenAllowanceIsIgnored() {
        assertNull(AiAllowance.from(null))
        assertNull(AiAllowance.from(obj("""{"period":"month"}""")))
        assertNull(AiAllowance.from(obj("""{"tier":"free","limit_inr":"x","left_inr":1}""")))
        assertEquals(0f, AiAllowance("free", "month", 0.0, 0.0, null, false).fractionLeft)
        assertEquals(1f, AiAllowance("free", "month", 5.0, 9.0, null, false).fractionLeft)
    }

    @Test fun notesSayWhatHappensWhenItRunsOut() {
        assertTrue(allowanceNote(AiAllowance("paid", "month", 40.0, 0.0, null, true)).contains("lighter model"))
        assertTrue(allowanceNote(AiAllowance("trial", "trial", 3.0, 0.0, null, false)).contains("Pick a plan"))
        assertTrue(allowanceNote(AiAllowance("free", "month", 5.0, 0.0, null, false)).contains("AI comes back"))
        assertTrue(allowanceNote(AiAllowance("weekly", "week", 10.0, 6.0, null, false)).contains("keeps working"))
    }

    @Test fun perkFollowsTheConsole() {
        assertEquals(40.0, allowanceAmounts(obj("{}")).getValue("paid"), 0.0)
        val cfg = obj("""{"ai.allowance_inr":{"paid":50,"weekly":12.5,"free":-1}}""")
        assertEquals(5.0, allowanceAmounts(cfg).getValue("free"), 0.0) // negative values fall back to the default
        assertTrue(allowancePerk(cfg).startsWith("AI is included: ₹50 of AI each month on every plan (₹12.50 a week on Weekly)."))
    }

    @Test fun trialReminderADayBeforeTheEnd() {
        val day = 24 * 60 * 60 * 1000L
        val now = 1_000_000_000_000L
        assertEquals(now + 2 * day, TrialReminder.fireAt(now + 3 * day, now))
        assertNull(TrialReminder.fireAt(now + day / 2, now)) // less than a day left: too late to remind
    }

    @Test fun trialRecapLine() {
        assertEquals("You logged 9 meals and asked the coach 1 question", TrialRecap(9, 1).line)
        assertEquals("You logged 1 meal and asked the coach 0 questions", TrialRecap(1, 0).line)
        val w = TrialRecap.window(10L * 24 * 60 * 60 * 1000)
        assertEquals(7L * 24 * 60 * 60 * 1000, w.first)
    }

    @Test fun proOrTrialCreditIsNotShownOnceProHasEnded() {
        fun a(tier: String) = AiAllowance(tier, "month", 40.0, 34.1, null, false)
        listOf("paid", "weekly", "trial").forEach { assertNull(it, a(it).forPro(false)); assertEquals(a(it), a(it).forPro(true)) }
        assertEquals(a("free"), a("free").forPro(false))
    }

    @Test fun usedIsTheLimitMinusWhatsLeft() {
        assertEquals(27.5, AiAllowance("paid", "month", 40.0, 12.5, null, false).usedInr, 0.001)
        assertEquals(0.0, AiAllowance("free", "month", 5.0, 9.0, null, false).usedInr, 0.0)
    }

    @Test fun everyPlanHasANameAndOnlyFreeExplainsWhatItCanUse() {
        fun a(tier: String) = AiAllowance(tier, "month", 5.0, 5.0, null, false)
        assertEquals(listOf("Free", "Free trial", "Pro (weekly)", "Pro"), listOf("free", "trial", "weekly", "paid").map { planName(a(it)) })
        assertTrue(aiUseNote(a("free")) != null)
        assertNull(aiUseNote(a("trial")))
    }

    @Test fun thePopUpsShortLineSaysWhatHappensNext() {
        assertEquals("Refills every week", creditNote(AiAllowance("weekly", "week", 10.0, 6.0, null, false)))
        assertEquals("For your whole trial", creditNote(AiAllowance("trial", "trial", 3.0, 1.0, null, false)))
        assertEquals("Used up. Pick a plan", creditNote(AiAllowance("trial", "trial", 3.0, 0.0, null, false)))
        assertEquals("Used up. Back next month", creditNote(AiAllowance("free", "month", 5.0, 0.0, null, false)))
        assertEquals("On a lighter model", creditNote(AiAllowance("paid", "month", 40.0, 0.0, null, true)))
    }
}
