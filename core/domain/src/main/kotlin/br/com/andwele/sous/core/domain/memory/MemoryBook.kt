package br.com.andwele.sous.core.domain.memory

import br.com.andwele.sous.core.domain.Outcome

/**
 * What Sous knows about the household across conversations: short facts the cook asked it to keep, such as the
 * city, who eats at home, allergies and tastes. Kept on the device only. Facts are personal: never log them.
 */
interface MemoryBook {
    /** Oldest first, so a fact keeps its place in the prompt. */
    suspend fun facts(): Outcome<List<String>>

    /** Keeps [sFact]; the oldest fact goes when the book is full. Saving the same fact again keeps one copy. */
    suspend fun remember(sFact: String): Outcome<Unit>

    /** Drops every fact that contains [sAbout], ignoring case; the count of facts dropped. */
    suspend fun forget(sAbout: String): Outcome<Int>
}
