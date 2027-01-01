@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fitdecoded.india.ui.components

import com.fitdecoded.india.ui.i18n.FitText
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.tr
import android.annotation.SuppressLint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDRadius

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

/** The user's profile photo (if uploaded), otherwise their initials on an accent gradient. */
@Composable
fun ProfileAvatar(name: String?, size: Dp, modifier: Modifier = Modifier) {
    val images = LocalContext.current.container.images
    val version by images.avatarVersion.collectAsState()
    val file = remember(version) { images.avatarFile.takeIf { it.exists() } }
    Box(modifier.size(size).shadow(10.dp, CircleShape, ambientColor = FD.AccentFill, spotColor = FD.AccentFill).clip(CircleShape).background(AccentFillBrush), contentAlignment = Alignment.Center) {
        if (file != null) {
            coil.compose.AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current).data(file).memoryCacheKey("avatar_$version").diskCacheKey("avatar_$version").build(),
                contentDescription = "Profile photo", modifier = Modifier.fillMaxSize().padding(2.dp).clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            val initials = name.orEmpty().trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }
            if (initials.isNotEmpty()) Text(initials, color = FD.OnAccentFill, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.36f).sp)
            else Icon(androidx.compose.material.icons.Icons.Default.Person, null, tint = FD.OnAccentFill, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
fun Wordmark(modifier: Modifier = Modifier, fontSize: Int = 30) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = FD.Text)) { append("FIT") }; withStyle(SpanStyle(color = FD.Accent)) { append("DECODED") }
    }, modifier = modifier, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = fontSize.sp, letterSpacing = 0.5.sp)
}

// ---------------- Glass design system ----------------

/** Brand backdrop: near-black with one faint accent glow at the top. Kept subtle so content stays crisp. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(FD.Bg).drawBehind {
        val w = size.width
        drawRect(Brush.radialGradient(listOf(FD.Accent.copy(alpha = 0.035f), Color.Transparent), center = Offset(w * 0.5f, 0f), radius = w * 1.1f))
    }) {
        // No Surface sits under screens any more, so set the default text/icon colour here.
        CompositionLocalProvider(LocalContentColor provides FD.Text) { content() }
    }
}

// Built from the active palette, so they follow dark/light mode.
private val cardFill get() = FD.palette.let { Brush.verticalGradient(listOf(it.cardTop, it.cardBottom)) }
private val tileFill get() = FD.palette.let { Brush.verticalGradient(listOf(it.tileTop, it.tileBottom)) }
private val cardEdge get() = FD.palette.let { p -> if (p.isDark) Brush.verticalGradient(listOf(p.edge.copy(alpha = 0.10f), p.edge.copy(alpha = 0.03f)))
    else Brush.verticalGradient(listOf(p.edge.copy(alpha = 0.08f), p.edge.copy(alpha = 0.06f))) }
val AccentBrush get() = Brush.linearGradient(listOf(FD.Accent, FD.Accent2))
val AccentFillBrush get() = Brush.linearGradient(listOf(FD.AccentFill, FD.AccentFill2))

/**
 * Card surface: flat white on the grey page in light mode, a dark gradient with a hairline top-lit edge in dark mode.
 * [strong] = an inner tile (lighter, no shadow) used inside cards.
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false): Modifier =
    if (strong) this.clip(shape).background(tileFill, shape)
    else if (FD.isDark) this.clip(shape).background(cardFill, shape).border(1.dp, cardEdge, shape)
    else this.clip(shape).background(cardFill, shape)

@Composable
fun FDCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    Column(
        modifier.cardEnter().graphicsLayer { scaleX = scale; scaleY = scale }
            .fillMaxWidth().glass(RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/**
 * Cards rise and fade in as a page opens, in a short cascade: cards composed together form a burst
 * and each one starts 45 ms after the previous (at most 7 steps), so lists flow in instead of popping.
 * Only while the page is opening: cards that appear later (scrolled into view, new search results) are
 * simply there. Fading each of them in made lists look blank and jumpy while scrolling.
 */
private object CardCascade {
    private var burstStart = 0L
    private var count = 0
    fun nextDelay(): Long {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - burstStart > 650) { burstStart = now; count = 0 }
        return (count++).coerceAtMost(7) * 45L
    }
}

