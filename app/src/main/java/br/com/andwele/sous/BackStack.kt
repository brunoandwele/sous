package br.com.andwele.sous

/**
 * Back never empties the stack: Sous is the tablet's home screen, so there is nothing behind the first screen and
 * an empty Navigation 3 back stack would crash.
 */
internal fun MutableList<Any>.popUnlessRoot() {
    if (size > 1) removeAt(lastIndex)
}
