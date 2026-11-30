package br.com.andwele.sous.core.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Opening a screen: it glides in from the right while the one behind recedes and dims. Only translation, scale
 * and alpha move, all on the render layer.
 */
fun <S> AnimatedContentTransitionScope<S>.sousPush(blAnimate: Boolean): ContentTransform {
    if (!blAnimate) return EnterTransition.None togetherWith ExitTransition.None
    val cEnter = slideInHorizontally(SousMotion.screenSpring(IntOffset(1, 1))) { iWidth -> pushOffset(iWidth) } +
        fadeIn(SousMotion.screenSpring())
    val cExit = scaleOut(SousMotion.screenSpring(), targetScale = SousMotion.BEHIND_SCALE) +
        fadeOut(SousMotion.screenSpring())
    return cEnter togetherWith cExit
}

/** Going back: the exact reverse of [sousPush], with the leaving screen drawn on top until it is gone. */
fun <S> AnimatedContentTransitionScope<S>.sousPop(blAnimate: Boolean): ContentTransform {
    if (!blAnimate) return EnterTransition.None togetherWith ExitTransition.None
    val cEnter = scaleIn(SousMotion.screenSpring(), initialScale = SousMotion.BEHIND_SCALE) +
        fadeIn(SousMotion.screenSpring())
    val cExit = slideOutHorizontally(SousMotion.screenSpring(IntOffset(1, 1))) { iWidth -> pushOffset(iWidth) } +
        fadeOut(SousMotion.screenSpring())
    return (cEnter togetherWith cExit).apply { targetContentZIndex = -1f }
}

internal fun pushOffset(iWidth: Int): Int = (iWidth * SousMotion.PUSH_OFFSET_FRACTION).toInt()
