package br.com.andwele.sous.core.domain.recipe

import br.com.andwele.sous.core.domain.Outcome

/** One line of the ingredient list: "arroz", "2 xícaras". The amount is free text, as a cook says it. */
data class Ingredient(val sName: String, val sAmount: String)

/** One step; [iMinutes] is the time the step takes on its own (simmer, rest, bake), null when it has none. */
data class RecipeStep(val sText: String, val iMinutes: Int?)

/** A recipe as Sous shows it. [sImageUrl] is the web photo found for it, null until one is found. */
data class Recipe(
    val sTitle: String,
    val iServings: Int,
    val lsIngredients: List<Ingredient>,
    val lsSteps: List<RecipeStep>,
    val sImageUrl: String? = null,
)

data class SavedRecipe(val lId: Long, val tRecipe: Recipe)

/**
 * The cook's saved recipes, kept on the device. A recipe is identified by its title, ignoring case and accents:
 * saving "Feijoada" again replaces the earlier one. Calls run off the main thread.
 */
interface RecipeBook {
    suspend fun save(tRecipe: Recipe): Outcome<SavedRecipe>

    /** Most recently saved first. */
    suspend fun list(): Outcome<List<SavedRecipe>>

    /** The most recent recipe whose title contains [sQuery]; null when none does. */
    suspend fun find(sQuery: String): Outcome<SavedRecipe?>

    suspend fun delete(lId: Long): Outcome<Unit>
}
