package br.com.andwele.sous.feature.recipes

import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeDisplay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.roundToInt

/** What the recipe screen shows: the recipe, the step the cook is on and how many people it is for. */
data class RecipeUiState(val tRecipe: Recipe? = null, val iCurrentStep: Int = 0, val iServings: Int = 0) {
    val dScale: Double
        get() = if (tRecipe == null || tRecipe.iServings <= 0) 1.0 else iServings.toDouble() / tRecipe.iServings
}

/**
 * The recipe on screen, shared by touch and voice: "próximo" from the model and a tap on a step move the same
 * state. One instance lives in the app container, so the recipe survives leaving and reopening the screen.
 */
class RecipeState : RecipeDisplay {
    private val flMutable = MutableStateFlow(RecipeUiState())
    val flUiState: StateFlow<RecipeUiState> = flMutable.asStateFlow()

    private val flOpenRequestsMutable = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when a recipe is shown, so :app brings the recipe screen to the front. */
    val flOpenRequests: SharedFlow<Unit> = flOpenRequestsMutable.asSharedFlow()

    override val tShown: Recipe? get() = flMutable.value.tRecipe

    override val iCurrentStep: Int get() = flMutable.value.iCurrentStep

    override fun show(tRecipe: Recipe) {
        flMutable.value = RecipeUiState(tRecipe = tRecipe, iCurrentStep = 0, iServings = tRecipe.iServings.coerceAtLeast(1))
        flOpenRequestsMutable.tryEmit(Unit)
    }

    override fun next(): Boolean = moveTo(flMutable.value.iCurrentStep + 1)

    override fun previous(): Boolean = moveTo(flMutable.value.iCurrentStep - 1)

    fun moveTo(iStep: Int): Boolean {
        val iLast = flMutable.value.tRecipe?.lsSteps?.lastIndex ?: return false
        if (iStep !in 0..iLast) return false
        flMutable.update { it.copy(iCurrentStep = iStep) }
        return true
    }

    override fun setServings(iServings: Int) {
        flMutable.update { tState ->
            if (tState.tRecipe == null) tState else tState.copy(iServings = iServings.coerceIn(1, MAX_SERVINGS))
        }
    }

    /** Only for the recipe still on screen: a photo found late must not land on the next recipe. */
    fun setImage(sForTitle: String, sUrl: String) {
        flMutable.update { tState ->
            val tRecipe = tState.tRecipe
            if (tRecipe?.sTitle == sForTitle) tState.copy(tRecipe = tRecipe.copy(sImageUrl = sUrl)) else tState
        }
    }
}

const val MAX_SERVINGS = 24

/**
 * Scales the quantity that opens an amount ("2 xícaras", "1/2 colher", "1 1/2 kg", "0,5 l") and keeps the rest of
 * the text. Amounts without a leading quantity ("a gosto") stay as they are.
 */
fun scaledAmount(sAmount: String, dScale: Double): String {
    if (dScale == 1.0) return sAmount
    val cMatch = LEADING_QUANTITY.find(sAmount) ?: return sAmount
    val lsParts = cMatch.value.trim().split(' ').filter { it.isNotEmpty() }.map(::quantityOf)
    val lsKnown = lsParts.filterNotNull()
    if (lsKnown.size != lsParts.size) return sAmount
    val sSeparator = if (cMatch.value.last().isWhitespace()) " " else ""
    return formatQuantity(lsKnown.sum() * dScale) + sSeparator + sAmount.substring(cMatch.range.last + 1)
}

/** "2", "0,5" or "1/2"; null for a zero denominator. */
private fun quantityOf(sPart: String): Double? {
    if ('/' !in sPart) return sPart.replace(',', '.').toDoubleOrNull()
    val (sTop, sBottom) = sPart.split('/')
    val dBottom = sBottom.toDouble()
    return if (dBottom == 0.0) null else sTop.toDouble() / dBottom
}

/** "1,5", "2", "0,3": one decimal at most, with the Brazilian comma. */
private fun formatQuantity(dValue: Double): String {
    val iTenths = (dValue * 10).roundToInt()
    return if (iTenths % 10 == 0) (iTenths / 10).toString() else String.format(Locale.ROOT, "%.1f", iTenths / 10.0).replace('.', ',')
}

private val LEADING_QUANTITY = Regex("""^\s*(\d+(?:[.,]\d+)?(?:/\d+)?)(?:\s+\d+/\d+)?\s?""")
