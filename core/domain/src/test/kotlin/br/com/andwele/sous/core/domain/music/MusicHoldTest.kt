package br.com.andwele.sous.core.domain.music

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicHoldTest {

    @Test
    fun theVoiceLowersTheMusicInsteadOfSilencingIt() {
        assertEquals(MusicHold.DUCKED, musicHold(blVoiceBusy = true, blAlarmRinging = false))
    }

    @Test
    fun anAlarmSilencesTheMusicEvenWhileSousSpeaks() {
        assertEquals(MusicHold.SILENT, musicHold(blVoiceBusy = false, blAlarmRinging = true))
        assertEquals(MusicHold.SILENT, musicHold(blVoiceBusy = true, blAlarmRinging = true))
    }

    @Test
    fun nothingBusyGivesTheFullVolumeBack() {
        assertEquals(MusicHold.NONE, musicHold(blVoiceBusy = false, blAlarmRinging = false))
    }
}
