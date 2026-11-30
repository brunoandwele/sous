package br.com.andwele.sous.feature.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import br.com.andwele.sous.core.domain.recipe.SavedRecipe
import br.com.andwele.sous.core.ui.SHARED_RECIPES
import br.com.andwele.sous.core.ui.SousCard
import br.com.andwele.sous.core.ui.SousPill
import br.com.andwele.sous.core.ui.SousSpacing
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.core.ui.sharedRecipeKey
import br.com.andwele.sous.core.ui.sousSharedBounds

/** Navigation 3 key of this screen; only :app maps keys to screens. */
data object RecipeBookKey

@Composable
fun RecipeBookScreen(
    cState: RecipeBookState,
    fnOnOpen: (Recipe) -> Unit,
    fnOnBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(cState) { cState.refresh() }
    val tUi by cState.flUiState.collectAsState()
    RecipeBookContent(
        tUi = tUi,
        fnOnOpen = { tSaved ->
            cState.disarm()
            fnOnOpen(tSaved.tRecipe)
        },
        fnOnDelete = { tSaved -> cState.deleteTapped(tSaved.lId) },
        fnOnBack = fnOnBack,
        modifier = modifier,
    )
}

/** Three columns of cards, big enough to hit with a floury finger; the delete pill asks once before acting. */
@Composable
internal fun RecipeBookContent(
    tUi: RecipeBookUiState,
    fnOnOpen: (SavedRecipe) -> Unit,
    fnOnDelete: (SavedRecipe) -> Unit,
    fnOnBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    Column(
        modifier = modifier
            .fillMaxSize()
            // Grows out of the home card that opened it.
            .sousSharedBounds(SHARED_RECIPES)
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(horizontal = SousSpacing.SCREEN_X, vertical = SousSpacing.SCREEN_Y),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = stringResource(R.string.book_title),
                style = cTypography.cTitle.copy(color = cColors.cInk),
                modifier = Modifier.weight(1f),
            )
            SousPill(sText = stringResource(R.string.recipe_back), fnOnClick = fnOnBack)
        }
        Spacer(Modifier.height(SousSpacing.GAP))
        // Cards already read stay usable when a later read or delete fails: the notice goes above them.
        if (tUi.blIsUnavailable && tUi.lsRecipes.isNotEmpty()) {
            BasicText(stringResource(R.string.book_unavailable), style = cTypography.cLabel.copy(color = cColors.cSecondary))
            Spacer(Modifier.height(SousSpacing.GAP))
        }
        when {
            !tUi.blIsLoaded -> Unit
            tUi.blIsUnavailable && tUi.lsRecipes.isEmpty() -> EmptyBook(R.string.book_unavailable)
            tUi.lsRecipes.isEmpty() -> EmptyBook(R.string.book_empty)
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                horizontalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
                verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP),
            ) {
                items(tUi.lsRecipes, key = { it.lId }) { tSaved ->
                    BookCard(
                        tSaved = tSaved,
                        blIsArmed = tUi.lArmedId == tSaved.lId,
                        fnOnOpen = { fnOnOpen(tSaved) },
                        fnOnDelete = { fnOnDelete(tSaved) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookCard(
    tSaved: SavedRecipe,
    blIsArmed: Boolean,
    fnOnOpen: () -> Unit,
    fnOnDelete: () -> Unit,
    modifier: Modifier,
) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    val iMinutes = totalMinutes(tSaved)
    SousCard(
        modifier = modifier
            .fillMaxWidth()
            .height(CARD_HEIGHT)
            .sousSharedBounds(sharedRecipeKey(tSaved.tRecipe.sTitle)),
        sOnClickLabel = stringResource(R.string.book_open),
        fnOnClick = fnOnOpen,
    ) {
        BasicText(
            text = tSaved.tRecipe.sTitle,
            style = cTypography.cTitle.copy(color = cColors.cInk),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = if (iMinutes > 0) {
                    stringResource(R.string.book_meta_time, tSaved.tRecipe.iServings, iMinutes)
                } else {
                    stringResource(R.string.recipe_servings, tSaved.tRecipe.iServings)
                },
                style = cTypography.cBody.copy(color = cColors.cSecondary),
                modifier = Modifier.weight(1f),
            )
            SousPill(
                sText = stringResource(if (blIsArmed) R.string.book_delete_confirm else R.string.book_delete),
                blIsActive = blIsArmed,
                fnOnClick = fnOnDelete,
            )
        }
    }
}

@Composable
private fun EmptyBook(iMessage: Int) {
    val cColors = SousTheme.cColors
    val cTypography = SousTheme.cTypography
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(text = stringResource(iMessage), style = cTypography.cTitle.copy(color = cColors.cInk))
        Spacer(Modifier.height(8.dp))
        BasicText(text = stringResource(R.string.book_example), style = cTypography.cBody.copy(color = cColors.cSecondary))
    }
}

private const val COLUMNS = 3
private val CARD_HEIGHT = 160.dp

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun RecipeBookContentPreview() {
    val lsSaved = listOf("Feijoada", "Strogonoff de frango", "Bolo de cenoura com cobertura de chocolate", "Arroz")
        .mapIndexed { iIndex, sTitle ->
            SavedRecipe(
                lId = iIndex.toLong(),
                tRecipe = Recipe(
                    sTitle = sTitle,
                    iServings = 4,
                    lsIngredients = emptyList(),
                    lsSteps = listOf(RecipeStep(sText = "Cozinhe.", iMinutes = 20 * iIndex)),
                ),
            )
        }
    SousTheme {
        RecipeBookContent(
            tUi = RecipeBookUiState(lsRecipes = lsSaved, blIsLoaded = true, lArmedId = 1),
            fnOnOpen = {},
            fnOnDelete = {},
            fnOnBack = {},
        )
    }
}
