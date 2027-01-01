package com.fitdecoded.india.ui.components

import androidx.compose.ui.semantics.contentType
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDBrand
import com.fitdecoded.india.ui.theme.FDRadius
import com.fitdecoded.india.util.Dates
import java.time.Instant
import java.time.ZoneOffset

/** Scrim of the rounded photo card: clear at the top, deepening to charcoal where the white text sits. Light mode uses [LightScrim]. */
private fun heroScrim(): Brush = Brush.verticalGradient(
    0.0f to FDBrand.Charcoal.copy(alpha = 0.35f),
    0.28f to Color.Transparent,
    0.55f to FDBrand.Charcoal.copy(alpha = 0.55f),
    1.0f to FDBrand.Charcoal.copy(alpha = 0.96f),
)

/** Text size above which a light header fades its whole photo instead of keeping the text clear of the subject. */
private const val HeaderLargeText = 1.15f

/** Light mode: header text keeps to the left of the photo's subject, unless large text needs the full width. */
@Composable
private fun besideSubject(): Boolean = !FD.isDark && androidx.compose.ui.platform.LocalDensity.current.fontScale <= HeaderLargeText

/** Light mode's fade over a photo. Dark text can't sit on a dark subject, so with large text the whole photo fades behind it. */
@Composable
private fun BoxScope.LightScrim() {
    val c = FD.Header
    Box(Modifier.matchParentSize().background(
        if (besideSubject()) Brush.horizontalGradient(0f to c.copy(alpha = 0.95f), 0.45f to c.copy(alpha = 0.65f), 0.68f to c.copy(alpha = 0f))
        else Brush.horizontalGradient(0f to c.copy(alpha = 0.95f), 0.6f to c.copy(alpha = 0.88f), 1f to c.copy(alpha = 0.75f))))
}

@Composable
private fun HeroBadge(text: String) {
    Surface(color = FDBrand.NeonLime, shape = RoundedCornerShape(50)) {
        Text(
            text.uppercase(), color = FDBrand.Charcoal, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Lime pill CTA with a play/arrow glyph, the primary action inside a hero photo. */
@Composable
fun HeroCta(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector = Icons.Default.ArrowForward) {
    Surface(onClick = onClick, shape = RoundedCornerShape(FDRadius.Button), color = FDBrand.NeonLime, modifier = modifier.heightIn(min = 44.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = FDBrand.Charcoal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = FDBrand.Charcoal, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Editorial hero card: full photo, soft top-to-bottom charcoal scrim (safe in both themes), lime pill
 * badge, large display title and an optional white CTA pill.
 */
/**
 * How far the page hero may reach past the screen's side padding so its photo runs edge to edge.
 * [ScreenScaffold] provides its padding; elsewhere it is 0 and the hero stays a rounded card.
 */
val LocalHeroBleed = staticCompositionLocalOf { 0.dp }

/** True over a dark header photo, where text and accents are white and lime. False over the light photos of light mode. */
val LocalOnPhoto = staticCompositionLocalOf { false }

/** Photo with the subject on the right and room for text on the left, ending in a clean edge. Dark or light with the theme. */
@Composable
private fun BoxScope.HeaderPhoto(@DrawableRes imageRes: Int, alignment: Alignment = Alignment.CenterEnd) {
    val ink = FD.Header
    Image(
        painterResource(FeatureHeroes.themed(LocalFeatureHero.current ?: imageRes)), contentDescription = null,
        modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = alignment,
    )
    if (!FD.isDark) { LightScrim(); return }
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to ink.copy(alpha = 0.85f), 0.5f to ink.copy(alpha = 0.45f), 0.85f to Color.Transparent)))
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to ink, 0.3f to Color.Transparent, 0.45f to Color.Transparent, 1f to ink.copy(alpha = 0.8f))))
}

/** Title and one line under it, over a header photo. */
@Composable
private fun HeaderText(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    val width = if (besideSubject()) 0.66f else 1f
    Column(modifier) {
        Text(title, color = FD.OnHeader, style = MaterialTheme.typography.headlineMedium, fontSize = 25.sp, lineHeight = 29.sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
            // A set width: sized to its own text, a Hindi title could split one word over two lines.
            modifier = Modifier.fillMaxWidth(width).semantics { heading() })
        if (!subtitle.isNullOrBlank()) Text(subtitle, color = FD.OnHeaderMuted, style = MaterialTheme.typography.bodySmall, fontSize = 14.sp,
            maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(width).padding(top = 3.dp))
    }
}

