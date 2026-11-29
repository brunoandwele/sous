package br.com.andwele.sous

import org.junit.Assert.assertEquals
import org.junit.Test

class BackStackTest {
    @Test
    fun backOnTheHomeScreenKeepsTheHomeScreen() {
        val lsBackStack = mutableListOf<Any>("home")

        lsBackStack.popUnlessRoot()

        assertEquals(listOf<Any>("home"), lsBackStack)
    }

    @Test
    fun backOnAnInnerScreenGoesBackOneScreen() {
        val lsBackStack = mutableListOf<Any>("home", "settings")

        lsBackStack.popUnlessRoot()

        assertEquals(listOf<Any>("home"), lsBackStack)
    }
}
