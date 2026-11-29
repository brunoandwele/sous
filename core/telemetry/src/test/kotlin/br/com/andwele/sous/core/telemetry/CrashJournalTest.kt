package br.com.andwele.sous.core.telemetry

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CrashJournalTest {

    @get:Rule
    val cTemp = TemporaryFolder()

    private val cOriginalHandler: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()

    @After
    fun restoreHandler() {
        Thread.setDefaultUncaughtExceptionHandler(cOriginalHandler)
    }

    private fun journal(iMaxBytes: Int = 64 * 1024) = CrashJournal(
        cFile = cTemp.root.resolve("crash-journal.txt"),
        sVersion = "1.0 (1)",
        iMaxBytes = iMaxBytes,
        fnNow = { 0L },
    )

    @Test
    fun entryHasVersionThreadAndClassNamesButNoMessages() {
        val cJournal = journal()
        val eCrash = IllegalStateException("user said: secret recipe", IOException("token=abc"))

        cJournal.record(sThreadName = "main", eCrash = eCrash)

        val sText = cJournal.read()
        assertTrue(sText.startsWith("=== "))
        assertTrue(sText.contains(" version=1.0 (1) thread=main\n"))
        assertTrue(sText.contains("\njava.lang.IllegalStateException\n"))
        assertTrue(sText.contains("\nCaused by: java.io.IOException\n"))
        assertTrue(sText.contains("\tat br.com.andwele.sous.core.telemetry.CrashJournalTest"))
        assertFalse(sText.contains("secret recipe"))
        assertFalse(sText.contains("token=abc"))
    }

    @Test
    fun keepsOnlyTheNewestEntriesThatFit() {
        val cJournal = journal(iMaxBytes = 6 * 1024)

        repeat(20) { iIndex -> cJournal.record(sThreadName = "worker-$iIndex", eCrash = RuntimeException()) }

        val sText = cJournal.read()
        assertTrue(sText.toByteArray().size <= 6 * 1024)
        assertTrue(sText.startsWith("=== "))
        assertTrue(sText.contains("thread=worker-19\n"))
        assertFalse(sText.contains("thread=worker-0\n"))
    }

    @Test
    fun causeCycleDoesNotLoopForever() {
        val eFirst = RuntimeException()
        val eSecond = IllegalArgumentException(eFirst)
        eFirst.initCause(eSecond)

        journal().record(sThreadName = "main", eCrash = eFirst)

        assertEquals(2, journal().read().lines().count { it.endsWith("Exception") })
    }

    @Test
    fun installedHandlerRecordsAndChainsToThePreviousOne() {
        var eForwarded: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, eCrash -> eForwarded = eCrash }
        val cJournal = journal()
        cJournal.install()
        val eCrash = IllegalStateException()

        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), eCrash)

        assertSame(eCrash, eForwarded)
        assertTrue(cJournal.read().contains("java.lang.IllegalStateException"))
    }

    @Test
    fun recordingFailureStillForwardsTheCrashWithTheFailureAttached() {
        var eForwarded: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, eCrash -> eForwarded = eCrash }
        // The journal's parent is a regular file, so the temp file cannot be created.
        val cBlocker = cTemp.newFile("not-a-directory")
        CrashJournal(cFile = cBlocker.resolve("crash-journal.txt"), sVersion = "1.0 (1)").install()
        val eCrash = IllegalStateException()

        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), eCrash)

        assertSame(eCrash, eForwarded)
        assertEquals(1, eCrash.suppressed.size)
    }
}
