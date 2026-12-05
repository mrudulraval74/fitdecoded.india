package com.fitdecoded.india.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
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

/** Central FitDecoded design tokens. Every screen reads colours from here. */
object FD {
    val Bg = Color(0xFF0D1315)
    /** Translucent glass fill for fields, chips and inline panels (over [AppBackground]). */
    val BgSecondary = Color(0xFF1A2527)
    val Card = Color(0xFF1B2929)
    val CardRaised = Color(0xFF213232)
    val Accent = Color(0xFFB4FF1A)
    /** Second gradient stop: mint, for 3D accent gradients and background light. */
    val Accent2 = Color(0xFF2EE6A6)
    val Clear = Color.Transparent
    /** Opaque panel for dialogs, menus and sheets (glass would show the scrim through). */
    val Panel = Color(0xFF16211F)
    val OnAccent = Color(0xFF101719)
    val Text = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFFC4CFCE)
    val TextFaint = Color(0xFF93A09F)
    val Border = Color(0xFF263436)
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
    surface = FD.Panel, onSurface = FD.Text,
    surfaceVariant = FD.Card, onSurfaceVariant = FD.TextMuted,
    surfaceContainer = FD.Card, surfaceContainerHigh = FD.CardRaised,
    surfaceContainerHighest = FD.CardRaised, surfaceContainerLow = FD.Panel,
    outline = FD.Border, outlineVariant = FD.Border,
    error = FD.Error, onError = FD.Text,
)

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
fun FitDecodedTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
