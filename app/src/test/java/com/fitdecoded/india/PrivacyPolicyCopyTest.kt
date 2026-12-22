package com.fitdecoded.india

import com.fitdecoded.india.data.prefs.Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app shows assets/privacy_policy.md, the Play listing links to the hosted copy built from docs/PRIVACY_POLICY.md.
 * QA 2026-12-22: the issue-report section was added to the docs copy only, so users agreed to an older policy.
 */
class PrivacyPolicyCopyTest {
    private fun root(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "docs/PRIVACY_POLICY.md").exists() }

    @Test
    fun appCopyMatchesDocs() {
        val r = root()
        assertEquals(
            "Run tools/privacy/build_privacy_html.py: the app's privacy policy differs from docs/PRIVACY_POLICY.md",
            File(r, "docs/PRIVACY_POLICY.md").readText(),
            File(r, "app/src/main/assets/privacy_policy.md").readText(),
        )
    }

    @Test
    fun policyVersionMatchesEffectiveDate() {
        val text = File(root(), "docs/PRIVACY_POLICY.md").readText()
        val shown = Regex("""\*\*Effective date:\*\* (\d{1,2} \w+ \d{4})""").find(text)?.groupValues?.get(1)
        assertTrue("No effective date in the policy", shown != null)
        val date = LocalDate.parse(shown, DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))
        assertEquals("Bump Policy.VERSION when the policy changes, so users agree again", date.toString(), Policy.VERSION)
    }
}