private const val PAGE_OPENING_MS = 500L

/** When the page on screen opened ([android.os.SystemClock.uptimeMillis]), or null outside a [PageEnter]. */
private val LocalPageOpenedAt = staticCompositionLocalOf<Long?> { null }

/** Wraps one page of the app, so its cards know when it opened. See [cardEnter]. */
@Composable
fun PageEnter(content: @Composable () -> Unit) {
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }
    CompositionLocalProvider(LocalPageOpenedAt provides openedAt, content = content)
}

@Composable
fun Modifier.cardEnter(): Modifier {
    val openedAt = LocalPageOpenedAt.current
    val animate = remember { openedAt != null && android.os.SystemClock.uptimeMillis() - openedAt < PAGE_OPENING_MS }
    if (!animate) return this
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(CardCascade.nextDelay())
        progress.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 260f))
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 28.dp.toPx()
        val s = 0.97f + 0.03f * p
        scaleX = s; scaleY = s
    }
}

private val LocalKpiWidth = compositionLocalOf<Dp?> { null }

/**
 * Grid of KPI tiles that always fits the screen (no sideways scrolling): as many columns as fit at
 * [minTile] width (2 on phones), wrapping to new rows. Every tile in the grid has the same width.
 */
@Composable
fun KpiRow(count: Int, modifier: Modifier = Modifier, minTile: Dp = 140.dp, content: @Composable RowScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val effectiveMin = if (minTile != 140.dp) minTile else if (count == 3) 96.dp else if (maxWidth < 290.dp) 110.dp else 140.dp
        val gap = 10.dp
        val cols = ((maxWidth + gap) / (effectiveMin + gap)).toInt().coerceIn(1, count.coerceAtLeast(1))
        val w = ((maxWidth - gap * (cols - 1) - 1.dp) / cols).coerceAtLeast(1.dp)
        CompositionLocalProvider(LocalKpiWidth provides w) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap), maxItemsInEachRow = cols) {
                content()
            }
        }
    }
}

/** "THIS WEEK" -> "This week": section titles read as calm sentence-case headings. */
private fun sentenceCase(t: String): String =
    if (t.any { it.isLowerCase() }) t else t.lowercase().replaceFirstChar { it.uppercase() }

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sentenceCase(text), style = MaterialTheme.typography.titleLarge, fontSize = 17.sp, color = FD.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() })
        if (action != null && onAction != null) Box(
            Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(10.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAction).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(action, color = FD.Accent, style = MaterialTheme.typography.labelLarge, fontSize = 14.sp) }
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, unit: String = "", sub: String? = null, accent: Color = FD.Text) {
    val tileWidth = LocalKpiWidth.current
    val m = if (tileWidth != null) modifier.width(tileWidth).heightIn(min = 78.dp).glass(RoundedCornerShape(18.dp), strong = true).padding(horizontal = 12.dp, vertical = 10.dp) else modifier
    Column(m.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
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
            val arc = if (color == FD.Accent) Brush.sweepGradient(listOf(FD.Accent2, FD.Accent, FD.Accent2)) else Brush.linearGradient(listOf(color, color))
            drawArc(arc, -90f, 360f * p, false, style = Stroke(s, cap = StrokeCap.Round), topLeft = Offset(s / 2, s / 2), size = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s))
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
            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (frac > 1.1f) Brush.linearGradient(listOf(FD.Warning, FD.Warning)) else if (color == FD.Accent) AccentBrush else Brush.linearGradient(listOf(color.copy(alpha = 0.75f), color))))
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

