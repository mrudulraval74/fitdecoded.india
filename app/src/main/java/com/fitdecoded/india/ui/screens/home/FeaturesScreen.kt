package com.fitdecoded.india.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDRadius

/**
 * "All tools": every screen in FitDecoded, grouped the same way as the tabs. Instead of a wall of
 * text it shows your shortcuts and recent tools first, then every tool as an icon, one card per group.
 * Search finds any tool by name or by what it does (e.g. "creatine", "HbA1c"). Pick a group, search or
 * tap "Edit" to see tools as rows with what they do and a star that pins them to Today.
 */
@Composable
fun FeaturesScreen(nav: (String) -> Unit, back: () -> Unit, initialGroup: String = "") {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val tools = rememberTools()
    val targets = rememberSearchTargets(tools)
    val byId = remember(tools) { tools.associateBy { it.id } }
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    val goal by c.repo.goal.collectAsStateWithLifecycle(null)
    val pinnedIds = canonicalToolIds(prefs?.pinnedTools ?: defaultPinnedFor(goal?.primaryGoal))
    val pinned = pinnedIds.mapNotNull { byId[it] }
    val recent = canonicalToolIds(prefs?.recentTools.orEmpty()).mapNotNull { byId[it] }.filter { it.id !in pinnedIds }.take(3)
    // "New" badges only once someone has found their way around a little, so a new user isn't shown 50 of them.
    val used = prefs?.usedTools.orEmpty()
    val showNew = used.size >= 3

    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(ToolGroup.of(initialGroup)) }
    // Editing shortcuts shows every tool as a row with a star; otherwise all of them fit as icons.
    var editing by rememberSaveable { mutableStateOf(initialGroup == EDIT_SHORTCUTS) }

    fun open(t: Tool) {
        if (!t.searchOnly) actions.run { settings.recordToolUse(t.id) }
        nav(t.route)
    }
    fun togglePin(t: Tool) {
        val now = pinnedIds.toMutableList()
        when {
            t.id in now -> { now.remove(t.id); actions.run("Removed ${t.title} from Today") { settings.setPinnedTools(now) } }
            now.size >= MAX_PINNED_TOOLS -> actions.toast("You can pin up to $MAX_PINNED_TOOLS. Unpin one first.")
            else -> { now.add(t.id); actions.run("Pinned ${t.title} to Today") { settings.setPinnedTools(now) } }
        }
    }
    val isPro = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
    fun row(t: Tool): @Composable () -> Unit = { ToolRow(t, t.id in pinnedIds, { open(t) }, if (t.searchOnly) null else ({ togglePin(t) }), isNew = showNew && !t.searchOnly && t.id !in used) }
    fun cell(t: Tool) = GridItem(t.icon, t.title, note = if (showNew && t.id !in used) "New" else null, noteAccent = true,
        pro = !isPro && com.fitdecoded.india.billing.ProPlans.featureForPath(t.route) != null) { open(t) }

    val q = query.trim()
    LazyScreenScaffold("All tools", back, bottomPadding = 24.dp) {
        item {
            FDHeroBanner(
                imageRes = com.fitdecoded.india.R.drawable.hero_coach_ai,
                title = "${tools.size} features, one tap away",
                subtitle = if (editing) "Tap ☆ to pin a tool to Today" else "Grouped like your tabs",
            )
        }
        item {
            FDSearchField(query = query, onQueryChange = { query = it }, placeholder = "Find a page, e.g. recipes, reports, settings")  // Same words as Jump to: one feature search (FIT-53)
        }
        if (q.isNotEmpty()) {
            val hits = searchTools(targets, q, Translator::lookup)
            if (hits.isEmpty()) item {
                FDCard { EmptyState(Icons.Default.SearchOff, "No tool found", "Try another word, like water, weight or report.", action = "Clear search", onAction = { query = "" }) }
            } else {
                item { Text("${hits.size} found", style = MaterialTheme.typography.labelMedium, color = FD.TextFaint) }
                item { ListCard(hits.map { row(it) }) }
            }
            return@LazyScreenScaffold
        }
        item { ChoiceChips(listOf<ToolGroup?>(null) + ToolGroup.entries, group, { it?.label ?: "All" }, { group = it }, scrollable = true) }

        if (group == null) {
            item {
                SectionTitle("Your shortcuts", action = if (editing) "Done" else "Edit", onAction = { editing = !editing })
                if (editing || pinned.isEmpty()) Text(if (pinned.isEmpty()) "No shortcuts yet. Tap ☆ next to any tool to add one." else "These show on Today. Tap ☆ next to any tool to add or remove one.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            if (pinned.isNotEmpty()) item { ShortcutGrid(pinned, onOpen = { open(it) }) }
            if (recent.isNotEmpty() && !editing) {
                item { SectionTitle("Recently opened") }
                item { ListCard(recent.map { row(it) }) }
            }
        }

        (group?.let { listOf(it) } ?: ToolGroup.entries).forEach { g ->
            val list = tools.filter { it.group == g }
            if (list.isEmpty()) return@forEach
            item(key = "h_" + g.name) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.label, style = MaterialTheme.typography.titleLarge, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    Text("${list.size}", style = MaterialTheme.typography.labelMedium, color = FD.TextFaint)
                }
            }
            item(key = "g_" + g.name) {
                if (editing || group != null) ListCard(list.map { row(it) }) else IconGrid(list.map { cell(it) })
            }
        }
    }
}

/** Opens [FeaturesScreen] with every tool as a row and its star, to choose the shortcuts on Today. */
const val EDIT_SHORTCUTS = "SHORTCUTS"

/** One tool as a compact row: icon, name, what it does, and a star to pin it to Today (none when [onTogglePin] is null). */
@Composable
private fun ToolRow(t: Tool, pinned: Boolean, onOpen: () -> Unit, onTogglePin: (() -> Unit)?, isNew: Boolean = false) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(start = 13.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(t.icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (isNew) { Spacer(Modifier.width(6.dp)); Badge("New", FD.Accent2) }
            }
            Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onTogglePin != null) IconButton(onTogglePin) {
            Icon(if (pinned) Icons.Default.Star else Icons.Default.StarBorder,
                if (pinned) "Remove ${t.title} from Today" else "Pin ${t.title} to Today",
                tint = if (pinned) FD.Accent else FD.TextFaint)
        }
    }
}

/**
 * Your pinned tools as round icons in one card, four or five to a row so rows fill up and nothing scrolls
 * sideways. Used on Today and at the top of All tools. [onAll] adds an "All tools" button at the end.
 */
@Composable
fun ShortcutGrid(tools: List<Tool>, onOpen: (Tool) -> Unit, modifier: Modifier = Modifier, onAll: (() -> Unit)? = null) {
    val isPro = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
    val cells = tools.take(MAX_PINNED_TOOLS).map { t ->
        GridItem(t.icon, t.title, pro = !isPro && com.fitdecoded.india.billing.ProPlans.featureForPath(t.route) != null) { onOpen(t) }
    } + listOfNotNull(onAll?.let { GridItem(Icons.Default.Apps, "All tools", onClick = it) })
    IconGrid(cells, modifier, columns = if (cells.size <= 4 || cells.size in 7..8) 4 else 5)
}
