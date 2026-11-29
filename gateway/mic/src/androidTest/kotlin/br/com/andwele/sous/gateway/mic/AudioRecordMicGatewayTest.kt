package br.com.andwele.sous.gateway.mic

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.andwele.sous.core.domain.voice.MicEvent
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on the tablet. Install with `adb install -r -t -g` so RECORD_AUDIO is granted. Real time, not virtual:
 * the point is that the driver delivers 100 ms frames at the pace of the clock.
 */
@RunWith(AndroidJUnit4::class)
class AudioRecordMicGatewayTest {

    @Test
    fun deliversTenFullFramesPerSecondAndReleasesTheMicrophone() = runBlocking {
        val cGateway = AudioRecordMicGateway()
        val lStartNs = System.nanoTime()

        val lsEvents = cGateway.capture().take(20).toList()

        val lElapsedMs = (System.nanoTime() - lStartNs) / 1_000_000
        val lsFrames = lsEvents.filterIsInstance<MicEvent.Frame>()
        assertEquals("every event is a frame: $lsEvents", 20, lsFrames.size)
        assertTrue(lsFrames.all { it.baPcm.size == FRAME_BYTES })
        assertTrue("2 s of audio took $lElapsedMs ms", lElapsedMs in 1_700..2_600)

        // A second capture only works if the first one released the microphone.
        assertTrue(cGateway.capture().take(1).toList().single() is MicEvent.Frame)
    }
}
