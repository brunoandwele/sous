package br.com.andwele.sous.core.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Brand book: docs/brand/sous-brand-book.md. Values come from the Sala launcher (tcl-55c6k specs/06, Palette.kt).

/** State and brand only: listening, the active item, the dot of "Sous.". Never text on a light surface. */
val VOLT = Color(0xFFCCFF00)
val VOLT_PRESSED = Color(0xFFB9E600)

@Immutable
class SousColors(
    val blIsDark: Boolean,
    val cBackground: Color,
    val cSurface: Color,
    /** Area behind the item in focus (the current step, the current timer). */
    val cStage: Color,
    /** Thin inner border of cards and pills. */
    val cHairline: Color,
    val cInk: Color,
    val cSecondary: Color,
    val cAccent: Color,
    val cAccentPressed: Color,
    /** Ink on top of [cAccent]. */
    val cOnAccent: Color,
)

val DARK_COLORS = SousColors(
    blIsDark = true,
    cBackground = Color(0xFF07080A),
    cSurface = Color(0xFF14171B),
    cStage = Color(0xFF101317),
    cHairline = Color(0x1AFFFFFF),
    cInk = Color(0xFFFFFFFF),
    cSecondary = Color(0xA3FFFFFF),
    cAccent = VOLT,
    cAccentPressed = VOLT_PRESSED,
    cOnAccent = Color(0xFF0B0C0E),
)

val LIGHT_COLORS = SousColors(
    blIsDark = false,
    cBackground = Color(0xFFF5F5F7),
    cSurface = Color(0xFFFFFFFF),
    cStage = Color(0xFFE8E8EC),
    cHairline = Color(0x170B0C0E),
    cInk = Color(0xFF0B0C0E),
    cSecondary = Color(0x9E0B0C0E),
    cAccent = VOLT,
    cAccentPressed = VOLT_PRESSED,
    cOnAccent = Color(0xFF0B0C0E),
)

/** Large corners, pills and a hairline border; no shadows or blur (the GPU is a Mali-400 class part). */
object SousShape {
    val PILL = RoundedCornerShape(percent = 50)
    val CARD = RoundedCornerShape(28.dp)
    val HAIRLINE_WIDTH = 1.dp

    /** Minimum touch target: the tablet is used with wet or floury hands. */
    val MIN_TARGET = 48.dp
}

/** Layout rhythm in dp; on the M10A (160 dpi) 1 dp is 1 px, so on-device screenshots measure exactly. */
object SousSpacing {
    /** Left and right screen margin. */
    val SCREEN_X = 48.dp

    /** Top and bottom screen margin. */
    val SCREEN_Y = 40.dp

    /** Between cards and between columns. */
    val GAP = 24.dp
    val CARD_PADDING = 28.dp
    val PILL_PADDING_X = 24.dp
}

/** Only translation, scale and alpha are animated, so an animation never triggers layout. */
object SousMotion {
    /** Strong ease-out, no overshoot: everything that enters, leaves or answers a touch. */
    val OUT: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** Things that travel across the screen. */
    val IN_OUT: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    const val ENTER_MS = 240
    const val EXIT_MS = 160
    const val PRESS_MS = 100
    const val PRESS_SCALE = 0.97f

    /** Screens move on a critically damped spring: it can be interrupted mid-way and never overshoots. */
    const val SCREEN_STIFFNESS = 380f
    const val SCREEN_DAMPING = 1f

    /** What the hand moves gets a hint of bounce, like a card settling under a finger. */
    const val TOUCH_STIFFNESS = 700f
    const val TOUCH_DAMPING = 0.78f

    /** A pushed screen glides a quarter of the width instead of sliding across the whole screen. */
    const val PUSH_OFFSET_FRACTION = 0.25f

    /** The screen behind recedes a little, so the new one reads as on top of it. */
    const val BEHIND_SCALE = 0.94f

    fun <T> screenSpring(tVisibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = SCREEN_DAMPING, stiffness = SCREEN_STIFFNESS, visibilityThreshold = tVisibilityThreshold)

    fun <T> touchSpring(): SpringSpec<T> = spring(dampingRatio = TOUCH_DAMPING, stiffness = TOUCH_STIFFNESS)
}

/** False when the system's "Remove animations" is on; transitions are then skipped, not shortened. */
fun animationsEnabled(cContext: Context): Boolean =
    Settings.Global.getFloat(cContext.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
