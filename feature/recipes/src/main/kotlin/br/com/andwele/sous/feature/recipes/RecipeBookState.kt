package br.com.andwele.sous.feature.recipes

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.recipe.SavedRecipe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [blIsLoaded] tells "no recipes yet" from "still reading"; [lArmedId] is the card waiting for a second tap to delete. */
data class RecipeBookUiState(
    val lsRecipes: List<SavedRecipe> = emptyList(),
    val blIsLoaded: Boolean = false,
    val blIsUnavailable: Boolean = false,
    val lArmedId: Long? = null,
)

/** The saved recipes as the book screen shows them. Deleting takes two taps on the same card. */
class RecipeBookState(private val cScope: CoroutineScope, private val cBook: RecipeBook) {
    private val flMutable = MutableStateFlow(RecipeBookUiState())
    val flUiState: StateFlow<RecipeBookUiState> = flMutable.asStateFlow()

    fun refresh() {
        cScope.launch {
            val cOutcome = cBook.list()
            flMutable.update { tOld ->
                when (cOutcome) {
                    is Outcome.Success -> tOld.copy(lsRecipes = cOutcome.cValue, blIsLoaded = true, blIsUnavailable = false)
                    is Outcome.Failure -> tOld.copy(blIsLoaded = true, blIsUnavailable = true)
                }
            }
        }
    }

    /** First tap arms the card, a second tap on the same card deletes it; tapping another card moves the arm. */
    fun deleteTapped(lId: Long) {
        if (flMutable.value.lArmedId != lId) {
            flMutable.update { it.copy(lArmedId = lId) }
            return
        }
        flMutable.update { it.copy(lArmedId = null) }
        cScope.launch {
            val cOutcome = cBook.delete(lId)
            flMutable.update { tOld ->
                when (cOutcome) {
                    is Outcome.Success ->
                        tOld.copy(lsRecipes = tOld.lsRecipes.filterNot { it.lId == lId }, blIsUnavailable = false)
                    is Outcome.Failure -> tOld.copy(blIsUnavailable = true)
                }
            }
        }
    }

    fun disarm() {
        flMutable.update { it.copy(lArmedId = null) }
    }
}

/** Minutes of the steps that take time on their own; what the card shows as "about 1 h 30". */
fun totalMinutes(tSaved: SavedRecipe): Int = tSaved.tRecipe.lsSteps.sumOf { it.iMinutes ?: 0 }
