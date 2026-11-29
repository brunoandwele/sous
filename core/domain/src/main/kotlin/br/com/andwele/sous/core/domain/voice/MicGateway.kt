package br.com.andwele.sous.core.domain.voice

import br.com.andwele.sous.core.domain.FailureReason
import kotlinx.coroutines.flow.Flow

/** Microphone audio: 16 kHz, mono, signed 16-bit little-endian PCM, the input format of the Gemini Live API. */
const val MIC_SAMPLE_RATE_HZ = 16_000

/** Each frame carries this much audio: short enough for a quick reply, long enough to keep the A7 idle. */
const val MIC_FRAME_MS = 100

/** What capturing produces: audio frames until it stops, or one failure that ends the stream. */
sealed interface MicEvent {
    /** Not a data class: two frames are never compared by content. */
    class Frame(val baPcm: ByteArray) : MicEvent

    data class Failed(val enReason: FailureReason) : MicEvent
}

/** Captures the microphone with echo cancellation. Implementations live in `:gateway:mic`. */
interface MicGateway {
    /**
     * Records while collected and releases the microphone when the collector stops. The app must hold the
     * RECORD_AUDIO permission first; without it the stream is a single [MicEvent.Failed].
     */
    fun capture(): Flow<MicEvent>
}
