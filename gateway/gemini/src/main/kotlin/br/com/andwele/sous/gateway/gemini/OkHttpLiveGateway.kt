package br.com.andwele.sous.gateway.gemini

import android.util.Base64
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.voice.LiveEvent
import br.com.andwele.sous.core.domain.voice.LiveGateway
import br.com.andwele.sous.core.domain.voice.LiveSession
import br.com.andwele.sous.core.domain.voice.LiveSetup
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** The default Live model on the Gemini API docs, 2026-11-29 ("Default Live API model for most voice agents"). */
const val GEMINI_LIVE_MODEL = "gemini-3.8-live"

/**
 * Gemini Live over a WebSocket. The API key arrives per session from the device keystore and only travels in a
 * request header, over TLS. There is no logging interceptor, and OkHttp exceptions never leave this class, so the key
 * cannot reach a log.
 */
class OkHttpLiveGateway(
    private val cClient: OkHttpClient = OkHttpClient.Builder()
        // A live socket stays open between turns; pings keep NAT and Wi-Fi power save from dropping it.
        .pingInterval(PING_SECONDS, TimeUnit.SECONDS)
        .build(),
    private val sModel: String = GEMINI_LIVE_MODEL,
) : LiveGateway {
    private val cProtocol = LiveProtocol(
        fnEncode = { baBytes -> Base64.encodeToString(baBytes, Base64.NO_WRAP) },
        fnDecode = { sText -> Base64.decode(sText, Base64.DEFAULT) },
    )

    override fun open(sApiKey: String, tSetup: LiveSetup): Outcome<LiveSession> {
        val cRequest = liveRequest(sApiKey) ?: return Outcome.Failure(FailureReason.UNAUTHORIZED)
        val cSession = OkHttpLiveSession(cProtocol = cProtocol)
        val cSocket = cClient.newWebSocket(cRequest, cSession.cListener)
        // OkHttp queues sends made before the handshake and flushes them in order, so the setup goes first even if
        // a caller ignores Ready and streams audio at once.
        cSocket.send(cProtocol.setup(sModel, tSetup))
        cSession.attach(cSocket)
        return Outcome.Success(cSession)
    }
}

internal class OkHttpLiveSession(private val cProtocol: LiveProtocol) : LiveSession {
    // Unlimited: audio arrives faster than real time, and the player drains it at its own pace.
    private val cEvents = Channel<LiveEvent>(Channel.UNLIMITED)
    // The app closes on its thread while OkHttp reports on its own: without this, both could send an Ended.
    private val cEnded = AtomicBoolean(false)

    // Written on the caller's thread, read from OkHttp's reader thread and the mic's.
    @Volatile
    private var cSocket: WebSocket? = null

    override val flEvents: Flow<LiveEvent> = cEvents.receiveAsFlow()

    val cListener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) = deliver(text)

        // The service sends its JSON in binary frames.
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = deliver(bytes.utf8())

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            end(enReason = closeReason(code), iCode = code)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) =
            end(enReason = closeReason(code), iCode = code)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
            end(enReason = handshakeReason(response?.code), iCode = response?.code)
    }

    fun attach(cNewSocket: WebSocket) {
        cSocket = cNewSocket
    }

    override fun sendAudio(baPcm: ByteArray): Outcome<Unit> = send(cProtocol.audio(baPcm))

    override fun sendToolResult(sId: String, sName: String, mpResult: Map<String, Any?>): Outcome<Unit> =
        send(cProtocol.toolResult(sId = sId, sName = sName, mpResult = mpResult))

    override fun close(): Outcome<Unit> {
        cSocket?.close(NORMAL_CLOSURE, null)
        end(enReason = null, iCode = null)
        return Outcome.Success(Unit)
    }

    /** False from OkHttp means the socket is closing or its outgoing queue is full. */
    private fun send(sMessage: String): Outcome<Unit> =
        if (cSocket?.send(sMessage) == true) Outcome.Success(Unit) else Outcome.Failure(FailureReason.UNAVAILABLE)

    private fun deliver(sMessage: String) {
        cProtocol.parse(sMessage).forEach { cEvents.trySend(it) }
    }

    /** Only the first end counts; the channel then completes the flow. */
    private fun end(enReason: FailureReason?, iCode: Int?) {
        if (!cEnded.compareAndSet(false, true)) return
        cEvents.trySend(LiveEvent.Ended(enReason = enReason, iCode = iCode))
        cEvents.close()
    }
}

/**
 * Any abnormal close is UNAVAILABLE. The service uses 1007 and 1008 both for a bad key and for a bad setup, and
 * calling a setup bug "wrong key" would lead the cook to erase a good one.
 */
internal fun closeReason(iCode: Int): FailureReason? =
    if (iCode == NORMAL_CLOSURE) null else FailureReason.UNAVAILABLE

/** Only an HTTP refusal of the handshake itself is sure to be about the credential. */
internal fun handshakeReason(iHttpCode: Int?): FailureReason =
    if (iHttpCode == HTTP_UNAUTHORIZED || iHttpCode == HTTP_FORBIDDEN) FailureReason.UNAUTHORIZED else FailureReason.UNAVAILABLE

/**
 * The key goes in the `x-goog-api-key` header, the only way the docs show: auth keys ("AQ.", the only kind AI Studio
 * creates since May 2026) are reported to fail as a `?key=` parameter, and a header keeps the key out of the URL.
 * Null when the key holds characters a header cannot carry.
 */
internal fun liveRequest(sApiKey: String): Request? = try {
    Request.Builder().url(ENDPOINT).header(API_KEY_HEADER, sApiKey).build()
} catch (eCause: IllegalArgumentException) {
    null
}

private const val API_KEY_HEADER = "x-goog-api-key"

private const val ENDPOINT =
    "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
private const val PING_SECONDS = 20L
private const val NORMAL_CLOSURE = 1000
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
