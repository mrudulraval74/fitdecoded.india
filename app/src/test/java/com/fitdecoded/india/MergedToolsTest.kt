package com.fitdecoded.india

import com.fitdecoded.india.ui.screens.home.MERGED_TOOL_IDS
import com.fitdecoded.india.ui.screens.home.canonicalToolIds
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tools merged by UX tracker A12 (FIT-368): saved shortcuts and recents keep working under the new tool. */
class MergedToolsTest {
    @Test fun accountShortcutBecomesBackupAndSync() {
        assertEquals(listOf("weight", "backup", "fasting"), canonicalToolIds(listOf("weight", "account", "fasting")))
    }

    @Test fun bothPinnedKeepsOneInTheFirstPlace() {
        assertEquals(listOf("account", "backup").let { canonicalToolIds(it) }, listOf("backup"))
        assertEquals(listOf("backup", "water"), canonicalToolIds(listOf("backup", "water", "account")))
    }

    @Test fun otherIdsAreUntouched() {
        val ids = listOf("weight", "supplements", "fasting", "reports")
        assertEquals(ids, canonicalToolIds(ids))
        assertEquals(emptyList<String>(), canonicalToolIds(emptyList()))
    }

    @Test fun mergedIdsPointToToolsThatStillExist() {
        // The target must not itself be merged away, or a shortcut would vanish.
        MERGED_TOOL_IDS.values.forEach { assertEquals(null, MERGED_TOOL_IDS[it]) }
    }
}
