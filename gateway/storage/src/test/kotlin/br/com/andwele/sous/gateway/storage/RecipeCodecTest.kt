package br.com.andwele.sous.gateway.storage

import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeCodecTest {
    private val tRecipe = Recipe(
        sTitle = "Arroz soltinho",
        iServings = 4,
        lsIngredients = listOf(Ingredient(sName = "arroz", sAmount = "2 xícaras"), Ingredient(sName = "sal", sAmount = "")),
        lsSteps = listOf(RecipeStep(sText = "Refogue o alho", iMinutes = 2), RecipeStep(sText = "Sirva", iMinutes = null)),
        sImageUrl = "https://example.com/arroz.jpg",
    )

    @Test
    fun aRecipeSurvivesTheRoundTrip() {
        assertEquals(tRecipe, recipeOf(tRecipe.toJson()))
    }

    @Test
    fun aRecipeWithoutPhotoKeepsNoPhoto() {
        val tPlain = tRecipe.copy(sImageUrl = null)

        assertEquals(tPlain, recipeOf(tPlain.toJson()))
    }

    @Test
    fun aRowThatIsNotARecipeIsSkipped() {
        assertNull(recipeOf("""{"servings":2}"""))
        assertNull(recipeOf("not json"))
    }

    @Test
    fun titlesMatchIgnoringCaseAccentsAndSpaces() {
        assertEquals("feijoada a mineira", titleKey("  Feijoada  à MINEIRA "))
        assertEquals(titleKey("Pão de Queijo"), titleKey("pao de queijo"))
    }
}
