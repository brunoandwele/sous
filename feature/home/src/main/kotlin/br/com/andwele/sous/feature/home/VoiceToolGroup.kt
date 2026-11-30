package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.voice.ToolSpec

/** Several tool sets as one: each call goes to the set that declared its name. Names must not repeat. */
class VoiceToolGroup(private val lsGroups: List<VoiceTools>) : VoiceTools {
    private val mpOwners: Map<String, VoiceTools> = lsGroups
        .flatMap { cTools -> cTools.lsSpecs.map { tSpec -> tSpec.sName to cTools } }
        .toMap()

    init {
        require(mpOwners.size == lsGroups.sumOf { it.lsSpecs.size }) { "duplicate tool name" }
    }

    override val lsSpecs: List<ToolSpec> = lsGroups.flatMap { it.lsSpecs }

    override val blSearchesTheWeb: Boolean = lsGroups.any { it.blSearchesTheWeb }

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> =
        mpOwners[sName]?.call(sName, mpArgs) ?: NoVoiceTools.call(sName, mpArgs)
}
