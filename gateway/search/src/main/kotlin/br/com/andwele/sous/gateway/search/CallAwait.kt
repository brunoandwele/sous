package br.com.andwele.sous.gateway.search

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Waits for the response without blocking a thread, and cancels the HTTP call when the caller is cancelled: a tap
 * on the orb ends the session at once instead of after the network gives up.
 */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { cContinuation ->
    cContinuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                cContinuation.resume(response) { _, cUnread, _ -> cUnread.close() }
            }

            override fun onFailure(call: Call, e: IOException) {
                cContinuation.resumeWithException(e)
            }
        },
    )
}
