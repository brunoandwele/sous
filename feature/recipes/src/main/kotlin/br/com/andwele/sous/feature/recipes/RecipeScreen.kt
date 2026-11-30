package br.com.andwele.sous.feature.recipes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.andwele.sous.core.domain.recipe.Ingredient
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeStep
import br.com.andwele.sous.core.ui.SousMotion
import br.com.andwele.sous.core.ui.SousPill
import br.com.andwele.sous.core.ui.SousShape
import br.com.andwele.sous.core.ui.SousSpacing
import br.com.andwele.sous.core.ui.SousTheme
import br.com.andwele.sous.core.ui.sharedRecipeKey
import br.com.andwele.sous.core.ui.sousClickable
import br.com.andwele.sous.core.ui.sousSharedBounds

/** Navigation 3 key of this screen; only :app maps keys to screens. */
data object RecipeKey

/**
 * A recipe read from across the kitchen: photo, servings and ingredients on the left, the steps on the right with
 * the current one lifted onto the stage. [fnStartTimer] comes from :app, which owns the timers.
 */
@Composable
fun RecipeScreen(
    cState: RecipeState,
    fnStartTimer: (lDurationMs: Long, sLabel: String) -> Unit,
    fnOnBack: () -> Unit,
    modifier: Modifier = Modifier,
    fnPhoto: @Composable (String?) -> ImageBitmap? = { null },
) {
    val tUi by cState.flUiState.collectAsState()
    RecipeContent(
        tUi = tUi,
        cPhoto = fnPhoto(tUi.tRecipe?.sImageUrl),
        fnOnStep = { cState.moveTo(it) },
        fnOnServings = cState::setServings,
        fnStartTimer = fnStartTimer,
        fnOnBack = fnOnBack,
        modifier = modifier,
    )
}

@Composable
internal fun RecipeContent(
    tUi: RecipeUiState,
    cPhoto: ImageBitmap?,
    fnOnStep: (Int) -> Unit,
    fnOnServings: (Int) -> Unit,
    fnStartTimer: (Long, String) -> Unit,
    fnOnBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cColors = SousTheme.cColors
    val cType = SousTheme.cTypography
    Row(
        modifier = modifier
            .fillMaxSize()
            .sousSharedBounds(sharedRecipeKey(tUi.tRecipe?.sTitle.orEmpty()))
            .background(cColors.cBackground)
            .systemBarsPadding()
            .padding(horizontal = SousSpacing.SCREEN_X, vertical = SousSpacing.SCREEN_Y),
        horizontalArrangement = Arrangement.spacedBy(SousSpacing.GAP * 2),
    ) {
        val tRecipe = tUi.tRecipe
        if (tRecipe == null) {
            BasicText(stringResource(R.string.recipe_empty), style = cType.cTitle.copy(color = cColors.cSecondary), modifier = Modifier.weight(1f))
            SousPill(sText = stringResource(R.string.recipe_back), fnOnClick = fnOnBack)
            return@Row
        }
        Column(modifier = Modifier.weight(0.42f), verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP)) {
            RecipePhoto(sTitle = tRecipe.sTitle, cPhoto = cPhoto)
            BasicText(tRecipe.sTitle, style = cType.cTitle.copy(color = cColors.cInk))
            ServingsStepper(iServings = tUi.iServings, fnOnServings = fnOnServings)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { BasicText(stringResource(R.string.recipe_ingredients).uppercase(), style = cType.cLabel.copy(color = cColors.cSecondary)) }
                itemsIndexed(tRecipe.lsIngredients) { _, tIngredient ->
                    IngredientLine(tIngredient = tIngredient, dScale = tUi.dScale)
                }
            }
        }
        Column(modifier = Modifier.weight(0.58f), verticalArrangement = Arrangement.spacedBy(SousSpacing.GAP)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    if (tRecipe.lsSteps.isEmpty()) "" else stringResource(R.string.recipe_step_of, tUi.iCurrentStep + 1, tRecipe.lsSteps.size),
                    style = cType.cLabel.copy(color = cColors.cSecondary),
                    modifier = Modifier.weight(1f),
                )
                SousPill(sText = stringResource(R.string.recipe_back), fnOnClick = fnOnBack)
            }
            StepList(tRecipe = tRecipe, iCurrent = tUi.iCurrentStep, fnOnStep = fnOnStep, fnStartTimer = fnStartTimer, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(SousSpacing.GAP)) {
                SousPill(sText = stringResource(R.string.recipe_previous), fnOnClick = { fnOnStep(tUi.iCurrentStep - 1) })
                val blLast = tUi.iCurrentStep >= tRecipe.lsSteps.lastIndex
                SousPill(
                    sText = stringResource(if (blLast) R.string.recipe_done else R.string.recipe_next),
                    blIsActive = true,
                    fnOnClick = { if (blLast) fnOnBack() else fnOnStep(tUi.iCurrentStep + 1) },
                )
            }
        }
    }
}

