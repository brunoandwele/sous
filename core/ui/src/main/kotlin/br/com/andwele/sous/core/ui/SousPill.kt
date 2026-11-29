package br.com.andwele.sous.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Label or button in a pill. Active means "this is happening now" (listening, a running timer): volt fill,
 * which is the only place volt sits behind text.
 */
@Composable
fun SousPill(
    sText: String,
    modifier: Modifier = Modifier,
    blIsActive: Boolean = false,
    fnOnClick: (() -> Unit)? = null,
    fnLeading: (@Composable () -> Unit)? = null,
) {
    val cColors = SousTheme.cColors
    val cFill = if (blIsActive) cColors.cAccent else cColors.cStage
    val cInk = if (blIsActive) cColors.cOnAccent else cColors.cInk
    val cPress = if (fnOnClick != null) Modifier.sousClickable(fnOnClick = fnOnClick) else Modifier
    Row(
        modifier = modifier
            .then(cPress)
            .heightIn(min = SousShape.MIN_TARGET)
            .clip(SousShape.PILL)
            .background(cFill)
            .border(SousShape.HAIRLINE_WIDTH, cColors.cHairline, SousShape.PILL)
            .padding(horizontal = SousSpacing.PILL_PADDING_X),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        fnLeading?.invoke()
        BasicText(text = sText, style = SousTheme.cTypography.cLabel.copy(color = cInk))
    }
}
