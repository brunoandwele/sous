package br.com.andwele.sous.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalSousColors = staticCompositionLocalOf { DARK_COLORS }
private val LocalSousTypography = staticCompositionLocalOf { SOUS_TYPOGRAPHY }

/** Dark by default: the hub stays on all day and the dark theme is the brand's main face. */
@Composable
fun SousTheme(blDark: Boolean = true, fnContent: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSousColors provides if (blDark) DARK_COLORS else LIGHT_COLORS,
        LocalSousTypography provides SOUS_TYPOGRAPHY,
        content = fnContent,
    )
}

object SousTheme {
    val cColors: SousColors
        @Composable @ReadOnlyComposable
        get() = LocalSousColors.current

    val cTypography: SousTypography
        @Composable @ReadOnlyComposable
        get() = LocalSousTypography.current
}
