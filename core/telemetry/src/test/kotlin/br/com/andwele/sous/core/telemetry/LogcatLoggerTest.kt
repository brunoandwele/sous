package br.com.andwele.sous.core.telemetry

import br.com.andwele.sous.core.domain.telemetry.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogcatLoggerTest {

    @Test
    fun levelsBelowTheMinimumAreNotLoggable() {
        val cLogger = LogcatLogger(enMinLevel = LogLevel.WARN)

        assertFalse(cLogger.isLoggable(LogLevel.DEBUG))
        assertFalse(cLogger.isLoggable(LogLevel.INFO))
        assertTrue(cLogger.isLoggable(LogLevel.WARN))
        assertTrue(cLogger.isLoggable(LogLevel.ERROR))
    }

    @Test
    fun tagIsPrefixedAndFitsTheAndroid6Limit() {
        assertEquals("Sous/wake", logcatTag("wake"))
        assertEquals(23, logcatTag("a-module-name-that-is-too-long").length)
    }
}
