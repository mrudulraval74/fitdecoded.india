package com.fitdecoded.india.domain

/** Limits when adding exercises or stretches by hand to a plan day or a live workout. */
object ExerciseLimits {
    /** Exercises and stretches together in one plan day or one workout. */
    const val MAX_ITEMS = 20

    /** Yoga poses and stretches in one plan day or workout (a warm-up plus a cooldown is plenty). */
    const val MAX_STRETCHES = 6

    /**
     * Why [newId] can't be added to a list that already holds [existingIds], or null if it can. [stretchesNow] counts
     * the stretches already there, checked when [isStretch].
     */
    fun problem(existingIds: List<Long>, newId: Long, name: String, where: String, isStretch: Boolean = false, stretchesNow: Int = 0): String? = when {
        newId in existingIds -> "$name is already in this $where"
        existingIds.size >= MAX_ITEMS -> "This $where already has $MAX_ITEMS exercises and stretches, the most it can hold. Remove one to add another."
        isStretch && stretchesNow >= MAX_STRETCHES -> "This $where already has $MAX_STRETCHES stretches, the most it can hold. Remove one to add another."
        else -> null
    }

    /** How many more stretches fit in a day or workout that holds [items] things, [stretches] of them stretches. */
    fun stretchRoom(items: Int, stretches: Int): Int = minOf(MAX_STRETCHES - stretches, MAX_ITEMS - items).coerceAtLeast(0)
}
