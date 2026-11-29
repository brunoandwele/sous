package br.com.andwele.sous.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Static TTFs (Android 6 cannot read variable fonts), SIL OFL: core/ui/GEIST-OFL.txt. */
val GEIST = FontFamily(
    Font(R.font.geist_light, FontWeight.Light),
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
)

/** Sizes are read from across the kitchen on a 10" 1280×800 panel. */
@Immutable
class SousTypography(
    /** The home clock, read from across the room. */
    val cHero: TextStyle,
    /** Clock and timers: digits of fixed width. */
    val cDisplay: TextStyle,
    val cTitle: TextStyle,
    val cBody: TextStyle,
    val cLabel: TextStyle,
)

val SOUS_TYPOGRAPHY = SousTypography(
    cHero = TextStyle(
        fontFamily = GEIST,
        fontWeight = FontWeight.Light,
        fontSize = 168.sp,
        lineHeight = 168.sp,
        letterSpacing = (-0.04).em,
        fontFeatureSettings = "tnum",
    ),
    cDisplay = TextStyle(
        fontFamily = GEIST,
        fontWeight = FontWeight.Light,
        fontSize = 72.sp,
        letterSpacing = (-0.02).em,
        fontFeatureSettings = "tnum",
    ),
    cTitle = TextStyle(fontFamily = GEIST, fontWeight = FontWeight.Medium, fontSize = 32.sp, letterSpacing = (-0.01).em),
    cBody = TextStyle(fontFamily = GEIST, fontWeight = FontWeight.Normal, fontSize = 20.sp),
    cLabel = TextStyle(fontFamily = GEIST, fontWeight = FontWeight.Medium, fontSize = 16.sp),
)
