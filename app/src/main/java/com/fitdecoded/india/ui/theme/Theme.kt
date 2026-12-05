package com.fitdecoded.india.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Central FitDecoded design tokens. Every screen reads colours from here. */
object FD {
    val Bg = Color(0xFF101719)
    val BgSecondary = Color(0xFF172222)
    val Card = Color(0xFF1B2929)
    val CardRaised = Color(0xFF213232)
    val Accent = Color(0xFFB4FF1A)
    val OnAccent = Color(0xFF101719)
    val Text = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFF9AA6A6)
    val TextFaint = Color(0xFF66716F)
    val Border = Color(0xFF2A3A3A)
    val Success = Color(0xFF8BD650)
    val Warning = Color(0xFFF2B33D)
    val Error = Color(0xFFEF5350)
    // Macro colours used consistently in charts and legends.
    val Protein = Color(0xFFB4FF1A)
    val Carbs = Color(0xFF6BC5F3)
    val Fat = Color(0xFFF2B33D)
    val Fibre = Color(0xFFC08BF3)
    val Water = Color(0xFF4FB3E8)
}

private val colors = darkColorScheme(
    primary = FD.Accent, onPrimary = FD.OnAccent,
    secondary = FD.Accent, onSecondary = FD.OnAccent,
    background = FD.Bg, onBackground = FD.Text,
    surface = FD.BgSecondary, onSurface = FD.Text,
    surfaceVariant = FD.Card, onSurfaceVariant = FD.TextMuted,
    surfaceContainer = FD.Card, surfaceContainerHigh = FD.CardRaised,
    surfaceContainerHighest = FD.CardRaised, surfaceContainerLow = FD.BgSecondary,
    outline = FD.Border, outlineVariant = FD.Border,
    error = FD.Error, onError = FD.Text,
)

private val display = FontFamily.SansSerif
private val typography = Typography(
    displaySmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp),
    headlineSmall = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.5.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.8.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp),
)

@Composable
fun FitDecodedTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
