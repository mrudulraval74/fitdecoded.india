package com.fitdecoded.india.ui.screens.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.CareGuide
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.nav.SettingsItem
import com.fitdecoded.india.ui.nav.SettingsSection

/**
 * Everything the feature search (Jump to and All tools) can find: every tool, and the [searchOnlyTargets], which are
 * things people look for that live inside a page (widgets, language, app lock, sign out...).
 */
@Composable
fun rememberSearchTargets(tools: List<Tool>): List<Tool> {
    val accounts = LocalContext.current.container.auth.configured
    return remember(tools, accounts) { tools + searchOnlyTargets(accounts) }
}

/**
 * Settings, tabs, actions and first-aid guides that are not tools of their own. They only show up in search results:
 * they can't be pinned and don't count as tools. When a page gets a new setting, add it here so people can find it.
 */
internal fun searchOnlyTargets(accounts: Boolean): List<Tool> = buildList {
    fun add(id: String, g: ToolGroup, title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, route: String, keywords: String) =
        add(Tool("find_$id", g, title, sub, icon, route, keywords, searchOnly = true))

    val A = ToolGroup.APP
    val prefs = SettingsSection.PREFERENCES
    val privacy = SettingsSection.PRIVACY
    add("widgets", A, "Home screen widgets", "Settings › Preferences", Icons.Default.Widgets, R.settings(prefs, SettingsItem.WIDGETS),
        "widget add widget water widget quick log workout widget launcher hide numbers")
    add("language", A, "Language", "Settings › Preferences", Icons.Default.Translate, R.settings(prefs, SettingsItem.LANGUAGE),
        "translate translation bhasha english hindi gujarati marathi bengali tamil telugu kannada हिन्दी ગુજરાતી मराठी বাংলা தமிழ் తెలుగు ಕನ್ನಡ")
    add("theme", A, "Appearance", "Settings › Preferences", Icons.Default.DarkMode, R.settings(prefs), "theme dark mode light mode night colour color system black")
    add("units", A, "Units", "Settings › Preferences", Icons.Default.Straighten, R.settings(prefs), "kg lb lbs pounds kilograms cm inches feet ft ml oz metric imperial")
    add("app_lock", A, "App lock", "Settings › Privacy & data", Icons.Default.Fingerprint, R.settings(privacy), "fingerprint face unlock biometric pin password security screen lock")
    add("export", A, "Export data (CSV)", "Settings › Privacy & data", Icons.Default.TableChart, R.settings(privacy), "download excel spreadsheet share my data")
    add("reset", A, "Reset app", "Privacy & delete data", Icons.Default.RestartAlt, R.PRIVACY, "erase clear all data factory delete everything start again")
    add("analytics", A, "Usage analytics", "Privacy & delete data", Icons.Default.Insights, R.PRIVACY, "tracking share usage consent")
    add("privacy_policy", A, "Privacy policy", "Privacy & delete data", Icons.Default.Policy, R.PRIVACY, "terms legal data policy")
    add("photo", A, "Profile photo", "Tap your picture at the top of Settings", Icons.Default.AccountCircle, R.settings(SettingsSection.PROFILE), "avatar picture dp change photo remove photo")
    add("report", A, "Report a problem or send feedback", "Settings › Help & about", Icons.Default.Feedback, R.settings(SettingsSection.HELP),
        "bug issue error crash complaint contact support not working suggestion")
    add("tour", A, "Replay the app tour", "How to use the app", Icons.Default.PlayArrow, R.GUIDE, "tutorial walkthrough tips slides reset tips onboarding")
    add("all_tools", A, "All tools", "Every feature, grouped like the tabs", Icons.Default.Apps, R.features(), "features menu everything list")
    add("shortcuts", A, "Edit shortcuts on Today", "Choose which tools are pinned", Icons.Default.Star, R.features(EDIT_SHORTCUTS), "pin favourite favorite customise customize home")
    add("restore", A, "Restore a backup", "Backup & sync", Icons.Default.Restore, R.BACKUP, "recover old data new phone transfer import file zip")
    if (accounts) {
        add("sign_in", A, "Sign in & cloud sync", "Backup & sync", Icons.Default.CloudDone, R.ACCOUNT,
            "account login log in email password forgot create account register signup sign up sync conflict combine devices")
        add("sign_out", A, "Sign out", "Backup & sync", Icons.AutoMirrored.Filled.Logout, R.ACCOUNT, "logout log out switch account")
        add("delete_account", A, "Delete account", "Backup & sync", Icons.Default.DeleteForever, R.ACCOUNT, "remove close account")
        add("gym_code", A, "Gym referral code", "Settings › Account & Pro", Icons.Default.FitnessCenter, R.settings(SettingsSection.ACCOUNT), "referral invite gym code link gym")
    }
    add("cancel_pro", A, "Manage or cancel Pro", "FitDecoded Pro", Icons.Default.WorkspacePremium, R.PAYWALL, "cancel subscription refund payment billing price restore purchase free trial")

    val F = ToolGroup.FOOD
    add("food_tab", F, "Food diary", "The Food tab: today's meals and macros", Icons.Default.Restaurant, R.FUEL,
        "breakfast lunch dinner snack meals calories eaten copy yesterday voice quick add khana")
    add("add_recipe", F, "Create a recipe", "Add your own home recipe", Icons.Default.Add, R.recipeEdit(), "new recipe add recipe")
    add("add_food", F, "Create a food", "Add your own food or scan its label", Icons.Default.Add, R.foodEdit(), "custom food new food nutrition label")

    val T = ToolGroup.TRAINING
    add("train_tab", T, "Train", "The Train tab: today's workout", Icons.Default.FitnessCenter, R.TRAIN, "start workout gym session muscle map exercise today")
    add("import_workouts", T, "Import workouts", "From Strong or Hevy, in Workout history", Icons.Default.UploadFile, R.HISTORY, "csv strong hevy import")

    val B = ToolGroup.BODY
    add("progress_tab", B, "Progress", "The You tab: weight, stats and photos", Icons.Default.Insights, R.PROGRESS, "charts graph stats trend")
    add("add_weight", B, "Add weight", "Log a weigh-in", Icons.Default.Add, R.weightAdd(), "log weight weigh in vajan wajan")
    add("scale_photo", B, "Scale photo", "Read your weight from a photo", Icons.Default.PhotoCamera, R.weightAdd(ocr = true), "weight ocr weighing machine camera")
    add("compare_photos", B, "Before & after comparison", "Progress photos", Icons.Default.Compare, R.COMPARE, "compare photos transformation overlay")

    add("health_tab", ToolGroup.HEALTH, "Health", "The You tab: sleep, water, doses and vitals", Icons.Default.Favorite, R.HEALTH_HUB, "wellness lifestyle")

    add("today_tab", A, "Today", "The home page", Icons.Default.Home, R.HOME, "home dashboard main start page streak")

    // First-aid and symptom guides, so "headache" or "burn" opens its guide.
    CareGuide.topics.forEach { t ->
        add("care_${t.id}", ToolGroup.HEALTH, t.title, "First aid guide", Icons.Default.LocalHospital, R.careTopic(t.id), t.keywords.joinToString(" "))
    }
}

