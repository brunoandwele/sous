package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.memory.MemoryBook
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec

/**
 * Lets the model keep and drop household facts. What it keeps reaches the next conversation through
 * [rememberedContext], so the cook says the city or an allergy once.
 */
class MemoryVoiceTools(private val cMemory: MemoryBook) : VoiceTools {
    override val lsSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            sName = REMEMBER_FACT,
            sDescription = "Keeps a lasting fact about the household for future conversations: the city, who eats " +
                "at home, allergies, diets, tastes, the cook's name. One short sentence in Portuguese per fact.",
            lsParams = listOf(
                ToolParam(
                    sName = ARG_FACT,
                    enType = ToolParamType.STRING,
                    sDescription = "Such as \"A Ana é alérgica a camarão\".",
                ),
            ),
        ),
        ToolSpec(
            sName = FORGET_FACT,
            sDescription = "Forgets every kept fact that mentions the given word, when the cook asks to forget it " +
                "or it is no longer true.",
            lsParams = listOf(
                ToolParam(sName = ARG_ABOUT, enType = ToolParamType.STRING, sDescription = "Such as \"camarão\"."),
            ),
        ),
    )

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = when (sName) {
        REMEMBER_FACT -> when (cMemory.remember((mpArgs[ARG_FACT] as? String).orEmpty())) {
            is Outcome.Success -> mapOf("status" to "remembered")
            is Outcome.Failure -> memoryRefusal("memory_unavailable")
        }
        FORGET_FACT -> when (val cOutcome = cMemory.forget((mpArgs[ARG_ABOUT] as? String).orEmpty())) {
            is Outcome.Success -> mapOf("status" to "forgotten", "count" to cOutcome.cValue)
            is Outcome.Failure -> memoryRefusal("memory_unavailable")
        }
        else -> memoryRefusal("unknown_tool")
    }
}

/**
 * The facts as a prompt paragraph, or an empty string when there are none or the book cannot be read: a
 * conversation without memory is better than none.
 */
suspend fun rememberedContext(cMemory: MemoryBook): String {
    val lsFacts = (cMemory.facts() as? Outcome.Success)?.cValue.orEmpty()
    if (lsFacts.isEmpty()) return ""
    return "\nWhat you know about this household from earlier conversations, kept with remember_fact: " +
        lsFacts.joinToString(separator = " ") { if (it.endsWith('.')) it else "$it." }
}

private fun memoryRefusal(sReason: String): Map<String, Any?> = mapOf("status" to "error", "reason" to sReason)

private const val REMEMBER_FACT = "remember_fact"
private const val FORGET_FACT = "forget_fact"
private const val ARG_FACT = "fact"
private const val ARG_ABOUT = "about"
