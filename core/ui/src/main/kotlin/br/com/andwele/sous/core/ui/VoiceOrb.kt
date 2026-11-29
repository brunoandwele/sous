package br.com.andwele.sous.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the voice loop is doing; the orb is the one place on screen that always tells. */
enum class VoiceState { IDLE, LISTENING, THINKING, SPEAKING }

/**
 * Microphone button that shows [enState]. Idle is quiet (stage fill); listening and speaking are volt with a
 * slow halo; thinking is a turning arc. Only scale, alpha and rotation animate, all in the render layer.
 */
@Composable
fun VoiceOrb(
    enState: VoiceState,
    sDescription: String,
    modifier: Modifier = Modifier,
    cSize: Dp = 96.dp,
    fnOnClick: (() -> Unit)? = null,
) {
    val cColors = SousTheme.cColors
    val blIsLive = enState == VoiceState.LISTENING || enState == VoiceState.SPEAKING
    val cFill = if (blIsLive) cColors.cAccent else cColors.cStage
    val cGlyph = if (blIsLive) cColors.cOnAccent else cColors.cInk
    val cPress = if (fnOnClick != null) Modifier.sousClickable(sDescription, fnOnClick) else Modifier
    Box(
        modifier = modifier
            .size(cSize)
            .semantics { contentDescription = sDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (blIsLive && SousTheme.blAnimationsEnabled) {
            Halo(cColor = cColors.cAccent, iPeriodMs = if (enState == VoiceState.LISTENING) 1400 else 2200)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(cPress)
                .clip(CircleShape)
                .background(cFill)
                .border(SousShape.HAIRLINE_WIDTH, cColors.cHairline, CircleShape),
        ) {
            Canvas(Modifier.fillMaxSize()) { drawMicrophone(cGlyph) }
            if (enState == VoiceState.THINKING) {
                ThinkingArc(cColor = cColors.cAccent, blAnimate = SousTheme.blAnimationsEnabled)
            }
        }
    }
}

@Composable
private fun Halo(cColor: Color, iPeriodMs: Int) {
    val cTransition = rememberInfiniteTransition(label = "halo")
    val fProgress by cTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(iPeriodMs, easing = SousMotion.OUT), RepeatMode.Restart),
        label = "halo-progress",
    )
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val fScale = 1f + 0.45f * fProgress
                scaleX = fScale
                scaleY = fScale
                alpha = 0.35f * (1f - fProgress)
            }
            .clip(CircleShape)
            .background(cColor),
    )
}

@Composable
private fun ThinkingArc(cColor: Color, blAnimate: Boolean) {
    val fRotation = if (blAnimate) {
        val cTransition = rememberInfiniteTransition(label = "thinking")
        val fAngle by cTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
            label = "thinking-angle",
        )
        fAngle
    } else {
        0f
    }
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { rotationZ = fRotation },
    ) {
        val fStroke = size.minDimension * 0.05f
        drawArc(
            color = cColor,
            startAngle = -90f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(fStroke, fStroke),
            size = Size(size.width - 2 * fStroke, size.height - 2 * fStroke),
            style = Stroke(width = fStroke, cap = StrokeCap.Round),
        )
    }
}

/** A capsule, its cradle and a stem, drawn instead of shipping an icon font for one glyph. */
private fun DrawScope.drawMicrophone(cColor: Color) {
    val fUnit = size.minDimension
    val fStroke = fUnit * 0.035f
    val fCapsuleWidth = fUnit * 0.16f
    val fCapsuleHeight = fUnit * 0.26f
    val fCenterX = size.width / 2
    val fTop = size.height * 0.27f
    drawRoundRect(
        color = cColor,
        topLeft = Offset(fCenterX - fCapsuleWidth / 2, fTop),
        size = Size(fCapsuleWidth, fCapsuleHeight),
        cornerRadius = CornerRadius(fCapsuleWidth / 2),
    )
    val fCradle = fUnit * 0.26f
    drawArc(
        color = cColor,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(fCenterX - fCradle / 2, fTop + fCapsuleHeight - fCradle * 0.62f),
        size = Size(fCradle, fCradle),
        style = Stroke(width = fStroke, cap = StrokeCap.Round),
    )
    val fStemTop = fTop + fCapsuleHeight - fCradle * 0.62f + fCradle
    val fStemBottom = fStemTop + fUnit * 0.08f
    drawLine(cColor, Offset(fCenterX, fStemTop), Offset(fCenterX, fStemBottom), fStroke, StrokeCap.Round)
}
