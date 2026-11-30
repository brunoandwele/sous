package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeDisplay
import br.com.andwele.sous.core.domain.voice.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RecipeVoiceToolsTest {

    private class FakeDisplay : RecipeDisplay {
        override var tShown: Recipe? = null
        override var iCurrentStep: Int = 0
        var iServings: Int = 0

        override fun show(tRecipe: Recipe) {
            tShown = tRecipe
            iCurrentStep = 0
        }

        override fun next(): Boolean {
            val iSteps = tShown?.lsSteps?.size ?: return false
            if (iCurrentStep + 1 >= iSteps) return false
            iCurrentStep++
            return true
        }

        override fun previous(): Boolean {
            if (tShown == null || iCurrentStep == 0) return false
            iCurrentStep--
            return true
        }

        override fun setServings(iServings: Int): Int {
            this.iServings = iServings.coerceAtMost(24)
            return this.iServings
        }
    }

    private val mpRice = mapOf(
        "title" to "  Arroz branco ",
        "servings" to 4.0,
        "ingredients" to listOf(
            mapOf("name" to "arroz", "amount" to "2 xícaras"),
            mapOf("name" to "", "amount" to "1"),
            "lixo",
        ),
        "steps" to listOf(
            mapOf("text" to "Refogue o alho."),
            mapOf("text" to "Cozinhe com a tampa.", "minutes" to 15),
        ),
    )

    @Test
    fun showRecipeOpensTheScreenAtTheFirstStep() = runTest {
        val cDisplay = FakeDisplay()
        val mpResult = RecipeVoiceTools(cDisplay, Dispatchers.Unconfined).call("show_recipe", mpRice)

        assertEquals("shown", mpResult["status"])
        assertEquals(1, mpResult["step_number"])
        assertEquals(2, mpResult["of"])
        val tShown = cDisplay.tShown!!
        assertEquals("Arroz branco", tShown.sTitle)
        assertEquals(4, tShown.iServings)
        assertEquals(listOf("arroz"), tShown.lsIngredients.map { it.sName })
        assertNull(tShown.lsSteps[0].iMinutes)
        assertEquals(15, tShown.lsSteps[1].iMinutes)
    }

    @Test
    fun aRecipeWithoutStepsIsRefused() = runTest {
        val cDisplay = FakeDisplay()
        val mpResult = RecipeVoiceTools(cDisplay, Dispatchers.Unconfined)
            .call("show_recipe", mpRice + ("steps" to emptyList<Any>()))

        assertEquals("error", mpResult["status"])
        assertNull(cDisplay.tShown)
    }

    @Test
    fun stepsWalkForwardAndBackAndStopAtTheEnds() = runTest {
        val cTools = RecipeVoiceTools(FakeDisplay(), Dispatchers.Unconfined)
        assertEquals("no_recipe_on_screen", cTools.call("next_step", emptyMap())["reason"])

        cTools.call("show_recipe", mpRice)
        assertEquals("at_first_step", cTools.call("previous_step", emptyMap())["status"])
        val mpSecond = cTools.call("next_step", emptyMap())
        assertEquals(2, mpSecond["step_number"])
        assertEquals(15, mpSecond["minutes"])
        assertEquals("finished", cTools.call("next_step", emptyMap())["status"])
        assertEquals(1, cTools.call("previous_step", emptyMap())["step_number"])
    }

    @Test
    fun servingsNeedARecipeAndAPositiveNumber() = runTest {
        val cDisplay = FakeDisplay()
        val cTools = RecipeVoiceTools(cDisplay, Dispatchers.Unconfined)
        assertEquals("no_recipe_on_screen", cTools.call("set_servings", mapOf("servings" to 2))["reason"])

        cTools.call("show_recipe", mpRice)
        assertEquals("invalid_servings", cTools.call("set_servings", mapOf("servings" to 0))["reason"])
        assertEquals("ok", cTools.call("set_servings", mapOf("servings" to "6"))["status"])
        assertEquals(6, cDisplay.iServings)
    }

    @Test
    fun theVoiceSaysTheServingsTheScreenShows() = runTest {
        val cTools = RecipeVoiceTools(FakeDisplay(), Dispatchers.Unconfined)
        cTools.call("show_recipe", mpRice)

        assertEquals(24, cTools.call("set_servings", mapOf("servings" to 50))["servings"])
    }

    @Test
    fun aNumberThatIsNotUsableIsNeverACrash() = runTest {
        val cTools = RecipeVoiceTools(FakeDisplay(), Dispatchers.Unconfined)
        for (cOdd in listOf("NaN", "Infinity", Double.NaN, 1e300)) {
            val mpOddRice = mpRice + mapOf("servings" to cOdd, "steps" to listOf(mapOf("text" to "Cozinhe.", "minutes" to cOdd)))
            val mpShown = cTools.call("show_recipe", mpOddRice)

            assertEquals("shown", mpShown["status"])
            assertNull(mpShown["minutes"])
            assertEquals("invalid_servings", cTools.call("set_servings", mapOf("servings" to cOdd))["reason"])
        }
    }

    @Test
    fun aRecipeThatReachedTheScreenWithoutStepsIsNotACrash() = runTest {
        val cDisplay = object : RecipeDisplay by FakeDisplay() {
            override val tShown = Recipe(sTitle = "A", iServings = 1, lsIngredients = emptyList(), lsSteps = emptyList())
            override fun next() = true
        }

        assertEquals("error", RecipeVoiceTools(cDisplay, Dispatchers.Unconfined).call("next_step", emptyMap())["status"])
    }

    @Test
    fun theGroupRoutesEachCallToItsOwnerAndRejectsDuplicates() = runTest {
        val cDisplay = FakeDisplay()
        val cGroup = VoiceToolGroup(listOf(NoVoiceTools, RecipeVoiceTools(cDisplay, Dispatchers.Unconfined)))
        assertEquals(4, cGroup.lsSpecs.size)
        cGroup.call("show_recipe", mpRice)
        assertEquals("Arroz branco", cDisplay.tShown?.sTitle)
        assertEquals("error", cGroup.call("fly", emptyMap())["status"])

        val cTwin = object : VoiceTools {
            override val lsSpecs = listOf(ToolSpec(sName = "next_step", sDescription = "", lsParams = emptyList()))
            override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = emptyMap()
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceToolGroup(listOf(cTwin, RecipeVoiceTools(cDisplay, Dispatchers.Unconfined)))
        }
    }
}
