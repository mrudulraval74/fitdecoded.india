package com.fitdecoded.india.ui.i18n

/**
 * Hand-written Hindi and Gujarati for the most-seen lines that contain numbers. The on-device translator reads
 * "1,621 kcal left today" as "left" in the sense of gave up, so these never go through it.
 */
internal object Phrases {
    private const val N = """([\d,.]+)"""
    private class Phrase(pattern: String, val hi: String, val gu: String) { val regex = Regex("^$pattern$") }

    private val all = listOf(
        Phrase("$N kcal left today", "आज $1 kcal बाकी", "આજે $1 kcal બાકી"),
        Phrase("$N kcal over your target today", "आज लक्ष्य से $1 kcal ज़्यादा", "આજે લક્ષ્યથી $1 kcal વધારે"),
        Phrase("$N kcal left", "$1 kcal बाकी", "$1 kcal બાકી"),
        Phrase("$N kcal over", "$1 kcal ज़्यादा", "$1 kcal વધારે"),
        Phrase("$N kcal eaten", "$1 kcal खाया", "$1 kcal ખાધું"),
        Phrase("of $N today", "आज के $1 में से", "આજના $1 માંથી"),
        Phrase("$N of $N eaten", "$2 में से $1 खाया", "$2 માંથી $1 ખાધું"),
        Phrase("$N of $N kcal", "$2 में से $1 kcal", "$2 માંથી $1 kcal"),
        Phrase("$N ml of $N ml", "$2 ml में से $1 ml", "$2 ml માંથી $1 ml"),
        Phrase("$N ml more to go today", "आज $1 ml और पीना है", "આજે $1 ml વધુ પીવાનું છે"),
        Phrase("$N of $N done", "$2 में से $1 पूरे", "$2 માંથી $1 પૂરાં"),
        Phrase("$N kg to lose", "$1 kg घटाना है", "$1 kg ઘટાડવાનું છે"),
        Phrase("$N kg to gain", "$1 kg बढ़ाना है", "$1 kg વધારવાનું છે"),
    )

    fun find(language: String, text: String): String? {
        if (language != "hi" && language != "gu") return null
        if (text.none { it.isDigit() }) return null
        val p = all.firstOrNull { it.regex.matches(text) } ?: return null
        return p.regex.replace(text, if (language == "hi") p.hi else p.gu)
    }

    private const val MARK = '\u2060'

    /** Marks a person's name (or anything they typed) so it is shown as it is, never translated. */
    fun keep(name: String): String = "$MARK$name$MARK"

    fun hasKept(text: String) = MARK in text

    /** Translates only the parts of [text] outside [keep], leaving the joining punctuation in place. */
    fun aroundKept(text: String, translate: (String) -> String): String = text.split(MARK).mapIndexed { i, part ->
        if (i % 2 == 1) return@mapIndexed part
        val core = part.trim { !it.isLetterOrDigit() }
        if (core.isEmpty()) part else part.replace(core, translate(core))
    }.joinToString("")
}
