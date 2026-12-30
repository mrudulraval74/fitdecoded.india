package com.fitdecoded.india.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Turns days like pages of a book. Only the parts of the page inside [DayPages] move: the next day sits right beside
 * the current one and both follow the finger, so there is never an empty or faded moment (that looked like blinking).
 * Several [DayPages] can share one DaySlide and move together.
 */
@Stable
class DaySlide(start: Long, private val scope: CoroutineScope) {
    /** The day resting on the page. */
    internal var base by mutableLongStateOf(start); private set
    /** The day beside it while something moves, on the right ([side] 1) or the left (-1). */
    internal var beside by mutableStateOf<Long?>(null); private set
    internal var side by mutableIntStateOf(0); private set
    /** How far [base] is from its place, in pixels. */
    internal var x by mutableFloatStateOf(0f); private set
    internal var width by mutableFloatStateOf(1080f)

    private var job: Job? = null
    private var arriving = false // the day beside is on its way in
    private var fling = 0f

    /** Stops where it is. A day on its way in counts as the current one, so quick swipes carry on from it. */
    internal fun grab() {
        job?.cancel()
        val next = beside
        if (arriving && next != null) { val old = base; base = next; x += side * width; beside = old; side = -side }
        arriving = false
    }

    internal fun dragBy(dx: Float, lastDay: Long) {
        val blocked = x + dx < 0 && base >= lastDay
        x = (x + if (blocked) dx * 0.2f else dx).coerceIn(-width, width)
        val s = -sign(x).toInt()
        if (s != 0 && s != side) { side = s; beside = (base + s).takeIf { it <= lastDay } }
    }

    /** The day to open when the finger lifts, or null to slide back. A quick flick needs less travel. */
    internal fun release(velocity: Float, flick: Float): Long? {
        val next = beside
        val toward = -side * velocity
        if (next != null && toward > -flick && (abs(x) > width * 0.3f || toward > flick)) { fling = velocity; return next }
        settle()
        return null
    }

    internal fun settle() { run(0f) { beside = null; side = 0 } }

    internal fun moveTo(day: Long) {
        if (day == beside && arriving) return
        if (arriving) grab()
        if (day == base) { settle(); return }
        val s = if (day > base) 1 else -1
        if (x * s > 0) x = 0f
        side = s; beside = day; arriving = true
        run(-s * width) { base = day; x = 0f; beside = null; side = 0; arriving = false }
    }

    private fun run(to: Float, done: () -> Unit) {
        job?.cancel()
        val v = fling; fling = 0f
        job = scope.launch {
            animate(x, to, v, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f, visibilityThreshold = 1f)) { value, _ -> x = value.coerceIn(-width, width) }
            done()
        }
    }
}

/** Follows [day] however it changes: a swipe, an arrow, midnight or another page. */
@Composable
fun rememberDaySlide(day: Long): DaySlide {
    val scope = rememberCoroutineScope()
    val slide = remember { DaySlide(day, scope) }
    LaunchedEffect(day) { slide.moveTo(day) }
    return slide
}

/** Lets a sideways swipe anywhere on this area turn the day, never past [lastDay]. */
fun Modifier.swipeDays(slide: DaySlide, lastDay: Long, onPick: (Long) -> Unit): Modifier = composed {
    val last by rememberUpdatedState(lastDay)
    val pick by rememberUpdatedState(onPick)
    val haptics = LocalHapticFeedback.current
    onSizeChanged { slide.width = it.width.toFloat() }.pointerInput(slide) {
        val tracker = VelocityTracker()
        val flick = 400.dp.toPx()
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking(); slide.grab() },
            onDragCancel = { slide.settle() },
            onDragEnd = { slide.release(tracker.calculateVelocity().x, flick)?.let { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick(it) } },
        ) { change, dx ->
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            slide.dragBy(dx, last)
        }
    }
}

/** A part of the page that belongs to one day. Its height changes smoothly between a full and an empty day. */
@Composable
fun DayPages(slide: DaySlide, content: @Composable (Long) -> Unit) {
    val days = listOfNotNull(slide.base, slide.beside)
    Layout({ days.forEach { d -> key(d) { Box { content(d) } } } }) { parts, constraints ->
        val pages = parts.map { it.measure(constraints.copy(minHeight = 0)) }
        val now = pages[0]; val next = pages.getOrNull(1)
        val moved = (abs(slide.x) / slide.width).coerceIn(0f, 1f)
        val h = if (next == null) now.height else (now.height + (next.height - now.height) * moved).toInt()
        layout(constraints.maxWidth, h) {
            // The page leaving steps back a little and the one arriving comes forward.
            now.placeWithLayer(0, 0) { translationX = slide.x; val s = 1f - 0.05f * (abs(slide.x) / slide.width).coerceIn(0f, 1f); scaleX = s; scaleY = s }
            next?.placeWithLayer(0, 0) {
                val at = slide.x + slide.side * slide.width
                translationX = at; val s = 1f - 0.05f * (abs(at) / slide.width).coerceIn(0f, 1f); scaleX = s; scaleY = s
            }
        }
    }
}

/** The day's name, which rolls in the direction the days move. */
@Composable
fun DayName(day: Long, style: TextStyle, color: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    AnimatedContent(day, modifier, transitionSpec = {
        val dir = if (targetState > initialState) 1 else -1
        (slideInHorizontally { dir * it / 2 } + fadeIn()).togetherWith(slideOutHorizontally { -dir * it / 2 } + fadeOut()).using(SizeTransform(clip = false))
    }, label = "day name") { d -> Text(Dates.relative(d), style = style, color = color, maxLines = 1) }
}

/** Names the day for a moment after it changes, wherever the page is scrolled to. */
@Composable
fun DayChangedLabel(day: Long, modifier: Modifier = Modifier) {
    var last by remember { mutableLongStateOf(day) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        if (day == last) { show = false; return@LaunchedEffect }
        last = day; show = true
        kotlinx.coroutines.delay(1500)
        show = false
    }
    AnimatedVisibility(show, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        Surface(shape = RoundedCornerShape(24.dp), color = FD.Strong, contentColor = FD.OnStrong,
            border = BorderStroke(1.dp, FD.OnStrong.copy(alpha = 0.3f)), shadowElevation = 6.dp) {
            DayName(day, MaterialTheme.typography.titleMedium, FD.OnStrong, Modifier.padding(horizontal = 20.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
