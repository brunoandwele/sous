package br.com.andwele.sous.gateway.radio

import br.com.andwele.sous.core.domain.music.MusicHold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldVolumeTest {

    @Test
    fun duckedIsAudibleButWellBelowFull() {
        val fDucked = holdVolume(MusicHold.DUCKED)
        assertTrue("ducked must still play, was $fDucked", fDucked > 0f)
        assertTrue("ducked must sit under the voice, was $fDucked", fDucked <= 0.25f)
    }

    @Test
    fun silentIsZeroAndNoneIsFull() {
        assertEquals(0f, holdVolume(MusicHold.SILENT), 0f)
        assertEquals(1f, holdVolume(MusicHold.NONE), 0f)
    }
}
