package com.fitdecoded.india.ui.components

import androidx.compose.ui.unit.sp
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.theme.FD
import kotlin.math.roundToInt

data class ChartPoint(val x: Double, val y: Double, val label: String = "")

/**
 * Interactive line chart with tap-to-inspect value tooltip, optional secondary smoothed series, and target line.
 * X values are numeric (e.g. epoch days) so gaps in logging show as real gaps in time.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>, modifier: Modifier = Modifier, height: Dp = 180.dp, color: Color = FD.Accent,
    target: Double? = null, unit: String = "", description: String = "Line chart",
    secondaryPoints: List<ChartPoint> = emptyList(), secondaryColor: Color = FD.Accent2, secondaryLabel: String? = null,
) {
    if (points.size < 2) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(if (points.isEmpty()) "No data yet" else "Add one more entry to see a trend", color = FD.TextFaint, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val allY = points.map { it.y } + secondaryPoints.map { it.y } + listOfNotNull(target)
    val minY = allY.min(); val maxY = allY.max()
    val pad = ((maxY - minY) * 0.15).coerceAtLeast(0.5)
    val lo = minY - pad; val hi = maxY + pad
    val minX = (points.minOf { it.x }).coerceAtMost(secondaryPoints.minOfOrNull { it.x } ?: Double.MAX_VALUE)
    val maxX = (points.maxOf { it.x }).coerceAtLeast(secondaryPoints.maxOfOrNull { it.x } ?: -Double.MAX_VALUE).let { if (it == minX) minX + 1 else it }
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    val selected = selectedIdx?.let { points.getOrNull(it) }

    Column(modifier.fillMaxWidth().semantics { contentDescription = "$description: ${points.size} points from ${"%.1f".format(points.first().y)} to ${"%.1f".format(points.last().y)} $unit" }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) {
                Text("${selected.label}: ${"%.1f".format(selected.y)} $unit", style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.weight(1f))
            } else {
                Text("%.1f".format(hi), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f))
            }
            if (secondaryLabel != null && secondaryPoints.size >= 2) {
                Text("$secondaryLabel  ", style = MaterialTheme.typography.labelSmall, color = secondaryColor)
            }
            target?.let { Text("Target ${"%.1f".format(it)} $unit", style = MaterialTheme.typography.labelSmall, color = FD.Warning) }
        }
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(points) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val idx = points.indices.minByOrNull { i ->
                        val px = ((points[i].x - minX) / (maxX - minX) * w).toFloat()
                        kotlin.math.abs(px - offset.x)
                    }
                    selectedIdx = if (selectedIdx == idx) null else idx
                }
            }
        ) {
            val w = size.width; val h = size.height
            fun px(x: Double) = ((x - minX) / (maxX - minX) * w).toFloat()
            fun py(y: Double) = (h - (y - lo) / (hi - lo) * h).toFloat()
            for (i in 0..3) { val gy = h * i / 3f; drawLine(FD.Border, Offset(0f, gy), Offset(w, gy), 1f) }
            target?.let { drawLine(FD.Warning, Offset(0f, py(it)), Offset(w, py(it)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))) }
            val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(px(p.x), py(p.y)) else lineTo(px(p.x), py(p.y)) } }
            val fill = Path().apply { addPath(path); lineTo(px(points.last().x), h); lineTo(px(points.first().x), h); close() }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)))
            drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            if (secondaryPoints.size >= 2) {
                val secPath = Path().apply { secondaryPoints.forEachIndexed { i, p -> if (i == 0) moveTo(px(p.x), py(p.y)) else lineTo(px(p.x), py(p.y)) } }
                drawPath(secPath, secondaryColor, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            }
            if (points.size <= 40) points.forEach { drawCircle(color, 3.5.dp.toPx(), Offset(px(it.x), py(it.y))) }
            drawCircle(FD.Text, 5.dp.toPx(), Offset(px(points.last().x), py(points.last().y)))
            selected?.let { p ->
                val sx = px(p.x); val sy = py(p.y)
                drawLine(color.copy(alpha = 0.55f), Offset(sx, 0f), Offset(sx, h), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawCircle(color, 7.dp.toPx(), Offset(sx, sy))
                drawCircle(FD.Bg, 3.dp.toPx(), Offset(sx, sy))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f))
            Text("%.1f".format(lo), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f))
            Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        }
    }
}

data class Bar(val label: String, val value: Double, val color: Color = FD.Accent)

@Composable
fun BarChart(bars: List<Bar>, modifier: Modifier = Modifier, height: Dp = 140.dp, target: Double? = null, valueFormat: (Double) -> String = { "%.0f".format(it) }) {
    if (bars.isEmpty() || bars.all { it.value <= 0.0 }) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) { Text("No data yet", color = FD.TextFaint, style = MaterialTheme.typography.bodySmall) }
        return
    }
    val max = (bars.maxOf { it.value }.coerceAtLeast(target ?: 0.0) * 1.1).coerceAtLeast(1.0)
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }
    val selectedBar = selectedIdx?.let { bars.getOrNull(it) }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Bar chart: " + bars.joinToString { "${it.label} ${valueFormat(it.value)}" } }) {
        if (selectedBar != null) {
            Text("${selectedBar.label}: ${valueFormat(selectedBar.value)}", style = MaterialTheme.typography.labelSmall, color = selectedBar.color)
        }
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(bars) {
                detectTapGestures { offset ->
                    val slot = (size.width.toFloat() / bars.size).coerceAtLeast(1f)
                    val idx = (offset.x / slot).toInt().coerceIn(0, bars.lastIndex)
                    selectedIdx = if (selectedIdx == idx) null else idx
                }
            }
        ) {
            val slot = size.width / bars.size
            val bw = (slot * 0.6f).coerceAtMost(36.dp.toPx())
            bars.forEachIndexed { i, b ->
                val bh = (b.value / max * size.height).toFloat()
                val alpha = if (selectedIdx == null || selectedIdx == i) 1f else 0.45f
                drawRoundRect(b.color.copy(alpha = alpha), Offset(i * slot + (slot - bw) / 2, size.height - bh), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(6f, 6f))
            }
            target?.let { val ty = (size.height - it / max * size.height).toFloat(); drawLine(FD.Warning, Offset(0f, ty), Offset(size.width, ty), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))) }
        }
        Row(Modifier.fillMaxWidth()) { bars.forEachIndexed { i, b -> Text(b.label, style = MaterialTheme.typography.labelSmall, fontSize = (if (bars.size > 8) 12f / (androidx.compose.ui.platform.LocalDensity.current.fontScale / 1.1f).coerceAtLeast(1f) else 12f).sp, letterSpacing = 0.sp, color = if (selectedIdx == i) b.color else FD.TextFaint, modifier = Modifier.weight(1f), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
    }
}

/** Donut of protein/carbs/fat calorie share. */
@Composable
fun MacroDonut(protein: Double, carbs: Double, fat: Double, modifier: Modifier = Modifier, size: Dp = 110.dp) {
    val p = protein * 4; val c = carbs * 4; val f = fat * 9; val t = p + c + f
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(size).semantics { contentDescription = if (t <= 0) "No macros logged" else "Protein ${(p / t * 100).roundToInt()}%, carbs ${(c / t * 100).roundToInt()}%, fat ${(f / t * 100).roundToInt()}%" }) {
            val s = 14.dp.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            if (t <= 0) { drawArc(FD.Border, 0f, 360f, false, tl, arcSize, style = Stroke(s)); return@Canvas }
            var start = -90f
            listOf(p to FD.Protein, c to FD.Carbs, f to FD.Fat).forEach { (v, col) ->
                val sweep = (v / t * 360).toFloat()
                drawArc(col, start, sweep, false, tl, arcSize, style = Stroke(s)); start += sweep
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend("Protein", protein, if (t > 0) p / t else 0.0, FD.Protein)
            Legend("Carbs", carbs, if (t > 0) c / t else 0.0, FD.Carbs)
            Legend("Fat", fat, if (t > 0) f / t else 0.0, FD.Fat)
        }
    }
}

@Composable
private fun Legend(name: String, grams: Double, share: Double, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Spacer(Modifier.width(6.dp))
        Text("$name  ${grams.roundToInt()} g · ${(share * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = FD.Text)
    }
}