/**
 * Page photo under the top bar: it continues the dark bar edge to edge, with a big status line (what's true
 * right now) and one short line under it. [badge] says what the page is; it is left out when the bar above
 * already says the same. Inside a page without edge-to-edge room it is a rounded card.
 * [classic] keeps the older photo card (Snap a meal and Barcode keep their look).
 */
@Composable
fun FDHeroBanner(
    @DrawableRes imageRes: Int,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null,
    height: Dp = 180.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leadingOverlay: (@Composable () -> Unit)? = null,
    classic: Boolean = false,
) {
    if (classic) { ClassicHeroBanner(imageRes, title, subtitle, badge, ctaLabel, onCta, height, modifier, onClick, leadingOverlay); return }
    val bleed = LocalHeroBleed.current
    val edge = bleed > 0.dp
    val page = LocalPageTitle.current
    val label = badge?.takeIf { it.isNotBlank() && !page.contains(it, ignoreCase = true) && !it.contains(page.ifEmpty { "\u0000" }, ignoreCase = true) }
    Box(
        modifier.fillMaxWidth().then(if (edge) Modifier.bleed(bleed).pullUp(PageTopGap) else Modifier.clip(RoundedCornerShape(22.dp)))
            .clipToBounds().heightIn(min = 112.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        HeaderPhoto(imageRes)
        CompositionLocalProvider(LocalContentColor provides FD.OnHeader, LocalOnPhoto provides FD.isDark) {
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .padding(start = if (edge) bleed + 4.dp else 16.dp, end = if (edge) bleed else 16.dp, bottom = 14.dp, top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (leadingOverlay != null) leadingOverlay()
                if (label != null) HeroEyebrow(label)
                Row(verticalAlignment = Alignment.Bottom) {
                    HeaderText(title, subtitle, Modifier.weight(1f))
                    if (!ctaLabel.isNullOrBlank() && onCta != null) {
                        Spacer(Modifier.width(10.dp))
                        HeroCta(ctaLabel, onCta)
                    }
                }
            }
        }
    }
}

/** Moves a page's first item up by [gap], so it touches what is above it. */
private fun Modifier.pullUp(gap: Dp): Modifier = this.layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val up = gap.roundToPx()
    layout(p.width, (p.height - up).coerceAtLeast(0)) { p.place(0, -up) }
}

@Composable
private fun ClassicHeroBanner(
    @DrawableRes imageRes: Int, title: String, subtitle: String?, badge: String?, ctaLabel: String?, onCta: (() -> Unit)?,
    height: Dp, modifier: Modifier, onClick: (() -> Unit)?, leadingOverlay: (@Composable () -> Unit)?,
) {
    val shape = RoundedCornerShape(FDRadius.Card)
    val boxContent: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().heightIn(min = height.coerceAtLeast(168.dp))) {
            Image(painterResource(FeatureHeroes.themed(LocalFeatureHero.current ?: imageRes)), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            if (FD.isDark) Box(Modifier.matchParentSize().background(heroScrim())) else LightScrim()
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (leadingOverlay != null) leadingOverlay()
                if (!badge.isNullOrBlank()) HeroBadge(badge)
                Text(
                    title, color = FD.OnHeader, style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, color = FD.OnHeaderMuted, style = MaterialTheme.typography.bodySmall, maxLines = 3,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(if (besideSubject()) 0.66f else 1f))
                        if (besideSubject()) Spacer(Modifier.weight(0.34f))
                    } else Spacer(Modifier.weight(1f))
                    if (!ctaLabel.isNullOrBlank() && onCta != null) {
                        Spacer(Modifier.width(10.dp))
                        HeroCta(ctaLabel, onCta)
                    }
                }
            }
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = if (FD.isDark) FDBrand.Charcoal else FD.Header) { boxContent() }
    } else {
        Surface(modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = if (FD.isDark) FDBrand.Charcoal else FD.Header) { boxContent() }
    }
}

