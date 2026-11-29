package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.list.ShoppingList
import java.io.File

/** The shopping list in a text file, one item per line, written the same safe way as [FileMemoryBook]. */
class FileShoppingList(cFile: File, private val iMaxItems: Int = MAX_ITEMS) : ShoppingList {
    private val cLines = LineFile(cFile)

    override suspend fun items(): Outcome<List<String>> = cLines.io { Outcome.Success(cLines.read()) }

    override suspend fun add(lsItems: List<String>): Outcome<Int> = cLines.io {
        val lsList = cLines.read().toMutableList()
        var iAdded = 0
        for (sItem in lsItems.map(::clean).filter { it.isNotEmpty() }) {
            if (lsList.size >= iMaxItems) break
            if (lsList.none { it.equals(sItem, ignoreCase = true) }) {
                lsList += sItem
                iAdded++
            }
        }
        if (iAdded > 0) cLines.write(lsList)
        Outcome.Success(iAdded)
    }

    override suspend fun remove(sAbout: String): Outcome<Int> = cLines.io {
        val sNeedle = clean(sAbout)
        if (sNeedle.isEmpty()) return@io Outcome.Success(0)
        val lsList = cLines.read()
        val lsKept = lsList.filterNot { it.contains(sNeedle, ignoreCase = true) }
        if (lsKept.size != lsList.size) cLines.write(lsKept)
        Outcome.Success(lsList.size - lsKept.size)
    }

    override suspend fun clear(): Outcome<Unit> = cLines.io {
        cLines.write(emptyList())
        Outcome.Success(Unit)
    }
}

/** A list longer than this is a sign of a runaway tool call, not a shopping trip. */
private const val MAX_ITEMS = 100
