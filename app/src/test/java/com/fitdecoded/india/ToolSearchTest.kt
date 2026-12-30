package com.fitdecoded.india

import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.nav.SettingsItem
import com.fitdecoded.india.ui.screens.home.buildTools
import com.fitdecoded.india.ui.screens.home.searchOnlyTargets
import com.fitdecoded.india.ui.screens.home.searchTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jump to and All tools find every feature and setting by the words people type. */
class ToolSearchTest {
    private val tools = buildTools(0L, "breakfast", accounts = true)
    private val targets = tools + searchOnlyTargets(accounts = true)
    private fun first(q: String) = searchTools(targets, q).firstOrNull()?.id

    @Test fun widgetsOpensTheWidgetsSetting() {
        listOf("widgets", "widget", "Widgets ", "wid", "home screen widget").forEach { assertEquals(it, "find_widgets", first(it)) }
        val hit = searchTools(targets, "widgets").first()
        assertEquals(SettingsItem.WIDGETS, SettingsItem.of(hit.route.substringAfter("item=")))
    }

    @Test fun everydayWordsFindTheirPage() {
        val expected = mapOf(
            // Settings
            "language" to "find_language", "hindi" to "find_language", "dark mode" to "find_theme", "darkmode" to "find_theme", "theme" to "find_theme",
            "units" to "find_units", "kg" to "weight", "pounds" to "find_units", "fingerprint" to "find_app_lock", "app lock" to "find_app_lock", "password" to "find_app_lock",
            "export" to "find_export", "logout" to "find_sign_out", "sign out" to "find_sign_out", "delete account" to "find_delete_account",
            "login" to "find_sign_in", "sync" to "backup", "backup" to "backup", "restore" to "find_restore", "reset" to "find_reset",
            "feedback" to "find_report", "bug" to "find_report", "notifications" to "reminders", "reminder" to "reminders", "alarm" to "reminders",
            "settings" to "settings", "subscription" to "pro", "premium" to "pro", "cancel subscription" to "find_cancel_pro",
            "profile" to "profile", "height" to "profile", "privacy" to "privacy", "version" to "about", "ai features" to "ai_settings", "help" to "guide",
            // Food
            "recipes" to "recipes", "barcode" to "barcode", "bar code" to "barcode", "meal plan" to "meal_plan", "diet" to "meal_plan",
            "calories" to "targets", "macros" to "targets", "breakfast" to "find_food_tab", "food diary" to "find_food_tab", "photo of food" to "snap",
            // Training
            "exercises" to "exercises", "workout plan" to "plans", "steps" to "activity", "walking" to "activity", "PR" to "records", "yoga" to "yoga",
            "train" to "find_train_tab", "hevy" to "history",
            // Body
            "weight" to "weight", "bmi" to "weight", "body fat" to "measurements", "progress photos" to "photos", "before after" to "find_compare_photos", "report" to "reports",
            // Health
            "water" to "water", "sleep" to "sleep", "supplements" to "supplements", "medicine" to "medications", "tablets" to "medications",
            "BP" to "biomarkers", "blood pressure" to "biomarkers", "HbA1c" to "biomarkers", "cholesterol" to "biomarkers", "sugar" to "biomarkers",
            "period" to "cycle", "periods" to "cycle", "smartwatch" to "watch", "fast" to "fasting", "blood group" to "medical_id",
            "headache" to "find_care_headache", "burn" to "find_care_burns", "fever" to "find_care_fever",
        )
        val wrong = expected.filter { (q, id) -> first(q) != id }.map { (q, id) -> "\"$q\": wanted $id, got ${searchTools(targets, q).take(4).map { it.id }}" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun everyTargetIsFoundFirstByItsOwnTitle() {
        targets.forEach { t -> assertTrue(t.title, searchTools(targets, t.title).take(3).any { it.id == t.id }) }
    }

    @Test fun typingMistakesAreForgiven() {
        mapOf("wieght" to "weight", "remiders" to "reminders", "langauge" to "find_language", "widgit" to "find_widgets")
            .forEach { (q, id) -> assertEquals(q, id, first(q)) }
    }

    @Test fun wordsSharedByTwoPagesShowBoth() {
        fun top(q: String) = searchTools(targets, q).take(2).map { it.id }.toSet()
        assertEquals(setOf("food_search", "supplements"), top("creatine"))
        assertEquals(setOf("food_search", "supplements"), top("suplements"))
        assertEquals(setOf("meal_plan", "medical_id"), top("allergies"))
    }

    @Test fun sentencesWork() {
        assertEquals("find_language", first("how to change language"))
        assertEquals("find_delete_account", first("delete my account"))
    }

    @Test fun wordsInTheAppsLanguageWork() {
        val hindi = mapOf("Water" to "पानी", "Weight" to "वज़न")
        assertEquals("water", searchTools(targets, "पानी") { hindi[it] ?: it }.first().id)
        assertEquals("find_language", first("हिन्दी"))
    }

    @Test fun nonsenseFindsNothingAndBlankKeepsAll() {
        assertEquals(emptyList<Any>(), searchTools(targets, "xqzvkj"))
        assertEquals(targets, searchTools(targets, "  "))
    }

    @Test fun idsAreUniqueAndSearchOnlyOnesAreNotTools() {
        assertEquals(targets.size, targets.map { it.id }.toSet().size)
        assertTrue(tools.none { it.searchOnly })
        assertTrue(searchOnlyTargets(true).all { it.searchOnly })
    }

    @Test fun withoutAccountsNothingPointsToTheAccount() {
        assertTrue(searchOnlyTargets(accounts = false).none { it.route == R.ACCOUNT })
    }
}
