package com.fitdecoded.india.domain

import java.security.SecureRandom

/** What a new account password must have. Signing in is not checked, so passwords made before these rules still work. */
object PasswordRules {
    const val MIN = 8
    /** The server's hashing reads only the first 72 bytes. */
    const val MAX_BYTES = 72

    data class Rule(val label: String, val ok: Boolean)
    enum class Strength(val label: String) { WEAK("Weak"), GOOD("Good"), STRONG("Strong") }

    fun check(password: String, email: String): List<Rule> = listOf(
        Rule("At least $MIN characters", password.length >= MIN),
        Rule("A capital and a small letter", password.any { it.isUpperCase() } && password.any { it.isLowerCase() }),
        Rule("A number or symbol", password.any { !it.isLetter() && !it.isWhitespace() }),
        Rule("Not a common word, pattern or your email", password.isNotEmpty() && !isEasyToGuess(password, email)),
    )

    /** What to tell the user, or null when the password can be used. */
    fun problem(password: String, email: String): String? = when {
        password.toByteArray().size > MAX_BYTES -> "This password is too long. Use up to $MAX_BYTES characters."
        else -> check(password, email).firstOrNull { !it.ok }?.let {
            if (it.label.startsWith("Not")) "This password is easy to guess. Avoid common words, patterns like 1234 and your email." else "Your password needs: ${it.label.replaceFirstChar(Char::lowercase)}"
        }
    }

    fun strength(password: String, email: String): Strength = when {
        problem(password, email) != null -> Strength.WEAK
        password.length >= 16 || (password.length >= 12 && password.any { it.isDigit() } && password.any { !it.isLetterOrDigit() }) -> Strength.STRONG
        else -> Strength.GOOD
    }

    /** A random password that is easy to copy by hand: three groups of four, without look-alikes such as 0 and O. */
    fun suggest(random: SecureRandom = SecureRandom()): String {
        while (true) {
            val p = (1..3).joinToString("-") { (1..4).map { LETTERS[random.nextInt(LETTERS.length)] }.joinToString("") }
            if (p.any { it.isDigit() } && problem(p, "") == null) return p
        }
    }

    internal fun isEasyToGuess(password: String, email: String): Boolean {
        val lower = password.lowercase()
        // "P@ssw0rd2026!" is still "password": numbers and symbols around a word, or swapped into it, are guessed first.
        val core = lower.dropWhile { !it.isLetter() }.dropLastWhile { !it.isLetter() }.map { SWAPS[it] ?: it }.filter { it.isLetter() }.joinToString("")
        if (core in COMMON) return true
        val name = email.substringBefore('@').lowercase().filter { it.isLetter() }
        if (name.length >= 4 && core.contains(name)) return true
        if (lower.toSet().size < 6) return true
        // More than half of it runs in order (abcd, 4321), along the keyboard (qwer) or repeats (aaaa).
        val steps = lower.zipWithNext().count { (a, b) -> (a.isLetterOrDigit() && b.isLetterOrDigit() && b - a in -1..1) || KEYBOARD.any { row -> row.contains("$a$b") || row.contains("$b$a") } }
        return steps * 2 > lower.length - 1
    }

    private const val LETTERS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val SWAPS = mapOf('@' to 'a', '4' to 'a', '0' to 'o', '1' to 'i', '!' to 'i', '3' to 'e', '$' to 's', '5' to 's', '7' to 't')
    private val KEYBOARD = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val COMMON = setOf(
        "password", "passwords", "mypassword", "passcode", "newpassword", "pass", "passwd", "admin", "administrator", "welcome", "letmein", "login", "user",
        "test", "testing", "demo", "guest", "secret", "changeme", "default", "master", "hello", "helloworld", "iloveyou", "loveyou", "love", "lovely",
        "sunshine", "princess", "monkey", "dragon", "football", "cricket", "baseball", "superman", "batman", "spiderman", "ironman", "pokemon", "shadow",
        "michael", "computer", "internet", "samsung", "iphone", "android", "google", "facebook", "instagram", "whatsapp", "youtube", "gmail",
        "india", "bharat", "hindustan", "mumbai", "delhi", "gujarat", "ahmedabad", "bangalore", "krishna", "jaishreeram", "jaishriram", "jaishreekrishna",
        "sairam", "omsairam", "ganesh", "ganpati", "mahadev", "harharmahadev", "waheguru", "allah", "bismillah", "jesus", "sachin", "virat", "dhoni", "kohli",
        "fitness", "fitdecoded", "fitdecodedindia", "workout", "gym", "health", "healthy", "strong", "summer", "winter", "january", "december",
        "qwerty", "qwertyuiop", "asdfgh", "asdfghjkl", "zxcvbnm", "abc", "abcd", "abcdef",
    )
}
