package br.com.andwele.sous.konsist

import com.lemonappdev.konsist.api.Konsist
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Guards the rules against a silent empty scope: if Konsist stops seeing the app, every rule would pass. */
class SmokeTest {
    @Test
    fun `scope reads the app sources`() {
        val names = Konsist.scopeFromProduction().files.map { it.name }
        assertTrue("MainActivity" in names, "Konsist no longer sees app/src/main (found: $names)")
    }
}
