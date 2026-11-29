package br.com.andwele.sous.core.domain.search

import br.com.andwele.sous.core.domain.Outcome

/** One page the search found, with a short excerpt of it. */
data class SearchSource(val sTitle: String, val sUrl: String, val sSnippet: String)

/** What the web says about a question: a short answer when the service writes one, and the pages behind it. */
data class SearchResult(val sAnswer: String?, val lsSources: List<SearchSource>)

/**
 * Web search by question. Implementations live in `:gateway:search`. The question is what the cook asked, so it
 * leaves the tablet; it never goes to a log.
 */
interface SearchGateway {
    /** UNAUTHORIZED when no key is saved or the service refused it; UNAVAILABLE when offline or over the quota. */
    suspend fun search(sQuestion: String): Outcome<SearchResult>

    /**
     * The address of one photo of [sSubject], such as a dish; null when the search found none. Same failures as
     * [search]. Without an implementation there is never a photo.
     */
    suspend fun findImage(sSubject: String): Outcome<String?> = Outcome.Success(null)
}
