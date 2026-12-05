@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fitdecoded.india.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitdecoded.india.ui.theme.FD

/** Official logo if bundled as res/drawable-nodpi/fitdecoded_logo.png, otherwise the typographic wordmark. */
@SuppressLint("DiscouragedApi")
@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val id = remember { ctx.resources.getIdentifier("fitdecoded_logo", "drawable", ctx.packageName) }
    if (id != 0) {
        Image(painterResource(id), contentDescription = "FitDecoded logo", modifier = modifier.size(size).clip(CircleShape))
    } else {
        Box(modifier.size(size).clip(CircleShape).background(FD.Bg).border(2.dp, FD.Accent, CircleShape), contentAlignment = Alignment.Center) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = FD.Text)) { append("F") }; withStyle(SpanStyle(color = FD.Accent)) { append("D") }
            }, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (size.value * 0.36f).sp)
        }
    }
}

@Composable
fun Wordmark(modifier: Modifier = Modifier, fontSize: Int = 30) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = FD.Text)) { append("FIT") }; withStyle(SpanStyle(color = FD.Accent)) { append("DECODED") }
    }, modifier = modifier, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = fontSize.sp, letterSpacing = 0.5.sp)
}

@Composable
fun FDCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape, color = FD.Card, border = BorderStroke(1.dp, FD.Border),
    ) { Column(Modifier.padding(padding), content = content) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(action, color = FD.Accent) }
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, unit: String = "", sub: String? = null, accent: Color = FD.Text) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, maxLines = 1)
            if (unit.isNotEmpty()) Text(" $unit", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(bottom = 3.dp))
        }
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 2)
    }
}

@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier, size: Dp = 96.dp, stroke: Dp = 10.dp, color: Color = FD.Accent, center: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            drawArc(FD.Border, 0f, 360f, false, style = Stroke(s), topLeft = Offset(s / 2, s / 2), size = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s))
            drawArc(color, -90f, 360f * p, false, style = Stroke(s, cap = StrokeCap.Round), topLeft = Offset(s / 2, s / 2), size = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s))
        }
        center()
    }
}

/** Horizontal meter: label, "value / target unit" and a bar. Overshoot is shown in amber. */
@Composable
fun Meter(label: String, value: Double, target: Double?, unit: String, color: Color = FD.Accent, modifier: Modifier = Modifier) {
    val frac = if (target == null || target <= 0) 0f else (value / target).toFloat()
    val p by animateFloatAsState(frac.coerceIn(0f, 1f), tween(600), label = "meter")
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = FD.Text, modifier = Modifier.weight(1f))
            Text(if (target != null) "${value.toInt()} / ${target.toInt()} $unit" else "${value.toInt()} $unit", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(FD.Border)) {
            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (frac > 1.1f) FD.Warning else color))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = FD.TextFaint, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = FD.Text, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, textAlign = TextAlign.Center)
        if (action != null && onAction != null) { Spacer(Modifier.height(10.dp)); PrimaryButton(action, onAction) }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = FD.Accent, contentColor = FD.OnAccent, disabledContainerColor = FD.Border)) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, color: Color = FD.Text) {
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, FD.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color)) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text)
    }
}

/** Text field that accepts decimal numbers; returns the raw string so partially typed values are allowed. */
@Composable
fun NumberField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, decimal: Boolean = true, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.isEmpty() || v.matches(Regex(if (decimal) "^\\d{0,5}([.,]\\d{0,2})?$" else "^\\d{0,6}$"))) onValueChange(v.replace(',', '.')) },
        label = { Text(label) }, singleLine = true, isError = isError, modifier = modifier,
        suffix = suffix?.let { { Text(it, color = FD.TextMuted) } },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        colors = fieldColors(),
    )
}

@Composable
fun TextInput(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1) {
    OutlinedTextField(value, onValueChange, label = { Text(label) }, singleLine = singleLine, minLines = minLines, modifier = modifier.fillMaxWidth(), colors = fieldColors())
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FD.Accent, unfocusedBorderColor = FD.Border, focusedLabelColor = FD.Accent, cursorColor = FD.Accent,
    focusedContainerColor = FD.BgSecondary, unfocusedContainerColor = FD.BgSecondary,
)

@Composable
fun <T> ChoiceChips(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FDChip(label(o), o == selected) { onSelect(o) } }
    }
}

@Composable
fun <T> MultiChips(options: List<T>, selected: Set<T>, label: (T) -> String, onToggle: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FDChip(label(o), o in selected) { onToggle(o) } }
    }
}

@Composable
fun FDChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, label = { Text(text) }, modifier = Modifier.heightIn(min = 40.dp),
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FD.Accent, selectedLabelColor = FD.OnAccent, containerColor = FD.BgSecondary, labelColor = FD.Text),
        border = FilterChipDefaults.filterChipBorder(true, selected, borderColor = FD.Border, selectedBorderColor = FD.Accent))
}

@Composable
fun Disclaimer(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(FD.BgSecondary).padding(10.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Default.Info, null, tint = FD.TextMuted, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
}

@Composable
fun Badge(text: String, color: Color = FD.Accent) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FD.Bg, titleContentColor = FD.Text, navigationIconContentColor = FD.Text, actionIconContentColor = FD.Text),
    )
}

/** Standard screen: top bar + scrollable padded column. */
@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, fab: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = { FDTopBar(title, onBack, actions) }, floatingActionButton = fab, containerColor = FD.Bg) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

@Composable
fun Modifier.verticalScrollSafe(): Modifier = this.verticalScroll(androidx.compose.foundation.rememberScrollState())

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = FD.Card,
        title = { Text(title) }, text = { Text(text, color = FD.TextMuted) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (destructive) FD.Error else FD.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = FD.TextMuted) } })
}

@Composable
fun RatingRow(label: String, value: Int, onChange: (Int) -> Unit, low: String = "Low", high: String = "High") {
    Column {
        Row { Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Text("$value/5", color = FD.Accent) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            (1..5).forEach { n ->
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (n <= value) FD.Accent else FD.BgSecondary)
                    .clickable { onChange(n) }.semantics { contentDescription = "$label $n of 5" }, contentAlignment = Alignment.Center) {
                    Text("$n", color = if (n <= value) FD.OnAccent else FD.TextMuted, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row { Text(low, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.weight(1f)); Text(high, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint) }
    }
}

@Composable
fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, color = FD.TextMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, color = FD.Text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}
