package com.fitdecoded.india.domain

/**
 * AI answers often come back with Markdown marks (**bold**, * bullets, # headings) even when asked for plain text.
 * This turns them into text a person can read, and says which parts to show in bold.
 */
object AiText {
    class Styled(val text: String, val bold: List<IntRange>)

    private val bullet = Regex("""^(\s*)[*\-+]\s+""")
    private val heading = Regex("""^\s*#{1,6}\s+(.*?)\s*#*\s*$""")
    private val rule = Regex("""^\s*([*_-])(\s*\1){2,}\s*$""")
    private val mark = Regex("""\*\*(\S(?:.*?\S)?)\*\*|__(\S(?:.*?\S)?)__|(?<![\w*])\*(\S(?:[^*]*?\S)?)\*(?![\w*])|`([^`]+)`""")

    fun parse(raw: String): Styled {
        val out = StringBuilder()
        val bold = mutableListOf<IntRange>()
        raw.trim().lines().filterNot { rule.matches(it) }.forEachIndexed { i, line ->
            if (i > 0) out.append('\n')
            val title = heading.find(line)?.groupValues?.get(1)
            val start = out.length
            inline(title ?: line.replace(bullet, "$1• "), out, if (title == null) bold else mutableListOf())
            if (title != null && out.length > start) bold += start until out.length
        }
        return Styled(out.toString(), bold)
    }

    fun plain(raw: String): String = parse(raw).text

    private fun inline(line: String, out: StringBuilder, bold: MutableList<IntRange>) {
        var from = 0
        for (m in mark.findAll(line)) {
            out.append(line, from, m.range.first)
            val strong = m.groupValues[1].ifEmpty { m.groupValues[2] }
            val start = out.length
            out.append(strong.ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } })
            if (strong.isNotEmpty()) bold += start until out.length
            from = m.range.last + 1
        }
        out.append(line, from, line.length)
    }
}
