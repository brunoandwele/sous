package br.com.andwele.sous.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/**
 * Click with the brand's press feedback: a short scale-down, no ripple. A ripple redraws an area every frame,
 * and the scale stays in the render layer, so it never re-lays out the content.
 */
@Composable
fun Modifier.sousClickable(sOnClickLabel: String? = null, fnOnClick: () -> Unit): Modifier {
    val cInteraction = remember { MutableInteractionSource() }
    val blIsPressed by cInteraction.collectIsPressedAsState()
    val fScale by animateFloatAsState(
        targetValue = if (blIsPressed) SousMotion.PRESS_SCALE else 1f,
        animationSpec = if (SousTheme.blAnimationsEnabled) {
            tween(durationMillis = SousMotion.PRESS_MS, easing = SousMotion.OUT)
        } else {
            snap()
        },
        label = "press",
    )
    return this
        .graphicsLayer {
            scaleX = fScale
            scaleY = fScale
        }
        .clickable(
            interactionSource = cInteraction,
            indication = null,
            onClickLabel = sOnClickLabel,
            role = Role.Button,
            onClick = fnOnClick,
        )
}
