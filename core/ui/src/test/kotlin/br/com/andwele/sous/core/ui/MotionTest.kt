package br.com.andwele.sous.core.ui

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VectorizedAnimationSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun aScreenSpringNeverOvershoots() {
        val fPeak = peak(SousMotion.screenSpring<Float>().vectorize(Float.VectorConverter))

        assertTrue("peak was $fPeak", fPeak <= 1f + 1e-3f)
    }

    @Test
    fun aTouchSpringBouncesALittle() {
        val fPeak = peak(SousMotion.touchSpring<Float>().vectorize(Float.VectorConverter))

        assertTrue("peak was $fPeak", fPeak > 1.01f && fPeak < 1.1f)
    }

    @Test
    fun aPushedScreenTravelsAQuarterOfTheWidth() {
        assertEquals(320, pushOffset(iWidth = 1280))
    }

    /** Highest value of a 0 → 1 animation, sampled every frame at 60 Hz. */
    private fun peak(cSpec: VectorizedAnimationSpec<AnimationVector1D>): Float {
        val cStart = AnimationVector1D(0f)
        val cEnd = AnimationVector1D(1f)
        val lDurationNs = cSpec.getDurationNanos(cStart, cEnd, cStart)
        return (0L..lDurationNs step FRAME_NS).maxOf { lTime ->
            cSpec.getValueFromNanos(lTime, cStart, cEnd, cStart).value
        }
    }
}

private const val FRAME_NS = 16_666_667L
