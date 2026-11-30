package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.memory.MemoryBook
import java.io.File

/**
 * The household facts in a small text file, one per line: a few dozen lines need no database.
 */
class FileMemoryBook(cFile: File, private val iMaxFacts: Int = MAX_FACTS) : MemoryBook {
    private val cLines = LineFile(cFile)

    override suspend fun facts(): Outcome<List<String>> = cLines.io { Outcome.Success(cLines.read()) }

    override suspend fun remember(sFact: String): Outcome<Unit> = cLines.io {
        val sClean = clean(sFact)
        if (sClean.isEmpty()) return@io Outcome.Failure(FailureReason.UNKNOWN)
        val lsKept = cLines.read().filterNot { it.equals(sClean, ignoreCase = true) }
        cLines.write((lsKept + sClean).takeLast(iMaxFacts))
        Outcome.Success(Unit)
    }

    override suspend fun forget(sAbout: String): Outcome<Int> = cLines.io {
        val sNeedle = clean(sAbout)
        if (sNeedle.isEmpty()) return@io Outcome.Success(0)
        val lsFacts = cLines.read()
        val lsKept = lsFacts.filterNot { it.contains(sNeedle, ignoreCase = true) }
        if (lsKept.size != lsFacts.size) cLines.write(lsKept)
        Outcome.Success(lsFacts.size - lsKept.size)
    }
}

/** One line, bounded: a fact is a sentence, not a document. */
internal fun clean(sFact: String): String =
    sFact.replace(Regex("\\s+"), " ").trim().take(MAX_FACT_CHARS)

/** Enough for a household; the prompt stays short enough for the Live session's setup. */
private const val MAX_FACTS = 40
private const val MAX_FACT_CHARS = 200
