package com.fitdecoded.india.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

/** Photo scrim used by every hero: clear at the top, deepening to charcoal where text sits. */
private fun heroScrim(fadeTo: Color = FDBrand.Charcoal): Brush {
    // On a light card the text is dark, so the photo must fade to light behind it; a dark middle band made titles
    // unreadable when large fonts or narrow screens push the text up into it.
    val light = fadeTo.luminance() > 0.5f
    return if (light) Brush.verticalGradient(
        0.0f to FDBrand.Charcoal.copy(alpha = 0.2f),
        0.18f to Color.Transparent,
        0.38f to fadeTo.copy(alpha = 0.78f),
        1.0f to fadeTo.copy(alpha = 0.96f),
    ) else Brush.verticalGradient(
        0.0f to FDBrand.Charcoal.copy(alpha = 0.35f),
        0.28f to Color.Transparent,
        0.55f to FDBrand.Charcoal.copy(alpha = 0.55f),
        1.0f to fadeTo.copy(alpha = 0.96f),
    )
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

/** White pill CTA with a play/arrow glyph, the primary action inside a hero photo. */
@Composable
fun HeroCta(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector = Icons.Default.ArrowForward) {
    Surface(onClick = onClick, shape = RoundedCornerShape(FDRadius.Button), color = FDBrand.White, modifier = modifier.heightIn(min = 44.dp)) {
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

/**
 * Page hero, as in the redesign mockups: the feature's photo runs edge to edge and fades into the page,
 * with a small lime label (what the page is), a big status line (what's true right now) and one short
 * line under it. [badge] is the label, [title] the status. [classic] keeps the older rounded photo card
 * (Snap a meal and Barcode keep their look).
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
    val shape = RoundedCornerShape(if (edge) 0.dp else FDRadius.Card)
    val bg = FD.Bg
    Box(
        modifier.fillMaxWidth().then(if (edge) Modifier.bleed(bleed).padding(top = 0.dp) else Modifier)
            .clip(shape).heightIn(min = height.coerceAtLeast(184.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Image(
            painterResource(LocalFeatureHero.current ?: imageRes), contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd,
        )
        // Fade the photo into the page: from the left (where the text sits), the top (under the top bar) and the bottom.
        // Wide enough fade that text stays readable when it runs across most of a narrow phone or wraps with large fonts.
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to bg.copy(alpha = 0.94f), 0.55f to bg.copy(alpha = 0.78f), 0.85f to bg.copy(alpha = 0.3f), 1f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to bg.copy(alpha = 0.85f), 0.22f to Color.Transparent, 0.55f to Color.Transparent, 1f to bg)))
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .padding(start = if (edge) bleed else 18.dp, end = if (edge) bleed else 18.dp, bottom = 14.dp, top = 72.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingOverlay != null) leadingOverlay()
            if (!badge.isNullOrBlank()) HeroEyebrow(badge)
            Text(
                title, color = if (FD.isDark) FDBrand.White else FD.Text, style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = FD.TextMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                if (!ctaLabel.isNullOrBlank() && onCta != null) {
                    Spacer(Modifier.width(10.dp))
                    HeroCta(ctaLabel, onCta)
                }
            }
        }
    }
}

@Composable
private fun ClassicHeroBanner(
    @DrawableRes imageRes: Int, title: String, subtitle: String?, badge: String?, ctaLabel: String?, onCta: (() -> Unit)?,
    height: Dp, modifier: Modifier, onClick: (() -> Unit)?, leadingOverlay: (@Composable () -> Unit)?,
) {
    val shape = RoundedCornerShape(FDRadius.Card)
    val boxContent: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().heightIn(min = height.coerceAtLeast(168.dp))) {
            Image(painterResource(LocalFeatureHero.current ?: imageRes), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(heroScrim()))
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (leadingOverlay != null) leadingOverlay()
                if (!badge.isNullOrBlank()) HeroBadge(badge)
                Text(
                    title, color = FDBrand.White, style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, color = Color(0xFFD6E0DE), style = MaterialTheme.typography.bodySmall, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FDBrand.Charcoal) { boxContent() }
    } else {
        Surface(modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FDBrand.Charcoal) { boxContent() }
    }
}

/**
 * Hero cover card: a photo header that fades into an [FD.Card] body holding rings, metrics or buttons.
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
    val shape = RoundedCornerShape(FDRadius.Card)
    val inner: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().heightIn(min = coverHeight.coerceAtLeast(132.dp))) {
                Image(painterResource(LocalFeatureHero.current ?: imageRes), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(heroScrim(FD.Card)))
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().then(lightTextBacking(FD.Card)).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (!badge.isNullOrBlank()) HeroEyebrow(badge)
                    if (title.isNotBlank()) {
                        Text(
                            title, color = if (FD.isDark) FDBrand.White else FD.Text, style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, color = FD.TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp, top = 4.dp), content = body)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FD.Card, border = BorderStroke(1.dp, FD.Border)) { inner() }
    } else {
        Surface(modifier = modifier.fillMaxWidth().clip(shape), shape = shape, color = FD.Card, border = BorderStroke(1.dp, FD.Border)) { inner() }
    }
}

/**
 * Full-bleed hero header for the main tabs: edge-to-edge photo under the status bar, screen title and
 * actions on top, and [content] (eyebrow, big number, CTA...) anchored at the bottom over the scrim.
 * The photo fades into the screen background so the cards below continue seamlessly.
 */
/** True where a parent header already shows the page title, so [FDHeroHeader] leaves it out. */
val LocalHeroTitleHidden = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun FDHeroHeader(
    @DrawableRes imageRes: Int,
    title: String,
    modifier: Modifier = Modifier,
    height: Dp = 280.dp,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    // Photos stay the same, shown ~30% shorter so a page's real content starts higher; text inside still sets the minimum.
    // Inside You there's no title row, so the photo only needs room for the text at its bottom.
    val titleHidden = LocalHeroTitleHidden.current
    Box(modifier.fillMaxWidth().heightIn(min = if (titleHidden) 150.dp else (height * 0.7f).coerceAtLeast(180.dp))) {
        Image(painterResource(LocalFeatureHero.current ?: imageRes), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        // In the light theme the text below is dark, so the photo fades to light sooner: large fonts and small
        // screens make the header taller and push the text up into the middle of the photo.
        Box(Modifier.matchParentSize().background(if (FD.isDark) Brush.verticalGradient(
            0.0f to FDBrand.Charcoal.copy(alpha = 0.55f),
            0.30f to Color.Transparent,
            0.62f to FD.Bg.copy(alpha = 0.72f),
            1.0f to FD.Bg,
        ) else Brush.verticalGradient(
            0.0f to FDBrand.Charcoal.copy(alpha = 0.55f),
            0.26f to Color.Transparent,
            0.42f to FD.Bg.copy(alpha = 0.7f),
            0.62f to FD.Bg.copy(alpha = 0.9f),
            1.0f to FD.Bg,
        )))
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Inside You, the You header and its Progress / Health switch already name the page.
            if (LocalHeroTitleHidden.current) Spacer(Modifier.weight(1f))
            else Text(title, style = MaterialTheme.typography.headlineMedium, color = FDBrand.White,
                modifier = Modifier.weight(1f).semantics { heading() })
            CompositionLocalProvider(LocalContentColor provides FDBrand.White) { actions() }
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = if (titleHidden) 56.dp else 96.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Light theme: a soft light backing right behind the text, so dark text stays readable whatever the
            // photo shows there (large fonts and small screens push the text up into the photo).
            val backing = FD.Bg
            val textBacking = if (FD.isDark) Modifier else Modifier.drawBehind {
                val lead = 28.dp.toPx(); val side = 20.dp.toPx()
                drawRect(
                    Brush.verticalGradient(0f to backing.copy(alpha = 0f), lead / (size.height + lead) to backing.copy(alpha = 0.8f), 1f to backing.copy(alpha = 0.95f),
                        startY = -lead, endY = size.height),
                    topLeft = androidx.compose.ui.geometry.Offset(-side, -lead),
                    size = androidx.compose.ui.geometry.Size(size.width + side * 2, size.height + lead + 12.dp.toPx()),
                )
            }
            Column(textBacking, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompositionLocalProvider(LocalContentColor provides if (FD.isDark) FDBrand.White else FD.Text) { content() }
            }
        }
    }
}

/** Small uppercase eyebrow line used inside hero headers ("WEEK 3 OF 8 · STRENGTH"). */
@Composable
fun HeroEyebrow(text: String, color: Color = FD.Accent) {
    Text(text.uppercase(), color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

/** Round translucent icon button that sits on top of hero photos. */
@Composable
fun HeroIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = FDBrand.Charcoal.copy(alpha = 0.55f), modifier = Modifier.padding(start = 6.dp).size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription, tint = FDBrand.White, modifier = Modifier.size(22.dp)) }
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
        placeholder = { Text(placeholder, color = FD.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
) {
    var show by remember { mutableStateOf(false) }
    val isErr = !errorText.isNullOrBlank()
    val msg = if (isErr) errorText else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isErr,
        supportingText = msg?.let { { Text(it, color = if (isErr) FD.Error else FD.TextMuted) } },
        modifier = modifier.fillMaxWidth(),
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
    iconTint: Color = FD.Accent,
    trailing: @Composable () -> Unit = { Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint) },
    onClick: (() -> Unit)? = null,
) {
    FDCard(onClick = onClick, padding = 14.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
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
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = FD.Panel,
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
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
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

/** Full-bleed brand hero for welcome / sign-in: big photo, logo row on top, headline anchored at the bottom. */
@Composable
fun FDBrandHero(
    @DrawableRes imageRes: Int,
    modifier: Modifier = Modifier,
    height: Dp = 460.dp,
    leading: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().height(height)) {
        Image(painterResource(imageRes), contentDescription = null, modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0.0f to FDBrand.Charcoal.copy(alpha = 0.45f),
            0.28f to Color.Transparent,
            0.55f to FD.Bg.copy(alpha = 0.80f),
            0.80f to FD.Bg,
            1.0f to FD.Bg,
        )))
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            leading()
            BrandLogo(34.dp)
            Spacer(Modifier.width(10.dp))
            Text("FitDecoded", style = MaterialTheme.typography.titleLarge, color = FDBrand.White)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Light theme: a soft light backing right behind the text, so dark text stays readable whatever the
            // photo shows there (large fonts and small screens push the text up into the photo).
            val backing = FD.Bg
            val textBacking = if (FD.isDark) Modifier else Modifier.drawBehind {
                val lead = 28.dp.toPx(); val side = 20.dp.toPx()
                drawRect(
                    Brush.verticalGradient(0f to backing.copy(alpha = 0f), lead / (size.height + lead) to backing.copy(alpha = 0.8f), 1f to backing.copy(alpha = 0.95f),
                        startY = -lead, endY = size.height),
                    topLeft = androidx.compose.ui.geometry.Offset(-side, -lead),
                    size = androidx.compose.ui.geometry.Size(size.width + side * 2, size.height + lead + 12.dp.toPx()),
                )
            }
            Column(textBacking, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompositionLocalProvider(LocalContentColor provides if (FD.isDark) FDBrand.White else FD.Text) { content() }
            }
        }
    }
}

/** Soft lime pill used above hero headlines ("BUILT FOR INDIA"). */
@Composable
fun HeroPill(text: String) {
    Surface(shape = RoundedCornerShape(999.dp), color = FD.Accent.copy(alpha = 0.16f)) {
        Text(text.uppercase(), color = FD.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** "Eat right. / Train smart. / Decode your fitness." with the last line in lime (same as the owner console). */
@Composable
fun BrandHeadline(modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append("Eat right.\nTrain smart.\n")
            withStyle(androidx.compose.ui.text.SpanStyle(color = FD.Accent)) { append("Decode your fitness.") }
        },
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp, lineHeight = 42.sp, letterSpacing = (-1.2).sp),
        color = if (FD.isDark) FDBrand.White else FD.Text,
    )
}

/** One line on what the app does, with feature chips: shown under [BrandHeadline] on sign-in screens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrandTagline(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Food, workouts and an AI coach in one app, so you always know what to eat and how to train.",
            style = MaterialTheme.typography.bodyLarge, color = FD.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Nutrition", "Workouts", "AI coach", "Progress").forEach { label ->
                Surface(shape = RoundedCornerShape(999.dp), color = FD.Accent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, FD.Accent.copy(alpha = 0.30f))) {
                    Text(label, color = FD.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
    }
}

/** Glassy stat tile for hero feature strips. */
@Composable
fun HeroStat(value: String, caption: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(FD.Text.copy(alpha = 0.06f)).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = FD.Text)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
}


/**
 * Light theme only: a soft light backing behind hero text, fading in just above it, so dark text stays readable
 * over any photo however tall the text gets (large fonts, small screens, long translations).
 */
@Composable
private fun lightTextBacking(color: Color): Modifier = if (FD.isDark) Modifier else Modifier.drawBehind {
    val lead = 24.dp.toPx()
    drawRect(
        Brush.verticalGradient(0f to color.copy(alpha = 0f), lead / (size.height + lead) to color.copy(alpha = 0.82f), 1f to color.copy(alpha = 0.96f),
            startY = -lead, endY = size.height),
        topLeft = androidx.compose.ui.geometry.Offset(0f, -lead),
        size = androidx.compose.ui.geometry.Size(size.width, size.height + lead),
    )
}
