package com.fitdecoded.india

import com.fitdecoded.india.widget.WidgetData
import com.fitdecoded.india.widget.canUndoGlass
import com.fitdecoded.india.widget.widgetsSignedOut
import org.junit.Assert.*
import org.junit.Test

/** Home-screen widgets when the account on the phone changes. */
class WidgetAccountTest {
    private val window = 5 * 60_000L

    @Test fun signedOutOnlyWhenAccountsAreOnAndNobodyIsSignedIn() {
        assertTrue(widgetsSignedOut(accountsOn = true, userId = null))
        assertFalse(widgetsSignedOut(accountsOn = true, userId = "a"))
        assertFalse(widgetsSignedOut(accountsOn = false, userId = null))
    }

    @Test fun signedOutWidgetHoldsNoData() {
        val d = WidgetData.signedOut(pro = true, todayIndex = 0)
        assertTrue(d.locked && d.signedOut)
        assertEquals(0, d.kcal + d.protein + d.carbs + d.fat + d.waterMl + d.weekDays + d.streak)
        assertNull(d.calTarget); assertNull(d.waterTarget); assertNull(d.session); assertNull(d.planned); assertNull(d.undoMl)
        assertEquals("Sign in to see your day", d.lockText)
        assertEquals("Sign in", d.waterButton)
    }

    @Test fun hiddenNumbersSayWhyAndKeepTheWaterButton() {
        val d = WidgetData.signedOut(pro = true, todayIndex = 0).copy(signedOut = false)
        assertEquals("Hidden by app lock", d.copy(appLock = true).lockText)
        assertEquals("Numbers hidden", d.lockText)
        assertEquals("+ 250 ml", d.waterButton)
        assertEquals("Add 250 ml of water", d.waterButtonDescription)
    }

    @Test fun undoBelongsToTheAccountThatAddedTheGlass() {
        assertTrue(canUndoGlass(7, 1_000, "legacy", "legacy", 2_000, window))
        assertFalse(canUndoGlass(7, 1_000, "legacy", "user_b", 2_000, window))
        assertFalse(canUndoGlass(7, 1_000, null, "legacy", 2_000, window))
        assertFalse(canUndoGlass(7, 1_000, "legacy", "legacy", 1_001 + window, window))
        assertFalse(canUndoGlass(0, 1_000, "legacy", "legacy", 2_000, window))
    }
}
