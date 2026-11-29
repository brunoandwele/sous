package br.com.andwele.sous.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.x contrast of the brand pairs: 4.5:1 for text, 3:1 for large text and state marks. */
class ContrastTest {

    private fun contrast(cForeground: Color, cBackground: Color): Float {
        val fFront = cForeground.compositeOver(cBackground).luminance()
        val fBack = cBackground.luminance()
        return (maxOf(fFront, fBack) + 0.05f) / (minOf(fFront, fBack) + 0.05f)
    }

    private fun assertAtLeast(fMinimum: Float, cForeground: Color, cBackground: Color, sPair: String) {
        val fRatio = contrast(cForeground, cBackground)
        assertTrue("$sPair: $fRatio < $fMinimum", fRatio >= fMinimum)
    }

    @Test
    fun textIsReadableOnEverySurfaceOfBothThemes() {
        listOf(DARK_COLORS, LIGHT_COLORS).forEach { cColors ->
            val sTheme = if (cColors.blIsDark) "dark" else "light"
            listOf(cColors.cBackground, cColors.cSurface, cColors.cStage).forEach { cSurface ->
                assertAtLeast(4.5f, cColors.cInk, cSurface, "$sTheme ink")
                assertAtLeast(4.5f, cColors.cSecondary, cSurface, "$sTheme secondary")
            }
            assertAtLeast(4.5f, cColors.cOnAccent, cColors.cAccent, "$sTheme on accent")
            assertAtLeast(4.5f, cColors.cOnAccent, cColors.cAccentPressed, "$sTheme on accent pressed")
        }
    }

    @Test
    fun voltWorksAsAStateMarkOnDarkButNotAsTextOnLight() {
        assertAtLeast(3f, VOLT, DARK_COLORS.cBackground, "volt on dark")
        assertTrue(contrast(VOLT, LIGHT_COLORS.cBackground) < 3f)
    }
}
