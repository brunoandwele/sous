package br.com.andwele.sous.core.domain.voice

import br.com.andwele.sous.core.domain.Outcome

/**
 * Plays the spoken reply: mono, signed 16-bit little-endian PCM at [LIVE_OUTPUT_SAMPLE_RATE_HZ]. Implementations
 * live in `:gateway:speaker`. One output at a time; [open] while open starts over.
 */
interface SpeakerGateway {
    fun open(): Outcome<Unit>

    /** Returns once [baPcm] is queued to play, so a caller writing in a loop is paced by the playback itself. */
    suspend fun write(baPcm: ByteArray): Outcome<Unit>

    /** Drops what is queued and not yet heard, as when the cook interrupts; the output stays open. */
    fun flush(): Outcome<Unit>

    fun close(): Outcome<Unit>
}