private val ButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(FDRadius.Button)
    // Neon Lime with charcoal text in both themes.
    val look = if (enabled) Modifier.background(FD.Strong, shape) else Modifier.background(FD.Border, shape)
    Button(onClick, modifier.heightIn(min = 54.dp).then(look), enabled = enabled, shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = FD.OnStrong, disabledContainerColor = Color.Transparent, disabledContentColor = FD.TextFaint), contentPadding = ButtonPadding) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        FitText(text, 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, color: Color = FD.Text) {
    OutlinedButton(onClick, modifier.heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(FDRadius.Button), border = BorderStroke(1.dp, FD.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color), contentPadding = ButtonPadding) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        FitText(text, 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Text field that accepts decimal numbers; returns the raw string so partially typed values are allowed. */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    decimal: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    errorText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val msg = if (isError && !errorText.isNullOrBlank()) errorText else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.isEmpty() || v.matches(Regex(if (decimal) "^\\d{0,5}([.,]\\d{0,2})?$" else "^\\d{0,6}$"))) onValueChange(v.replace(',', '.')) },
        label = { Text(label) }, singleLine = true, isError = isError, modifier = modifier,
        suffix = suffix?.let { { Text(it, color = FD.TextMuted) } },
        supportingText = msg?.let { { Text(it, color = if (isError) FD.Error else FD.TextMuted) } },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onNext = { onImeAction?.invoke() }),
        shape = RoundedCornerShape(FDRadius.Field),
        colors = fieldColors(),
    )
}

@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    placeholder: String? = null,
    isError: Boolean = false,
    errorText: String? = null,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val msg = if (isError && !errorText.isNullOrBlank()) errorText else supportingText
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = FD.TextFaint) } },
        singleLine = singleLine, minLines = minLines, isError = isError,
        supportingText = msg?.let { { Text(it, color = if (isError) FD.Error else FD.TextMuted) } },
        leadingIcon = leadingIcon?.let { { Icon(it, null, tint = FD.TextMuted) } },
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        shape = RoundedCornerShape(FDRadius.Field),
        modifier = modifier.fillMaxWidth(), colors = fieldColors(),
    )
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FD.Accent, unfocusedBorderColor = FD.Border, focusedLabelColor = FD.Accent, cursorColor = FD.Accent,
    focusedContainerColor = FD.BgSecondary, unfocusedContainerColor = FD.BgSecondary,
)

@Composable
fun <T> ChoiceChips(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, scrollable: Boolean = false) {
    if (scrollable) {
        Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> FDChip(label(o), o == selected) { onSelect(o) } }
        }
    } else {
        FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> FDChip(label(o), o == selected) { onSelect(o) } }
        }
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
    FilterChip(selected, onClick, label = { Text(text) }, modifier = Modifier.heightIn(min = 44.dp),
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FD.Strong, selectedLabelColor = FD.OnStrong, containerColor = FD.Card, labelColor = FD.Text),
        shape = RoundedCornerShape(FDRadius.Field),
        border = FilterChipDefaults.filterChipBorder(true, selected, borderColor = FD.Border, selectedBorderColor = FD.Strong))
}

@Composable
fun Disclaimer(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.Top) {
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

/** Diet of a food, as the small FSSAI-style mark shows it. Egg counts as non-veg (the app's convention). */
enum class DietKind(val label: String) { VEGAN("Vegan"), VEG("Veg"), EGG("Egg"), NON_VEG("Non-veg") }

fun dietKind(isVegetarian: Boolean, isVegan: Boolean, containsEgg: Boolean): DietKind = when {
    containsEgg && !isVegetarian -> DietKind.EGG
    !isVegetarian -> DietKind.NON_VEG
    isVegan -> DietKind.VEGAN
    else -> DietKind.VEG
}

private val VegGreen = Color(0xFF14A44D)
private val NonVegRed = Color(0xFFD7263D)

/**
 * The Indian veg / non-veg mark: a green (veg, vegan) or red (egg, non-veg) dot in a square outline, on a white
 * tile so it reads on the dark theme, with a short label beside it.
 */
@Composable
fun DietMark(kind: DietKind, showLabel: Boolean = true) {
    val c = if (kind == DietKind.VEG || kind == DietKind.VEGAN) VegGreen else NonVegRed
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.size(13.dp).clip(RoundedCornerShape(2.dp)).background(Color.White).border(1.5.dp, c, RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(6.dp).clip(CircleShape).background(c)) }
        // The mark keeps its official colour; the word uses the theme's shade, which has enough contrast to read.
        if (showLabel) Text(kind.label, style = MaterialTheme.typography.labelSmall, color = if (c == VegGreen) FD.Success else FD.Error)
    }
}

/** Title in the bar above the page on screen, so the photo under it doesn't repeat the same word. */
val LocalPageTitle = staticCompositionLocalOf { "" }

