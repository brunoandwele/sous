package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.memory.MemoryBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * The household facts in a small text file, one per line. A few dozen lines need no database; a write goes to a
 * temporary file renamed over the old one, so a power cut leaves either the old facts or the new ones.
 */
class FileMemoryBook(private val cFile: File, private val iMaxFacts: Int = MAX_FACTS) : MemoryBook {
    private val cLock = Mutex()

    override suspend fun facts(): Outcome<List<String>> = io { Outcome.Success(read()) }

    override suspend fun remember(sFact: String): Outcome<Unit> = io {
        val sClean = clean(sFact)
        if (sClean.isEmpty()) return@io Outcome.Failure(FailureReason.UNKNOWN)
        val lsKept = read().filterNot { it.equals(sClean, ignoreCase = true) }
        write((lsKept + sClean).takeLast(iMaxFacts))
        Outcome.Success(Unit)
    }

    override suspend fun forget(sAbout: String): Outcome<Int> = io {
        val sNeedle = clean(sAbout)
        if (sNeedle.isEmpty()) return@io Outcome.Success(0)
        val lsFacts = read()
        val lsKept = lsFacts.filterNot { it.contains(sNeedle, ignoreCase = true) }
        if (lsKept.size != lsFacts.size) write(lsKept)
        Outcome.Success(lsFacts.size - lsKept.size)
    }

    private fun read(): List<String> =
        if (cFile.exists()) cFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() } else emptyList()

    private fun write(lsFacts: List<String>) {
        cFile.parentFile?.mkdirs()
        val cTemp = File(cFile.path + ".tmp")
        cTemp.writeText(lsFacts.joinToString(separator = "\n", postfix = "\n"), Charsets.UTF_8)
        if (!cTemp.renameTo(cFile)) throw IOException("rename failed")
    }

    private suspend fun <T> io(fnBlock: () -> Outcome<T>): Outcome<T> = withContext(Dispatchers.IO) {
        cLock.withLock {
            try {
                fnBlock()
            } catch (eIo: IOException) {
                Outcome.Failure(FailureReason.UNAVAILABLE)
            }
        }
    }
}

/** One line, bounded: a fact is a sentence, not a document. */
internal fun clean(sFact: String): String =
    sFact.replace(Regex("\\s+"), " ").trim().take(MAX_FACT_CHARS)

/** Enough for a household; the prompt stays short enough for the Live session's setup. */
private const val MAX_FACTS = 40
private const val MAX_FACT_CHARS = 200
