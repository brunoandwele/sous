package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileShoppingListTest {
    @get:Rule
    val cFolder = TemporaryFolder()

    private fun list(iMax: Int = 100) = FileShoppingList(File(cFolder.root, "lists/shopping.txt"), iMaxItems = iMax)

    private fun FileShoppingList.lsItems(): List<String> = runBlocking { (items() as Outcome.Success).cValue }

    @Test
    fun addSkipsWhatIsAlreadyThereAndSurvivesANewInstance() = runBlocking {
        assertEquals(Outcome.Success(2), list().add(listOf("Arroz", "feijão")))
        assertEquals(Outcome.Success(1), list().add(listOf("arroz", "Cebola", " ")))
        assertEquals(listOf("Arroz", "feijão", "Cebola"), list().lsItems())
    }

    @Test
    fun addStopsAtTheLimit() = runBlocking {
        val cList = list(iMax = 2)
        assertEquals(Outcome.Success(2), cList.add(listOf("a", "b", "c")))
        assertEquals(listOf("a", "b"), cList.lsItems())
    }

    @Test
    fun removeAndClear() = runBlocking {
        val cList = list()
        cList.add(listOf("Leite integral", "Leite de coco", "Ovos"))
        assertEquals(Outcome.Success(2), cList.remove("leite"))
        assertEquals(listOf("Ovos"), cList.lsItems())
        cList.clear()
        assertEquals(emptyList<String>(), cList.lsItems())
    }
}
