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
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDRadius

/**
 * "All tools": every screen in FitDecoded, grouped the same way as the tabs. Instead of a wall of
 * 45 tiles it shows your shortcuts and recent tools first, then each group with its top four tools
 * and a "Show all" link. Search finds any tool by name or by what it does (e.g. "creatine", "HbA1c").
 * Tap the star on any tool to pin it to Today.
 */
@Composable
fun FeaturesScreen(nav: (String) -> Unit, back: () -> Unit, initialGroup: String = "") {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val tools = rememberTools()
    val byId = remember(tools) { tools.associateBy { it.id } }
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    val goal by c.repo.goal.collectAsStateWithLifecycle(null)
    val pinnedIds = prefs?.pinnedTools ?: defaultPinnedFor(goal?.primaryGoal)
    val pinned = pinnedIds.mapNotNull { byId[it] }
    val recent = prefs?.recentTools.orEmpty().mapNotNull { byId[it] }.filter { it.id !in pinnedIds }.take(3)
    // "New" badges only once someone has found their way around a little, so a new user isn't shown 50 of them.
    val used = prefs?.usedTools.orEmpty()
    val showNew = used.size >= 3
    val notTried = tools.filter { it.group != ToolGroup.APP && it.id !in used }

    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(ToolGroup.of(initialGroup)) }
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }

    fun open(t: Tool) {
        actions.run { settings.recordToolUse(t.id) }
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
    val row: @Composable (Tool) -> Unit = { t -> ToolRow(t, t.id in pinnedIds, { open(t) }, { togglePin(t) }, isNew = showNew && t.id !in used) }

    val q = query.trim()
    LazyScreenScaffold("All tools", back, bottomPadding = 24.dp) {
        item {
            FDHeroBanner(
                imageRes = com.fitdecoded.india.R.drawable.hero_coach_ai,
                title = "All FitDecoded tools",
                subtitle = "Grouped like your tabs. Tap ☆ to pin a tool to Today",
                badge = "${tools.size} features",
                height = 116.dp,
            )
        }
        item {
            FDSearchField(query = query, onQueryChange = { query = it }, placeholder = "Search tools, e.g. creatine, sleep, PDF")
        }
        if (q.isNotEmpty()) {
            val hits = tools.filter { it.matches(q) }
            if (hits.isEmpty()) item {
                FDCard { EmptyState(Icons.Default.SearchOff, "No tool found", "Try another word, like water, weight or report.", action = "Clear search", onAction = { query = "" }) }
            } else {
                item { Text("${hits.size} found", style = MaterialTheme.typography.labelMedium, color = FD.TextFaint) }
                items(hits, key = { "s_" + it.id }) { row(it) }
            }
            return@LazyScreenScaffold
        }
        item { ChoiceChips(listOf<ToolGroup?>(null) + ToolGroup.entries, group, { it?.label ?: "All" }, { group = it }, scrollable = true) }

        if (group == null) {
            item {
                Column {
                    SectionTitle("Your shortcuts")
                    Text("These show on Today. Tap ☆ next to any tool to add or remove one.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    if (pinned.isEmpty()) Text("No shortcuts yet.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    else ShortcutStrip(pinned, onOpen = { open(it) })
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle("Recently opened") }
                items(recent, key = { "r_" + it.id }) { row(it) }
            }
            if (showNew && notTried.isNotEmpty()) {
                item { SectionTitle("New to you · ${notTried.size} not tried yet") }
                items(notTried.take(4), key = { "n_" + it.id }) { row(it) }
            }
        }

        (group?.let { listOf(it) } ?: ToolGroup.entries).forEach { g ->
            val list = tools.filter { it.group == g }
            if (list.isEmpty()) return@forEach
            val showAll = group != null || g.name in expanded
            item(key = "h_" + g.name) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(g.icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(g.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${list.size}", style = MaterialTheme.typography.labelMedium, color = FD.TextFaint)
                }
            }
            items(if (showAll) list else list.take(PREVIEW), key = { g.name + "_" + it.id }) { row(it) }
            if (!showAll && list.size > PREVIEW) item(key = "m_" + g.name) {
                TextButton({ expanded = expanded + g.name }) {
                    Text("Show all ${list.size} ${g.label.lowercase()} tools", color = FD.Accent)
                }
            }
        }
    }
}

/** How many tools each group shows before "Show all". */
private const val PREVIEW = 4

/** One tool as a compact row: icon, name, what it does, and a star to pin it to Today. */
@Composable
private fun ToolRow(t: Tool, pinned: Boolean, onOpen: () -> Unit, onTogglePin: () -> Unit, isNew: Boolean = false) {
    FDCard(onClick = onOpen, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = FD.Accent.copy(alpha = 0.14f), shape = CircleShape, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = FD.Accent, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (isNew) { Spacer(Modifier.width(6.dp)); Badge("New", FD.Accent2) }
                }
                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onTogglePin) {
                Icon(if (pinned) Icons.Default.Star else Icons.Default.StarBorder,
                    if (pinned) "Remove ${t.title} from Today" else "Pin ${t.title} to Today",
                    tint = if (pinned) FD.Accent else FD.TextFaint)
            }
        }
    }
}

/**
 * Shortcut buttons in a fixed grid of [SHORTCUT_COLUMNS] per row (two rows at most, since at most
 * [MAX_PINNED_TOOLS] can be pinned), so nothing scrolls sideways. Used on Today (your pinned tools)
 * and at the top of All tools. [trailing] adds an extra button at the end, such as "All tools".
 */
@Composable
fun ShortcutStrip(tools: List<Tool>, onOpen: (Tool) -> Unit, modifier: Modifier = Modifier, trailing: (@Composable (Modifier) -> Unit)? = null) {
    // Each cell is a tool, or null for the trailing button.
    val cells: List<Tool?> = tools.take(MAX_PINNED_TOOLS) + if (trailing != null) listOf(null) else emptyList()
    // Five across normally; four or three on small phones or with large text, so labels stay readable.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val cols = (maxWidth / (66.dp * scale)).toInt().coerceIn(3, SHORTCUT_COLUMNS)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            cells.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { t ->
                        if (t != null) ShortcutButton(t.icon, t.title, Modifier.weight(1f)) { onOpen(t) }
                        else trailing?.invoke(Modifier.weight(1f))
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Shortcut buttons per row on Today and All tools. */
const val SHORTCUT_COLUMNS = 5

@Composable
fun ShortcutButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(color = FD.Card, shape = RoundedCornerShape(FDRadius.Button), border = androidx.compose.foundation.BorderStroke(1.dp, FD.Border), modifier = Modifier.size(50.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = FD.Accent) }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 2, minLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
fun FeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FDCard(modifier = modifier.heightIn(min = 104.dp), onClick = onClick, padding = 12.dp) {
        Surface(
            color = FD.Accent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
