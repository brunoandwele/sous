package br.com.andwele.sous.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip

/** Surface with large corners and a hairline border; no shadow. Pressable only when [fnOnClick] is given. */
@Composable
fun SousCard(
    modifier: Modifier = Modifier,
    sOnClickLabel: String? = null,
    fnOnClick: (() -> Unit)? = null,
    fnContent: @Composable ColumnScope.() -> Unit,
) {
    val cColors = SousTheme.cColors
    val cPress = if (fnOnClick != null) Modifier.sousClickable(sOnClickLabel, fnOnClick) else Modifier
    Column(
        modifier = modifier
            .then(cPress)
            .defaultMinSize(minWidth = SousShape.MIN_TARGET, minHeight = SousShape.MIN_TARGET)
            .clip(SousShape.CARD)
            .background(cColors.cSurface)
            .border(SousShape.HAIRLINE_WIDTH, cColors.cHairline, SousShape.CARD)
            .padding(SousSpacing.CARD_PADDING),
        content = fnContent,
    )
}
