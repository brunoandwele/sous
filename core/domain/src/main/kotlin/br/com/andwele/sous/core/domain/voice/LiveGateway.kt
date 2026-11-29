package br.com.andwele.sous.core.domain.voice

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.flow.Flow

/** Spoken replies arrive as 24 kHz, mono, signed 16-bit little-endian PCM. */
const val LIVE_OUTPUT_SAMPLE_RATE_HZ = 24_000

enum class ToolParamType { INTEGER, STRING, ARRAY, OBJECT }

/**
 * One argument of a tool. An [ToolParamType.ARRAY] describes its elements in [tItems]; an [ToolParamType.OBJECT]
 * lists its keys in [lsFields]. In a tool call they arrive as `List<Any?>` and `Map<String, Any?>`.
 */
data class ToolParam(
    val sName: String,
    val enType: ToolParamType,
    val sDescription: String,
    val blRequired: Boolean = true,
    val tItems: ToolParam? = null,
    val lsFields: List<ToolParam> = emptyList(),
)

/** A function the model may call during a conversation, such as starting a timer. */
data class ToolSpec(val sName: String, val sDescription: String, val lsParams: List<ToolParam>)

/**
 * How the conversation starts: who Sous is and what it can do. [sResumeHandle] continues an earlier conversation
 * with everything said in it; null starts a new one. [blWebSearch] lets the model search the web on its own.
 */
data class LiveSetup(
    val sSystemPrompt: String,
    val lsTools: List<ToolSpec>,
    val sResumeHandle: String? = null,
    val blWebSearch: Boolean = false,
)

/** What the model sends back during a session. */
sealed interface LiveEvent {
    /** The session is configured; audio sent from now on is heard. */
    data object Ready : LiveEvent

    /** A piece of the spoken reply. Not a data class: frames are never compared by content. */
    class Audio(val baPcm: ByteArray) : LiveEvent

    /** The cook spoke over the reply: drop what is still queued to play. */
    data object Interrupted : LiveEvent

    /**
     * From now on, [sHandle] resumes this conversation in a new session. Not a data class, so the handle never
     * lands in a log by accident: it grants access to the conversation.
     */
    class Resumable(val sHandle: String) : LiveEvent

    /** The model finished its turn and waits for the cook. */
    data object TurnComplete : LiveEvent

    /** Answer with [LiveSession.sendToolResult] using the same [sId]. */
    data class ToolCall(val sId: String, val sName: String, val mpArgs: Map<String, Any?>) : LiveEvent

    /**
     * The session is over; [enReason] is null when it closed normally. Nothing follows. [iCode] is the transport's
     * close or HTTP status code, kept for diagnosis on the device; null when the app closed the session itself.
     */
    data class Ended(val enReason: FailureReason?, val iCode: Int? = null) : LiveEvent
}

/** One open conversation. Its [flEvents] may be collected once. */
interface LiveSession {
    val flEvents: Flow<LiveEvent>

    /** Microphone audio in the format of [MIC_SAMPLE_RATE_HZ]. Send it only after [LiveEvent.Ready]. */
    fun sendAudio(baPcm: ByteArray): Outcome<Unit>

    fun sendToolResult(sId: String, sName: String, mpResult: Map<String, Any?>): Outcome<Unit>

    /** Ends the session; [flEvents] then emits [LiveEvent.Ended] and completes. */
    fun close(): Outcome<Unit>
}

/** A speech-to-speech conversation with the model. Implementations live in `:gateway:gemini`. */
interface LiveGateway {
    /** Starts connecting at once; [LiveEvent.Ready] or [LiveEvent.Ended] tells how it went. */
    fun open(sApiKey: String, tSetup: LiveSetup): Outcome<LiveSession>
}
