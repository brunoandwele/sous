package br.com.andwele.sous.gateway.mic

import android.media.AudioRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FillFrameTest {
    private var iCalls = 0

    /** Fails the test instead of hanging it if the loop never gives up. */
    private fun counted(iResult: Int): Int {
        check(++iCalls <= MAX_CALLS) { "fillFrame did not give up after $MAX_CALLS reads" }
        return iResult
    }

    @Test
    fun shortReadsAreJoinedIntoOneFrame() {
        val lsOffsets = mutableListOf<Int>()

        val iFilled = fillFrame(ByteArray(10), fnIsActive = { true }) { _, iOffset, iSize ->
            lsOffsets += iOffset
            counted(minOf(4, iSize))
        }

        assertEquals(10, iFilled)
        assertEquals(listOf(0, 4, 8), lsOffsets)
    }

    @Test
    fun aDriverThatDeliversNothingIsAFailureNotASpin() {
        val iFilled = fillFrame(ByteArray(10), fnIsActive = { true }) { _, _, _ -> counted(0) }

        assertEquals(AudioRecord.ERROR_INVALID_OPERATION, iFilled)
        assertEquals(1, iCalls)
    }

    @Test
    fun aDriverErrorIsReturnedAsIs() {
        val iFilled = fillFrame(ByteArray(10), fnIsActive = { true }) { _, _, _ -> counted(AudioRecord.ERROR_BAD_VALUE) }

        assertEquals(AudioRecord.ERROR_BAD_VALUE, iFilled)
    }

    @Test
    fun aCancelInTheMiddleLeavesTheFrameShort() {
        val iFilled = fillFrame(ByteArray(10), fnIsActive = { iCalls < 1 }) { _, _, _ -> counted(4) }

        assertTrue("filled $iFilled", iFilled in 0..9)
        assertEquals(1, iCalls)
    }
}

private const val MAX_CALLS = 50
