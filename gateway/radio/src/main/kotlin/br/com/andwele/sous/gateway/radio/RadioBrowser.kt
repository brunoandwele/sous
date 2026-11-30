package br.com.andwele.sous.gateway.radio

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray

/** A station that can be streamed: its name as the directory lists it and the resolved stream address. */
internal data class Station(val sName: String, val sUrl: String)

/**
 * Radio Browser (radio-browser.info): a free, open directory of internet radios, with no key and no account.
 * Searches go to the round-robin name, which lands on any of its mirrors.
 */
internal object RadioBrowser {
    /** Genre in Brazil first ("mpb"), then a station name ("Jovem Pan"), then the genre anywhere ("jazz"). */
    fun searchUrls(sQuery: String): List<HttpUrl> {
        val sTerm = sQuery.trim().lowercase()
        return listOf(
            searchUrl(sField = "tag", sTerm = sTerm, sCountryCode = BRAZIL),
            searchUrl(sField = "name", sTerm = sTerm, sCountryCode = BRAZIL),
            searchUrl(sField = "tag", sTerm = sTerm, sCountryCode = null),
        )
    }

    /** Keeps what MediaPlayer on Android 6 plays from a live stream: MP3, no HLS, last check passed. */
    fun stations(sJson: String): List<Station> {
        val cArray = JSONArray(sJson)
        return (0 until cArray.length()).mapNotNull { iIndex ->
            val cItem = cArray.optJSONObject(iIndex) ?: return@mapNotNull null
            val sUrl = cItem.optString("url_resolved").trim()
            val blPlayable = cItem.optString("codec").equals(PLAYABLE_CODEC, ignoreCase = true) &&
                cItem.optInt("hls") == 0 &&
                cItem.optInt("lastcheckok") == 1 &&
                (sUrl.startsWith("http://") || sUrl.startsWith("https://"))
            if (blPlayable) Station(sName = cItem.optString("name").trim(), sUrl = sUrl) else null
        }
    }

    private fun searchUrl(sField: String, sTerm: String, sCountryCode: String?): HttpUrl =
        BASE_URL.toHttpUrl().newBuilder()
            .addQueryParameter(sField, sTerm)
            .apply { if (sCountryCode != null) addQueryParameter("countrycode", sCountryCode) }
            .addQueryParameter("hidebroken", "true")
            .addQueryParameter("order", "clickcount")
            .addQueryParameter("reverse", "true")
            .addQueryParameter("limit", RESULTS_PER_SEARCH.toString())
            .build()
}

private const val BASE_URL = "https://all.api.radio-browser.info/json/stations/search"
private const val BRAZIL = "BR"
private const val RESULTS_PER_SEARCH = 10
/**
 * Measured on the M10A (2026-11-29): MP3 streams prepare in 0.3 to 4.8 s, raw AAC and AAC+ streams never finish
 * preparing (30 s), on http and https alike.
 */
private const val PLAYABLE_CODEC = "MP3"