private val separators = Regex("[^\\p{L}\\p{M}\\p{N}]+")

/** Words that say nothing about which page is meant ("how to change my language"). Dropped unless they are all there is. */
private val fillers = setOf("a", "an", "the", "my", "to", "of", "for", "in", "on", "and", "or", "is", "it", "i", "do", "can", "how", "where", "what", "with", "from")

private fun words(s: String): List<String> = s.lowercase().split(separators).filter { it.isNotEmpty() }

/** [w] as typed and without its plural ending, so "widgets" finds "widget" and "allergies" finds "allergy". */
private fun forms(w: String): List<String> = when {
    w.length > 4 && w.endsWith("ies") -> listOf(w, w.dropLast(3) + "y", w.dropLast(1))
    w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> listOf(w, w.dropLast(1))
    else -> listOf(w)
}

private const val NO_MATCH = Int.MAX_VALUE

private class Entry(val tool: Tool, tr: (String) -> String) {
    val title = words(tool.title) + words(tr(tool.title))
    val keywords = words(tool.keywords)
    val subtitle = words(tool.subtitle) + words(tr(tool.subtitle))
    val group = words(tool.group.label)
    private val spots = listOf(title to 0, keywords to 1, subtitle to 3, group to 8)

    /** How well one typed word fits: 0 is best. Whole words beat beginnings, and the title beats everything else. */
    fun score(word: String): Int {
        var best = NO_MATCH
        for (f in forms(word)) for ((list, base) in spots) for (w in list) {
            val s = when {
                w == f || w in forms(f) || f in forms(w) -> base
                w.startsWith(f) -> base + 2
                f.length >= 3 && w.contains(f) -> base + 6
                else -> continue
            }
            if (s < best) best = s
        }
        return best
    }

