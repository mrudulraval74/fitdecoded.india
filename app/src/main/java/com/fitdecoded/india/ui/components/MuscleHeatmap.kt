package com.fitdecoded.india.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD

/** Normalized muscle-region hitbox (0..1 space inside a single body panel) for front & back tap detection. */
private data class MuscleRegion(
    val muscle: String,
    val isFront: Boolean,
    val rects: List<Rect>,
    val cornerRadius: Float = 0.03f,
)

private val BODY_REGIONS = listOf(
    // Front regions (x in 0..1 of panel width, y in 0..1 of panel height)
    MuscleRegion("Shoulders", isFront = true, listOf(Rect(0.18f, 0.20f, 0.31f, 0.30f), Rect(0.69f, 0.20f, 0.82f, 0.30f))),
    MuscleRegion("Chest", isFront = true, listOf(Rect(0.32f, 0.22f, 0.49f, 0.33f), Rect(0.51f, 0.22f, 0.68f, 0.33f))),
    MuscleRegion("Biceps", isFront = true, listOf(Rect(0.16f, 0.31f, 0.28f, 0.43f), Rect(0.72f, 0.31f, 0.84f, 0.43f))),
    MuscleRegion("Abs", isFront = true, listOf(Rect(0.35f, 0.34f, 0.65f, 0.51f))),
    MuscleRegion("Forearms", isFront = true, listOf(Rect(0.13f, 0.44f, 0.25f, 0.56f), Rect(0.75f, 0.44f, 0.87f, 0.56f))),
    MuscleRegion("Quadriceps", isFront = true, listOf(Rect(0.31f, 0.53f, 0.48f, 0.74f), Rect(0.52f, 0.53f, 0.69f, 0.74f))),
    MuscleRegion("Calves", isFront = true, listOf(Rect(0.33f, 0.76f, 0.46f, 0.90f), Rect(0.54f, 0.76f, 0.67f, 0.90f))),
    // Back regions
    MuscleRegion("Shoulders", isFront = false, listOf(Rect(0.18f, 0.20f, 0.31f, 0.30f), Rect(0.69f, 0.20f, 0.82f, 0.30f))),
    MuscleRegion("Back", isFront = false, listOf(Rect(0.32f, 0.22f, 0.68f, 0.47f))),
    MuscleRegion("Triceps", isFront = false, listOf(Rect(0.16f, 0.31f, 0.28f, 0.43f), Rect(0.72f, 0.31f, 0.84f, 0.43f))),
    MuscleRegion("Forearms", isFront = false, listOf(Rect(0.13f, 0.44f, 0.25f, 0.56f), Rect(0.75f, 0.44f, 0.87f, 0.56f))),
    MuscleRegion("Glutes", isFront = false, listOf(Rect(0.31f, 0.48f, 0.49f, 0.59f), Rect(0.51f, 0.48f, 0.69f, 0.59f))),
    MuscleRegion("Hamstrings", isFront = false, listOf(Rect(0.31f, 0.60f, 0.48f, 0.75f), Rect(0.52f, 0.60f, 0.69f, 0.75f))),
    MuscleRegion("Calves", isFront = false, listOf(Rect(0.32f, 0.77f, 0.47f, 0.91f), Rect(0.53f, 0.77f, 0.68f, 0.91f))),
)

/** Width / height of one figure's drawing area. Fixed, so the body never stretches with the screen. */
internal const val FIGURE_ASPECT = 0.62f

/** The largest [FIGURE_ASPECT] area that fits in one half (front or back) of the picture, centred in it. */
internal fun figureFrame(panelLeft: Float, panelW: Float, panelH: Float): Rect {
    val w = minOf(panelW, panelH * FIGURE_ASPECT)
    val h = w / FIGURE_ASPECT
    return Rect(Offset(panelLeft + (panelW - w) / 2f, (panelH - h) / 2f), Size(w, h))
}

/** Convenience overload for weekly hard-set counts per muscle (normalizes 0..20+ sets into 0..1 intensity). */
@JvmName("MuscleHeatmapFromSets")
@Composable
fun MuscleHeatmap(
    muscleSets: Map<String, Int>,
    selectedMuscle: String? = null,
    onSelectMuscle: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scores = remember(muscleSets) {
        muscleSets.mapValues { (_, sets) -> (sets / 20f).coerceIn(0f, 1f) }
    }
    MuscleHeatmap(
        muscleScores = scores,
        selectedMuscle = selectedMuscle,
        onSelectMuscle = onSelectMuscle,
        warnOnHigh = false,
        showLegend = true,
        modifier = modifier,
    )
}

