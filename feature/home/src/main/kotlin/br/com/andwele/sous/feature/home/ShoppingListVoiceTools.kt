package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.list.ShoppingList
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec

/** The shopping list by voice: "põe leite na lista", "o que falta comprar?", "já comprei o arroz". */
class ShoppingListVoiceTools(private val cList: ShoppingList) : VoiceTools {
    override val lsSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            sName = ADD_TO_LIST,
            sDescription = "Adds items to the shopping list, such as the missing ingredients of a recipe. Items " +
                "already on the list are skipped.",
            lsParams = listOf(
                ToolParam(
                    sName = ARG_ITEMS,
                    enType = ToolParamType.ARRAY,
                    sDescription = "Each item with its amount when the cook said one, such as \"2 litros de leite\".",
                    tItems = ToolParam(sName = "item", enType = ToolParamType.STRING, sDescription = "One item."),
                ),
            ),
        ),
        ToolSpec(sName = READ_LIST, sDescription = "Reads the shopping list.", lsParams = emptyList()),
        ToolSpec(
            sName = REMOVE_FROM_LIST,
            sDescription = "Removes every item that mentions the given word, when it was bought or is not needed.",
            lsParams = listOf(
                ToolParam(sName = ARG_ABOUT, enType = ToolParamType.STRING, sDescription = "Such as \"leite\"."),
            ),
        ),
        ToolSpec(
            sName = CLEAR_LIST,
            sDescription = "Empties the shopping list. Only when the cook clearly asks to empty all of it.",
            lsParams = emptyList(),
        ),
    )

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = when (sName) {
        ADD_TO_LIST -> {
            val lsItems = (mpArgs[ARG_ITEMS] as? List<*>).orEmpty().filterIsInstance<String>()
            if (lsItems.isEmpty()) {
                listRefusal("missing_items")
            } else {
                when (val cOutcome = cList.add(lsItems)) {
                    is Outcome.Success -> mapOf("status" to "added", "count" to cOutcome.cValue)
                    is Outcome.Failure -> listRefusal("list_unavailable")
                }
            }
        }
        READ_LIST -> when (val cOutcome = cList.items()) {
            is Outcome.Success -> mapOf("status" to "ok", "count" to cOutcome.cValue.size, "items" to cOutcome.cValue)
            is Outcome.Failure -> listRefusal("list_unavailable")
        }
        REMOVE_FROM_LIST -> when (val cOutcome = cList.remove((mpArgs[ARG_ABOUT] as? String).orEmpty())) {
            is Outcome.Success -> mapOf("status" to "removed", "count" to cOutcome.cValue)
            is Outcome.Failure -> listRefusal("list_unavailable")
        }
        CLEAR_LIST -> when (cList.clear()) {
            is Outcome.Success -> mapOf("status" to "cleared")
            is Outcome.Failure -> listRefusal("list_unavailable")
        }
        else -> listRefusal("unknown_tool")
    }
}

private fun listRefusal(sReason: String): Map<String, Any?> = mapOf("status" to "error", "reason" to sReason)

private const val ADD_TO_LIST = "add_to_shopping_list"
private const val READ_LIST = "read_shopping_list"
private const val REMOVE_FROM_LIST = "remove_from_shopping_list"
private const val CLEAR_LIST = "clear_shopping_list"
private const val ARG_ITEMS = "items"
private const val ARG_ABOUT = "about"
