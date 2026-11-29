package br.com.andwele.sous.gateway.gemini

import br.com.andwele.sous.core.domain.voice.LiveEvent
import br.com.andwele.sous.core.domain.voice.LiveSetup
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LiveProtocolTest {
    private val cProtocol = LiveProtocol(
        fnEncode = { Base64.getEncoder().encodeToString(it) },
        fnDecode = { Base64.getDecoder().decode(it) },
    )

    private val tTimer = ToolSpec(
        sName = "start_timer",
        sDescription = "Starts a kitchen timer.",
        lsParams = listOf(
            ToolParam(sName = "seconds", enType = ToolParamType.INTEGER, sDescription = "Duration."),
            ToolParam(sName = "label", enType = ToolParamType.STRING, sDescription = "Name.", blRequired = false),
        ),
    )

    @Test
    fun setupAsksForAudioWithThePromptAndTheTools() {
        val cSetup = JSONObject(cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "Be brief.", lsTools = listOf(tTimer))))
            .getJSONObject("setup")

        assertEquals("models/m-1", cSetup.getString("model"))
        assertEquals("AUDIO", cSetup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
        assertEquals("Be brief.", cSetup.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val cDeclaration = cSetup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0)
        assertEquals("start_timer", cDeclaration.getString("name"))
        val cParameters = cDeclaration.getJSONObject("parameters")
        assertEquals("integer", cParameters.getJSONObject("properties").getJSONObject("seconds").getString("type"))
        assertEquals("string", cParameters.getJSONObject("properties").getJSONObject("label").getString("type"))
        assertEquals(1, cParameters.getJSONArray("required").length())
        assertEquals("seconds", cParameters.getJSONArray("required").getString(0))
    }

    @Test
    fun setupWithoutToolsHasNoToolsField() {
        val cSetup = JSONObject(cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "x", lsTools = emptyList())))
            .getJSONObject("setup")

        assertFalse(cSetup.has("tools"))
    }

    @Test
    fun setupAsksForResumptionAndAnUnlimitedContext() {
        val cSetup = JSONObject(cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "x", lsTools = emptyList())))
            .getJSONObject("setup")

        // Without compression an audio session ends at 15 minutes; the sliding window lifts that limit.
        assertTrue(cSetup.getJSONObject("contextWindowCompression").has("slidingWindow"))
        assertFalse(cSetup.getJSONObject("sessionResumption").has("handle"))
    }

    @Test
    fun setupResumesThePreviousConversation() {
        val cSetup = JSONObject(
            cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "x", lsTools = emptyList(), sResumeHandle = "h-9")),
        ).getJSONObject("setup")

        assertEquals("h-9", cSetup.getJSONObject("sessionResumption").getString("handle"))
    }

    @Test
    fun setupAddsGoogleSearchNextToTheFunctions() {
        val cTools = JSONObject(
            cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "x", lsTools = listOf(tTimer), blWebSearch = true)),
        ).getJSONObject("setup").getJSONArray("tools")

        assertEquals(2, cTools.length())
        assertTrue(cTools.getJSONObject(0).has("functionDeclarations"))
        assertTrue(cTools.getJSONObject(1).has("googleSearch"))
    }

    @Test
    fun resumptionUpdatesCarryTheNewHandleOnlyWhenResumable() {
        val lsEvents = cProtocol.parse("{\"sessionResumptionUpdate\":{\"newHandle\":\"h-2\",\"resumable\":true}}")
        val lsIgnored = cProtocol.parse("{\"sessionResumptionUpdate\":{\"newHandle\":\"\",\"resumable\":false}}")

        assertEquals("h-2", (lsEvents.single() as LiveEvent.Resumable).sHandle)
        assertTrue(lsIgnored.isEmpty())
    }

    @Test
    fun toolResultsCarryNestedLists() {
        val sMessage = cProtocol.toolResult(
            sId = "c2",
            sName = "list_timers",
            mpResult = mapOf("timers" to listOf(mapOf("timer_id" to 1, "label" to "arroz"))),
        )

        val cTimer = JSONObject(sMessage).getJSONObject("toolResponse").getJSONArray("functionResponses")
            .getJSONObject(0).getJSONObject("response").getJSONArray("timers").getJSONObject(0)
        assertEquals("arroz", cTimer.getString("label"))
    }

    @Test
    fun audioIsBase64PcmAt16kHz() {
        val cAudio = JSONObject(cProtocol.audio(byteArrayOf(1, 2, 3))).getJSONObject("realtimeInput").getJSONObject("audio")

        assertEquals("AQID", cAudio.getString("data"))
        assertEquals("audio/pcm;rate=16000", cAudio.getString("mimeType"))
    }

    @Test
    fun toolResultCarriesIdNameAndResponse() {
        val cResponse = JSONObject(cProtocol.toolResult(sId = "c1", sName = "start_timer", mpResult = mapOf("ok" to true)))
            .getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0)

        assertEquals("c1", cResponse.getString("id"))
        assertEquals("start_timer", cResponse.getString("name"))
        assertTrue(cResponse.getJSONObject("response").getBoolean("ok"))
    }

    @Test
    fun setupCompleteIsReady() {
        assertEquals(listOf(LiveEvent.Ready), cProtocol.parse("""{"setupComplete":{}}"""))
    }

    @Test
    fun audioPartsComeBeforeTheEndOfTheTurn() {
        val lsEvents = cProtocol.parse(
            """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AQID"}},""" +
                """{"inlineData":{"data":"BAU="}}]},"turnComplete":true}}""",
        )

        assertEquals(3, lsEvents.size)
        assertArrayEquals(byteArrayOf(1, 2, 3), (lsEvents[0] as LiveEvent.Audio).baPcm)
        assertArrayEquals(byteArrayOf(4, 5), (lsEvents[1] as LiveEvent.Audio).baPcm)
        assertEquals(LiveEvent.TurnComplete, lsEvents[2])
    }

    @Test
    fun interruptedIsReported() {
        assertEquals(listOf(LiveEvent.Interrupted), cProtocol.parse("""{"serverContent":{"interrupted":true}}"""))
    }

    @Test
    fun toolCallsBecomeEventsWithTheirArgs() {
        val lsEvents = cProtocol.parse(
            """{"toolCall":{"functionCalls":[{"id":"c1","name":"start_timer","args":{"seconds":300,"label":"arroz"}}]}}""",
        )

        assertEquals(
            listOf(LiveEvent.ToolCall(sId = "c1", sName = "start_timer", mpArgs = mapOf("seconds" to 300, "label" to "arroz"))),
            lsEvents,
        )
    }

    @Test
    fun nestedToolArgsBecomeListsAndMaps() {
        val lsEvents = cProtocol.parse(
            """{"toolCall":{"functionCalls":[{"id":"c2","name":"show_recipe","args":""" +
                """{"title":"Arroz","steps":[{"text":"Refogue","minutes":2},{"text":"Sirva","minutes":null}]}}]}}""",
        )

        val mpArgs = (lsEvents.single() as LiveEvent.ToolCall).mpArgs
        assertEquals(
            listOf(mapOf("text" to "Refogue", "minutes" to 2), mapOf("text" to "Sirva", "minutes" to null)),
            mpArgs["steps"],
        )
    }

    @Test
    fun arraysAndObjectsDeclareTheirItemsAndFields() {
        val tRecipe = ToolSpec(
            sName = "show_recipe",
            sDescription = "Shows a recipe.",
            lsParams = listOf(
                ToolParam(
                    sName = "steps",
                    enType = ToolParamType.ARRAY,
                    sDescription = "Steps.",
                    tItems = ToolParam(
                        sName = "step",
                        enType = ToolParamType.OBJECT,
                        sDescription = "One step.",
                        lsFields = listOf(
                            ToolParam(sName = "text", enType = ToolParamType.STRING, sDescription = "What to do."),
                            ToolParam(sName = "minutes", enType = ToolParamType.INTEGER, sDescription = "Time.", blRequired = false),
                        ),
                    ),
                ),
            ),
        )

        val cSteps = JSONObject(cProtocol.setup("m-1", LiveSetup(sSystemPrompt = "x", lsTools = listOf(tRecipe))))
            .getJSONObject("setup").getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
            .getJSONObject(0).getJSONObject("parameters").getJSONObject("properties").getJSONObject("steps")

        assertEquals("array", cSteps.getString("type"))
        val cStep = cSteps.getJSONObject("items")
        assertEquals("object", cStep.getString("type"))
        assertEquals("integer", cStep.getJSONObject("properties").getJSONObject("minutes").getString("type"))
        assertEquals("text", cStep.getJSONArray("required").getString(0))
        assertEquals(1, cStep.getJSONArray("required").length())
    }

    @Test
    fun aMalformedAudioPartIsDroppedAndTheRestKept() {
        val lsEvents = cProtocol.parse(
            """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"data":"!!!"}},{"inlineData":{"data":"AQID"}}]}}}""",
        )

        assertEquals(1, lsEvents.size)
        assertArrayEquals(byteArrayOf(1, 2, 3), (lsEvents[0] as LiveEvent.Audio).baPcm)
    }

    @Test
    fun unknownOrBrokenMessagesAreIgnored() {
        assertEquals(emptyList<LiveEvent>(), cProtocol.parse("""{"usageMetadata":{"totalTokenCount":10}}"""))
        assertEquals(emptyList<LiveEvent>(), cProtocol.parse("not json"))
    }
}