/**
 * Interactive anatomical front & back muscle heatmap.
 *
 * [muscleScores] maps muscle group names (e.g. "Chest", "Back", "Quadriceps") to normalized 0..1 intensity
 * (0 = untrained/recovered, 1 = high weekly sets or soreness). Null/absent entries render in muted surface tone.
 */
@Composable
fun MuscleHeatmap(
    muscleSets: Map<String, Int>,
    targetWeeklySets: Int = 14,
    selectedMuscle: String? = null,
    onSelectMuscle: ((String) -> Unit)? = null,
    warnOnHigh: Boolean = false,
    showLegend: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val denom = targetWeeklySets.coerceAtLeast(1).toFloat()
    val scores = remember(muscleSets, denom) { muscleSets.mapValues { (_, n) -> (n / denom).coerceIn(0f, 1f) } }
    MuscleHeatmap(scores, selectedMuscle, onSelectMuscle, warnOnHigh, showLegend, modifier)
}

@Composable
@JvmName("MuscleHeatmapScores")
fun MuscleHeatmap(
    muscleScores: Map<String, Float>,
    selectedMuscle: String? = null,
    onSelectMuscle: ((String) -> Unit)? = null,
    warnOnHigh: Boolean = false,
    showLegend: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val normScores = remember(muscleScores) {
        buildMap {
            muscleScores.forEach { (k, v) -> put(k.lowercase(), v.coerceIn(0f, 1f)) }
            // Alias "core" -> "abs" so either label lights up the torso core block
            val core = get("core")
            val abs = get("abs")
            if (abs == null && core != null) put("abs", core)
        }
    }

    val colors = heatPalette(warnOnHigh)
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isTablet) 380.dp else 260.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.panel)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier
                    .widthIn(max = MAX_FIGURES_WIDTH)
                    .fillMaxSize()
                    .then(
                        if (onSelectMuscle != null) {
                            Modifier.pointerInput(onSelectMuscle) {
                                detectTapGestures { offset ->
                                    val halfW = size.width / 2f
                                    val isFront = offset.x < halfW
                                    val frame = figureFrame(if (isFront) 0f else halfW, halfW, size.height.toFloat())
                                    val nx = (offset.x - frame.left) / frame.width
                                    val ny = (offset.y - frame.top) / frame.height
                                    val hit = BODY_REGIONS.firstOrNull { reg ->
                                        reg.isFront == isFront && reg.rects.any { r ->
                                            nx in r.left..r.right && ny in r.top..r.bottom
                                        }
                                    }
                                    hit?.let { onSelectMuscle(it.muscle) }
                                }
                            }
                        } else Modifier
                    ),
            ) {
                val panelW = size.width / 2f
                val panelH = size.height
                val front = figureFrame(0f, panelW, panelH)
                val back = figureFrame(panelW, panelW, panelH)
                drawSilhouette(front, colors)
                drawSilhouette(back, colors)
                // Thin divider between the front and back figures
                drawLine(colors.outline.copy(alpha = 0.25f), Offset(panelW, panelH * 0.06f), Offset(panelW, panelH * 0.94f), strokeWidth = 1.dp.toPx())

                BODY_REGIONS.forEach { region ->
                    val frame = if (region.isFront) front else back
                    val score = normScores[region.muscle.lowercase()] ?: 0f
                    val selected = selectedMuscle?.equals(region.muscle, ignoreCase = true) == true
                    val fill = colors.forScore(score)
                    region.rects.forEach { nr ->
                        // Inset slightly so neighbouring muscles read as separate shapes
                        val inset = 1.5.dp.toPx()
                        val left = frame.left + nr.left * frame.width + inset
                        val top = frame.top + nr.top * frame.height + inset
                        val w = nr.width * frame.width - inset * 2
                        val h = nr.height * frame.height - inset * 2
                        val cr = minOf(w, h) * 0.38f
                        if (score > 0.02f) {
                            // Soft glow behind trained muscles so they pop even at low screen brightness
                            drawRoundRect(
                                color = fill.copy(alpha = 0.28f),
                                topLeft = Offset(left - 3.dp.toPx(), top - 3.dp.toPx()),
                                size = Size(w + 6.dp.toPx(), h + 6.dp.toPx()),
                                cornerRadius = CornerRadius(cr + 3.dp.toPx(), cr + 3.dp.toPx()),
                            )
                        }
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(cr, cr),
                        )
                        drawRoundRect(
                            color = if (selected) colors.selected else if (score > 0.02f) fill else colors.outline.copy(alpha = 0.55f),
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(cr, cr),
                            style = Stroke(width = if (selected) 2.5.dp.toPx() else 1.dp.toPx()),
                        )
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 10.dp).widthIn(max = MAX_FIGURES_WIDTH).fillMaxWidth()) {
            Text("FRONT", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("BACK", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (showLegend) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                LegendSwatch("Not trained", colors.untrained, colors.outline)
                Spacer(Modifier.width(12.dp))
                LegendSwatch("Low", colors.low)
                Spacer(Modifier.width(12.dp))
                LegendSwatch("Medium", colors.mid)
                Spacer(Modifier.width(12.dp))
                LegendSwatch("High", colors.high)
            }
        }
    }
}

