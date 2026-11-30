package br.com.andwele.sous.gateway.radio

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Field names and values follow a real Radio Browser response from 2026-11-29. */
class RadioBrowserTest {

    private fun station(
        sName: String,
        sCodec: String = "MP3",
        iHls: Int = 0,
        iLastCheckOk: Int = 1,
        sUrl: String = "https://stream.example/$sName",
    ) = JSONObject()
        .put("name", " $sName ")
        .put("codec", sCodec)
        .put("hls", iHls)
        .put("lastcheckok", iLastCheckOk)
        .put("url_resolved", sUrl)

    @Test
    fun keepsOnlyStreamsMediaPlayerCanPlay() {
        val sJson = JSONArray(
            listOf(
                station("A"),
                station("B", sCodec = "mp3"),
                station("C", sCodec = "AAC+"),
                station("D", sCodec = "OGG"),
                station("E", iHls = 1),
                station("F", iLastCheckOk = 0),
                station("G", sUrl = "rtmp://x"),
            ),
        ).toString()

        assertEquals(listOf("A", "B"), RadioBrowser.stations(sJson).map { it.sName })
    }

    @Test
    fun searchesTheGenreInBrazilThenTheNameThenTheGenreAnywhere() {
        val lsUrls = RadioBrowser.searchUrls(" MPB ")

        assertEquals(listOf("mpb", null, "mpb"), lsUrls.map { it.queryParameter("tag") })
        assertEquals(listOf(null, "mpb", null), lsUrls.map { it.queryParameter("name") })
        assertEquals(listOf("BR", "BR", null), lsUrls.map { it.queryParameter("countrycode") })
        assertEquals("all.api.radio-browser.info", lsUrls.first().host)
        assertEquals("true", lsUrls.first().queryParameter("hidebroken"))
    }
}
