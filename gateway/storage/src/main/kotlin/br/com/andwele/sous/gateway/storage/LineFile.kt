package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * A short text file of lines, read and written whole. A write goes to a temporary file renamed over the old one,
 * so a power cut leaves either the old lines or the new ones. Callers run [read] and [write] inside [io].
 */
internal class LineFile(private val cFile: File) {
    private val cLock = Mutex()

    fun read(): List<String> =
        if (cFile.exists()) cFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() } else emptyList()

    fun write(lsLines: List<String>) {
        cFile.parentFile?.mkdirs()
        val cTemp = File(cFile.path + ".tmp")
        cTemp.writeText(lsLines.joinToString(separator = "\n", postfix = "\n"), Charsets.UTF_8)
        if (!cTemp.renameTo(cFile)) throw IOException("rename failed")
    }

    /** One caller at a time, off the main thread; a disk failure is an [Outcome.Failure], never a throw. */
    suspend fun <T> io(fnBlock: () -> Outcome<T>): Outcome<T> = withContext(Dispatchers.IO) {
        cLock.withLock {
            try {
                fnBlock()
            } catch (eIo: IOException) {
                Outcome.Failure(FailureReason.UNAVAILABLE)
            }
        }
    }
}
