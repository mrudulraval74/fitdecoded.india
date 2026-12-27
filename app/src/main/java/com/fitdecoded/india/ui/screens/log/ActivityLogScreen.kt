package com.fitdecoded.india.ui.screens.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates

/**
 * Activity log: everything you logged, newest first, grouped by day. Filter by kind, tap an entry to
 * open its page, and delete the simple ones (water, sleep, recovery, cardio, doses) with Undo.
 * Shows the last week first; "Show older" goes back up to 90 days.
 */
@Composable
fun ActivityLogScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val units = settings?.unitSystem
    val today = rememberToday()
    var days by rememberSaveable { mutableIntStateOf(7) }
    var filter by rememberSaveable { mutableStateOf<LogKind?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var hidden by remember { mutableStateOf(emptySet<String>()) }

    // Reload when the page comes back into view: entries added elsewhere meanwhile (the home-screen widget, another
    // page, sync) showed up only after leaving and reopening the log (found in FIT-54 testing).
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { refresh++ }

    val entries by produceState<List<LogEntry>?>(null, days, refresh, units, today) {
        value = runCatching { loadActivityLog(c.repo, today - days + 1, today, units) }.getOrDefault(emptyList())
    }

    fun delete(e: LogEntry) {
        val rm = e.remove ?: return
        hidden = hidden + e.key
        actions.run(onDone = { refresh++ }, onFinally = { hidden = hidden - e.key }) { rm() }
        e.restore?.let { put -> actions.undoable("Deleted ${e.title}") { put(); refresh++ } }
    }

    val list = entries.orEmpty().filter { (filter == null || it.kind == filter) && it.key !in hidden }
    LazyScreenScaffold("Activity log", back, actions = {
        IconButton({ nav(R.REPORTS) }) { Icon(Icons.Default.Assessment, "Reports and exports") }
    }) {
        item {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_home_today,
                title = if (entries == null) "Everything you logged" else "${entries.orEmpty().size} entries in $days days",
                subtitle = "Tap to open. Swipe or tap the bin to delete, with Undo",
                badge = "History",
                height = 150.dp,
            )
        }
        item {
            ChoiceChips(listOf<LogKind?>(null) + LogKind.entries, filter, { it?.label ?: "All" }, { filter = it })
        }
        when {
            entries == null -> item { InlineLoader("Loading your log…") }
            list.isEmpty() -> item {
                FDCard {
                    EmptyState(Icons.Default.History, "Nothing logged here yet",
                        "Tap the + button to log food, water, a workout or a dose. It shows up here straight away.",
                        action = if (filter != null) "Show everything" else null, onAction = { filter = null })
                }
            }
            else -> {
                list.groupBy { it.epochDay }.forEach { (day, rows) ->
                    item(key = "d$day") {
                        Text(Dates.relative(day), style = MaterialTheme.typography.titleSmall, color = FD.TextMuted,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                    items(rows, key = { it.key }) { e ->
                        val row: @Composable () -> Unit = { LogRow(e, onOpen = { e.route?.let(nav) }, onDelete = if (e.remove != null) ({ delete(e) }) else null) }
                        if (e.remove != null) SwipeToDelete({ delete(e) }, shape = RoundedCornerShape(20.dp), what = e.title, content = row) else row()
                    }
                }
            }
        }
        if (days < 90) item {
            TextButton({ days = (days + 14).coerceAtMost(90) }, Modifier.fillMaxWidth()) {
                Text("Show older entries", color = FD.Accent)
            }
        }
    }
}

@Composable
private fun LogRow(e: LogEntry, onOpen: () -> Unit, onDelete: (() -> Unit)?) {
    val (icon, tint) = kindIcon(e)
    FDCard(onClick = onOpen, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = tint.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${Dates.fmtTime(e.time)} · ${e.detail}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (onDelete != null) ConfirmDeleteButton(e.title, onDelete)
        }
    }
}

@Composable
private fun kindIcon(e: LogEntry): Pair<ImageVector, Color> = when {
    e.kind == LogKind.WATER -> Icons.Default.WaterDrop to FD.Accent
    e.kind == LogKind.FOOD -> Icons.Default.Restaurant to FD.Accent
    e.kind == LogKind.TRAINING && e.key.startsWith("a") -> Icons.AutoMirrored.Filled.DirectionsWalk to FD.Accent
    e.kind == LogKind.TRAINING -> Icons.Default.FitnessCenter to FD.Accent
    e.key.startsWith("kg") -> Icons.Default.MonitorWeight to FD.Accent
    e.key.startsWith("bm") -> Icons.Default.Straighten to FD.Accent
    e.key.startsWith("ph") -> Icons.Default.PhotoLibrary to FD.Accent
    e.key.startsWith("sl") -> Icons.Default.Bedtime to FD.Accent
    e.key.startsWith("rc") -> Icons.Default.Spa to FD.Accent
    e.key.startsWith("si") -> Icons.Default.Medication to FD.Accent
    e.key.startsWith("mi") -> Icons.Default.Vaccines to FD.Accent
    e.key.startsWith("bk") -> Icons.Default.MonitorHeart to FD.Accent
    else -> Icons.Default.Timer to FD.Accent
}
