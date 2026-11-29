package br.com.andwele.sous.core.domain.list

import br.com.andwele.sous.core.domain.Outcome

/** The household shopping list, kept on the device. Items are free text, as the cook says them. */
interface ShoppingList {
    /** In the order they were added. */
    suspend fun items(): Outcome<List<String>>

    /** Adds the items not already on the list (ignoring case); the count actually added. */
    suspend fun add(lsItems: List<String>): Outcome<Int>

    /** Drops every item that contains [sAbout], ignoring case; the count dropped. */
    suspend fun remove(sAbout: String): Outcome<Int>

    suspend fun clear(): Outcome<Unit>
}
