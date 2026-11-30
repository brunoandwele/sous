package br.com.andwele.sous.gateway.search

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixture follows the response documented in Tavily's API reference; no real call was made for it. */
class TavilyParserTest {

    private val sResponse = """
        {
          "query": "who is Leo Messi?",
          "answer": "Lionel Messi, born in 1987, is an Argentine footballer.",
          "images": [],
          "results": [
            {
              "title": "Lionel Messi Facts | Britannica",
              "url": "https://www.britannica.com/facts/Lionel-Messi",
              "content": "Lionel Messi, an Argentine footballer,\n is widely regarded as one of the greatest.",
              "score": 0.81025416,
              "raw_content": null,
              "id": "a3f9c2-04"
            }
          ],
          "response_time": "1.67",
          "usage": { "credits": 1 },
          "request_id": "123e4567-e89b-12d3-a456-426614174111"
        }
    """.trimIndent()

    @Test
    fun readsTheAnswerAndTheSources() {
        val tResult = TavilyParser.result(sResponse)

        assertEquals("Lionel Messi, born in 1987, is an Argentine footballer.", tResult.sAnswer)
        val tSource = tResult.lsSources.single()
        assertEquals("Lionel Messi Facts | Britannica", tSource.sTitle)
        assertEquals("https://www.britannica.com/facts/Lionel-Messi", tSource.sUrl)
        assertEquals("Lionel Messi, an Argentine footballer, is widely regarded as one of the greatest.", tSource.sSnippet)
    }

    @Test
    fun aMissingOrNullAnswerIsNull() {
        assertNull(TavilyParser.result("""{"results": []}""").sAnswer)
        assertNull(TavilyParser.result("""{"answer": null, "results": []}""").sAnswer)
        assertTrue(TavilyParser.result("""{"answer": ""}""").lsSources.isEmpty())
    }

    @Test
    fun fieldsTheServiceLeftNullAreEmpty() {
        val tSource = TavilyParser.result("""{"results": [{"title": null, "url": null, "content": null}]}""").lsSources.single()

        assertEquals(listOf("", "", ""), listOf(tSource.sTitle, tSource.sUrl, tSource.sSnippet))
    }

    @Test
    fun longTextIsCutForTheVoiceContext() {
        val sLong = "palavra ".repeat(200)
        val sJson = JSONObject()
            .put("answer", sLong)
            .put("results", listOf(JSONObject().put("title", sLong).put("url", "https://x.example").put("content", sLong)))
            .toString()

        val tResult = TavilyParser.result(sJson)

        assertEquals(600, tResult.sAnswer!!.length)
        assertTrue(tResult.sAnswer!!.endsWith("…"))
        assertEquals(300, tResult.lsSources.single().sSnippet.length)
        assertEquals(120, tResult.lsSources.single().sTitle.length)
    }

    @Test
    fun theRequestAsksForTheCheapestShortSearch() {
        val cBody = JSONObject(requestBody("preço do tomate hoje"))

        assertEquals("preço do tomate hoje", cBody.getString("query"))
        assertEquals("basic", cBody.getString("search_depth"))
        assertEquals("basic", cBody.getString("include_answer"))
        assertEquals(3, cBody.getInt("max_results"))
    }

    @Test
    fun theFirstHttpsImageWinsInEitherShape() {
        val sPlain = """{"images": ["http://old.example/a.jpg", "https://cdn.example/feijoada.jpg"]}"""
        val sDescribed = """{"images": [{"url": "https://cdn.example/b.jpg", "description": "feijoada"}]}"""

        assertEquals("https://cdn.example/feijoada.jpg", TavilyParser.firstImage(sPlain))
        assertEquals("https://cdn.example/b.jpg", TavilyParser.firstImage(sDescribed))
        assertNull(TavilyParser.firstImage("""{"images": []}"""))
        assertNull(TavilyParser.firstImage("""{"results": []}"""))
        assertNull(TavilyParser.firstImage("""{"images": ["http://only.example/c.jpg"]}"""))
    }

    @Test
    fun theImageRequestAsksForImagesAndNoAnswer() {
        val cBody = JSONObject(imageRequestBody("Feijoada"))

        assertTrue(cBody.getString("query").startsWith("Feijoada"))
        assertTrue(cBody.getBoolean("include_images"))
        assertEquals(false, cBody.getBoolean("include_answer"))
        assertEquals(1, cBody.getInt("max_results"))
        assertEquals("basic", cBody.getString("search_depth"))
    }
}
