package com.fitdecoded.india.ui.i18n

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The app's Text: same as Material 3's, but shows [text] in the chosen app language. UI files import
 * this explicitly (`import com.fitdecoded.india.ui.i18n.Text`), which takes priority over the Material
 * star import, so every label is translated without changing each call.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val shown = Translator.lookup(text)
    if (maxLines == 1 && overflow == TextOverflow.Ellipsis) {
        // One-line labels (names, titles next to a chip or button) shrink a little to fit narrow phones and large
        // font settings, and only then end in "…".
        val merged = style.merge(TextStyle(color = color, fontSize = fontSize, fontWeight = fontWeight, fontStyle = fontStyle,
            fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration,
            textAlign = textAlign ?: TextAlign.Unspecified, lineHeight = lineHeight))
        val full = if (merged.fontSize.isSp) merged.fontSize else 14.sp
        val smallest = (full.value * 0.8f).coerceAtLeast(11f).coerceAtMost(full.value).sp
        androidx.compose.foundation.text.BasicText(
            shown, modifier, style = merged.copy(color = merged.color.takeOrElse { LocalContentColor.current }),
            onTextLayout = onTextLayout, overflow = TextOverflow.Ellipsis, softWrap = softWrap, maxLines = 1, minLines = minLines,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = full, stepSize = 0.5.sp),
        )
    } else androidx.compose.material3.Text(
        text = shown, modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration,
        textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
        minLines = minLines, onTextLayout = onTextLayout, style = style,
    )
}

/**
 * A one-line label that gets smaller when it does not fit (small phones, large text, long translations), so a
 * button or tab never shows "Disc…". [fontSize] is the normal size; below [minSize] the text is cut with dots. Not for use inside a row or column whose
 * height comes from IntrinsicSize.
 */
@Composable
fun FitText(
    text: String, fontSize: TextUnit, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null, style: TextStyle = LocalTextStyle.current, minSize: Float = 10f,
) {
    val smallest = (minSize / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp
    androidx.compose.material3.Text(
        text = Translator.lookup(text), modifier = modifier, color = color, fontWeight = fontWeight, style = style, letterSpacing = 0.sp,
        autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = fontSize, stepSize = 0.5.sp),
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    )
}

/** Translate a string for places that aren't a Text (content descriptions, chip labels built elsewhere). */
@Composable
fun tr(text: String): String = Translator.lookup(text)
