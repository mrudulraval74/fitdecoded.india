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
)

/** Standard FitDecoded design tokens: Charcoal `#101719`, Neon Lime `#B8F36B`, White `#FFFFFF`. */
object FDBrand {
    val Charcoal = Color(0xFF101719)
    val NeonLime = Color(0xFFB8F36B)
    val White = Color(0xFFFFFFFF)
}

object FDRadius {
    val Field = 12.dp
    val Card = 16.dp
    val Sheet = 24.dp
}

val DarkPalette = Palette(
    isDark = true,
    bg = FDBrand.Charcoal, bgSecondary = Color(0xFF192427), card = Color(0xFF192427), cardRaised = Color(0xFF212E32), panel = Color(0xFF151E21),
    accent = FDBrand.NeonLime, accent2 = Color(0xFF56E3B0), onAccent = FDBrand.Charcoal,
    accentFill = FDBrand.NeonLime, accentFill2 = Color(0xFF6FE6A8), onAccentFill = FDBrand.Charcoal,
    text = FDBrand.White, textMuted = Color(0xFFC9D4D3), textFaint = Color(0xFF93A3A2), border = Color(0xFF2B3A3E),
    success = Color(0xFF8FE365), warning = Color(0xFFF4BD50), error = Color(0xFFFF7A76),
    errorFill = Color(0xFFC62828), onErrorFill = FDBrand.White,
    carbs = Color(0xFF6BC5F3), fat = Color(0xFFF4BD50), fibre = Color(0xFFC08BF3), water = Color(0xFF58B9EC),
    cardTop = Color(0xFF1A2528), cardBottom = Color(0xFF141D20), tileTop = Color(0xFF202D31), tileBottom = Color(0xFF192427),
    edge = FDBrand.White, shadow = Color.Black,
)

/** Light mode: high-contrast `#101719` Charcoal text/buttons + `#B8F36B` Neon Lime fills + accessible `#2F6B00` readable green accents on `#FFFFFF`. */
val LightPalette = Palette(
    isDark = false,
    bg = Color(0xFFF4F7F5), bgSecondary = Color(0xFFE8EFEA), card = FDBrand.White, cardRaised = Color(0xFFEAF0ED), panel = FDBrand.White,
    accent = Color(0xFF2F6B00), accent2 = Color(0xFF006E50), onAccent = FDBrand.White,
    accentFill = FDBrand.NeonLime, accentFill2 = Color(0xFF9BE84E), onAccentFill = FDBrand.Charcoal,
    text = FDBrand.Charcoal, textMuted = Color(0xFF394745), textFaint = Color(0xFF566561), border = Color(0xFFC7D3CE),
    success = Color(0xFF266E12), warning = Color(0xFF8E5500), error = Color(0xFFC12020),
    errorFill = Color(0xFFC12020), onErrorFill = FDBrand.White,
    carbs = Color(0xFF11679A), fat = Color(0xFF8D5700), fibre = Color(0xFF6B3AA8), water = Color(0xFF0E6BA3),
    cardTop = FDBrand.White, cardBottom = Color(0xFFF7FAF8), tileTop = Color(0xFFF1F5F3), tileBottom = Color(0xFFE8EFEA),
    edge = FDBrand.Charcoal, shadow = Color(0xFF859690),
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
        background = p.bg, onBackground = p.text, surface = p.panel, onSurface = p.text,
        surfaceVariant = p.card, onSurfaceVariant = p.textMuted, surfaceContainer = p.card, surfaceContainerHigh = p.cardRaised,
        surfaceContainerHighest = p.cardRaised, surfaceContainerLow = p.panel, outline = p.border, outlineVariant = p.border,
        error = p.errorFill, onError = p.onErrorFill,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, onSecondary = p.onAccent,
        background = p.bg, onBackground = p.text, surface = p.panel, onSurface = p.text,
        surfaceVariant = p.card, onSurfaceVariant = p.textMuted, surfaceContainer = p.card, surfaceContainerHigh = p.cardRaised,
        surfaceContainerHighest = p.cardRaised, surfaceContainerLow = p.panel, outline = p.border, outlineVariant = p.border,
        error = p.errorFill, onError = p.onErrorFill,
    )
}

/** Poppins (SIL Open Font License 1.1), bundled in res/font. */
private val poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_extrabold, FontWeight.ExtraBold),
    Font(R.font.poppins_extrabold, FontWeight.Black),
)
private val typography = Typography(
    displaySmall = TextStyle(fontFamily = poppins, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = poppins, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = poppins, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = poppins, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = poppins, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = poppins, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = poppins, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = poppins, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.3.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp),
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
