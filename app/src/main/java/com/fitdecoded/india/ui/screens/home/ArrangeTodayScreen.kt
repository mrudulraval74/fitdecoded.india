package com.fitdecoded.india.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.TodayLayout
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD

/**
 * Arrange my Today page (FIT-185): switch cards on or off and put them in your own order, by dragging the handle
 * (after a long press) or with the up and down buttons, which also work with TalkBack. Every change shows on Today
 * at once; "Use the standard order" goes back to the order for your goal, with Undo.
 */
@Composable
fun ArrangeTodayScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val goalRow by repo.goal.collectAsStateWithLifecycle(null)
    val goal = goalRow?.primaryGoal?.let { Goal.of(it) }
    val saved = profile?.todayLayout
    // The list being edited; follows the saved line until the user changes something here.
    var entries by remember(saved, goal) { mutableStateOf(TodayLayout.parse(saved, goal)) }

    fun save(next: List<TodayLayout.Entry>) {
        entries = next
        val raw = TodayLayout.encode(next, goal)
        actions.run(guardKey = null) { repo.setTodayLayout(raw) }
    }

    ScreenScaffold("Arrange Today", back) {
        Text(
            "Switch cards on or off, and put them in your order. Hold the handle to drag a card, or use the arrows. Today changes at once.",
            style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted,
        )
        Spacer(Modifier.height(8.dp))
        FDBanner(
            "Some things always show",
            "A running workout, a running fast, a dose that's due, sync problems and the backup reminder show even when their card is off. Hidden cards stay in All tools.",
        )
        Spacer(Modifier.height(12.dp))

        // Drag state: which row is held and how far it has moved since its last swap.
        var dragging by remember { mutableStateOf<TodayLayout.Card?>(null) }
        var dragOffset by remember { mutableFloatStateOf(0f) }
        val heights = remember { mutableStateMapOf<TodayLayout.Card, Int>() }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(FD.Card)) {
            entries.forEachIndexed { index, e ->
              // key(): the row (and its drag gesture) moves with its card. Without it, the first swap handed the row's
              // place to the next card, which cancelled the drag and scrolled the page instead.
              key(e.card) {
                val held = dragging == e.card
                val title = com.fitdecoded.india.ui.i18n.tr(e.card.title)
                Row(
                    Modifier.fillMaxWidth().zIndex(if (held) 1f else 0f)
                        .onSizeChanged { heights[e.card] = it.height }
                        .graphicsLayer { if (held) { translationY = dragOffset; shadowElevation = 12f } }
                        .background(if (held) FD.CardRaised else FD.Card)
                        .heightIn(min = 64.dp).padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Drag handle: long-press, then move. The row swaps with its neighbour once it passes half of it.
                    Box(
                        Modifier.size(48.dp).pointerInput(e.card) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragging = e.card; dragOffset = 0f },
                                onDragEnd = { dragging = null; dragOffset = 0f; save(entries) },
                                onDragCancel = { dragging = null; dragOffset = 0f; save(entries) },
                            ) { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val i = entries.indexOfFirst { it.card == e.card }
                                if (dragOffset > 0 && i < entries.lastIndex) {
                                    val h = heights[entries[i + 1].card] ?: return@detectDragGesturesAfterLongPress
                                    if (dragOffset > h / 2f) { entries = TodayLayout.move(entries, i, i + 1); dragOffset -= h }
                                } else if (dragOffset < 0 && i > 0) {
                                    val h = heights[entries[i - 1].card] ?: return@detectDragGesturesAfterLongPress
                                    if (-dragOffset > h / 2f) { entries = TodayLayout.move(entries, i, i - 1); dragOffset += h }
                                }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.DragHandle, "Hold to drag $title", tint = FD.TextFaint) }
                    // One stop for TalkBack: name, on or off, position, and Move up / Move down as actions. It has to be on a
                    // merging node: on the row itself, which only groups its children, TalkBack never reached it.
                    Column(
                        Modifier.weight(1f).padding(end = 4.dp)
                            .semantics(mergeDescendants = true) {
                                stateDescription = if (e.shown) "On, position ${index + 1} of ${entries.size}" else "Off, position ${index + 1} of ${entries.size}"
                                customActions = buildList {
                                    if (index > 0) add(CustomAccessibilityAction("Move up") { save(TodayLayout.move(entries, index, index - 1)); true })
                                    if (index < entries.lastIndex) add(CustomAccessibilityAction("Move down") { save(TodayLayout.move(entries, index, index + 1)); true })
                                }
                            },
                    ) {
                        // No line limit: at 320 dp with text at 150% the descriptions need 4 to 5 lines.
                        Text(e.card.title, style = MaterialTheme.typography.titleSmall, color = if (e.shown) FD.Text else FD.TextFaint)
                        Text(e.card.sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    // Up and down stacked, so the card name keeps room on a 320 dp phone with large text.
                    Column {
                        IconButton({ save(TodayLayout.move(entries, index, index - 1)) }, enabled = index > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, "Move $title up")
                        }
                        IconButton({ save(TodayLayout.move(entries, index, index + 1)) }, enabled = index < entries.lastIndex) {
                            Icon(Icons.Default.KeyboardArrowDown, "Move $title down")
                        }
                    }
                    Switch(
                        checked = e.shown,
                        onCheckedChange = { save(TodayLayout.setShown(entries, e.card, it)) },
                        modifier = Modifier.semantics { contentDescription = title },
                        colors = SwitchDefaults.colors(checkedTrackColor = FD.AccentFill, checkedThumbColor = FD.OnAccentFill),
                    )
                }
                if (index < entries.lastIndex) HorizontalDivider(color = FD.Border, modifier = Modifier.padding(start = 52.dp))
              }
            }
        }
        Spacer(Modifier.height(16.dp))
        val isStandard = entries == TodayLayout.standard(goal)
        SecondaryButton("Use the standard order", {
            val before = entries
            save(TodayLayout.standard(goal))
            actions.undoable("Standard order back") { repo.setTodayLayout(TodayLayout.encode(before, goal)) }
        }, Modifier.fillMaxWidth(), enabled = !isStandard, icon = Icons.Default.RestartAlt)
        Spacer(Modifier.height(6.dp))
        Text(
            "The standard order follows your goal" + (goal?.let { " (${it.label})" } ?: "") + ". Your order is saved with your profile, so it comes with sync and backups.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint,
        )
    }
}
