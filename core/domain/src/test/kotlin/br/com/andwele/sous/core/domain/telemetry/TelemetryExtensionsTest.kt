package br.com.andwele.sous.core.domain.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class TelemetryExtensionsTest {

    private data class Entry(val enLevel: LogLevel, val sModule: String, val sMessage: String, val eCause: Throwable?)

    private class RecordingLogger(private val enMinLevel: LogLevel) : Logger {
        val lsEntries = mutableListOf<Entry>()

        override fun isLoggable(enLevel: LogLevel): Boolean = enLevel >= enMinLevel

        override fun write(enLevel: LogLevel, sModule: String, sMessage: String, eCause: Throwable?) {
            lsEntries += Entry(enLevel = enLevel, sModule = sModule, sMessage = sMessage, eCause = eCause)
        }
    }

    private class RecordingTracer : Tracer {
        val lsEvents = mutableListOf<String>()

        override fun beginSection(sName: String) {
            lsEvents += "begin:$sName"
        }

        override fun endSection() {
            lsEvents += "end"
        }
    }

    @Test
    fun disabledLevelNeverBuildsTheMessage() {
        val cLogger = RecordingLogger(enMinLevel = LogLevel.WARN)
        var blBuilt = false

        cLogger.debug("test") {
            blBuilt = true
            "event=ignored"
        }

        assertFalse(blBuilt)
        assertEquals(emptyList<Entry>(), cLogger.lsEntries)
    }

    @Test
    fun enabledLevelWritesModuleMessageAndCause() {
        val cLogger = RecordingLogger(enMinLevel = LogLevel.INFO)
        val eCause = IllegalStateException("boom")

        cLogger.info("wake") { "event=detected" }
        cLogger.error("gemini", eCause) { "event=request_failed" }

        assertEquals(
            listOf(
                Entry(enLevel = LogLevel.INFO, sModule = "wake", sMessage = "event=detected", eCause = null),
                Entry(enLevel = LogLevel.ERROR, sModule = "gemini", sMessage = "event=request_failed", eCause = eCause),
            ),
            cLogger.lsEntries,
        )
    }

    @Test
    fun traceWrapsTheBlockAndReturnsItsValue() {
        val cTracer = RecordingTracer()

        val iResult = cTracer.trace("stt") { 42 }

        assertEquals(42, iResult)
        assertEquals(listOf("begin:stt", "end"), cTracer.lsEvents)
    }

    @Test
    fun traceEndsTheSectionWhenTheBlockThrows() {
        val cTracer = RecordingTracer()
        val eExpected = IllegalArgumentException("bad frame")

        val eThrown = runCatching { cTracer.trace("tts") { throw eExpected } }.exceptionOrNull()

        assertSame(eExpected, eThrown)
        assertEquals(listOf("begin:tts", "end"), cTracer.lsEvents)
    }
}
