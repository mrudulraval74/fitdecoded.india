package com.fitdecoded.india.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.fitdecoded.india.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One complete set of colours. [FD] reads from whichever palette is active (dark or light). */
data class Palette(
    val isDark: Boolean,
    val bg: Color, val bgSecondary: Color, val card: Color, val cardRaised: Color, val panel: Color,
    val accent: Color, val accent2: Color, val onAccent: Color,
    /** Brand Neon Lime fill + Charcoal ink across BOTH Dark and Light themes (`#B8F36B` / `#101719`, ~13.9:1 contrast). */
    val accentFill: Color, val accentFill2: Color, val onAccentFill: Color,
    val text: Color, val textMuted: Color, val textFaint: Color, val border: Color,
    val success: Color, val warning: Color, val error: Color,
    val errorFill: Color, val onErrorFill: Color,
    val carbs: Color, val fat: Color, val fibre: Color, val water: Color,
    /** Card and inner-tile gradient stops, top-lit edge and shadow. */
    val cardTop: Color, val cardBottom: Color, val tileTop: Color, val tileBottom: Color, val edge: Color, val shadow: Color,
    /** Selected chips and segments and full-width buttons: lime with charcoal ink in both themes. */
    val strong: Color, val onStrong: Color,
    /** The mint card in a card grid, and the fill of thin progress bars. */
    val mintCard: Color, val bar: Color,
    /** Page headers and the strip behind the status bar, with the text and round buttons on them. */
    val header: Color, val onHeader: Color, val onHeaderMuted: Color, val headerButton: Color,
    /** The circle and icon of tool grids and lists. */
    val iconCircle: Color, val icon: Color,
)

/** Standard FitDecoded design tokens: Charcoal `#101719`, Neon Lime `#B8F36B`, White `#FFFFFF`. */
object FDBrand {
    val Charcoal = Color(0xFF101719)
    val NeonLime = Color(0xFFB8F36B)
    val White = Color(0xFFFFFFFF)
}

/** Modern redesign radii: soft, generous corners. */
object FDRadius {
    val Field = 16.dp
    val Button = 18.dp
    val Card = 24.dp
    val Tile = 20.dp
    val Sheet = 28.dp
}

val DarkPalette = Palette(
    isDark = true,
    bg = Color(0xFF0C1214), bgSecondary = Color(0xFF162024), card = Color(0xFF162024), cardRaised = Color(0xFF1E2B2F), panel = Color(0xFF121A1D),
    accent = FDBrand.NeonLime, accent2 = Color(0xFF56E3B0), onAccent = FDBrand.Charcoal,
    accentFill = FDBrand.NeonLime, accentFill2 = FDBrand.NeonLime, onAccentFill = FDBrand.Charcoal,
    text = FDBrand.White, textMuted = Color(0xFFC9D4D3), textFaint = Color(0xFF93A3A2), border = Color(0xFF24333A),
    success = Color(0xFF8FE365), warning = Color(0xFFF4BD50), error = Color(0xFFFF7A76),
    errorFill = Color(0xFFC62828), onErrorFill = FDBrand.White,
    carbs = Color(0xFF6BC5F3), fat = Color(0xFFF4BD50), fibre = Color(0xFFC08BF3), water = Color(0xFF58B9EC),
    cardTop = Color(0xFF172226), cardBottom = Color(0xFF151F22), tileTop = Color(0xFF1E2B2F), tileBottom = Color(0xFF1B272B),
    edge = FDBrand.White, shadow = Color.Black,
    strong = FDBrand.NeonLime, onStrong = FDBrand.Charcoal, mintCard = Color(0xFF14483B), bar = Color(0xFF8FD43F),
    header = Color(0xFF070B0C), onHeader = FDBrand.White, onHeaderMuted = Color(0xFFD3DCDA), headerButton = Color(0xB82A3335),
    iconCircle = Color(0xFF1E2B2F), icon = FDBrand.White,
)

/** Light mode: light page headers, high-contrast `#101719` Charcoal text + `#B8F36B` Neon Lime fills + accessible `#2F6B00` readable green accents on `#FFFFFF`. */
val LightPalette = Palette(
    isDark = false,
    bg = Color(0xFFECEFED), bgSecondary = Color(0xFFF1F5F3), card = FDBrand.White, cardRaised = Color(0xFFEEF2F0), panel = FDBrand.White,
    accent = Color(0xFF2F6B00), accent2 = Color(0xFF006E50), onAccent = FDBrand.White,
    accentFill = FDBrand.NeonLime, accentFill2 = FDBrand.NeonLime, onAccentFill = FDBrand.Charcoal,
    text = FDBrand.Charcoal, textMuted = Color(0xFF394745), textFaint = Color(0xFF566561), border = Color(0xFFD5DDD9),
    success = Color(0xFF266E12), warning = Color(0xFF8E5500), error = Color(0xFFC12020),
    errorFill = Color(0xFFC12020), onErrorFill = FDBrand.White,
    carbs = Color(0xFF11679A), fat = Color(0xFF8D5700), fibre = Color(0xFF6B3AA8), water = Color(0xFF0E6BA3),
    cardTop = FDBrand.White, cardBottom = FDBrand.White, tileTop = Color(0xFFF1F5F3), tileBottom = Color(0xFFF1F5F3),
    edge = FDBrand.Charcoal, shadow = Color(0xFF859690),
    strong = FDBrand.NeonLime, onStrong = FDBrand.Charcoal, mintCard = Color(0xFFCBEEDF), bar = Color(0xFF6DB51E),
    header = Color(0xFFF0F5F1), onHeader = FDBrand.Charcoal, onHeaderMuted = Color(0xFF394745), headerButton = Color(0xE6FFFFFF),
    iconCircle = Color(0xFFE3F6CB), icon = Color(0xFF2F6B00),
)

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/**
 * Central FitDecoded design tokens. Every screen reads colours from here.
 * Values come from the active [Palette] (snapshot state), so switching theme recomposes the UI.
 */
