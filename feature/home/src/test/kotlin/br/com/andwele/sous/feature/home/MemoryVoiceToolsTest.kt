package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.memory.MemoryBook
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryVoiceToolsTest {

    private class FakeMemory(private val blBroken: Boolean = false) : MemoryBook {
        val lsFacts = mutableListOf<String>()

        override suspend fun facts(): Outcome<List<String>> =
            if (blBroken) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(lsFacts.toList())

        override suspend fun remember(sFact: String): Outcome<Unit> {
            if (blBroken || sFact.isBlank()) return Outcome.Failure(FailureReason.UNAVAILABLE)
            lsFacts += sFact
            return Outcome.Success(Unit)
        }

        override suspend fun forget(sAbout: String): Outcome<Int> {
            val iBefore = lsFacts.size
            lsFacts.removeAll { it.contains(sAbout, ignoreCase = true) }
            return Outcome.Success(iBefore - lsFacts.size)
        }
    }

    @Test
    fun rememberedFactsReachTheNextPrompt() = runTest {
        val cMemory = FakeMemory()
        val cTools = MemoryVoiceTools(cMemory)
        assertEquals("remembered", cTools.call("remember_fact", mapOf("fact" to "Moramos em Campinas"))["status"])
        assertEquals(
            "\nWhat you know about this household from earlier conversations, kept with remember_fact: " +
                "Moramos em Campinas.",
            rememberedContext(cMemory),
        )
    }

    @Test
    fun forgetReportsHowManyWentAway() = runTest {
        val cMemory = FakeMemory().apply { lsFacts += listOf("A Ana é alérgica a camarão", "Moramos em Campinas") }
        val mpResult = MemoryVoiceTools(cMemory).call("forget_fact", mapOf("about" to "camarão"))
        assertEquals(mapOf("status" to "forgotten", "count" to 1), mpResult)
        assertEquals(listOf("Moramos em Campinas"), cMemory.lsFacts)
    }

    @Test
    fun aBrokenBookIsARefusalAndAnEmptyContext() = runTest {
        val cMemory = FakeMemory(blBroken = true)
        val mpResult = MemoryVoiceTools(cMemory).call("remember_fact", mapOf("fact" to "x"))
        assertEquals(mapOf("status" to "error", "reason" to "memory_unavailable"), mpResult)
        assertEquals("", rememberedContext(cMemory))
    }
}
