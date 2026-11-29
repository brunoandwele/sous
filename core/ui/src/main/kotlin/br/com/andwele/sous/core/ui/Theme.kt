package br.com.andwele.sous.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

private val LocalSousColors = staticCompositionLocalOf { DARK_COLORS }
private val LocalSousTypography = staticCompositionLocalOf { SOUS_TYPOGRAPHY }
private val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/** Dark by default: the hub stays on all day and the dark theme is the brand's main face. */
@Composable
fun SousTheme(blDark: Boolean = true, fnContent: @Composable () -> Unit) {
    val cContext = LocalContext.current
    // Read once per theme: the setting lives in a ContentResolver, which is not free to query on every frame.
    val blAnimationsEnabled = remember(cContext) { animationsEnabled(cContext) }
    CompositionLocalProvider(
        LocalSousColors provides if (blDark) DARK_COLORS else LIGHT_COLORS,
        LocalSousTypography provides SOUS_TYPOGRAPHY,
        LocalAnimationsEnabled provides blAnimationsEnabled,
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

    /** False when the system's "Remove animations" is on. */
    val blAnimationsEnabled: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalAnimationsEnabled.current
}
