package br.com.andwele.sous.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/** The shared-transition layer around the screens; null in previews and tests. Provided once by :app. */
val LocalSousSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The enter/exit animation of the screen being composed; :app provides it per screen. */
val LocalSousScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * The same thing on two screens, such as a card and the screen it opens: while the screen changes, the element
 * grows from where it was to where it lands, so the eye follows it. Both ends use the same [sKey]. Without the
 * scopes, or with animations off, it does nothing.
 */
@Composable
fun Modifier.sousSharedBounds(sKey: String): Modifier {
    val cShared = LocalSousSharedScope.current ?: return this
    val cScreen = LocalSousScreenScope.current ?: return this
    if (!SousTheme.blAnimationsEnabled) return this
    return with(cShared) {
        this@sousSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(sKey),
            animatedVisibilityScope = cScreen,
            boundsTransform = SHARED_BOUNDS,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

private val SHARED_BOUNDS = BoundsTransform { _, _ -> SousMotion.screenSpring(Rect.VisibilityThreshold) }

/** The home "Receitas" card and the recipe book it opens. */
const val SHARED_RECIPES = "recipes"

/** A saved recipe's card and the recipe screen it opens; titles are what both ends know. */
fun sharedRecipeKey(sTitle: String): String = "recipe:$sTitle"
