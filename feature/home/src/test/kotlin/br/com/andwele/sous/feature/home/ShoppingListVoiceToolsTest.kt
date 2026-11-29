package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.list.ShoppingList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ShoppingListVoiceToolsTest {

    private class FakeList(private val blBroken: Boolean = false) : ShoppingList {
        val lsItems = mutableListOf<String>()

        override suspend fun items(): Outcome<List<String>> =
            if (blBroken) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(lsItems.toList())

        override suspend fun add(lsItems: List<String>): Outcome<Int> {
            if (blBroken) return Outcome.Failure(FailureReason.UNAVAILABLE)
            this.lsItems += lsItems
            return Outcome.Success(lsItems.size)
        }

        override suspend fun remove(sAbout: String): Outcome<Int> {
            val iBefore = lsItems.size
            lsItems.removeAll { it.contains(sAbout, ignoreCase = true) }
            return Outcome.Success(iBefore - lsItems.size)
        }

        override suspend fun clear(): Outcome<Unit> = Outcome.Success(Unit).also { lsItems.clear() }
    }

    @Test
    fun addThenReadThenRemove() = runTest {
        val cList = FakeList()
        val cTools = ShoppingListVoiceTools(cList)
        assertEquals(
            mapOf("status" to "added", "count" to 2),
            cTools.call("add_to_shopping_list", mapOf("items" to listOf("Leite", "Ovos"))),
        )
        assertEquals(
            mapOf("status" to "ok", "count" to 2, "items" to listOf("Leite", "Ovos")),
            cTools.call("read_shopping_list", emptyMap()),
        )
        assertEquals(mapOf("status" to "removed", "count" to 1), cTools.call("remove_from_shopping_list", mapOf("about" to "leite")))
        assertEquals(listOf("Ovos"), cList.lsItems)
    }

    @Test
    fun addWithoutItemsIsRefused() = runTest {
        val mpResult = ShoppingListVoiceTools(FakeList()).call("add_to_shopping_list", mapOf("items" to "leite"))
        assertEquals(mapOf("status" to "error", "reason" to "missing_items"), mpResult)
    }

    @Test
    fun aBrokenListIsARefusal() = runTest {
        val mpResult = ShoppingListVoiceTools(FakeList(blBroken = true)).call("read_shopping_list", emptyMap())
        assertEquals(mapOf("status" to "error", "reason" to "list_unavailable"), mpResult)
    }
}