/** Bar at the top of every feature page, dark or light with the theme. The page's photo ([FDHeroBanner]) continues it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    val ink = FD.OnHeader
    TopAppBar(
        title = { BarTitle(title) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (FD.isDark) ink.copy(alpha = 0.12f) else FD.HeaderButton), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", modifier = Modifier.size(20.dp))
                }
            }
        },
        actions = {
            actions()
            IssueReportAction()
        },
        colors = FD.Header.let { bar ->
            TopAppBarDefaults.topAppBarColors(containerColor = bar, scrolledContainerColor = bar, titleContentColor = ink, navigationIconContentColor = ink, actionIconContentColor = ink)
        },
    )
}

/** A page's name in the bar: one line that shrinks a little; two lines when that isn't enough (large text, long or translated names). */
@Composable
private fun BarTitle(title: String) {
    val style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 0.sp)
    val shown = tr(title)
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints {
        // The largest size, down to 15 dp, at which the whole name fits on one line.
        val oneLine = remember(shown, scale, constraints.maxWidth) {
            generateSequence(20f) { it - 0.5f }.takeWhile { it >= 15f / scale }.firstOrNull {
                measurer.measure(shown, style.copy(fontSize = it.sp), softWrap = false, maxLines = 1).size.width <= constraints.maxWidth
            }
        }
        if (oneLine != null) Text(title, style = style, fontSize = oneLine.sp, maxLines = 1, softWrap = false)
        // The bar's height doesn't grow, so the two lines stop growing at 20 dp each.
        else Text(title, style = style, fontSize = (20f / scale).coerceAtMost(16f).sp, lineHeight = (24f / scale).coerceAtMost(19f).sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Space above the first card of a page; a photo at the top takes it back so it touches the bar. */
internal val PageTopGap = 12.dp

/** Standard screen: top bar + scrollable padded column. When [part] changes, the page starts at its top again. */
@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, fab: @Composable () -> Unit = {}, bottomPadding: Dp = 96.dp, contentModifier: Modifier = Modifier, part: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = { FDTopBar(title, onBack, actions) }, floatingActionButton = fab, containerColor = FD.Clear) { pad ->
        CompositionLocalProvider(LocalHeroBleed provides 16.dp, LocalPageTitle provides title) {
            Column(
                Modifier.padding(pad).imePadding().fillMaxSize().then(contentModifier).verticalScrollSafe(part).padding(horizontal = 16.dp).padding(top = PageTopGap, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
            )
        }
    }
}

/** Vertical scroll that survives leaving the page. [part] is what the page shows now (a setup step, a result): a new part starts at the top. */
@Composable
fun Modifier.verticalScrollSafe(part: Any? = null): Modifier {
    val state = androidx.compose.foundation.rememberScrollState()
    // Coming back to a page whose content loads a moment later (a plan's exercises, a list) starts with nothing to
    // scroll, which pulls the saved position to the top. Remember where the user was and go back there once the page
    // is tall enough (or give up after a moment, or as soon as they scroll themselves).
    var wanted by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var restored by remember { mutableStateOf(wanted == 0) }
    LaunchedEffect(state) {
        if (!restored) launch { kotlinx.coroutines.delay(1500); restored = true }
        androidx.compose.runtime.snapshotFlow { Triple(state.maxValue, state.value, state.isScrollInProgress) }.collect { (max, v, dragging) ->
            when {
                !restored && dragging -> restored = true
                !restored && max >= wanted -> { state.scrollTo(wanted); restored = true }
                restored -> wanted = v
            }
        }
    }
    // The same scroll state serves every part, so without this the next setup step opened where the last one was left,
    // which hid the first health conditions.
    var shownPart by remember { mutableStateOf(part) }
    LaunchedEffect(part) {
        if (shownPart != part) { shownPart = part; restored = true; wanted = 0; state.scrollTo(0) }
    }
    return this.verticalScroll(state)
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = FD.Panel,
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
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).then(if (n <= value) Modifier.background(AccentFillBrush) else Modifier.glass(RoundedCornerShape(FDRadius.Field)))
                    .clickable { onChange(n) }.semantics { contentDescription = "$label $n of 5" }, contentAlignment = Alignment.Center) {
                    Text("$n", color = if (n <= value) FD.OnAccentFill else FD.TextMuted, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row { Text(low, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.weight(1f)); Text(high, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint) }
    }
}

