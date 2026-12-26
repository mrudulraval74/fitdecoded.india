package com.fitdecoded.india.domain

/** Limits when adding exercises or stretches by hand to a plan day or a live workout. */
object ExerciseLimits {
    /** Exercises and stretches together in one plan day or one workout. */
    const val MAX_ITEMS = 20

    /** Yoga poses and stretches in one plan day or workout (a warm-up plus a cooldown is plenty). */
    const val MAX_STRETCHES = 6

    /** Sets of one exercise in a workout (the plan editor allows the same). */
    const val MAX_SETS = 20

    /** Days in one workout plan: one per weekday. */
    const val MAX_PLAN_DAYS = 7

    /** "This day has 34 exercises…" for a day saved before these limits, or null when it is within them. */
    fun overLimit(items: Int, stretches: Int, where: String = "day"): String? = when {
        items > MAX_ITEMS -> "This $where has $items exercises and stretches, more than the $MAX_ITEMS it should hold. Remove some to keep workouts doable."
        stretches > MAX_STRETCHES -> "This $where has $stretches stretches, more than the $MAX_STRETCHES it should hold. Remove some."
        else -> null
    }

    /** Workouts a week for a plan: picked weekdays if any, else its training days. */
    fun perWeek(weekdaysCsv: List<String>, trainingDays: Int): Int {
        val picked = weekdaysCsv.flatMap { it.split(',') }.mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()
        return if (picked.isNotEmpty()) picked.size else trainingDays
    }

    /**
     * Why [newId] can't be added to a list that already holds [existingIds], or null if it can. [stretchesNow] counts
     * the stretches already there, checked when [isStretch].
     */
    fun problem(existingIds: List<Long>, newId: Long, name: String, where: String, isStretch: Boolean = false, stretchesNow: Int = 0): String? = when {
        newId in existingIds -> "$name is already in this $where"
        existingIds.size >= MAX_ITEMS -> "This $where already has ${existingIds.size} exercises and stretches; it can hold $MAX_ITEMS. Remove one to add another."
        isStretch && stretchesNow >= MAX_STRETCHES -> "This $where already has $stretchesNow stretches; it can hold $MAX_STRETCHES. Remove one to add another."
        else -> null
    }

    /** How many more stretches fit in a day or workout that holds [items] things, [stretches] of them stretches. */
    fun stretchRoom(items: Int, stretches: Int): Int = minOf(MAX_STRETCHES - stretches, MAX_ITEMS - items).coerceAtLeast(0)
}
