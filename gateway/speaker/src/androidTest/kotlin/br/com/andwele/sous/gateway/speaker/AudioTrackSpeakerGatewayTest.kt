package br.com.andwele.sous.gateway.speaker

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.voice.LIVE_OUTPUT_SAMPLE_RATE_HZ
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

/** Runs on the tablet, and plays a quiet tone for about a second. */
@RunWith(AndroidJUnit4::class)
class AudioTrackSpeakerGatewayTest {
    private val cGateway = AudioTrackSpeakerGateway()

    @After
    fun closeTheTrack() {
        cGateway.close()
    }

    @Test
    fun writingOneSecondTakesAboutOneSecond() = runBlocking {
        assertEquals(Outcome.Success(Unit), cGateway.open())
        val lStartNs = System.nanoTime()

        repeat(TOTAL_CHUNKS) { iChunk -> assertEquals(Outcome.Success(Unit), cGateway.write(tone(iChunk))) }

        // Writes return once queued: the last 200 ms of buffer may still be playing.
        val lElapsedMs = (System.nanoTime() - lStartNs) / 1_000_000
        assertTrue("took $lElapsedMs ms", lElapsedMs in 700..1_400)
    }

    @Test
    fun flushKeepsTheOutputOpen() = runBlocking {
        cGateway.open()
        cGateway.write(tone(0))

        assertEquals(Outcome.Success(Unit), cGateway.flush())
        assertEquals(Outcome.Success(Unit), cGateway.write(tone(1)))
    }

    @Test
    fun writingWhileClosedFails() = runBlocking {
        assertEquals(Outcome.Failure(FailureReason.UNAVAILABLE), cGateway.write(tone(0)))
    }

    /** The session closes the speaker from its own thread while a write waits for room. Silence, so nothing is heard. */
    @Test
    fun closingReleasesABlockedWriteAndNeverThrows() = runBlocking {
        repeat(CLOSE_ROUNDS) {
            assertEquals(Outcome.Success(Unit), cGateway.open())
            val cWriting = async(Dispatchers.Default) { cGateway.write(ByteArray(LONG_WRITE_BYTES)) }
            delay(WRITE_HEAD_START_MS)

            cGateway.close()

            withTimeout(WRITE_RETURNS_WITHIN_MS) { cWriting.await() }
            assertEquals(Outcome.Failure(FailureReason.UNAVAILABLE), cGateway.write(ByteArray(4)))
        }
    }

    /** 100 ms of a 440 Hz tone at a tenth of full scale, continuing the phase of the previous chunk. */
    private fun tone(iChunk: Int): ByteArray {
        val iSamples = LIVE_OUTPUT_SAMPLE_RATE_HZ / 10
        val baPcm = ByteArray(iSamples * 2)
        for (iSample in 0 until iSamples) {
            val iT = iChunk * iSamples + iSample
            val iValue = (sin(2 * PI * 440 * iT / LIVE_OUTPUT_SAMPLE_RATE_HZ) * 3_276).toInt()
            baPcm[iSample * 2] = iValue.toByte()
            baPcm[iSample * 2 + 1] = (iValue shr 8).toByte()
        }
        return baPcm
    }
}

private const val TOTAL_CHUNKS = 10
private const val CLOSE_ROUNDS = 20
private const val WRITE_HEAD_START_MS = 60L
private const val WRITE_RETURNS_WITHIN_MS = 1_000L

/** Two seconds of audio: far more than the 200 ms buffer, so the write blocks. */
private const val LONG_WRITE_BYTES = LIVE_OUTPUT_SAMPLE_RATE_HZ * 2 * 2
