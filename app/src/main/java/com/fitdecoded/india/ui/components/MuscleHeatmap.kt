package com.fitdecoded.india.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(FD.CardRaised.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (onSelectMuscle != null) {
                            Modifier.pointerInput(onSelectMuscle) {
                                detectTapGestures { offset ->
                                    val halfW = size.width / 2f
                                    val isFront = offset.x < halfW
                                    val panelX = if (isFront) offset.x else offset.x - halfW
                                    val nx = (panelX / halfW).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height).coerceIn(0f, 1f)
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
                drawSilhouette(originX = 0f, panelW = panelW, panelH = panelH)
                drawSilhouette(originX = panelW, panelW = panelW, panelH = panelH)

                BODY_REGIONS.forEach { region ->
                    val originX = if (region.isFront) 0f else panelW
                    val score = normScores[region.muscle.lowercase()] ?: 0f
                    val selected = selectedMuscle?.equals(region.muscle, ignoreCase = true) == true
                    val fill = heatColor(score, warnOnHigh)
                    region.rects.forEach { nr ->
                        val left = originX + nr.left * panelW
                        val top = nr.top * panelH
                        val w = nr.width * panelW
                        val h = nr.height * panelH
                        val cr = region.cornerRadius * panelW
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(cr, cr),
                        )
                        if (selected || score > 0.05f) {
                            drawRoundRect(
                                color = if (selected) FD.Text else fill.copy(alpha = 0.9f),
                                topLeft = Offset(left, top),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(cr, cr),
                                style = Stroke(width = if (selected) 2.5.dp.toPx() else 1.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("FRONT", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("BACK", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (showLegend) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                LegendSwatch("None", FD.CardRaised)
                Spacer(Modifier.width(12.dp))
                LegendSwatch("Low", heatColor(0.25f, warnOnHigh))
                Spacer(Modifier.width(12.dp))
                LegendSwatch("Mod", heatColor(0.55f, warnOnHigh))
                Spacer(Modifier.width(12.dp))
                LegendSwatch("High", heatColor(0.95f, warnOnHigh))
            }
        }
    }
}

private fun DrawScope.drawSilhouette(originX: Float, panelW: Float, panelH: Float) {
    val bodyTint = FD.Border.copy(alpha = 0.55f)
    // Head
    drawCircle(
        color = bodyTint,
        radius = panelW * 0.095f,
        center = Offset(originX + panelW * 0.50f, panelH * 0.095f),
    )
    // Neck
    drawRoundRect(
        color = bodyTint,
        topLeft = Offset(originX + panelW * 0.44f, panelH * 0.16f),
        size = Size(panelW * 0.12f, panelH * 0.055f),
        cornerRadius = CornerRadius(4f, 4f),
    )
    // Torso outline base
    drawRoundRect(
        color = bodyTint.copy(alpha = 0.3f),
        topLeft = Offset(originX + panelW * 0.30f, panelH * 0.21f),
        size = Size(panelW * 0.40f, panelH * 0.32f),
        cornerRadius = CornerRadius(panelW * 0.06f, panelW * 0.06f),
    )
}

private fun heatColor(score: Float, warnOnHigh: Boolean): Color = when {
    score <= 0.02f -> FD.CardRaised.copy(alpha = 0.9f)
    score < 0.35f -> FD.Accent2.copy(alpha = 0.45f)
    score < 0.72f -> if (warnOnHigh) FD.Warning.copy(alpha = 0.62f) else FD.Accent.copy(alpha = 0.62f)
    else -> if (warnOnHigh) FD.Error.copy(alpha = 0.85f) else FD.Accent.copy(alpha = 0.92f)
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
}
