package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.recipe.RecipeDisplay
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import br.com.andwele.sous.core.domain.recipe.SavedRecipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeBookVoiceToolsTest {

    private class FakeBook(private val blBroken: Boolean = false) : RecipeBook {
        val lsSaved = mutableListOf<SavedRecipe>()

        override suspend fun save(tRecipe: Recipe): Outcome<SavedRecipe> {
            if (blBroken) return Outcome.Failure(FailureReason.UNAVAILABLE)
            lsSaved.removeAll { it.tRecipe.sTitle.equals(tRecipe.sTitle, ignoreCase = true) }
            val tSaved = SavedRecipe(lId = lsSaved.size + 1L, tRecipe = tRecipe)
            lsSaved.add(0, tSaved)
            return Outcome.Success(tSaved)
        }

        override suspend fun list(): Outcome<List<SavedRecipe>> =
            if (blBroken) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(lsSaved.toList())

        override suspend fun find(sQuery: String): Outcome<SavedRecipe?> =
            if (blBroken) {
                Outcome.Failure(FailureReason.UNAVAILABLE)
            } else {
                Outcome.Success(lsSaved.firstOrNull { it.tRecipe.sTitle.contains(sQuery, ignoreCase = true) })
            }

        override suspend fun delete(lId: Long): Outcome<Unit> = Outcome.Success(Unit)
    }

    private class FakeDisplay : RecipeDisplay {
        override var tShown: Recipe? = null
        override val iCurrentStep: Int = 0

        override fun show(tRecipe: Recipe) {
            tShown = tRecipe
        }

        override fun next(): Boolean = false

        override fun previous(): Boolean = false

        override fun setServings(iServings: Int): Int = iServings
    }

    private fun recipe(sTitle: String) = Recipe(
        sTitle = sTitle,
        iServings = 6,
        lsIngredients = listOf(Ingredient(sName = "feijão", sAmount = "500 g"), Ingredient(sName = "sal", sAmount = "")),
        lsSteps = listOf(RecipeStep(sText = "Cozinhe.", iMinutes = 90)),
    )

    @Test
    fun savingNeedsARecipeOnScreen() = runTest {
        val cBook = FakeBook()
        val cDisplay = FakeDisplay()
        val cTools = RecipeBookVoiceTools(cBook, cDisplay, Dispatchers.Unconfined)
        assertEquals("no_recipe_on_screen", cTools.call("save_recipe", emptyMap())["reason"])

        cDisplay.show(recipe("Feijoada"))
        val mpResult = cTools.call("save_recipe", emptyMap())
        assertEquals("saved", mpResult["status"])
        assertEquals(listOf("Feijoada"), cBook.lsSaved.map { it.tRecipe.sTitle })
    }

    @Test
    fun openShowsTheSavedRecipeOrSaysItIsMissing() = runTest {
        val cBook = FakeBook().apply { save(recipe("Feijoada completa")) }
        val cDisplay = FakeDisplay()
        val cTools = RecipeBookVoiceTools(cBook, cDisplay, Dispatchers.Unconfined)

        assertEquals("missing_name", cTools.call("open_recipe", mapOf("name" to "  "))["reason"])
        assertEquals("recipe_not_saved", cTools.call("open_recipe", mapOf("name" to "lasanha"))["reason"])
        assertNull(cDisplay.tShown)

        val mpResult = cTools.call("open_recipe", mapOf("name" to "feijoada"))
        assertEquals("shown", mpResult["status"])
        assertEquals(6, mpResult["servings"])
        assertEquals("Feijoada completa", cDisplay.tShown?.sTitle)
        // A new session has never heard this recipe: it needs what to read aloud.
        assertEquals(listOf("500 g feijão", "sal"), mpResult["ingredients"])
        assertEquals(1, mpResult["step_number"])
        assertEquals("Cozinhe.", mpResult["text"])
        assertEquals(90, mpResult["minutes"])
    }

    @Test
    fun listReturnsTheTitlesMostRecentFirst() = runTest {
        val cBook = FakeBook().apply {
            save(recipe("Arroz"))
            save(recipe("Feijão"))
        }
        val mpResult = RecipeBookVoiceTools(cBook, FakeDisplay(), Dispatchers.Unconfined).call("list_recipes", emptyMap())
        assertEquals(2, mpResult["count"])
        assertEquals(listOf("Feijão", "Arroz"), mpResult["titles"])
    }

    @Test
    fun aBrokenBookIsARefusalNotACrash() = runTest {
        val cDisplay = FakeDisplay().apply { show(recipe("Feijoada")) }
        val cTools = RecipeBookVoiceTools(FakeBook(blBroken = true), cDisplay, Dispatchers.Unconfined)
        listOf("save_recipe" to emptyMap(), "open_recipe" to mapOf("name" to "x"), "list_recipes" to emptyMap())
            .forEach { (sName, mpArgs) -> assertEquals("book_unavailable", cTools.call(sName, mpArgs)["reason"]) }
    }
}
