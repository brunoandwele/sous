package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.recipe.RecipeDisplay
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The cook's saved recipes by voice. A saved recipe opens without a new search, so it answers even offline.
 * The book switches to its own thread; the display is touched only on [cMainDispatcher].
 */
class RecipeBookVoiceTools(
    private val cBook: RecipeBook,
    private val cDisplay: RecipeDisplay,
    private val cMainDispatcher: CoroutineDispatcher,
) : VoiceTools {
    override val lsSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            sName = SAVE_RECIPE,
            sDescription = "Saves the recipe on the screen in the cook's recipe book. Saving the same dish again " +
                "replaces it.",
            lsParams = emptyList(),
        ),
        ToolSpec(
            sName = OPEN_RECIPE,
            sDescription = "Opens a saved recipe on the screen by part of its name. Try it before searching or " +
                "inventing a recipe the cook says they saved.",
            lsParams = listOf(
                ToolParam(sName = ARG_NAME, enType = ToolParamType.STRING, sDescription = "Such as \"feijoada\"."),
            ),
        ),
        ToolSpec(
            sName = LIST_RECIPES,
            sDescription = "Lists the titles of the saved recipes, most recent first.",
            lsParams = emptyList(),
        ),
    )

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = when (sName) {
        SAVE_RECIPE -> save()
        OPEN_RECIPE -> open((mpArgs[ARG_NAME] as? String)?.trim().orEmpty())
        LIST_RECIPES -> list()
        else -> bookRefusal("unknown_tool")
    }

    private suspend fun save(): Map<String, Any?> {
        val tRecipe = withContext(cMainDispatcher) { cDisplay.tShown } ?: return bookRefusal("no_recipe_on_screen")
        return when (val cOutcome = cBook.save(tRecipe)) {
            is Outcome.Success -> mapOf("status" to "saved", "title" to cOutcome.cValue.tRecipe.sTitle)
            is Outcome.Failure -> bookRefusal("book_unavailable")
        }
    }

    private suspend fun open(sQuery: String): Map<String, Any?> {
        if (sQuery.isEmpty()) return bookRefusal("missing_name")
        return when (val cOutcome = cBook.find(sQuery)) {
            is Outcome.Success -> {
                val tSaved = cOutcome.cValue ?: return bookRefusal("recipe_not_saved")
                withContext(cMainDispatcher) { cDisplay.show(tSaved.tRecipe) }
                opened(tSaved.tRecipe)
            }
            is Outcome.Failure -> bookRefusal("book_unavailable")
        }
    }

    private suspend fun list(): Map<String, Any?> = when (val cOutcome = cBook.list()) {
        is Outcome.Success -> mapOf(
            "status" to "ok",
            "count" to cOutcome.cValue.size,
            "titles" to cOutcome.cValue.take(MAX_LISTED).map { it.tRecipe.sTitle },
        )
        is Outcome.Failure -> bookRefusal("book_unavailable")
    }
}

/** A new session knows nothing of a saved recipe: it gets the ingredients and the first step to read aloud. */
private fun opened(tRecipe: Recipe): Map<String, Any?> {
    val mpRecipe = mapOf(
        "status" to "shown",
        "title" to tRecipe.sTitle,
        "servings" to tRecipe.iServings,
        "steps" to tRecipe.lsSteps.size,
        "ingredients" to tRecipe.lsIngredients.map { "${it.sAmount} ${it.sName}".trim() },
    )
    val tFirst = tRecipe.lsSteps.firstOrNull() ?: return mpRecipe
    return mpRecipe + mapOf("step_number" to 1, "text" to tFirst.sText, "minutes" to tFirst.iMinutes)
}

private fun bookRefusal(sReason: String): Map<String, Any?> = mapOf("status" to "error", "reason" to sReason)

/** Enough to read aloud; the cook browses the rest on the screen. */
private const val MAX_LISTED = 20
private const val SAVE_RECIPE = "save_recipe"
private const val OPEN_RECIPE = "open_recipe"
private const val LIST_RECIPES = "list_recipes"
private const val ARG_NAME = "name"
