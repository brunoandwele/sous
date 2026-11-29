package br.com.andwele.sous.feature.settings

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStateTest {

    /** Built at runtime so no key-shaped literal sits in the source for the secret scanners. */
    private val sFakeKey = "AIza" + "Sy0123456789abcdefghijklmnopqr-_XYZ"

    private class FakeSecrets(var sStored: String? = null, var blFails: Boolean = false) : SecretGateway {
        override suspend fun read(enName: SecretName): Outcome<String?> =
            if (blFails) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(sStored)

        override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> {
            if (blFails) return Outcome.Failure(FailureReason.UNAVAILABLE)
            sStored = sValue
            return Outcome.Success(Unit)
        }

        override suspend fun clear(enName: SecretName): Outcome<Unit> {
            sStored = null
            return Outcome.Success(Unit)
        }
    }

    private fun TestScope.settingsState(cSecrets: SecretGateway) =
        SettingsState(cScope = TestScope(UnconfinedTestDispatcher(testScheduler)), cSecrets = cSecrets)

    @Test
    fun showsOnlyTheLastFourCharactersOfAStoredKey() = runTest {
        val cState = settingsState(FakeSecrets(sStored = sFakeKey))
        cState.load()
        assertEquals(KeyStatus.Saved(sTail = "_XYZ"), cState.flKeyStatus.value)
    }

    @Test
    fun savesATrimmedKeyAndClearsIt() = runTest {
        val cSecrets = FakeSecrets()
        val cState = settingsState(cSecrets)

        cState.save("  $sFakeKey\n")
        assertEquals(sFakeKey, cSecrets.sStored)
        assertEquals(KeyStatus.Saved(sTail = "_XYZ"), cState.flKeyStatus.value)

        cState.clear()
        assertNull(cSecrets.sStored)
        assertEquals(KeyStatus.Missing, cState.flKeyStatus.value)
    }

    @Test
    fun aTypoNeverOverwritesTheStoredKey() = runTest {
        val cSecrets = FakeSecrets(sStored = sFakeKey)
        val cState = settingsState(cSecrets)

        cState.save(sFakeKey.dropLast(1))
        assertEquals(KeyStatus.Invalid, cState.flKeyStatus.value)
        assertEquals(sFakeKey, cSecrets.sStored)
    }

    @Test
    fun aKeystoreFailureIsShownNotThrown() = runTest {
        val cState = settingsState(FakeSecrets(blFails = true))
        cState.load()
        assertEquals(KeyStatus.Unavailable, cState.flKeyStatus.value)
        cState.save(sFakeKey)
        assertEquals(KeyStatus.Unavailable, cState.flKeyStatus.value)
    }

    @Test
    fun onlyGoogleKeyShapesArePlausible() {
        assertTrue(isPlausibleGeminiKey(sFakeKey))
        assertFalse(isPlausibleGeminiKey("BIza" + sFakeKey.drop(4)))
        assertFalse(isPlausibleGeminiKey(sFakeKey.dropLast(1) + "é"))
        assertFalse(isPlausibleGeminiKey(sFakeKey + "x"))
        assertFalse(isPlausibleGeminiKey(""))
    }

    /** AI Studio has created only auth keys ("AQ." prefix, length undocumented) since May 2026. */
    @Test
    fun authKeysFromAiStudioArePlausible() {
        val sAuthKey = "AQ." + "Ab8cd0123456789-_efghijklmnopqrstuvwxyzABCDEFGHIJKLM"
        assertTrue(isPlausibleGeminiKey(sAuthKey))
        assertFalse(isPlausibleGeminiKey("AQ."))
        assertFalse(isPlausibleGeminiKey("AQ.short"))
        assertFalse(isPlausibleGeminiKey(sAuthKey + " sentence"))
        assertFalse(isPlausibleGeminiKey("AQ" + sAuthKey.drop(3)))
    }
}
