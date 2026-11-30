package br.com.andwele.sous.core.domain.recipe

/** The recipe on the screen, as the voice drives it. Main thread only, like the screen it moves. */
interface RecipeDisplay {
    /** The recipe showing, or null before the first one. */
    val tShown: Recipe?

    /** Index of the step the cook is on. */
    val iCurrentStep: Int

    /** Shows [tRecipe] from its first step and brings its screen to the front. */
    fun show(tRecipe: Recipe)

    /** False when there is no next step: the recipe is done. */
    fun next(): Boolean

    fun previous(): Boolean

    /** The number the screen shows, which is [iServings] kept inside what it can scale to. */
    fun setServings(iServings: Int): Int
}
