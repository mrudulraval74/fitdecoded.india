package com.fitdecoded.india.domain

/** Limits when adding exercises or stretches by hand to a plan day or a live workout. */
object ExerciseLimits {
    /** Exercises and stretches together in one plan day or one workout. */
    const val MAX_ITEMS = 20

    /** Why [newId] can't be added to a list that already holds [existingIds], or null if it can. */
    fun problem(existingIds: List<Long>, newId: Long, name: String, where: String): String? = when {
        newId in existingIds -> "$name is already in this $where"
        existingIds.size >= MAX_ITEMS -> "This $where already has $MAX_ITEMS exercises and stretches, the most it can hold. Remove one to add another."
        else -> null
    }
}
