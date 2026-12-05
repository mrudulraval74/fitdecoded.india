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
    val text: Color, val textMuted: Color, val textFaint: Color, val border: Color,
    val success: Color, val warning: Color, val error: Color,
    val carbs: Color, val fat: Color, val fibre: Color, val water: Color,
    /** Card and inner-tile gradient stops, top-lit edge and shadow. */
    val cardTop: Color, val cardBottom: Color, val tileTop: Color, val tileBottom: Color, val edge: Color, val shadow: Color,
)

val DarkPalette = Palette(
    isDark = true,
    bg = Color(0xFF0D1315), bgSecondary = Color(0xFF1A2527), card = Color(0xFF1B2929), cardRaised = Color(0xFF213232), panel = Color(0xFF16211F),
    accent = Color(0xFFB4FF1A), accent2 = Color(0xFF2EE6A6), onAccent = Color(0xFF101719),
    text = Color(0xFFFFFFFF), textMuted = Color(0xFFC4CFCE), textFaint = Color(0xFF93A09F), border = Color(0xFF263436),
    success = Color(0xFF8BD650), warning = Color(0xFFF2B33D), error = Color(0xFFEF5350),
    carbs = Color(0xFF6BC5F3), fat = Color(0xFFF2B33D), fibre = Color(0xFFC08BF3), water = Color(0xFF4FB3E8),
    cardTop = Color(0xFF182325), cardBottom = Color(0xFF131C1E), tileTop = Color(0xFF213032), tileBottom = Color(0xFF1B282A),
    edge = Color.White, shadow = Color.Black,
)

/** Light mode: the lime is deepened to a green that stays readable as text on white (≥4.5:1). */
val LightPalette = Palette(
    isDark = false,
    bg = Color(0xFFF3F6F4), bgSecondary = Color(0xFFE6ECE9), card = Color(0xFFFFFFFF), cardRaised = Color(0xFFF0F4F2), panel = Color(0xFFFFFFFF),
    accent = Color(0xFF3F7E00), accent2 = Color(0xFF0B8F69), onAccent = Color(0xFFFFFFFF),
    text = Color(0xFF0E1716), textMuted = Color(0xFF3F4D4A), textFaint = Color(0xFF66736F), border = Color(0xFFD3DCD8),
    success = Color(0xFF2E7D1A), warning = Color(0xFFA86A00), error = Color(0xFFC62828),
    carbs = Color(0xFF1C7FB8), fat = Color(0xFFB27700), fibre = Color(0xFF7E4CC2), water = Color(0xFF1A86C2),
    cardTop = Color(0xFFFFFFFF), cardBottom = Color(0xFFF7FAF8), tileTop = Color(0xFFF1F5F3), tileBottom = Color(0xFFEAF0ED),
    edge = Color(0xFF0E1716), shadow = Color(0xFF8A9A95),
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
    val Text get() = palette.text
    val TextMuted get() = palette.textMuted
    val TextFaint get() = palette.textFaint
    val Border get() = palette.border
    val Success get() = palette.success
    val Warning get() = palette.warning
    val Error get() = palette.error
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
        error = p.error, onError = Color.White,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, onSecondary = p.onAccent,
        background = p.bg, onBackground = p.text, surface = p.panel, onSurface = p.text,
        surfaceVariant = p.card, onSurfaceVariant = p.textMuted, surfaceContainer = p.card, surfaceContainerHigh = p.cardRaised,
        surfaceContainerHighest = p.cardRaised, surfaceContainerLow = p.panel, outline = p.border, outlineVariant = p.border,
        error = p.error, onError = Color.White,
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
