package br.com.andwele.sous.feature.recipes

import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeStateTest {
    private val tRecipe = Recipe(
        sTitle = "Arroz",
        iServings = 4,
        lsIngredients = listOf(Ingredient(sName = "arroz", sAmount = "2 xícaras")),
        lsSteps = listOf(
            RecipeStep(sText = "Refogue", iMinutes = 2),
            RecipeStep(sText = "Cozinhe", iMinutes = 15),
            RecipeStep(sText = "Sirva", iMinutes = null),
        ),
    )

    @Test
    fun stepsMoveWithinTheRecipeOnly() {
        val cState = RecipeState().apply { show(tRecipe) }

        assertFalse(cState.previous())
        assertTrue(cState.next())
        assertTrue(cState.next())
        assertFalse(cState.next())
        assertEquals(2, cState.flUiState.value.iCurrentStep)
        assertTrue(cState.moveTo(0))
        assertEquals(0, cState.flUiState.value.iCurrentStep)
    }

    @Test
    fun showingARecipeStartsAtTheFirstStepWithItsServings() {
        val cState = RecipeState().apply {
            show(tRecipe)
            next()
            setServings(8)
            show(tRecipe)
        }

        assertEquals(0, cState.flUiState.value.iCurrentStep)
        assertEquals(4, cState.flUiState.value.iServings)
    }

    @Test
    fun servingsStayBetweenOneAndTheMaximumAndScaleTheAmounts() {
        val cState = RecipeState().apply { show(tRecipe) }

        cState.setServings(0)
        assertEquals(1, cState.flUiState.value.iServings)
        cState.setServings(99)
        assertEquals(MAX_SERVINGS, cState.flUiState.value.iServings)
        cState.setServings(6)
        assertEquals(1.5, cState.flUiState.value.dScale, 1e-9)
    }

    @Test
    fun nothingMovesWithoutARecipe() {
        val cState = RecipeState()

        assertFalse(cState.next())
        cState.setServings(3)
        assertNull(cState.flUiState.value.tRecipe)
        assertEquals(0, cState.flUiState.value.iServings)
    }

    @Test
    fun amountsScaleTheirLeadingQuantity() {
        assertEquals("3 xícaras", scaledAmount("2 xícaras", 1.5))
        assertEquals("1 colher", scaledAmount("1/2 colher", 2.0))
        assertEquals("3 kg", scaledAmount("1 1/2 kg", 2.0))
        assertEquals("0,8 l", scaledAmount("0,5 l", 1.5))
        assertEquals("750g", scaledAmount("500g", 1.5))
        assertEquals("a gosto", scaledAmount("a gosto", 2.0))
        assertEquals("2 xícaras", scaledAmount("2 xícaras", 1.0))
        assertEquals("1/0 x", scaledAmount("1/0 x", 2.0))
    }

    @Test
    fun aLatePhotoOnlyLandsOnTheRecipeItWasFoundFor() {
        val cState = RecipeState()
        val tFirst = Recipe(
            sTitle = "Feijoada",
            iServings = 6,
            lsIngredients = emptyList(),
            lsSteps = listOf(RecipeStep(sText = "Cozinhe.", iMinutes = null)),
        )
        cState.show(tFirst)
        cState.show(tFirst.copy(sTitle = "Arroz"))

        cState.setImage(sForTitle = "Feijoada", sUrl = "https://cdn.example/feijoada.jpg")
        assertNull(cState.tShown?.sImageUrl)

        cState.setImage(sForTitle = "Arroz", sUrl = "https://cdn.example/arroz.jpg")
        assertEquals("https://cdn.example/arroz.jpg", cState.tShown?.sImageUrl)
    }

    @Test
    fun anOddOrHugeQuantityIsNeverACrash() {
        assertEquals("1,5 xícaras", scaledAmount("1,5/2 xícaras", 2.0))
        assertEquals("6000000000 g", scaledAmount("3000000000 g", 2.0))
        val sHuge = "9".repeat(400) + " g"
        assertEquals(sHuge, scaledAmount(sHuge, 2.0))
        val sBeyondLong = "9".repeat(30) + " g"
        assertEquals(sBeyondLong, scaledAmount(sBeyondLong, 2.0))
    }
}
