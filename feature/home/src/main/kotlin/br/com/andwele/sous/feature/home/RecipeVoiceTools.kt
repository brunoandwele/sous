package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeDisplay
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Recipes on the screen by voice: the model sends the whole recipe once with show_recipe, then walks the cook
 * through it with next_step and previous_step. The display is confined to the main thread, hence [cMainDispatcher].
 */
class RecipeVoiceTools(
    private val cDisplay: RecipeDisplay,
    private val cMainDispatcher: CoroutineDispatcher,
) : VoiceTools {
    override val lsSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            sName = SHOW_RECIPE,
            sDescription = "Shows a recipe on the tablet's screen, with its ingredients and numbered steps, and " +
                "opens it at the first step. Call it before you talk about any recipe.",
            lsParams = listOf(
                ToolParam(sName = ARG_TITLE, enType = ToolParamType.STRING, sDescription = "The dish, such as \"Strogonoff de frango\"."),
                ToolParam(sName = ARG_SERVINGS, enType = ToolParamType.INTEGER, sDescription = "How many people it serves."),
                ToolParam(
                    sName = ARG_INGREDIENTS,
                    enType = ToolParamType.ARRAY,
                    sDescription = "Every ingredient.",
                    tItems = ToolParam(
                        sName = "ingredient",
                        enType = ToolParamType.OBJECT,
                        sDescription = "One ingredient.",
                        lsFields = listOf(
                            ToolParam(sName = ARG_NAME, enType = ToolParamType.STRING, sDescription = "Such as \"arroz\"."),
                            ToolParam(
                                sName = ARG_AMOUNT,
                                enType = ToolParamType.STRING,
                                sDescription = "Number first, such as \"2 xícaras\" or \"1/2 colher de chá\"; \"a gosto\" when none.",
                            ),
                        ),
                    ),
                ),
                ToolParam(
                    sName = ARG_STEPS,
                    enType = ToolParamType.ARRAY,
                    sDescription = "The steps in order, one action each.",
                    tItems = ToolParam(
                        sName = "step",
                        enType = ToolParamType.OBJECT,
                        sDescription = "One step.",
                        lsFields = listOf(
                            ToolParam(sName = ARG_TEXT, enType = ToolParamType.STRING, sDescription = "What to do, in one or two sentences."),
                            ToolParam(
                                sName = ARG_MINUTES,
                                enType = ToolParamType.INTEGER,
                                sDescription = "Minutes the step takes by itself (simmer, bake, rest); leave out when none.",
                                blRequired = false,
                            ),
                        ),
                    ),
                ),
            ),
        ),
        ToolSpec(sName = NEXT_STEP, sDescription = "Moves the screen to the next step and returns it.", lsParams = emptyList()),
        ToolSpec(sName = PREVIOUS_STEP, sDescription = "Moves the screen back one step and returns it.", lsParams = emptyList()),
        ToolSpec(
            sName = SET_SERVINGS,
            sDescription = "Changes how many people the recipe on screen serves; the screen scales the quantities.",
            lsParams = listOf(ToolParam(sName = ARG_SERVINGS, enType = ToolParamType.INTEGER, sDescription = "People.")),
        ),
    )

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = withContext(cMainDispatcher) {
        when (sName) {
            SHOW_RECIPE -> show(mpArgs)
            NEXT_STEP -> if (cDisplay.next()) currentStep() else finishedOrMissing()
            PREVIOUS_STEP -> if (cDisplay.previous()) currentStep() else finishedOrMissing(blAtStart = true)
            SET_SERVINGS -> servings(mpArgs[ARG_SERVINGS].asInt())
            else -> toolRefusal(REASON_UNKNOWN)
        }
    }

    private fun show(mpArgs: Map<String, Any?>): Map<String, Any?> {
        val tRecipe = recipeOf(mpArgs) ?: return toolRefusal("recipe_incomplete")
        cDisplay.show(tRecipe)
        return currentStep() + mapOf("status" to "shown")
    }

    private fun servings(iServings: Int?): Map<String, Any?> {
        if (cDisplay.tShown == null) return toolRefusal("no_recipe_on_screen")
        if (iServings == null || iServings < 1) return toolRefusal("invalid_servings")
        cDisplay.setServings(iServings)
        return mapOf("status" to "ok", "servings" to iServings)
    }

    private fun currentStep(): Map<String, Any?> {
        val tRecipe = cDisplay.tShown ?: return toolRefusal("no_recipe_on_screen")
        val tStep = tRecipe.lsSteps[cDisplay.iCurrentStep]
        return mapOf(
            "status" to "ok",
            "step_number" to cDisplay.iCurrentStep + 1,
            "of" to tRecipe.lsSteps.size,
            "text" to tStep.sText,
            "minutes" to tStep.iMinutes,
        )
    }

    private fun finishedOrMissing(blAtStart: Boolean = false): Map<String, Any?> = when {
        cDisplay.tShown == null -> toolRefusal("no_recipe_on_screen")
        blAtStart -> mapOf("status" to "at_first_step")
        else -> mapOf("status" to "finished")
    }
}

/** Null when the model left out the title or every step: a screen without steps helps nobody. */
internal fun recipeOf(mpArgs: Map<String, Any?>): Recipe? {
    val sTitle = (mpArgs[ARG_TITLE] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val lsSteps = (mpArgs[ARG_STEPS] as? List<*>).orEmpty().mapNotNull { oStep ->
        val mpStep = oStep as? Map<*, *> ?: return@mapNotNull null
        val sText = (mpStep[ARG_TEXT] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        RecipeStep(sText = sText, iMinutes = mpStep[ARG_MINUTES].asInt()?.takeIf { it > 0 })
    }
    if (lsSteps.isEmpty()) return null
    val lsIngredients = (mpArgs[ARG_INGREDIENTS] as? List<*>).orEmpty().mapNotNull { oItem ->
        val mpItem = oItem as? Map<*, *> ?: return@mapNotNull null
        val sName = (mpItem[ARG_NAME] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Ingredient(sName = sName, sAmount = (mpItem[ARG_AMOUNT] as? String)?.trim().orEmpty())
    }
    return Recipe(
        sTitle = sTitle,
        iServings = mpArgs[ARG_SERVINGS].asInt()?.takeIf { it > 0 } ?: 1,
        lsIngredients = lsIngredients,
        lsSteps = lsSteps,
    )
}

private fun Any?.asInt(): Int? = when (this) {
    is Number -> toDouble().roundToInt()
    is String -> trim().toDoubleOrNull()?.roundToInt()
    else -> null
}

private fun toolRefusal(sReason: String): Map<String, Any?> = mapOf("status" to "error", "reason" to sReason)

private const val SHOW_RECIPE = "show_recipe"
private const val NEXT_STEP = "next_step"
private const val PREVIOUS_STEP = "previous_step"
private const val SET_SERVINGS = "set_servings"
private const val ARG_TITLE = "title"
private const val ARG_SERVINGS = "servings"
private const val ARG_INGREDIENTS = "ingredients"
private const val ARG_NAME = "name"
private const val ARG_AMOUNT = "amount"
private const val ARG_STEPS = "steps"
private const val ARG_TEXT = "text"
private const val ARG_MINUTES = "minutes"
private const val REASON_UNKNOWN = "unknown_tool"