@Composable
fun KeyValue(k: String, v: String) {
    // Up to 60% for the value, so a long one wraps instead of squeezing the label to a letter per line.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { val valueMax = maxWidth * 0.6f; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(k, color = FD.TextMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, color = FD.Text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = valueMax))
    } }
}

/** Compact full-width segmented pill bar to split long screens into focused views without scrolling. */
@Composable
fun <T> SegmentBar(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Four or more choices don't fit one row with large text or longer translated words: two rows then.
    val crowded = options.size >= 4 && (LocalDensity.current.fontScale > 1.2f || com.fitdecoded.india.ui.i18n.Translator.lang != com.fitdecoded.india.ui.i18n.Translator.Lang.EN)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)).background(FD.Card)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { (if (crowded) options.chunked((options.size + 1) / 2) else listOf(options)).forEach { options -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        // Widths follow each option's longest word, so a long single word ("Performance") gets the room it
        // needs and multi-word labels ("Body & Photos") wrap instead.
        val weights = options.map { o -> tr(label(o)).split(' ').maxOf { it.length }.coerceAtLeast(5).toFloat() }
        options.forEachIndexed { i, opt ->
            val active = opt == selected
            Box(
                Modifier
                    .weight(weights[i])
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(FDRadius.Field))
                    .then(if (active) Modifier.background(FD.Strong) else Modifier)
                    .clickable { onSelect(opt) }
                    .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = active }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val ink = if (active) FD.OnStrong else FD.TextMuted
                val weight = if (active) FontWeight.Bold else FontWeight.Medium
                if (label(opt).trim().contains(' ')) {
                    // Several words: wrap onto two centred lines rather than shrinking to a tiny size.
                    Text(label(opt), style = MaterialTheme.typography.labelLarge, fontWeight = weight, color = ink,
                        textAlign = TextAlign.Center, maxLines = 2, lineHeight = 16.sp, overflow = TextOverflow.Ellipsis)
                } else FitText(label(opt), 14.sp, style = MaterialTheme.typography.labelLarge, fontWeight = weight, color = ink)
            }
        }
    } } }
}

/** App-wide report action supplied by AppNav and rendered at the end of each page header. */
val LocalIssueReporter = compositionLocalOf<(() -> Unit)?> { null }

/** One row of a page's ⋯ menu. */
data class MenuEntry(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val onClick: () -> Unit)

/**
 * The page's ⋯ menu: less-used actions as labelled rows (so headers keep at most two icons),
 * always ending with "Report a problem or send feedback".
 */
@Composable
fun MoreMenu(entries: List<MenuEntry> = emptyList(), onHero: Boolean = false, reportOption: Boolean = true) {
    val reportIssue = LocalIssueReporter.current.takeIf { reportOption }
    val all = entries + listOfNotNull(reportIssue?.let { MenuEntry("Report a problem or send feedback", Icons.Default.Feedback, it) })
    if (all.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        if (onHero) HeroIconButton(Icons.Default.MoreVert, "More options") { open = true }
        else IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = LocalContentColor.current) }
        DropdownMenu(open, { open = false }, modifier = Modifier.background(FD.Panel)) {
            all.forEach { e ->
                DropdownMenuItem(
                    text = { Text(e.label, color = FD.Text) },
                    leadingIcon = { Icon(e.icon, null, tint = FD.Accent) },
                    onClick = { open = false; e.onClick() },
                )
            }
        }
    }
}

/** A page's ⋯ menu with nothing but "Report a problem or send feedback". */
@Composable
fun IssueReportAction() = MoreMenu()


/**
 * A row of [count] equal items that never squeezes them: as many go on a line as fit at [minItemWidth] (scaled with
 * the phone's font size), and the rest wrap to the next line. Three tiles on a big phone, two plus one on a small
 * phone with large text.
 */
@Composable
fun FitRow(count: Int, minItemWidth: Dp, modifier: Modifier = Modifier, spacing: Dp = 10.dp, item: @Composable (index: Int, modifier: Modifier) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val min = minItemWidth * scale
        val cols = ((maxWidth + spacing) / (min + spacing)).toInt().coerceIn(1, count.coerceAtLeast(1))
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            (0 until count).chunked(cols).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) { line.forEach { i -> item(i, Modifier.weight(1f)) } }
            }
        }
    }
}
