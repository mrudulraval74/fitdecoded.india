package com.fitdecoded.india.ui.screens.log

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.ui.screens.home.Tool
import com.fitdecoded.india.ui.screens.home.rememberSearchTargets
import com.fitdecoded.india.ui.screens.home.rememberTools
import com.fitdecoded.india.ui.screens.home.searchTools
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

/**
 * "Jump to": a search icon on every tab's header that opens any of the app's features and settings by name or by
 * what it does ("creatine", "BP", "widgets"). Recently opened ones are listed first, so going back and
 * forth between pages is two taps.
 *
 * [onPhoto] = true draws the translucent round button used on photo headers.
 */
@Composable
fun JumpButton(nav: (String) -> Unit, onPhoto: Boolean = false) {
    var showJump by remember { mutableStateOf(false) }
    if (onPhoto) {
        HeroIconButton(Icons.Default.Search, "Jump to a feature") { showJump = true }
    } else {
        IconButton({ showJump = true }) { Icon(Icons.Default.Search, "Jump to a feature", tint = FD.TextMuted) }
    }
    if (showJump) JumpSheet(onDismiss = { showJump = false }, nav = { r -> showJump = false; nav(r) })
}

@Composable
private fun JumpSheet(onDismiss: () -> Unit, nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val tools = rememberTools()
    val targets = rememberSearchTargets(tools)
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val byId = remember(tools) { tools.associateBy { it.id } }
    val recent = com.fitdecoded.india.ui.screens.home.canonicalToolIds(prefs?.recentTools.orEmpty()).mapNotNull { byId[it] }
    val shown = if (q.isEmpty()) (recent + tools.filter { it !in recent }) else searchTools(targets, q, Translator::lookup)

    fun openTool(t: Tool) {
        // App-wide scope: the sheet (and its scope) closes as soon as we navigate.
        if (!t.searchOnly) c.appScope.launch { c.settings.recordToolUse(t.id) }
        nav(t.route)
    }

    FDBottomSheet(onDismiss = onDismiss, title = "Jump to") {
        FDSearchField(query = query, onQueryChange = { query = it }, placeholder = "Find a page, e.g. recipes, reports, settings")
        if (shown.isEmpty()) {
            Text("No feature matches \"$q\". Try another word.", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
        }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (q.isEmpty() && recent.isNotEmpty()) item { Text("Recent first", style = MaterialTheme.typography.labelMedium, color = FD.TextFaint) }
            items(shown, key = { it.id }) { t ->
                Surface(onClick = { openTool(t) }, color = FD.Clear, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = FD.Accent.copy(alpha = 0.14f), shape = CircleShape, modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp)) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.group.label + " · " + t.subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