/**
 * Photo card: a dark photo header with white text over an [FD.Card] body holding rings, metrics or buttons.
 */
@Composable
fun FDHeroCoverCard(
    @DrawableRes imageRes: Int,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    coverHeight: Dp = 140.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    // At the top of a page the photo runs edge to edge under the bar, with the body as its own card below.
    if (LocalHeroBleed.current > 0.dp) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FDHeroBanner(imageRes, title, subtitle, badge, onClick = onClick)
            FDCard(onClick = onClick, content = body)
        }
        return
    }
    val shape = RoundedCornerShape(FDRadius.Card)
    val inner: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().clipToBounds().heightIn(min = coverHeight.coerceIn(96.dp, 120.dp))) {
                HeaderPhoto(imageRes)
                CompositionLocalProvider(LocalContentColor provides FD.OnHeader, LocalOnPhoto provides FD.isDark) {
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!badge.isNullOrBlank()) HeroEyebrow(badge)
                        if (title.isNotBlank() || !subtitle.isNullOrBlank()) HeaderText(title, subtitle)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp, top = 14.dp), content = body)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FD.Card) { inner() }
    } else {
        Surface(modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FD.Card) { inner() }
    }
}

/**
 * Header of the main tabs and of first setup: an edge-to-edge photo with [leading] (back or your picture)
 * and round [actions] on top, then a [title] and one line about the page. [content] adds anything else
 * under it. It ends in a clean edge, and the cards start right below.
 */
@Composable
fun FDHeroHeader(
    @DrawableRes imageRes: Int,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    height: Dp = 140.dp,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().clipToBounds().heightIn(min = height)) {
        HeaderPhoto(imageRes)
        CompositionLocalProvider(LocalContentColor provides FD.OnHeader, LocalOnPhoto provides FD.isDark) {
            Column(Modifier.fillMaxWidth().heightIn(min = height), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading?.invoke()
                    Spacer(Modifier.weight(1f))
                    actions()
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (title.isNotBlank()) HeaderText(title, subtitle)
                    content()
                }
            }
        }
    }
}

/** Small uppercase eyebrow line used inside hero headers ("WEEK 3 OF 8 · STRENGTH"). */
@Composable
fun HeroEyebrow(text: String, color: Color = if (LocalOnPhoto.current) FDBrand.NeonLime else FD.Accent) {
    Text(text.uppercase(), color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

/** Round translucent icon button that sits on top of hero photos. */
@Composable
fun HeroIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = FD.HeaderButton, modifier = Modifier.padding(start = 6.dp).size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription, tint = FD.OnHeader, modifier = Modifier.size(21.dp)) }
    }
}

enum class FDBannerTone { INFO, WARNING, ERROR }

/** Shared top header for root tab destinations (consistent alignment, title, optional subtitle, actions). */
@Composable
fun FDScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** Unified search field with leading Search icon, trailing Clear button, and IME Search action. */
@Composable
fun FDSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        // Three lines so the example words stay readable with large text (130%+ cut them off, FIT-54 N-06, FIT-173).
        placeholder = { Text(placeholder, color = FD.TextFaint, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = FD.TextMuted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton({ onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search", tint = FD.TextMuted) } }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(FDRadius.Field),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = fieldColors(),
    )
}

/** Shared password input with visibility toggle, inline validation, and IME navigation. */
@Composable
fun FDPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    supportingText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    /** Shows the text without a tap on the eye, e.g. for a suggested password. */
    reveal: Boolean = false,
    /** Tells the phone's password manager what this is, so it can fill or save it. */
    autofill: androidx.compose.ui.autofill.ContentType? = null,
) {
    var show by remember(reveal) { mutableStateOf(reveal) }
    val isErr = !errorText.isNullOrBlank()
    val msg = if (isErr) errorText else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isErr,
        supportingText = msg?.let { { Text(it, color = if (isErr) FD.Error else FD.TextMuted) } },
        modifier = modifier.fillMaxWidth().then(if (autofill != null) Modifier.semantics { contentType = autofill } else Modifier),
        colors = fieldColors(),
        shape = RoundedCornerShape(FDRadius.Field),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onNext = { onImeAction?.invoke() }),
        trailingIcon = {
            IconButton({ show = !show }) {
                Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Hide password" else "Show password", tint = FD.TextMuted)
            }
        },
    )
}

