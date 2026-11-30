package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.search.SearchGateway
import br.com.andwele.sous.core.domain.search.SearchResult
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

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
        val cRequest = searchRequest(sKey = sKey, sBody = sBody)
            ?: return@withContext Outcome.Failure(FailureReason.UNAUTHORIZED)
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

/** Null when the key has characters that cannot go in a header: the exception's message would carry the key. */
private fun searchRequest(sKey: String, sBody: String): Request? = try {
    Request.Builder()
        .url(SEARCH_URL)
        .header("Authorization", "Bearer $sKey")
        .post(sBody.toRequestBody(JSON))
        .build()
} catch (eCause: IllegalArgumentException) {
    null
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
