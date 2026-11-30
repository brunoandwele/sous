package br.com.andwele.sous.gateway.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SqliteRecipeBookTest {
    private val cContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val sFile = "recipes-test.db"

    private fun recipe(sTitle: String) = Recipe(
        sTitle = sTitle,
        iServings = 2,
        lsIngredients = listOf(Ingredient(sName = "feijão", sAmount = "500 g")),
        lsSteps = listOf(RecipeStep(sText = "Cozinhe", iMinutes = 40)),
    )

    @After
    fun deleteDatabase() {
        cContext.deleteDatabase(sFile)
    }

    @Test
    fun savedRecipesSurviveANewBookAndAreFoundByName() = runTest {
        SqliteRecipeBook(cContext, sFile).save(recipe("Feijoada à mineira"))
        SqliteRecipeBook(cContext, sFile).save(recipe("Pão de queijo"))

        val cBook = SqliteRecipeBook(cContext, sFile)

        val lsTitles = (cBook.list() as Outcome.Success).cValue.map { it.tRecipe.sTitle }
        assertEquals(listOf("Pão de queijo", "Feijoada à mineira"), lsTitles)
        val tFound = (cBook.find("FEIJOADA") as Outcome.Success).cValue
        assertEquals("Feijoada à mineira", tFound?.tRecipe?.sTitle)
        assertNull((cBook.find("lasanha") as Outcome.Success).cValue)
        assertNull((cBook.find("%") as Outcome.Success).cValue)
    }

    @Test
    fun anEmptySearchFindsNothing() = runTest {
        val cBook = SqliteRecipeBook(cContext, sFile)
        cBook.save(recipe("Feijoada"))

        assertNull((cBook.find("") as Outcome.Success).cValue)
        assertNull((cBook.find("   ") as Outcome.Success).cValue)
    }

    @Test
    fun aNullInTheRowIsNotTheWordNull() {
        val sJson = """{"title":"A","servings":1,"ingredients":[{"name":"sal","amount":null}],"image":null}"""

        val tRead = recipeOf(sJson)

        assertEquals("", tRead?.lsIngredients?.single()?.sAmount)
        assertNull(tRead?.sImageUrl)
    }

    @Test
    fun savingTheSameDishAgainReplacesItAndDeleteRemovesIt() = runTest {
        val cBook = SqliteRecipeBook(cContext, sFile)
        cBook.save(recipe("Feijoada"))
        val tSecond = (cBook.save(recipe("feijoada").copy(iServings = 8)) as Outcome.Success).cValue

        val lsSaved = (cBook.list() as Outcome.Success).cValue
        assertEquals(1, lsSaved.size)
        assertEquals(8, lsSaved.single().tRecipe.iServings)

        cBook.delete(tSecond.lId)
        assertEquals(0, (cBook.list() as Outcome.Success).cValue.size)
    }
}
