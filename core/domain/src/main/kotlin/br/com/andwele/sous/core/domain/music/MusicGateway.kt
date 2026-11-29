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

    /** Silences the music without stopping the stream, while Sous listens or speaks or an alarm rings. */
    fun hold(blHeld: Boolean): Outcome<Unit>
}
