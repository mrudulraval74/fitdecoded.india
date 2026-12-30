package com.fitdecoded.india.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

/**
 * Swipe sideways on this area: right for [onPrevious], left for [onNext] (pass null to disable a direction).
 * Used for days, report periods, tabs and photos. Rows that scroll sideways themselves keep their own swipes.
 * With [follow], the area moves with the finger (and only stretches a little where there's nothing more), then
 * springs back, so it's clear a swipe is being taken. With [slide], only the parts marked [DaySlide.content] move.
 */
fun Modifier.swipeSideways(onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, follow: Boolean = false, slide: DaySlide? = null): Modifier = composed {
    val prev by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val haptics = LocalHapticFeedback.current
    val maxThreshold = with(LocalDensity.current) { 80.dp.toPx() }
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun settle() { if (follow) scope.launch { offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 520f)) } }
    pointerInput(Unit) {
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onDragCancel = { settle(); slide?.settle() },
            onDragEnd = {
                // A narrow strip needs less travel than a whole page.
                val threshold = minOf(maxThreshold, size.width * 0.18f)
                val action = when {
                    dragged > threshold -> prev
                    dragged < -threshold -> next
                    else -> null
                }
                if (action != null) { action(); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                else slide?.settle()
                settle()
            },
        ) { change, dx ->
            dragged += dx; change.consume()
            val open = if (dragged > 0) prev != null else next != null
            slide?.drag(dragged * if (open) 0.6f else 0.12f)
            if (follow) {
                scope.launch { offset.snapTo(dragged * if (open) 0.45f else 0.12f) }
            }
        }
    }.then(if (follow) Modifier.graphicsLayer { translationX = offset.value } else Modifier)
        .then(if (slide != null) Modifier.onSizeChanged { slide.width = it.width.toFloat() } else Modifier)
}

/**
 * Slides the content in when [key] changes: from the right for a later key (next day or week), from the left for
 * an earlier one, with a short fade, so a change made by a swipe or an arrow is easy to see.
 */
fun Modifier.slideOnChange(key: Long): Modifier = composed {
    val current by rememberUpdatedState(key)
    var shown by remember { mutableLongStateOf(key) }
    var dir by remember { mutableFloatStateOf(0f) }
    val shift = remember { androidx.compose.animation.core.Animatable(0f) }
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }
    val px = with(LocalDensity.current) { 64.dp.toPx() }
    LaunchedEffect(key) {
        if (key == shown) return@LaunchedEffect
        dir = if (key > shown) 1f else -1f
        shift.snapTo(dir * px); fade.snapTo(0.2f)
        shown = key
        launch { fade.animateTo(1f, androidx.compose.animation.core.tween(240)) }
        shift.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f))
    }
    graphicsLayer {
        // Until the animation starts, keep the new content off to the side, so it never flashes in place first.
        if (current != shown) { translationX = (if (current > shown) 1f else -1f) * px; alpha = 0.2f }
        else { translationX = shift.value; alpha = fade.value }
    }
}

/**
 * Moves only the parts of a page that belong to one day, so the header and buttons stay still. The old day slides
 * right out, the day changes while nothing is showing, and the new one slides in from the other side. Nothing fades:
 * fading the whole page looked like the app was blinking.
 */
@Stable
class DaySlide(private val scope: kotlinx.coroutines.CoroutineScope) {
    private val shift = androidx.compose.animation.core.Animatable(0f)
    private var job: kotlinx.coroutines.Job? = null
    private var pending: (() -> Unit)? = null
    internal var width = 1080f

    /** Put this on each part that shows the day. */
    val content: Modifier = Modifier.graphicsLayer { translationX = shift.value }

    internal fun drag(to: Float) { applyPending(); job?.cancel(); job = scope.launch { shift.snapTo(to) } }

    internal fun settle() { job?.cancel(); job = scope.launch { shift.animateTo(0f, androidx.compose.animation.core.tween(180)) } }

