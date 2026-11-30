package br.com.andwele.sous.gateway.gemini

import br.com.andwele.sous.core.domain.voice.LiveEvent
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import okhttp3.WebSocket
import okio.ByteString
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.CyclicBarrier
import kotlin.concurrent.thread

/** The app's close() and OkHttp's callbacks run on different threads, so they race to end the session. */
class SingleEndTest {
    private val cProtocol = LiveProtocol(fnEncode = { "" }, fnDecode = { ByteArray(0) })

    @Test
    fun closingFromTwoThreadsAtOnceEndsTheSessionOnce() = runBlocking {
        repeat(ROUNDS) {
            val cSession = OkHttpLiveSession(cProtocol = cProtocol)
            val cBarrier = CyclicBarrier(2)
            val cCloser = thread {
                cBarrier.await()
                cSession.close()
            }
            val cReader = thread {
                cBarrier.await()
                cSession.cListener.onClosed(NoSocket, 1000, "")
            }
            cCloser.join()
            cReader.join()

            assertEquals(1, cSession.flEvents.toList().count { cEvent -> cEvent is LiveEvent.Ended })
        }
    }

    @Test
    fun theFirstEndIsTheOneThatCounts() = runBlocking {
        val cSession = OkHttpLiveSession(cProtocol = cProtocol)

        cSession.cListener.onClosed(NoSocket, 1011, "")
        cSession.close()

        assertEquals(listOf(1011), cSession.flEvents.toList().map { cEvent -> (cEvent as LiveEvent.Ended).iCode })
    }
}

private object NoSocket : WebSocket {
    override fun request(): Request = Request.Builder().url("https://localhost/").build()
    override fun queueSize(): Long = 0
    override fun send(text: String): Boolean = false
    override fun send(bytes: ByteString): Boolean = false
    override fun close(code: Int, reason: String?): Boolean = false
    override fun cancel() = Unit
}

private const val ROUNDS = 5_000
