package br.com.andwele.sous.core.domain.music

import br.com.andwele.sous.core.domain.Outcome

/**
 * Music from internet radio, found by what the cook asked for. Implementations live in `:gateway:radio`.
 * Call from the main thread only. The query comes from speech, so it never goes to a log.
 */
interface MusicGateway {
    /**
     * Finds stations for [sQuery] (a genre, a mood or a station name, such as "mpb" or "Jovem Pan") and plays the
     * first one that starts, replacing what was playing. Success with the station's name, or with null when no
     * station matched or none of them started.
     */
    suspend fun play(sQuery: String): Outcome<String?>

    /** Stops the music. Stopping when nothing plays changes nothing. */
    fun stop(): Outcome<Unit>

    /** Lowers or silences the music without stopping the stream; [MusicHold.NONE] gives the full volume back. */
    fun hold(enHold: MusicHold): Outcome<Unit>
}

/** How far the music steps back for something else the cook has to hear. */
enum class MusicHold {
    /** Full volume. */
    NONE,

    /** Quieter but still playing, while Sous listens or speaks. */
    DUCKED,

    /** Silent, while an alarm rings, so the alarm is heard. */
    SILENT,
}

/** An alarm wins over the voice: a ringing timer must be heard even mid-sentence. */
fun musicHold(blVoiceBusy: Boolean, blAlarmRinging: Boolean): MusicHold = when {
    blAlarmRinging -> MusicHold.SILENT
    blVoiceBusy -> MusicHold.DUCKED
    else -> MusicHold.NONE
}
