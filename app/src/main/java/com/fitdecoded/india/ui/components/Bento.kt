package com.fitdecoded.india.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDBrand

/*
 * The card layout shared by the main tabs: one big soft green card for the page's main action, smaller white and
 * mint cards beside and under it, then grids of round icons and lists inside a single card.
 */

private val TileShape = RoundedCornerShape(22.dp)
/** Gap between cards in a card grid. */
val BentoGap = 10.dp
/** The big card is the same soft green, with dark ink and logo-green marks, in both themes. */
private val SoftGreenCard = Brush.linearGradient(listOf(Color(0xFFD0EDAA), Color(0xFFE6F7CE)))
private val LogoGreen = Color(0xFF2F6B00)

/** Small label in a card's corner. With [onClick] it is a button ("+250 ml"); [onLongClick] offers a choice of amounts. */
class TilePill(
    val text: String,
    val onClick: (() -> Unit)? = null,
    val onLongClick: (() -> Unit)? = null,
    val longClickLabel: String? = null,
    val description: String? = null,
)

/** The page's main action: a big soft green card with a round arrow and the action's icon faded into the corner. */
@Composable
fun BigTile(icon: ImageVector, title: String, sub: String, modifier: Modifier = Modifier, pro: Boolean = false, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier.cardEnter().pressScale(press).clip(TileShape).background(SoftGreenCard)
            .clickable(press, ripple(), role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, null, tint = LogoGreen.copy(alpha = 0.12f),
            modifier = Modifier.align(Alignment.CenterEnd).size(118.dp).graphicsLayer { translationX = 26.dp.toPx(); translationY = -8.dp.toPx() })
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = LogoGreen, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                if (pro) { com.fitdecoded.india.ui.screens.pro.ProBadge(); Spacer(Modifier.width(6.dp)) }
                Box(Modifier.size(34.dp).clip(CircleShape).background(LogoGreen), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.CallMade, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
            Column(Modifier.padding(top = 16.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontSize = wordFit(title, 22f, tileRoom(), MaterialTheme.typography.headlineSmall), color = FDBrand.Charcoal, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Color(0xFF35511D), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * [base] sp, or less when the longest word would not fit in [room]: keeps "FitDecoded" whole on a small phone or
 * with large text. Worked out from the text itself, because cards that share a height cannot measure it first.
 */
@Composable
private fun wordFit(text: String, base: Float, room: Dp, textStyle: androidx.compose.ui.text.TextStyle): androidx.compose.ui.unit.TextUnit {
    // Measure the longest word as it will really be drawn (font, weight, phone font size), so a word like
    // "Measurements" gets a size that fits rather than breaking across lines.
    val longest = com.fitdecoded.india.ui.i18n.tr(text).split(' ').maxByOrNull { it.length }.orEmpty()
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = textStyle.copy(fontSize = base.sp)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val width = remember(longest, base, density.fontScale) { measurer.measure(longest, style, softWrap = false, maxLines = 1).size.width }
    val roomPx = with(density) { room.toPx() } * 0.92f
    return if (width <= 0 || width <= roomPx) base.sp else (base * roomPx / width).coerceAtLeast(base * 0.6f).sp
}

/** Room for text in one of two cards side by side, after page margins, the gap and the card's own padding. */
@Composable
private fun tileRoom(): Dp = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.coerceAtMost(840) - 42) / 2 - 28).dp

/** A small card: icon and optional [pill] on top, title and one line under it. [strong] is the mint version. */
@Composable
fun SmallTile(
    icon: ImageVector, title: String, sub: String, modifier: Modifier = Modifier,
    pill: TilePill? = null, strong: Boolean = false, pro: Boolean = false, onClick: () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    Column(
        modifier.cardEnter().pressScale(press).heightIn(min = 92.dp).clip(TileShape)
            .background(if (strong) FD.MintCard else FD.Card)
            .clickable(press, ripple(), role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(FD.Accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.weight(1f).widthIn(min = 4.dp))
            if (pro) com.fitdecoded.india.ui.screens.pro.ProBadge()
            if (pro && pill != null) Spacer(Modifier.width(5.dp))
            pill?.let { Pill(it) }
        }
        Column(Modifier.padding(top = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontSize = wordFit(title, 15f, tileRoom(), MaterialTheme.typography.titleSmall), color = FD.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (strong) FD.TextMuted else FD.TextFaint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(p: TilePill) {
    val shape = RoundedCornerShape(50)
    val tap = p.onClick
    Box(
        // The label stays small, but its touch area reaches the size of a normal button.
        if (tap != null) Modifier.minimumInteractiveHeight()
            .clip(shape).combinedClickable(role = Role.Button, onClick = tap, onLongClick = p.onLongClick, onLongClickLabel = p.longClickLabel)
            .semantics { p.description?.let { contentDescription = it } }
        else Modifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(shape).background(FD.AccentFill.copy(alpha = if (FD.isDark) 0.20f else 0.45f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(p.text, style = MaterialTheme.typography.labelSmall, fontSize = (12f / (androidx.compose.ui.platform.LocalDensity.current.fontScale / 1.2f).coerceAtLeast(1f)).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = FD.Accent)
        }
    }
}

/** At least 40 dp tall to touch, without making the card's top row taller than its icon needs. */
private fun Modifier.minimumInteractiveHeight(): Modifier = this.heightIn(min = 40.dp).widthIn(min = 44.dp)

@Composable
private fun Modifier.pressScale(press: MutableInteractionSource): Modifier {
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** The dark card of the start pages ("Private · data stays on phone"), with an optional green-dot [pill]. */
@Composable
fun DarkTile(icon: ImageVector, title: String, sub: String, modifier: Modifier = Modifier, pill: String? = null, onClick: (() -> Unit)? = null) {
    val press = remember { MutableInteractionSource() }
    Column(
        modifier.cardEnter().pressScale(press).heightIn(min = 92.dp).clip(TileShape).background(FDBrand.Charcoal)
            .then(if (onClick != null) Modifier.clickable(press, ripple(), role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { })
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // The pill sits at the end of the icon's line, or drops under the icon when that line is too narrow (320 dp
        // screen, text at 150%: "No ads" was cut to "No", FIT-202). A custom layout so the tile reports the stacked
        // height to BentoRow and the subtitle below isn't cut.
        IconPillRow(Modifier.fillMaxWidth()) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color(0xFFB9F36B), modifier = Modifier.size(17.dp))
            }
            pill?.let { DotPill(it) }
        }
        Column(Modifier.padding(top = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontSize = wordFit(title, 15f, tileRoom(), MaterialTheme.typography.titleSmall), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** An icon and an optional pill: on one line with the pill at the end when both fit, otherwise the pill under the icon. */
@Composable
private fun IconPillRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.roundToPx() }
    androidx.compose.ui.layout.Layout(content, modifier, object : androidx.compose.ui.layout.MeasurePolicy {
        override fun androidx.compose.ui.layout.MeasureScope.measure(
            measurables: List<androidx.compose.ui.layout.Measurable>, constraints: androidx.compose.ui.unit.Constraints,
        ): androidx.compose.ui.layout.MeasureResult {
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val icon = measurables[0].measure(loose)
            val pill = measurables.getOrNull(1)?.measure(loose)
            val width = if (constraints.hasBoundedWidth) constraints.maxWidth else icon.width + gap + (pill?.width ?: 0)
            val inline = pill == null || icon.width + gap + pill.width <= width
            val height = when {
                pill == null -> icon.height
                inline -> maxOf(icon.height, pill.height)
                else -> icon.height + gap + pill.height
            }.coerceIn(constraints.minHeight, constraints.maxHeight)
            return layout(width, height) {
                if (pill == null) { icon.place(0, (height - icon.height) / 2); return@layout }
                if (inline) {
                    val line = maxOf(icon.height, pill.height)
                    icon.place(0, (line - icon.height) / 2)
                    pill.place(width - pill.width, (line - pill.height) / 2)
                } else {
                    icon.place(0, 0)
                    pill.place(0, icon.height + gap)
                }
            }
        }

        private fun h(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int): Int {
            val icon = measurables[0]; val pill = measurables.getOrNull(1)
            val ih = icon.minIntrinsicHeight(width)
            if (pill == null) return ih
            val fits = icon.maxIntrinsicWidth(ih) + gap + pill.maxIntrinsicWidth(Int.MAX_VALUE) <= width
            val ph = pill.minIntrinsicHeight(width)
            return if (fits) maxOf(ih, ph) else ih + gap + ph
        }
        private fun w(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>): Int =
            measurables.sumOf { it.maxIntrinsicWidth(Int.MAX_VALUE) } + if (measurables.size > 1) gap else 0

        override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int) = h(measurables, width)
        override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int) = h(measurables, width)
        override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int) =
            measurables.maxOf { it.minIntrinsicWidth(height) }
        override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int) = w(measurables)
    })
}

/** "● Popular": a small dark pill with a green dot, for dark cards. */
@Composable
private fun DotPill(text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFB9F36B)))
        Spacer(Modifier.width(5.dp))
        // 2 lines: wider than the whole tile at 320 dp with text at 150% ("New phone" showed as "New").
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A card that can be picked (goals in setup). Picked: soft green with a tick in a dark circle; not picked: white with an
 * empty circle, so the choice shows by shape as well as colour. Read by TalkBack as a checkbox.
 */
@Composable
fun SelectTile(icon: ImageVector, title: String, sub: String, selected: Boolean, modifier: Modifier = Modifier, pill: String? = null, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier.pressScale(press).heightIn(min = 104.dp).clip(TileShape)
            .then(if (selected) Modifier.background(SoftGreenCard) else Modifier.background(FD.Card))
            .toggleable(selected, press, ripple(), role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (selected) Color.White else FD.Accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (selected) LogoGreen else FD.Accent, modifier = Modifier.size(17.dp))
                }
                // The pill gets only the room left between icon and tick, so the tick keeps its full size on narrow
                // screens and large text (FIT-202, checked at 320 dp with text at 150%).
                Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterEnd) {
                    pill?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = if (selected) LogoGreen else FD.Accent)
                    }
                }
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(if (selected) LogoGreen else Color.Transparent)
                        .then(if (selected) Modifier else Modifier.border(1.5.dp, FD.TextFaint, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) { if (selected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            }
            Column(Modifier.padding(top = 8.dp)) {
                // 3 lines and line spacing that shrinks with the text: at 320 dp with text at 150% "Healthy weight gain"
                // was cut and shrunk titles like "Body recomposition" had wide gaps between lines (FIT-202).
                val titleSize = wordFit(title, 15f, tileRoom(), MaterialTheme.typography.titleSmall)
                Text(title, style = MaterialTheme.typography.titleSmall, fontSize = titleSize, lineHeight = titleSize * 1.25f,
                    color = if (selected) FDBrand.Charcoal else FD.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = if (selected) Color(0xFF35511D) else FD.TextFaint, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The big card beside a column of two small ones, all lining up top and bottom. */
@Composable
fun BentoTop(modifier: Modifier = Modifier, big: @Composable (Modifier) -> Unit, top: @Composable (Modifier) -> Unit, bottom: @Composable (Modifier) -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BentoGap)) {
        big(Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
            top(Modifier.fillMaxWidth().weight(1f))
            bottom(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Two small cards side by side, the same height. */
@Composable
fun BentoRow(modifier: Modifier = Modifier, left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BentoGap)) {
        left(Modifier.weight(1f).fillMaxHeight())
        right(Modifier.weight(1f).fillMaxHeight())
    }
}

/** One round icon with a label in an [IconGrid]. [note] is a second line ("420 kcal"); [pro] shows the PRO badge. */
class GridItem(
    val icon: ImageVector, val label: String, val note: String? = null, val noteAccent: Boolean = false,
    val pro: Boolean = false, val description: String? = null, val onClick: () -> Unit,
)

/** Round icons with labels, up to [columns] to a row, inside one white card. */
@Composable
fun IconGrid(items: List<GridItem>, modifier: Modifier = Modifier, columns: Int = 4) {
    BoxWithConstraints(modifier.cardEnter().fillMaxWidth().clip(TileShape).background(FD.Card).padding(horizontal = 6.dp, vertical = 8.dp)) {
        // Fewer to a row when a label like "Supplements" would not fit its cell.
        val cell = 68.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val fit = (maxWidth / cell).toInt().coerceIn(2, columns.coerceAtLeast(2))
        val perRow = if (fit < columns && items.size == fit + 1) (items.size + 1) / 2 else fit
        val room = maxWidth / perRow - 4.dp
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { IconCell(it, room, Modifier.weight(1f)) }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun IconCell(item: GridItem, room: Dp, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = item.onClick)
            .then(item.description?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            RoundIcon(item.icon, 42.dp)
            if (item.pro) com.fitdecoded.india.ui.screens.pro.ProBadge(Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(5.dp))
        Text(item.label, style = MaterialTheme.typography.labelSmall, fontSize = wordFit(item.label, 11.5f, room, MaterialTheme.typography.labelSmall), letterSpacing = 0.sp, color = FD.Text,
            maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        item.note?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, fontSize = wordFit(it, 11.5f, room, MaterialTheme.typography.labelSmall), letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (item.noteAccent) FD.Accent else FD.TextFaint, fontWeight = if (item.noteAccent) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

/** An icon in a pale circle, as used in grids and lists. */
@Composable
fun RoundIcon(icon: ImageVector, size: Dp = 38.dp, tint: Color = FD.Text) {
    Box(Modifier.size(size).clip(CircleShape).background(FD.CardRaised), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

/** Several rows in one card, with a thin line between them. */
@Composable
fun ListCard(rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    Column(modifier.cardEnter().fillMaxWidth().clip(TileShape).background(FD.Card)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) RowDivider()
            row()
        }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = FD.Border.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 14.dp))

/**
 * A section that folds: closed it is one row with a name and a short summary, and a tap on the row shows [content]
 * under it. Keeps long pages short without another row of tabs.
 */
@Composable
fun FoldCard(
    icon: ImageVector, title: String, sub: String?, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.cardEnter().fillMaxWidth().clip(TileShape).background(FD.Card)) {
        // The click sits here and not on the row, so TalkBack reads the name, the summary and open or closed as one item.
        Box(Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open", onClick = onToggle)
            .semantics { heading(); stateDescription = if (open) "Expanded" else "Collapsed" }) {
            ListRow(icon, title, sub, trailing = { Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = FD.TextMuted) })
        }
        if (open) content()
    }
}

/** Rows inside an open [FoldCard], with a thin line above each. */
@Composable
fun FoldRows(rows: List<@Composable () -> Unit>) = rows.forEach { row -> RowDivider(); row() }

/** A row in a [ListCard]: round icon, title, one line, and a value, button or arrow at the end. */
@Composable
fun ListRow(
    icon: ImageVector, title: String, sub: String? = null, tint: Color = FD.Text,
    trailing: @Composable () -> Unit = { Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint) }, onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(icon, 38.dp, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // Room for large text and longer languages on a 320 dp phone; only very long names a user typed are cut.
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

/** Small lime button for the end of a row ("Take", "Try"). */
@Composable
fun LimeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(14.dp)).background(FD.AccentFill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = FD.OnAccentFill, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** One row of thin bars: label, bar, "38/164 g". [note] is a short line under them. */
@Composable
fun MacroStrip(items: List<Triple<String, Double, Double?>>, modifier: Modifier = Modifier, note: String? = null, noteColor: Color = FD.TextFaint, onClick: (() -> Unit)? = null) {
    Column(
        modifier.cardEnter().fillMaxWidth().clip(TileShape).background(FD.Card)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        // Two to a row with large text, four otherwise.
        val perRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(perRow).forEach { part ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    part.forEach { (label, value, target) -> MacroBar(label, value, target, Modifier.weight(1f)) }
                }
            }
        }
        if (!note.isNullOrBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = noteColor, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun MacroBar(label: String, value: Double, target: Double?, modifier: Modifier) {
    val frac = if (target == null || target <= 0) 0f else (value / target).toFloat()
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.sp, color = FD.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(FD.Border)) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(if (frac > 1.1f) FD.Warning else FD.Bar))
        }
        Spacer(Modifier.height(4.dp))
        Text(if (target != null) "${value.toInt()}/${target.toInt()} g" else "${value.toInt()} g", style = MaterialTheme.typography.bodySmall,
            fontSize = 12.sp, color = FD.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