/** Keeps the front and back figures near each other on wide screens. */
private val MAX_FIGURES_WIDTH = 640.dp

/** Solid, high-contrast heat colours. No transparency on fills, so they stay readable on dim screens. */
private class HeatPalette(
    val panel: Color,
    val body: Color,
    val outline: Color,
    val untrained: Color,
    val low: Color,
    val mid: Color,
    val high: Color,
    val selected: Color,
) {
    fun forScore(score: Float): Color = when {
        score <= 0.02f -> untrained
        score < 0.35f -> low
        score < 0.72f -> mid
        else -> high
    }
}

private fun heatPalette(warnOnHigh: Boolean): HeatPalette = if (FD.isDark) HeatPalette(
    panel = Color(0xFF111A1D),
    body = Color(0xFF263439),
    outline = Color(0xFF8FA3A6),
    untrained = Color(0xFF3A4C52),
    low = Color(0xFF2FA37F),
    mid = if (warnOnHigh) FD.Warning else Color(0xFF7DDC8A),
    high = if (warnOnHigh) FD.Error else FD.Accent,
    selected = Color.White,
) else HeatPalette(
    panel = FD.CardRaised,
    body = Color(0xFFD5DFDA),
    outline = Color(0xFF6E7F7A),
    untrained = Color(0xFFBCC9C4),
    low = Color(0xFF8CCFB6),
    mid = if (warnOnHigh) FD.Warning else Color(0xFF3E9E5A),
    high = if (warnOnHigh) FD.Error else FD.Accent,
    selected = FD.Text,
)

/** Simple human outline (head, neck, torso, arms, legs) drawn behind the muscle shapes. */
private fun DrawScope.drawSilhouette(frame: Rect, colors: HeatPalette) {
    fun x(f: Float) = frame.left + f * frame.width
    fun y(f: Float) = frame.top + f * frame.height
    val stroke = Stroke(width = 1.2.dp.toPx())
    val outline = colors.outline.copy(alpha = 0.6f)
    fun part(l: Float, t: Float, r: Float, b: Float, round: Float = 0.45f) {
        val w = (r - l) * frame.width
        val h = (b - t) * frame.height
        val cr = minOf(w, h) * round
        drawRoundRect(colors.body, Offset(x(l), y(t)), Size(w, h), CornerRadius(cr, cr))
        drawRoundRect(outline, Offset(x(l), y(t)), Size(w, h), CornerRadius(cr, cr), style = stroke)
    }
    // Head
    val headR = minOf(frame.width * 0.085f, frame.height * 0.055f)
    drawCircle(colors.body, headR, Offset(x(0.5f), y(0.085f)))
    drawCircle(outline, headR, Offset(x(0.5f), y(0.085f)), style = stroke)
    part(0.44f, 0.14f, 0.56f, 0.21f, 0.3f)      // neck
    part(0.13f, 0.19f, 0.32f, 0.45f)            // left upper arm
    part(0.68f, 0.19f, 0.87f, 0.45f)            // right upper arm
    part(0.11f, 0.43f, 0.27f, 0.62f)            // left forearm + hand
    part(0.73f, 0.43f, 0.89f, 0.62f)            // right forearm + hand
    part(0.29f, 0.19f, 0.71f, 0.56f, 0.25f)     // torso
    part(0.29f, 0.52f, 0.50f, 0.94f, 0.4f)      // left leg
    part(0.50f, 0.52f, 0.71f, 0.94f, 0.4f)      // right leg
}

@Composable
private fun LegendSwatch(label: String, color: Color, border: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(color)
                .then(if (border != null) Modifier.border(1.dp, border.copy(alpha = 0.7f), RoundedCornerShape(4.dp)) else Modifier),
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    }
}