/** Unified Extended FAB with consistent Neon Lime (`#B8F36B`) fill + Charcoal (`#101719`) ink in both themes. */
@Composable
fun FDFab(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = FD.AccentFill,
        contentColor = FD.OnAccentFill,
        shape = RoundedCornerShape(FDRadius.Button),
        icon = { Icon(icon, null) },
        text = { Text(text, fontWeight = FontWeight.Bold) },
    )
}

/** Accessible full-row setting navigation row (`minHeight >= 56dp`). */
@Composable
fun FDSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = FD.Text,
    trailing: @Composable () -> Unit = { Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint) },
    onClick: (() -> Unit)? = null,
) {
    FDCard(onClick = onClick, padding = 11.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(icon, 38.dp, iconTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
            trailing()
        }
    }
}

/** Full-row toggleable switch setting (`>= 48dp` target with Switch role semantics). */
@Composable
fun FDSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = FD.AccentFill, checkedThumbColor = FD.OnAccentFill),
        )
    }
}

/** Inline banner for info, warning, or actionable errors. */
@Composable
fun FDBanner(
    title: String,
    message: String? = null,
    tone: FDBannerTone = FDBannerTone.INFO,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tint = when (tone) {
        FDBannerTone.INFO -> FD.Accent
        FDBannerTone.WARNING -> FD.Warning
        FDBannerTone.ERROR -> FD.Error
    }
    val icon = when (tone) {
        FDBannerTone.INFO -> Icons.Default.Info
        FDBannerTone.WARNING -> Icons.Default.Warning
        FDBannerTone.ERROR -> Icons.Default.ErrorOutline
    }
    FDCard(modifier = modifier, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
                if (!message.isNullOrBlank()) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel, color = FD.Accent, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Reusable error + retry card for failed loads/network calls. */
@Composable
fun FDErrorState(title: String, message: String, retryLabel: String = "Try again", onRetry: () -> Unit) {
    FDCard(padding = 16.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.ErrorOutline, null, tint = FD.Error, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = FD.Text)
            Text(message, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(retryLabel, onRetry)
        }
    }
}

/** Unified step progress header for multi-step flows. */
@Composable
fun FDStepProgress(step: Int, totalSteps: Int, label: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = { (step.toFloat() / totalSteps.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = FD.AccentFill,
            trackColor = FD.Border,
        )
        Text(label ?: "Step $step of $totalSteps", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    }
}

/** Standard ModalBottomSheet wrapper with handle bar, title, and IME-safe padding. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDBottomSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    containerColor: Color = FD.Panel,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = containerColor,
        contentColor = FD.Text,
        shape = RoundedCornerShape(topStart = FDRadius.Sheet, topEnd = FDRadius.Sheet),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            content()
            // The sheet is its own window above the page, so the page's messages (such as a failed photo scan) were hidden behind it.
            SnackbarHost(LocalSnackbar.current) { Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent) }
        }
    }
}

/** Shared dialog wrapper with consistent theme surface, scrolling safety, and primary/cancel buttons. */
@Composable
fun FDDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String = "Save",
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    dismissLabel: String? = "Cancel",
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.fillMaxWidth().imePadding().heightIn(max = 460.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel, color = if (confirmEnabled) FD.Accent else FD.TextFaint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = dismissLabel?.let { lbl ->
            { TextButton(onClick = onDismiss) { Text(lbl, color = FD.TextMuted) } }
        },
    )
}

/** Shared M3 DatePickerDialog with explicit Cancel + OK actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDDatePickerDialog(
    initialDay: Long,
    allowFuture: Boolean = false,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Dates.startOfDayMillis(initialDay) + 12 * 3_600_000,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || utcTimeMillis <= System.currentTimeMillis()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { ms ->
                    val chosen = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    onSelect(chosen)
                }
                onDismiss()
            }) { Text("OK", color = FD.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Cancel", color = FD.TextMuted) }
        },
    ) { DatePicker(state) }
}

/** Shared M3 TimePickerDialog with explicit title, Cancel, and OK buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDTimePickerDialog(
    title: String = "Choose time",
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean = true,
    onSelect: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour.coerceIn(0, 23), initialMinute.coerceIn(0, 59), is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({
                onSelect(state.hour, state.minute)
                onDismiss()
            }) { Text("OK", color = FD.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Cancel", color = FD.TextMuted) }
        },
    )
}

/** Lazy-list equivalent of [ScreenScaffold] for long directories and large catalogs. */
@Composable
fun LazyScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottomPadding: Dp = 96.dp,
    content: LazyListScope.() -> Unit,
) {
    Scaffold(topBar = { FDTopBar(title, onBack, actions) }, floatingActionButton = fab, containerColor = FD.Clear) { pad ->
        CompositionLocalProvider(LocalHeroBleed provides 16.dp, LocalPageTitle provides title) {
            LazyColumn(
                modifier = Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PageTopGap, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

/** Lets a child of a padded column run edge to edge by cancelling [horizontal] padding on each side. */
fun Modifier.bleed(horizontal: Dp): Modifier = this.layout { measurable, constraints ->
    val extra = horizontal.roundToPx() * 2
    val placeable = measurable.measure(
        if (constraints.hasBoundedWidth) constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra) else constraints
    )
    val w = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    layout(w, placeable.height) { placeable.place(-(placeable.width - w) / 2, 0) }
}

/** Brand header for welcome / sign-in: dark photo, logo row on top, headline anchored at the bottom. */
@Composable
fun FDBrandHero(
    @DrawableRes imageRes: Int,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    photoAlignment: Alignment = Alignment.CenterEnd,
    leading: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().clipToBounds().heightIn(min = height)) {
        HeaderPhoto(imageRes, photoAlignment)
        CompositionLocalProvider(LocalContentColor provides FD.OnHeader, LocalOnPhoto provides FD.isDark) {
            Column(Modifier.fillMaxWidth().heightIn(min = height), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    leading()
                    BrandLogo(34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("FitDecoded", style = MaterialTheme.typography.titleLarge, color = FD.OnHeader)
                }
                Column(Modifier.fillMaxWidth().then(lightTextBacking(FD.Header)).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
            }
        }
    }
}

/** Soft lime pill used above hero headlines ("BUILT FOR INDIA"). */
@Composable
fun HeroPill(text: String) {
    val lime = if (LocalOnPhoto.current) FDBrand.NeonLime else FD.Accent
    Surface(shape = RoundedCornerShape(999.dp), color = lime.copy(alpha = 0.16f)) {
        Text(text.uppercase(), color = lime, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** "Eat right. Train smart. / Decode your fitness." with the last line in lime (same words as the owner console). */
@Composable
fun BrandHeadline(modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append("Eat right. Train smart.\n")
            withStyle(androidx.compose.ui.text.SpanStyle(color = FD.Accent)) { append("Decode your fitness.") }
        },
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 31.sp),
        color = FD.OnHeader,
    )
}

/** One line on what the app does, shown under [BrandHeadline] on sign-in screens. */
@Composable
fun BrandTagline(modifier: Modifier = Modifier) {
    Text("Food, workouts and an AI coach in one app, so you always know what to eat and how to train.",
        modifier = modifier, style = MaterialTheme.typography.bodySmall, color = FD.OnHeaderMuted)
}

/** Glassy stat tile for hero feature strips. */
@Composable
fun HeroStat(value: String, caption: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(FD.Card).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = FD.Text)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
}


/**
 * Light theme only: a soft light backing behind hero text, fading in just above it, so dark text stays readable
 * over any photo however tall the text gets (large fonts, small screens, long translations).
 */
private fun lightTextBacking(color: Color): Modifier = if (FD.isDark) Modifier else Modifier.drawBehind {
    val lead = 24.dp.toPx()
    drawRect(
        Brush.verticalGradient(0f to color.copy(alpha = 0f), lead / (size.height + lead) to color.copy(alpha = 0.82f), 1f to color.copy(alpha = 0.96f),
            startY = -lead, endY = size.height),
        topLeft = androidx.compose.ui.geometry.Offset(0f, -lead),
        size = androidx.compose.ui.geometry.Size(size.width, size.height + lead),
    )
}
