package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.search.SearchGateway
import br.com.andwele.sous.core.domain.search.SearchResult
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Tavily web search. The key is typed on the tablet and read from [cSecrets] on every call, so a key saved
 * after the app started works without a restart, and nothing secret ships in the APK.
 */
class TavilySearchGateway(
    private val cSecrets: SecretGateway,
    private val cClient: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
) : SearchGateway {
    override suspend fun search(sQuestion: String): Outcome<SearchResult> =
        post(requestBody(sQuestion), TavilyParser::result)

    override suspend fun findImage(sSubject: String): Outcome<String?> =
        post(imageRequestBody(sSubject), TavilyParser::firstImage)

    private suspend fun <T> post(sBody: String, fnParse: (String) -> T): Outcome<T> = withContext(Dispatchers.IO) {
        val sKey = when (val cKey = cSecrets.read(SecretName.TAVILY_API_KEY)) {
            is Outcome.Success -> cKey.cValue ?: return@withContext Outcome.Failure(FailureReason.UNAUTHORIZED)
            is Outcome.Failure -> return@withContext cKey
        }
        val cRequest = Request.Builder()
            .url(SEARCH_URL)
            .header("Authorization", "Bearer $sKey")
            .post(sBody.toRequestBody(JSON))
            .build()
        try {
            cClient.newCall(cRequest).await().use { cResponse ->
                when {
                    cResponse.isSuccessful -> Outcome.Success(fnParse(cResponse.body.string()))
                    cResponse.code == HTTP_UNAUTHORIZED || cResponse.code == HTTP_FORBIDDEN ->
                        Outcome.Failure(FailureReason.UNAUTHORIZED)
                    // 429 and Tavily's 432/433 are quota limits: the service is fine, just not for now.
                    else -> Outcome.Failure(FailureReason.UNAVAILABLE)
                }
            }
        } catch (eCause: IOException) {
            Outcome.Failure(FailureReason.UNAVAILABLE)
        } catch (eCause: JSONException) {
            Outcome.Failure(FailureReason.UNKNOWN)
        }
    }
}

/**
 * Waits for the response without blocking a thread, and cancels the HTTP call when the caller is cancelled: a tap
 * on the orb ends the session at once instead of after the network gives up.
 */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cContinuation ->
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

/**
 * The cheapest search (1 credit) with a short written answer and few sources: the result goes into a voice
 * session whose context is small, and the model only needs enough to say one or two sentences.
 */
internal fun requestBody(sQuestion: String): String = JSONObject()
    .put("query", sQuestion)
    .put("search_depth", "basic")
    .put("include_answer", "basic")
    .put("max_results", MAX_RESULTS)
    .put("country", "brazil")
    .toString()

/** A photo of a dish costs the same 1 credit; no answer, one source, so the response stays small. */
internal fun imageRequestBody(sSubject: String): String = JSONObject()
    .put("query", "$sSubject receita foto")
    .put("search_depth", "basic")
    .put("include_answer", false)
    .put("include_images", true)
    .put("max_results", 1)
    .put("country", "brazil")
    .toString()

private val JSON = "application/json".toMediaType()
private const val SEARCH_URL = "https://api.tavily.com/search"
private const val MAX_RESULTS = 3
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val CALL_TIMEOUT_SECONDS = 15L
