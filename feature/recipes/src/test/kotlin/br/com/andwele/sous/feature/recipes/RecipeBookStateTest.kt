package br.com.andwele.sous.feature.recipes

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import br.com.andwele.sous.core.domain.recipe.SavedRecipe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeBookStateTest {

    private class FakeBook(var blBroken: Boolean = false) : RecipeBook {
        val lsSaved = mutableListOf(saved(1, "Feijoada", 90), saved(2, "Arroz", null))
        val lsDeleted = mutableListOf<Long>()

        override suspend fun save(tRecipe: Recipe): Outcome<SavedRecipe> = error("not used")

        override suspend fun list(): Outcome<List<SavedRecipe>> =
            if (blBroken) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(lsSaved.toList())

        override suspend fun find(sQuery: String): Outcome<SavedRecipe?> = error("not used")

        override suspend fun delete(lId: Long): Outcome<Unit> {
            if (blBroken) return Outcome.Failure(FailureReason.UNAVAILABLE)
            lsDeleted += lId
            lsSaved.removeAll { it.lId == lId }
            return Outcome.Success(Unit)
        }
    }

    @Test
    fun refreshLoadsTheBookOrSaysItIsUnavailable() = runTest(UnconfinedTestDispatcher()) {
        val cBook = FakeBook()
        val cState = RecipeBookState(cScope = this, cBook = cBook)
        assertFalse(cState.flUiState.value.blIsLoaded)

        cState.refresh()
        assertEquals(listOf("Feijoada", "Arroz"), cState.flUiState.value.lsRecipes.map { it.tRecipe.sTitle })
        assertTrue(cState.flUiState.value.blIsLoaded)

        cBook.blBroken = true
        cState.refresh()
        assertTrue(cState.flUiState.value.blIsUnavailable)
        assertEquals(2, cState.flUiState.value.lsRecipes.size)
    }

    @Test
    fun deletingTakesTwoTapsOnTheSameCard() = runTest(UnconfinedTestDispatcher()) {
        val cBook = FakeBook()
        val cState = RecipeBookState(cScope = this, cBook = cBook).apply { refresh() }

        cState.deleteTapped(1)
        assertEquals(1L, cState.flUiState.value.lArmedId)
        cState.deleteTapped(2)
        assertEquals(2L, cState.flUiState.value.lArmedId)
        assertTrue(cBook.lsDeleted.isEmpty())

        cState.deleteTapped(2)
        assertNull(cState.flUiState.value.lArmedId)
        assertEquals(listOf(2L), cBook.lsDeleted)
        assertEquals(listOf("Feijoada"), cState.flUiState.value.lsRecipes.map { it.tRecipe.sTitle })

        cState.deleteTapped(1)
        cState.disarm()
        assertNull(cState.flUiState.value.lArmedId)
    }

    @Test
    fun aDeleteThatFailedKeepsTheCardAndSaysSoUntilItWorks() = runTest(UnconfinedTestDispatcher()) {
        val cBook = FakeBook()
        val cState = RecipeBookState(cScope = this, cBook = cBook).apply { refresh() }

        cBook.blBroken = true
        repeat(2) { cState.deleteTapped(1) }
        assertTrue(cState.flUiState.value.blIsUnavailable)
        assertEquals(2, cState.flUiState.value.lsRecipes.size)

        cBook.blBroken = false
        repeat(2) { cState.deleteTapped(1) }
        assertFalse(cState.flUiState.value.blIsUnavailable)
        assertEquals(1, cState.flUiState.value.lsRecipes.size)
    }

    @Test
    fun totalMinutesAddsOnlyTimedSteps() {
        assertEquals(90, totalMinutes(saved(1, "Feijoada", 90)))
        assertEquals(0, totalMinutes(saved(2, "Arroz", null)))
    }
}

private fun saved(lId: Long, sTitle: String, iMinutes: Int?) = SavedRecipe(
    lId = lId,
    tRecipe = Recipe(
        sTitle = sTitle,
        iServings = 4,
        lsIngredients = emptyList(),
        lsSteps = listOf(RecipeStep(sText = "Prepare.", iMinutes = null), RecipeStep(sText = "Cozinhe.", iMinutes = iMinutes)),
    ),
)
