package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.search.SearchResult
import br.com.andwele.sous.core.domain.search.SearchSource
import org.json.JSONObject

/** Reads Tavily's search response, keeping it short enough for a voice session's context. */
internal object TavilyParser {
    fun result(sJson: String): SearchResult {
        val cRoot = JSONObject(sJson)
        val cResults = cRoot.optJSONArray("results")
        val lsSources = (0 until (cResults?.length() ?: 0)).mapNotNull { iIndex ->
            val cItem = cResults?.optJSONObject(iIndex) ?: return@mapNotNull null
            SearchSource(
                sTitle = cItem.text("title").clip(MAX_TITLE_CHARS),
                sUrl = cItem.text("url"),
                sSnippet = cItem.text("content").clip(MAX_SNIPPET_CHARS),
            )
        }
        val sAnswer = if (cRoot.isNull("answer")) null else cRoot.optString("answer").clip(MAX_ANSWER_CHARS)
        return SearchResult(sAnswer = sAnswer?.takeIf { it.isNotEmpty() }, lsSources = lsSources)
    }

    /**
     * The first HTTPS photo in `images`, which holds plain URLs, or `{url, description}` objects when descriptions
     * are asked for. Plain HTTP is skipped: Android blocks cleartext by default.
     */
    fun firstImage(sJson: String): String? {
        val cImages = JSONObject(sJson).optJSONArray("images") ?: return null
        return (0 until cImages.length())
            .map { iIndex -> cImages.optJSONObject(iIndex)?.optString("url") ?: cImages.optString(iIndex) }
            .firstOrNull { it.startsWith("https://") }
    }
}

/** On Android, optString turns a JSON null into the word "null". */
private fun JSONObject.text(sKey: String): String = if (isNull(sKey)) "" else optString(sKey)

/** Collapses whitespace and cuts at [iMax] characters, marking the cut with an ellipsis. */
internal fun String.clip(iMax: Int): String {
    val sFlat = trim().replace(WHITESPACE, " ")
    return if (sFlat.length <= iMax) sFlat else sFlat.take(iMax - 1).trimEnd() + "…"
}

private val WHITESPACE = Regex("\\s+")
private const val MAX_TITLE_CHARS = 120
private const val MAX_SNIPPET_CHARS = 300
private const val MAX_ANSWER_CHARS = 600
