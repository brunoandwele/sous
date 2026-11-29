package br.com.andwele.sous.core.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTextTest {

    @Test
    fun onlyTheColonsTakeTheColonColor() {
        val cText = clockString(sTime = "14:32:05", cDigits = Color.White, cColon = VOLT)

        assertEquals("14:32:05", cText.text)
        val lsColored = cText.spanStyles.map { cRange -> cText.text[cRange.start] to cRange.item.color }
        assertEquals(8, lsColored.size)
        lsColored.forEach { (chGlyph, cColor) ->
            assertEquals("glyph '$chGlyph'", if (chGlyph == ':') VOLT else Color.White, cColor)
        }
    }

    @Test
    fun anEmptyTimeRendersNothing() {
        assertEquals("", clockString(sTime = "", cDigits = Color.White, cColon = VOLT).text)
    }
}