    /** [dir] is 1 for a later day and -1 for an earlier one; [change] picks the day. Quick repeats each still count. */
    fun go(dir: Int, change: () -> Unit) {
        applyPending()
        pending = change
        job?.cancel()
        job = scope.launch {
            shift.animateTo(-dir * width, androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            applyPending()
            kotlinx.coroutines.delay(60) // the new day's entries load while nothing is on screen
            shift.snapTo(dir * width)
            shift.animateTo(0f, androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        }
    }

    private fun applyPending() { pending?.let { pending = null; it() } }
}

@Composable
fun rememberDaySlide(): DaySlide { val scope = rememberCoroutineScope(); return remember { DaySlide(scope) } }

/** Names the day for a moment after it changes, wherever the page is scrolled to. */
@Composable
fun DayChangedLabel(day: Long, modifier: Modifier = Modifier) {
    var last by remember { mutableLongStateOf(day) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        if (day == last) return@LaunchedEffect
        last = day; show = true
        kotlinx.coroutines.delay(1500)
        show = false
    }
    androidx.compose.animation.AnimatedVisibility(show, modifier, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp), color = FD.Strong, contentColor = FD.OnStrong,
            border = androidx.compose.foundation.BorderStroke(1.dp, FD.OnStrong.copy(alpha = 0.3f)), shadowElevation = 6.dp) {
            com.fitdecoded.india.ui.i18n.Text(com.fitdecoded.india.util.Dates.relative(day),
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        }
    }
}

/** Swipe sideways to move between [tabs]: left for the next tab, right for the previous one. */
fun <T> Modifier.swipeTabs(tabs: List<T>, current: T, onSelect: (T) -> Unit): Modifier {
    val i = tabs.indexOf(current)
    return swipeSideways(
        onPrevious = { if (i > 0) onSelect(tabs[i - 1]) },
        onNext = { if (i in 0 until tabs.lastIndex) onSelect(tabs[i + 1]) },
    )
}

/**
 * Asks "Delete [what]?" before running a delete. Every swipe-to-delete and one-tap delete button goes through this,
 * so an accidental swipe or tap never removes anything on its own.
 */
@Composable
fun DeleteConfirm(what: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog("Delete $what?", "It is removed from the app. Your other entries stay as they are.", "Delete", onConfirm, onDismiss, destructive = true)
}

/** A delete icon button that asks first. */
@Composable
fun ConfirmDeleteButton(
    what: String,
    onDelete: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.DeleteOutline,
    tint: androidx.compose.ui.graphics.Color = FD.TextFaint,
    description: String = "Delete $what",
) {
    var asking by remember { mutableStateOf(false) }
    androidx.compose.material3.IconButton({ asking = true }) { Icon(icon, description, tint = tint) }
    if (asking) DeleteConfirm(what, onDelete) { asking = false }
}

/**
 * Swipe a row left to delete it. The row snaps back and asks "Delete [what]?" first; the data change then removes it.
 * Pass confirm = false only when [onDelete] opens the screen's own confirmation dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(onDelete: () -> Unit, modifier: Modifier = Modifier, shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), what: String = "this entry", confirm: Boolean = true, content: @Composable () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val delete by rememberUpdatedState(onDelete)
    var asking by remember { mutableStateOf(false) }
    val once = remember { OncePerTouch() }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v == SwipeToDismissBoxValue.EndToStart && once.take()) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); if (confirm) asking = true else delete() }
        false
    }, positionalThreshold = { it * 0.4f })
    if (asking) DeleteConfirm(what, onDelete) { asking = false }
    SwipeToDismissBox(
        state, modifier = modifier.then(once.modifier), enableDismissFromStartToEnd = false,
        backgroundContent = {
            // Only while a swipe is under way: drawn all the time, the red showed through rows as they faded in on scroll.
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(Modifier.fillMaxSize().clip(shape).background(FD.Error.copy(alpha = 0.85f)).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                    Icon(Icons.Default.Delete, "Delete", tint = FD.Bg)
                }
            }
        },
    ) { content() }
}

/**
 * One action per touch: the swipe box can ask to confirm the same swipe more than once, and a second call would undo
 * the first (a set ticked and unticked again). [take] is true only the first time after a finger goes down.
 */
private class OncePerTouch {
    private var used = false
    fun take(): Boolean = !used.also { used = true }
    val modifier = Modifier.pointerInput(this) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            used = false
        }
    }
}

/** Swipe right for [onRight] (e.g. tick a set done) and left for [onLeft] (e.g. delete it). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeBothWays(onRight: () -> Unit, onLeft: () -> Unit, rightDone: Boolean = false, modifier: Modifier = Modifier, leftWhat: String = "this set", content: @Composable () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val right by rememberUpdatedState(onRight)
    var asking by remember { mutableStateOf(false) }
    val once = remember { OncePerTouch() }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v != SwipeToDismissBoxValue.Settled && once.take()) when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); right() }
            // Left is a delete, so it asks first.
            SwipeToDismissBoxValue.EndToStart -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); asking = true }
            else -> {}
        }
        false
    }, positionalThreshold = { it * 0.35f })
    if (asking) DeleteConfirm(leftWhat, onLeft) { asking = false }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    SwipeToDismissBox(
        state, modifier = modifier.then(once.modifier),
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) Box(
                Modifier.fillMaxSize().clip(shape).background(if (toRight) FD.Accent.copy(alpha = 0.85f) else FD.Error.copy(alpha = 0.85f)).padding(horizontal = 16.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (toRight) Icon(Icons.Default.Check, if (rightDone) "Mark not done" else "Mark done", tint = FD.Bg)
                else Icon(Icons.Default.Delete, "Delete", tint = FD.Bg)
            }
        },
    ) { content() }
}

/** Pinch to zoom (up to 4×), drag to pan while zoomed, double-tap to zoom in or reset. Resets when [key] changes. */
fun Modifier.zoomable(key: Any?): Modifier = composed {
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 4f)
        offset = if (scale == 1f) Offset.Zero else offset + pan * scale
    }
    this
        .pointerInput(key) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f }) }
        // Only claim one-finger drags while zoomed, so the page still scrolls and swipes normally at 1×.
        .transformable(state, canPan = { scale > 1f })
        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }
}