@Composable
private fun StepList(tRecipe: Recipe, iCurrent: Int, fnOnStep: (Int) -> Unit, fnStartTimer: (Long, String) -> Unit, modifier: Modifier) {
    val cList = rememberLazyListState()
    val blAnimate = SousTheme.blAnimationsEnabled
    // The current step glides to the top, so the next instruction is always where the eye already is.
    LaunchedEffect(iCurrent) {
        if (iCurrent !in tRecipe.lsSteps.indices) return@LaunchedEffect
        if (blAnimate) cList.animateScrollToItem(iCurrent) else cList.scrollToItem(iCurrent)
    }
    LazyColumn(state = cList, modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(tRecipe.lsSteps) { iIndex, tStep ->
            StepRow(
                iNumber = iIndex + 1,
                tStep = tStep,
                blIsCurrent = iIndex == iCurrent,
                fnOnClick = { fnOnStep(iIndex) },
                fnStartTimer = { iMinutes -> fnStartTimer(iMinutes * MS_PER_MINUTE, "${tRecipe.sTitle} · ${iIndex + 1}") },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun StepRow(iNumber: Int, tStep: RecipeStep, blIsCurrent: Boolean, fnOnClick: () -> Unit, fnStartTimer: (Int) -> Unit, modifier: Modifier) {
    val cColors = SousTheme.cColors
    val cFade: AnimationSpec<Color> = if (SousTheme.blAnimationsEnabled) SousMotion.screenSpring() else snap()
    val cStage by animateColorAsState(if (blIsCurrent) cColors.cStage else cColors.cBackground, cFade, label = "stage")
    val cInk by animateColorAsState(if (blIsCurrent) cColors.cInk else cColors.cSecondary, cFade, label = "ink")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SousShape.CARD)
            .sousClickable(fnOnClick = fnOnClick)
            .background(cStage)
            .padding(SousSpacing.CARD_PADDING / 2),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("$iNumber", style = SousTheme.cTypography.cTitle.copy(color = if (blIsCurrent) cColors.cAccent else cInk))
        BasicText(tStep.sText, style = SousTheme.cTypography.cBody.copy(color = cInk), modifier = Modifier.weight(1f))
        tStep.iMinutes?.takeIf { it > 0 }?.let { iMinutes ->
            SousPill(sText = stringResource(R.string.recipe_timer, iMinutes), blIsActive = blIsCurrent, fnOnClick = { fnStartTimer(iMinutes) })
        }
    }
}

@Composable
private fun RecipePhoto(sTitle: String, cPhoto: ImageBitmap?) {
    val cColors = SousTheme.cColors
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(SousShape.CARD).background(cColors.cStage),
        contentAlignment = Alignment.Center,
    ) {
        if (cPhoto != null) {
            Image(
                bitmap = cPhoto,
                contentDescription = sTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BasicText(sTitle.take(1).uppercase(), style = SousTheme.cTypography.cDisplay.copy(color = cColors.cAccent))
        }
    }
}

@Composable
private fun ServingsStepper(iServings: Int, fnOnServings: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        SousPill(sText = "−", fnOnClick = { fnOnServings(iServings - 1) }, modifier = Modifier.semanticsLabel(stringResource(R.string.recipe_fewer)))
        BasicText(stringResource(R.string.recipe_servings, iServings), style = SousTheme.cTypography.cBody.copy(color = SousTheme.cColors.cInk))
        SousPill(sText = "+", fnOnClick = { fnOnServings(iServings + 1) }, modifier = Modifier.semanticsLabel(stringResource(R.string.recipe_more)))
    }
}

@Composable
private fun IngredientLine(tIngredient: Ingredient, dScale: Double) {
    val cColors = SousTheme.cColors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(scaledAmount(tIngredient.sAmount, dScale), style = SousTheme.cTypography.cBody.copy(color = cColors.cAccent))
        BasicText(tIngredient.sName, style = SousTheme.cTypography.cBody.copy(color = cColors.cInk), modifier = Modifier.weight(1f))
    }
}

private fun Modifier.semanticsLabel(sLabel: String) = semantics { contentDescription = sLabel }

private const val MS_PER_MINUTE = 60_000L

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun RecipeContentPreview() {
    SousTheme {
        RecipeContent(
            tUi = RecipeUiState(
                tRecipe = Recipe(
                    sTitle = "Strogonoff de frango",
                    iServings = 4,
                    lsIngredients = listOf(Ingredient("peito de frango", "600 g"), Ingredient("creme de leite", "1 caixa")),
                    lsSteps = listOf(RecipeStep("Corte o frango em cubos", null), RecipeStep("Doure o frango", 8), RecipeStep("Junte o creme", 3)),
                ),
                iCurrentStep = 1,
                iServings = 4,
            ),
            cPhoto = null,
            fnOnStep = {},
            fnOnServings = {},
            fnStartTimer = { _, _ -> },
            fnOnBack = {},
        )
    }
}