object FD {
    var palette by mutableStateOf(DarkPalette)
    val isDark get() = palette.isDark
    val Bg get() = palette.bg
    /** Fill for fields, chips and inline panels. */
    val BgSecondary get() = palette.bgSecondary
    val Card get() = palette.card
    val CardRaised get() = palette.cardRaised
    val Accent get() = palette.accent
    /** Second gradient stop: mint, for accent gradients and background light. */
    val Accent2 get() = palette.accent2
    val Clear = Color.Transparent
    /** Opaque panel for dialogs, menus and sheets. */
    val Panel get() = palette.panel
    val OnAccent get() = palette.onAccent
    /** Neon Lime `#B8F36B` fill + Charcoal `#101719` ink consistent across Light & Dark modes. */
    val AccentFill get() = palette.accentFill
    val AccentFill2 get() = palette.accentFill2
    val OnAccentFill get() = palette.onAccentFill
    val Text get() = palette.text
    val Strong get() = palette.strong
    val OnStrong get() = palette.onStrong
    val MintCard get() = palette.mintCard
    val Bar get() = palette.bar
    val Header get() = palette.header
    val OnHeader get() = palette.onHeader
    val OnHeaderMuted get() = palette.onHeaderMuted
    val HeaderButton get() = palette.headerButton
    val IconCircle get() = palette.iconCircle
    val Icon get() = palette.icon
    val TextMuted get() = palette.textMuted
    val TextFaint get() = palette.textFaint
    val Border get() = palette.border
    val Success get() = palette.success
    val Warning get() = palette.warning
    val Error get() = palette.error
    val ErrorFill get() = palette.errorFill
    val OnErrorFill get() = palette.onErrorFill
    // Macro colours used consistently in charts and legends.
    val Protein get() = palette.accent
    val Carbs get() = palette.carbs
    val Fat get() = palette.fat
    val Fibre get() = palette.fibre
    val Water get() = palette.water
}

private fun schemeFor(p: Palette) = run {
    if (p.isDark) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, onSecondary = p.onAccent,
        secondaryContainer = p.strong, onSecondaryContainer = p.onStrong,
        background = p.bg, onBackground = p.text, surface = p.panel, onSurface = p.text,
        surfaceVariant = p.card, onSurfaceVariant = p.textMuted, surfaceContainer = p.card, surfaceContainerHigh = p.cardRaised,
        surfaceContainerHighest = p.cardRaised, surfaceContainerLow = p.panel, outline = p.border, outlineVariant = p.border,
        error = p.errorFill, onError = p.onErrorFill,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, onSecondary = p.onAccent,
        secondaryContainer = p.strong, onSecondaryContainer = p.onStrong,
        background = p.bg, onBackground = p.text, surface = p.panel, onSurface = p.text,
        surfaceVariant = p.card, onSurfaceVariant = p.textMuted, surfaceContainer = p.card, surfaceContainerHigh = p.cardRaised,
        surfaceContainerHighest = p.cardRaised, surfaceContainerLow = p.panel, outline = p.border, outlineVariant = p.border,
        error = p.errorFill, onError = p.onErrorFill,
    )
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: FontWeight) = weights.map { w ->
    Font(res, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
}.toTypedArray()

/** Space Grotesk (SIL OFL 1.1), variable font in res/font: headings and big numbers. */
val FDDisplay = FontFamily(*variable(R.font.space_grotesk, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black))
/** Inter (SIL OFL 1.1), variable font in res/font: body and UI text. */
val FDBody = FontFamily(*variable(R.font.inter, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black))

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = FDDisplay, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = FDDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = FDDisplay, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FDDisplay, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = FDBody, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FDBody, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = FDBody, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FDBody, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FDBody, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = FDBody, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = FDBody, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = FDBody, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.3.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
)

@Composable
fun FitDecodedTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
    val p = if (dark) DarkPalette else LightPalette
    // Set before children read FD.*; stabilises after one pass when the mode changes.
    if (FD.palette !== p) FD.palette = p
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    MaterialTheme(colorScheme = remember(p) { schemeFor(p) }, typography = typography, shapes = shapes, content = content)
}
