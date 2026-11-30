package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileMemoryBookTest {
    @get:Rule
    val cFolder = TemporaryFolder()

    private fun book(iMax: Int = 40) = FileMemoryBook(File(cFolder.root, "memory/facts.txt"), iMaxFacts = iMax)

    private fun FileMemoryBook.lsFacts(): List<String> = runBlocking { (facts() as Outcome.Success).cValue }

    @Test
    fun factsSurviveANewInstance() = runBlocking {
        book().remember("Moramos em  Campinas\n")
        book().remember("A Ana é alérgica a camarão")
        assertEquals(listOf("Moramos em Campinas", "A Ana é alérgica a camarão"), book().lsFacts())
    }

    @Test
    fun theSameFactIsKeptOnceAndMovesToTheEnd() = runBlocking {
        val cBook = book()
        cBook.remember("Gostamos de comida apimentada")
        cBook.remember("Somos quatro em casa")
        cBook.remember("gostamos de comida apimentada")
        assertEquals(listOf("Somos quatro em casa", "gostamos de comida apimentada"), cBook.lsFacts())
    }

    @Test
    fun theOldestFactGoesWhenFull() = runBlocking {
        val cBook = book(iMax = 2)
        listOf("um", "dois", "três").forEach { cBook.remember(it) }
        assertEquals(listOf("dois", "três"), cBook.lsFacts())
    }

    @Test
    fun forgetDropsEveryMatchAndCountsThem() = runBlocking {
        val cBook = book()
        listOf("A Ana é alérgica a camarão", "A Ana não come cebola", "Moramos em Campinas").forEach { cBook.remember(it) }
        assertEquals(Outcome.Success(2), cBook.forget("ana"))
        assertEquals(listOf("Moramos em Campinas"), cBook.lsFacts())
    }

    @Test
    fun aBlankFactIsRefused() = runBlocking {
        val cBook = book()
        assertEquals(true, cBook.remember("   ") is Outcome.Failure)
        assertEquals(emptyList<String>(), cBook.lsFacts())
    }
}
