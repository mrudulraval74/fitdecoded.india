package com.fitdecoded.india.domain

/**
 * Which cards the user shows on Today and in what order (FIT-185).
 *
 * Stored as one line on the profile, so it is part of cloud sync and every backup: card ids in order, a hidden card
 * written with a leading "-", e.g. `main,nutrients,-water_steps,shortcuts`. Empty means "the standard order for my
 * goal", which is also what a reset writes.
 *
 * Only these cards can be moved or hidden. The header, the week strip, notices, sync problems and the backup reminder
 * always show. A running workout, a running fast and a due dose also always show, even when the card they live in is
 * hidden (Today shows them on their own then), because they are time-critical.
 */
object TodayLayout {

    enum class Card(val id: String, val title: String, val sub: String) {
        MAIN("main", "Next step", "The big card, calories eaten and today's workout"),
        WATER_STEPS("water_steps", "Water and steps", "Add water with one tap, steps from your phone or watch"),
        NUTRIENTS("nutrients", "Protein, carbs, fat and fibre", "Today's amounts against your targets"),
        FIRST_WEEK("first_week", "Your first week", "Seven small steps, only for new users"),
        SHORTCUTS("shortcuts", "Your shortcuts", "The tools you pinned"),
        UP_NEXT("up_next", "Up next", "Readiness, your program and something new to try"),
        REWARDS("rewards", "Level and badges", "Your level, streak and latest badge");

        companion object {
            fun of(id: String): Card? = entries.firstOrNull { it.id == id }
        }
    }

    data class Entry(val card: Card, val shown: Boolean = true)

    /**
     * The standard order. Goals about building muscle put protein right under the main card; the rest keep calories
     * and water first. Calories eaten are always at the top, because they are inside [Card.MAIN].
     */
    fun standard(goal: Goal?): List<Entry> {
        val order = when (goal) {
            Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN, Goal.RECOMPOSITION, Goal.STRENGTH ->
                listOf(Card.MAIN, Card.NUTRIENTS, Card.WATER_STEPS, Card.FIRST_WEEK, Card.SHORTCUTS, Card.UP_NEXT, Card.REWARDS)
            else ->
                listOf(Card.MAIN, Card.WATER_STEPS, Card.NUTRIENTS, Card.FIRST_WEEK, Card.SHORTCUTS, Card.UP_NEXT, Card.REWARDS)
        }
        return order.map { Entry(it) }
    }

    /**
     * Reads a saved layout. Unknown ids (from a newer version) and repeats are skipped; a card the saved line doesn't
     * mention (new in this version) is added at the end, shown, so it never lands in the middle of someone's order.
     */
    fun parse(raw: String?, goal: Goal?): List<Entry> {
        if (raw.isNullOrBlank()) return standard(goal)
        val seen = LinkedHashMap<Card, Entry>()
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            val hidden = token.startsWith("-")
            val card = Card.of(token.removePrefix("-")) ?: return@forEach
            if (card !in seen) seen[card] = Entry(card, shown = !hidden)
        }
        if (seen.isEmpty()) return standard(goal)
        Card.entries.filter { it !in seen }.forEach { seen[it] = Entry(it) }
        return seen.values.toList()
    }

    /** The line to store. The standard order for the goal is stored as empty, so it follows a later goal change. */
    fun encode(entries: List<Entry>, goal: Goal?): String =
        if (entries == standard(goal)) "" else entries.joinToString(",") { (if (it.shown) "" else "-") + it.card.id }

    /** [entries] with the card at [from] moved to [to] (both clamped to the list). */
    fun move(entries: List<Entry>, from: Int, to: Int): List<Entry> {
        if (from !in entries.indices) return entries
        val target = to.coerceIn(0, entries.lastIndex)
        if (from == target) return entries
        return entries.toMutableList().apply { add(target, removeAt(from)) }
    }

    fun setShown(entries: List<Entry>, card: Card, shown: Boolean): List<Entry> =
        entries.map { if (it.card == card) it.copy(shown = shown) else it }
}