    /** Same as [score] for a word with a typing mistake ("wieght", "remiders"). */
    fun typoScore(word: String): Int {
        val exact = score(word)
        if (exact != NO_MATCH || word.length < 4) return exact
        val allowed = if (word.length >= 7) 2 else 1
        val near = (title + keywords).filter { it.length >= 4 }.minOfOrNull { typos(word, it) } ?: return NO_MATCH
        return if (near <= allowed) 10 + near else NO_MATCH
    }

    /** The words typed as one ("darkmode", "bodyfat") or a split one ("bar code"). */
    fun joinedMatch(q: String): Boolean = q.length >= 5 && (title.joinToString("").contains(q) || keywords.joinToString("").contains(q))
}

/** Letters to add, drop, replace or swap to turn [a] into [b]. */
private fun typos(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2) return 99
    val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..a.length) for (j in 1..b.length) {
        val same = if (a[i - 1] == b[j - 1]) 0 else 1
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + same)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
    }
    return d[a.length][b.length]
}

/**
 * The [targets] that fit [query], best first. Every word typed has to fit somewhere, in any order. Only when nothing
 * does, typing mistakes are forgiven, and after that one fitting word is enough. [translate] gives the text as shown
 * in the app's language, so people can also search in it.
 */
fun searchTools(targets: List<Tool>, query: String, translate: (String) -> String = { it }): List<Tool> {
    val all = words(query)
    if (all.isEmpty()) return targets
    val typed = all.filter { it !in fillers }.ifEmpty { all }
    val entries = targets.map { Entry(it, translate) }
    // Guides are found by symptom; a page of the app that fits equally well comes first.
    fun rank(e: Entry, score: Int) = score + if (e.tool.id.startsWith("find_care_")) 3 else 0
    fun ranked(score: (Entry) -> Int): List<Tool> =
        entries.map { it to score(it) }.filter { it.second != NO_MATCH }.sortedBy { (e, s) -> rank(e, s) }.map { it.first.tool }
    fun sum(scores: List<Int>) = if (NO_MATCH in scores) NO_MATCH else scores.sum()

    val joined = typed.joinToString("")
    return ranked { e ->
        val s = sum(typed.map(e::score))
        if (s == NO_MATCH && e.joinedMatch(joined)) 4 * typed.size else s
    }
        .ifEmpty { ranked { e -> sum(typed.map(e::typoScore)) } }
        .ifEmpty {
            if (typed.size == 1) emptyList()
            else ranked { e -> typed.map(e::typoScore).let { s -> if (s.all { it == NO_MATCH }) NO_MATCH else s.sumOf { if (it == NO_MATCH) 50 else it } } }
        }
}
