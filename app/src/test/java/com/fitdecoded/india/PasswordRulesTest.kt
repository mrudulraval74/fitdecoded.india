package com.fitdecoded.india

import com.fitdecoded.india.domain.PasswordRules
import com.fitdecoded.india.domain.PasswordRules.Strength
import org.junit.Assert.*
import org.junit.Test

class PasswordRulesTest {
    private val mail = "ravi.sharma88@example.com"

    @Test fun `easy passwords are refused`() {
        listOf("", "password", "12345678", "Short1!", "India@123", "Abcd1234", "alllowercase1", "NOSMALL12345", "NoNumbersHere",
            "Password@123", "P@ssw0rd2026!", "Welcome@2026", "India@12345", "JaiShreeRam@108", "Cricket#2026", "Admin@123456",
            "Abcdefgh1234", "Qwertyuiop1!", "Aaaaaaaaaa1!", "RaviSharma@88", "FitDecoded@2026").forEach {
            assertNotNull(it, PasswordRules.problem(it, mail)); assertEquals(it, Strength.WEAK, PasswordRules.strength(it, mail))
        }
    }

    @Test fun `good passwords are accepted`() {
        listOf("Mango7Rv", "Mango7River", "Blue-Kettle-42", "tR8vLq2mXz", "Three small birds 9").forEach { assertNull(it, PasswordRules.problem(it, mail)) }
        assertEquals(Strength.GOOD, PasswordRules.strength("Mango7River", mail))
        assertEquals(Strength.STRONG, PasswordRules.strength("Blue-Kettle-42", mail))
    }

    @Test fun `longer than the server reads is refused`() = assertNotNull(PasswordRules.problem("Mango7River-".repeat(7), mail))

    @Test fun `suggestions are strong and never the same`() {
        val all = List(300) { PasswordRules.suggest() }
        assertEquals(300, all.toSet().size)
        all.forEach { assertEquals(it, 14, it.length); assertEquals(it, Strength.STRONG, PasswordRules.strength(it, mail)) }
    }
}
