package br.com.andwele.sous.gateway.radio

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.music.MusicHold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Needs the network: a real station from the directory must stream on the tablet's own codecs and CA store. */
@RunWith(AndroidJUnit4::class)
class RadioMusicGatewayTest {

    @Test
    fun aGenreFindsAStationThatPlaysAndStops() = runBlocking {
        val cGateway = RadioMusicGateway()

        val cOutcome = cGateway.play("mpb")

        assertTrue(cOutcome.toString(), cOutcome is Outcome.Success)
        assertNotNull((cOutcome as Outcome.Success).cValue)
        delay(5_000)
        withContext(Dispatchers.Main) {
            assertTrue(cGateway.blIsPlaying)
            cGateway.hold(MusicHold.DUCKED)
            assertTrue("ducked keeps playing", cGateway.blIsPlaying)
            cGateway.hold(MusicHold.SILENT)
            assertTrue("silent is muted, not paused", cGateway.blIsPlaying)
            cGateway.stop()
            assertFalse(cGateway.blIsPlaying)
        }
    }
}
