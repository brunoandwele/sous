package br.com.andwele.sous.core.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/** Time or countdown ("14:32", "09:59"): digits in ink, colons in volt on dark and in faded ink on light. */
@Composable
fun ClockText(sTime: String, cStyle: TextStyle, modifier: Modifier = Modifier) {
    val cColors = SousTheme.cColors
    val cColon = if (cColors.blIsDark) cColors.cAccent else cColors.cInk.copy(alpha = 0.45f)
    val cText = remember(sTime, cColors) { clockString(sTime = sTime, cDigits = cColors.cInk, cColon = cColon) }
    BasicText(text = cText, style = cStyle, modifier = modifier)
}

internal fun clockString(sTime: String, cDigits: Color, cColon: Color): AnnotatedString = buildAnnotatedString {
    sTime.forEach { chGlyph ->
        withStyle(SpanStyle(color = if (chGlyph == ':') cColon else cDigits)) { append(chGlyph) }
    }
}
