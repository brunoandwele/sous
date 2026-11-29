package br.com.andwele.sous.core.telemetry

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.system.exitProcess

private const val ENTRY_MARK = "=== "
private const val MAX_CAUSE_DEPTH = 16

/**
 * Local record of uncaught exceptions, written synchronously (temp file + fsync + rename) before the process
 * dies, and trimmed to the newest entries that fit in [iMaxBytes]. Release builds have no Logcat, so this is
 * the only crash trace.
 *
 * Each entry holds time, app version, thread name and the stack with exception class names only: messages
 * can carry user text (transcripts, prompts), so they are never written. Frames are obfuscated in release;
 * `device/scripts/journal.sh` reads the file and retraces it with the build's mapping.
 */
class CrashJournal(
    private val cFile: File,
    private val sVersion: String,
    private val iMaxBytes: Int = 64 * 1024,
    private val fnNow: () -> Long = System::currentTimeMillis,
) {

    /** Chains to the handler that was installed before, so the system still reports and kills the process. */
    fun install() {
        val cPrevious = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { cThread, eCrash ->
            // A failure to record (full disk, I/O error) must never replace the original crash: it rides
            // along as a suppressed exception, so the system's report still shows why the journal is missing.
            runCatching { record(sThreadName = cThread.name, eCrash = eCrash) }
                .onFailure { eRecord -> eCrash.addSuppressed(eRecord) }
            if (cPrevious != null) cPrevious.uncaughtException(cThread, eCrash) else exitProcess(10)
        }
    }

    fun record(sThreadName: String, eCrash: Throwable) {
        val sEntry = buildString {
            append(ENTRY_MARK).append(timestamp(fnNow())).append(" version=").append(sVersion)
            append(" thread=").append(sThreadName).append('\n')
            appendStack(eCrash)
        }
        val sJournal = trimToNewest(readExisting() + sEntry)
        writeSync(sJournal)
    }

    fun read(): String = readExisting()

    /** An unreadable journal starts over empty: losing old entries beats losing the crash being recorded. */
    private fun readExisting(): String =
        runCatching { if (cFile.exists()) cFile.readText() else "" }.getOrElse { "" }

    /** Drops whole entries from the start until the journal fits; a single oversized entry is cut at the end. */
    private fun trimToNewest(sJournal: String): String {
        var sKept = sJournal
        while (sKept.toByteArray().size > iMaxBytes) {
            val iNext = sKept.indexOf("\n$ENTRY_MARK")
            if (iNext < 0) return sKept.take(iMaxBytes / 2)
            sKept = sKept.substring(iNext + 1)
        }
        return sKept
    }

    private fun writeSync(sJournal: String) {
        val cTemp = File(cFile.parentFile, "${cFile.name}.tmp")
        FileOutputStream(cTemp).use { cStream ->
            cStream.write(sJournal.toByteArray())
            cStream.fd.sync()
        }
        check(cTemp.renameTo(cFile)) { "rename failed" }
    }

    private fun timestamp(lMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date(lMillis))
}

internal fun StringBuilder.appendStack(eCrash: Throwable) {
    val stSeen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    var eCurrent: Throwable? = eCrash
    var sPrefix = ""
    var iDepth = 0
    while (eCurrent != null && iDepth < MAX_CAUSE_DEPTH && stSeen.add(eCurrent)) {
        append(sPrefix).append(eCurrent.javaClass.name).append('\n')
        eCurrent.stackTrace.forEach { cFrame -> append("\tat ").append(cFrame).append('\n') }
        eCurrent.suppressed.forEach { eSuppressed -> append("\tSuppressed: ").append(eSuppressed.javaClass.name).append('\n') }
        eCurrent = eCurrent.cause
        sPrefix = "Caused by: "
        iDepth++
    }
}
