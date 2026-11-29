package br.com.andwele.sous.gateway.gemini

import br.com.andwele.sous.core.domain.voice.LiveEvent
import br.com.andwele.sous.core.domain.voice.LiveSetup
import br.com.andwele.sous.core.domain.voice.MIC_SAMPLE_RATE_HZ
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The JSON of the Live API (BidiGenerateContent, v1beta). Pure: Base64 comes in as functions, because
 * android.util.Base64 does not exist in unit tests and java.util.Base64 needs API 26.
 */
internal class LiveProtocol(
    private val fnEncode: (ByteArray) -> String,
    private val fnDecode: (String) -> ByteArray,
) {
    fun setup(sModel: String, tSetup: LiveSetup): String = JSONObject()
        .put(
            "setup",
            JSONObject()
                .put("model", "models/$sModel")
                .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO")))
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", tSetup.sSystemPrompt))))
                // A sliding window lifts the 15 minute limit of audio sessions by dropping the oldest turns.
                .put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
                .put("sessionResumption", JSONObject().apply { tSetup.sResumeHandle?.let { put("handle", it) } })
                .apply { tools(tSetup)?.let { put("tools", it) } },
        )
        .toString()

    fun audio(baPcm: ByteArray): String = JSONObject()
        .put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject().put("data", fnEncode(baPcm)).put("mimeType", "audio/pcm;rate=$MIC_SAMPLE_RATE_HZ"),
            ),
        )
        .toString()

    fun toolResult(sId: String, sName: String, mpResult: Map<String, Any?>): String = JSONObject()
        .put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(
                    JSONObject().put("id", sId).put("name", sName).put("response", JSONObject(mpResult)),
                ),
            ),
        )
        .toString()

    /** One server message may carry several events, in order: audio parts first, then the end of the turn. */
    fun parse(sMessage: String): List<LiveEvent> {
        val cRoot = try {
            JSONObject(sMessage)
        } catch (eCause: JSONException) {
            return emptyList()
        }
        val lsEvents = mutableListOf<LiveEvent>()
        if (cRoot.has("setupComplete")) lsEvents += LiveEvent.Ready
        cRoot.optJSONObject("serverContent")?.let { cContent ->
            if (cContent.optBoolean("interrupted")) lsEvents += LiveEvent.Interrupted
            val cParts = cContent.optJSONObject("modelTurn")?.optJSONArray("parts") ?: JSONArray()
            for (iPart in 0 until cParts.length()) {
                val sData = cParts.optJSONObject(iPart)?.optJSONObject("inlineData")?.optString("data").orEmpty()
                // A malformed part is dropped: throwing here would kill OkHttp's reader thread.
                val baPcm = try {
                    fnDecode(sData)
                } catch (eCause: IllegalArgumentException) {
                    null
                }
                if (sData.isNotEmpty() && baPcm != null) lsEvents += LiveEvent.Audio(baPcm = baPcm)
            }
            if (cContent.optBoolean("turnComplete")) lsEvents += LiveEvent.TurnComplete
        }
        cRoot.optJSONObject("sessionResumptionUpdate")?.let { cUpdate ->
            val sHandle = cUpdate.optString("newHandle")
            if (cUpdate.optBoolean("resumable") && sHandle.isNotEmpty()) lsEvents += LiveEvent.Resumable(sHandle = sHandle)
        }
        val cCalls = cRoot.optJSONObject("toolCall")?.optJSONArray("functionCalls") ?: JSONArray()
        for (iCall in 0 until cCalls.length()) {
            val cCall = cCalls.optJSONObject(iCall) ?: continue
            lsEvents += LiveEvent.ToolCall(
                sId = cCall.optString("id"),
                sName = cCall.optString("name"),
                mpArgs = cCall.optJSONObject("args")?.toMap().orEmpty(),
            )
        }
        return lsEvents
    }

    private fun tools(tSetup: LiveSetup): JSONArray? {
        val cTools = JSONArray()
        if (tSetup.lsTools.isNotEmpty()) cTools.put(declarations(tSetup))
        if (tSetup.blWebSearch) cTools.put(JSONObject().put("googleSearch", JSONObject()))
        return cTools.takeIf { it.length() > 0 }
    }

    private fun declarations(tSetup: LiveSetup) = JSONObject().put(
        "functionDeclarations",
        JSONArray().apply {
            tSetup.lsTools.forEach { tTool ->
                put(
                    JSONObject()
                        .put("name", tTool.sName)
                        .put("description", tTool.sDescription)
                        .put("parameters", objectSchema(tTool.lsParams)),
                )
            }
        },
    )
}

/** OpenAPI-style schema of one argument, nested as deep as the tool describes it. */
private fun ToolParam.schema(): JSONObject = when (enType) {
    ToolParamType.INTEGER -> JSONObject().put("type", "integer")
    ToolParamType.STRING -> JSONObject().put("type", "string")
    ToolParamType.ARRAY -> JSONObject().put("type", "array").apply { tItems?.let { put("items", it.schema()) } }
    ToolParamType.OBJECT -> objectSchema(lsFields)
}.put("description", sDescription)

private fun objectSchema(lsFields: List<ToolParam>): JSONObject {
    val cProperties = JSONObject().apply { lsFields.forEach { put(it.sName, it.schema()) } }
    val cRequired = JSONArray().apply { lsFields.filter { it.blRequired }.forEach { put(it.sName) } }
    return JSONObject().put("type", "object").put("properties", cProperties).put("required", cRequired)
}

private fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { sKey -> opt(sKey).toPlain() }

private fun JSONArray.toList(): List<Any?> = (0 until length()).map { iIndex -> opt(iIndex).toPlain() }

/** org.json types never leave the gateway: callers see Map, List, String, numbers, Boolean and null. */
private fun Any?.toPlain(): Any? = when (this) {
    JSONObject.NULL, null -> null
    is JSONObject -> toMap()
    is JSONArray -> toList()
    else -> this
}
