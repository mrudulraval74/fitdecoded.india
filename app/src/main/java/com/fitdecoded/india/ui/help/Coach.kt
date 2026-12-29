package com.fitdecoded.india.ui.help

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.components.PrimaryButton
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import kotlin.math.roundToInt

/**
 * Game-style guided tour: the screen dims, a glowing spotlight sits on the real button, a pointer says what to
 * do with it and a card explains what happens. "Next" (or a tap on the spotlight) moves on; "Skip" ends it.
 *
 * Screens mark what can be pointed at with [coachTarget]; a step whose target isn't on screen is skipped.
 */
object CoachTargets {
    internal val bounds = mutableStateMapOf<String, Rect>()
}

/** Lets the guided tour point at this element as [id]. */
fun Modifier.coachTarget(id: String): Modifier = composed {
    // Forget the place when the element leaves the screen, so the tour never points at an old position.
    DisposableEffect(id) { onDispose { CoachTargets.bounds.remove(id) } }
    onGloballyPositioned { CoachTargets.bounds[id] = it.boundsInWindow() }
}

/** The picture slides of the old tour, opened from the App guide. */
object TourRequests {
    val slides = mutableStateOf(false)
    /** The first-day tour is on screen (tourSeen is already true by then), so Today can hold back the First week card. */
    val coachOpen = mutableStateOf(false)
}

/** One step: what to point at ([target], or null for a card in the middle), what it is, what to do and what happens. */
data class CoachStep(val target: String?, val title: String, val text: String, val hint: String? = null)

/** The first-day tour of the main screen and bottom bar. */
val firstDaySteps = listOf(
    CoachStep(null, "Welcome to FitDecoded", "A quick tour of where everything is. It takes 30 seconds, and you can skip it at any time."),
    CoachStep("week", "Your week", "Each day shows a dot when you've logged food. Tap a day to see its food, workout, water and steps. Swipe left or right to see other weeks.",
        "Swipe or tap a day"),
    CoachStep("log", "Log anything", "The + button is the fastest way to add water, a meal, your weight, a workout or a supplement. One tap saves, and Undo is always there.",
        "Tap + to log"),
    CoachStep("tab_food", "Food", "Search Indian foods, scan a packet's barcode or snap your plate. Calories and protein add up for you, meal by meal.",
        "Tap Food"),
    CoachStep("tab_train", "Train", "Today's workout from your plan. Tap Start, then tick each set as you go. Rest timers run on their own.",
        "Tap Train"),
    CoachStep("tab_you", "You", "Your weight trend, photos, health tools, reminders and settings.",
        "Tap You"),
    CoachStep(null, "You're ready", "Start with something small: log a glass of water or your next meal. You can replay this tour any time from the App guide."),
)

@Composable
fun CoachTour(steps: List<CoachStep>, onDone: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    // Steps whose button isn't on screen right now are left out.
    val shown = steps.filter { it.target == null || CoachTargets.bounds[it.target]?.let { r -> r.width > 0 && r.height > 0 } == true }
    if (shown.isEmpty()) { LaunchedEffect(Unit) { onDone() }; return }
    val step = shown[index.coerceIn(0, shown.lastIndex)]
    val last = index >= shown.lastIndex
    fun next() { if (last) onDone() else index++ }

    var origin by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(Size.Zero) }
    val density = LocalDensity.current
    val pad = with(density) { 8.dp.toPx() }
    val target = step.target?.let { CoachTargets.bounds[it] }?.translate(-origin.x, -origin.y)?.inflate(pad)
    // The spotlight glides from one button to the next; a centred card has no spotlight.
    val springy = spring<Float>(dampingRatio = 0.8f, stiffness = 260f)
    val l by animateFloatAsState(target?.left ?: (boxSize.width / 2), springy, label = "l")
    val t by animateFloatAsState(target?.top ?: (boxSize.height / 2), springy, label = "t")
    val r by animateFloatAsState(target?.right ?: (boxSize.width / 2), springy, label = "r")
    val b by animateFloatAsState(target?.bottom ?: (boxSize.height / 2), springy, label = "b")
    val dim by animateFloatAsState(if (boxSize == Size.Zero) 0f else 0.78f, tween(350), label = "dim")
    val pulse = rememberInfiniteTransition(label = "pulse")
    val ring by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "ring")
    val bob by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val spot = Rect(l, t, r, b)
    val corner = with(density) { 18.dp.toPx() }
    val accent = FD.Accent

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); boxSize = Size(it.size.width.toFloat(), it.size.height.toFloat()) }
            // Nothing behind the tour can be tapped; a tap on the spotlight counts as "Next".
            .pointerInput(step, spot) { detectTapGestures { p -> if (target != null && spot.contains(p)) next() } },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = dim))
            if (target != null) {
                drawRoundRect(Color.Transparent, spot.topLeft, spot.size, CornerRadius(corner), blendMode = BlendMode.Clear)
                drawRoundRect(accent, spot.topLeft, spot.size, CornerRadius(corner), style = Stroke(width = 3.dp.toPx()))
                // A ring that keeps growing out of the spotlight and fading, like a game's "tap here".
                val grow = 14.dp.toPx() * ring
                drawRoundRect(accent.copy(alpha = (1f - ring) * 0.7f), Offset(spot.left - grow, spot.top - grow),
                    Size(spot.width + grow * 2, spot.height + grow * 2), CornerRadius(corner + grow), style = Stroke(width = 2.dp.toPx()))
            }
        }

        // The pointer: a bouncing hand with what to do, on the side of the spotlight with more room.
        if (target != null && step.hint != null) {
            val below = spot.center.y < boxSize.height / 2
            val bounce = with(density) { 8.dp.toPx() } * bob * (if (below) 1f else -1f)
            var hintH by remember(step) { mutableIntStateOf(0) }
            var hintW by remember(step) { mutableIntStateOf(0) }
            val x = (spot.center.x - hintW / 2f).coerceIn(with(density) { 12.dp.toPx() }, boxSize.width - hintW - with(density) { 12.dp.toPx() })
            val y = if (below) spot.bottom + with(density) { 10.dp.toPx() } + bounce else spot.top - hintH - with(density) { 10.dp.toPx() } + bounce
            Row(
                Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .onGloballyPositioned { hintH = it.size.height; hintW = it.size.width }
                    .clip(CircleShape).background(accent).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.TouchApp, null, tint = FD.OnAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(step.hint, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FD.OnAccent)
            }
        }

        // The card: at the top when the spotlight is low on the screen, at the bottom when it's high, centred otherwise.
        val align = when {
            target == null -> Alignment.Center
            spot.center.y > boxSize.height / 2 -> Alignment.TopCenter
            else -> Alignment.BottomCenter
        }
        Column(
            Modifier.align(align).statusBarsPadding().navigationBarsPadding().padding(16.dp).widthIn(max = 480.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(FD.Panel).padding(18.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1} of ${shown.size}", style = MaterialTheme.typography.labelMedium, color = FD.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                // Progress dots
                shown.indices.forEach { i ->
                    Box(Modifier.padding(start = 4.dp).size(if (i == index) 18.dp else 6.dp, 6.dp).clip(CircleShape)
                        .background(if (i <= index) FD.Accent else FD.Border))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(step.text, style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!last) TextButton(onDone) { Text("Skip tour", color = FD.TextMuted) }
                if (index > 0) TextButton({ index-- }) { Text("Back", color = FD.TextMuted) }
                Spacer(Modifier.weight(1f))
                PrimaryButton(if (last) "Let's go" else if (index == 0) "Show me" else "Next", { next() })
            }
        }
    }
}
