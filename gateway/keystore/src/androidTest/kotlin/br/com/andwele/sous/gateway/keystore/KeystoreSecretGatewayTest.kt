package br.com.andwele.sous.gateway.keystore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyStore

/** Runs on the tablet: the Android keystore does not exist on the JVM. */
@RunWith(AndroidJUnit4::class)
class KeystoreSecretGatewayTest {
    private val cDir = File(InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir, "secrets-test")
    private val cGateway = KeystoreSecretGateway(cDir = cDir)
    private val cBlob = File(cDir, "gemini_api_key.bin")
    private val sFakeValue = "not-a-real-key-0123456789"

    @Before
    @After
    fun eraseEverything() = runTest {
        SecretName.entries.forEach { cGateway.clear(it) }
        cDir.deleteRecursively()
    }

    @Test
    fun nothingStoredReadsAsNull() = runTest {
        assertEquals(Outcome.Success(null), cGateway.read(SecretName.GEMINI_API_KEY))
    }

    @Test
    fun aWrittenValueReadsBackAndIsNotOnDiskInClear() = runTest {
        assertEquals(Outcome.Success(Unit), cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue))

        assertEquals(Outcome.Success(sFakeValue), cGateway.read(SecretName.GEMINI_API_KEY))
        assertFalse(String(cBlob.readBytes(), Charsets.ISO_8859_1).contains(sFakeValue))
    }

    @Test
    fun eachSecretKeepsItsOwnValue() = runTest {
        cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue)
        cGateway.write(SecretName.TAVILY_API_KEY, "second-value")
        cGateway.clear(SecretName.TAVILY_API_KEY)

        assertEquals(Outcome.Success(sFakeValue), cGateway.read(SecretName.GEMINI_API_KEY))
        assertEquals(Outcome.Success(null), cGateway.read(SecretName.TAVILY_API_KEY))
    }

    @Test
    fun writingAgainReplacesTheValue() = runTest {
        cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue)
        cGateway.write(SecretName.GEMINI_API_KEY, "second-value")

        assertEquals(Outcome.Success("second-value"), cGateway.read(SecretName.GEMINI_API_KEY))
    }

    @Test
    fun clearErasesTheValueAndTheKey() = runTest {
        cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue)

        assertEquals(Outcome.Success(Unit), cGateway.clear(SecretName.GEMINI_API_KEY))

        assertEquals(Outcome.Success(null), cGateway.read(SecretName.GEMINI_API_KEY))
        assertFalse(keyStore().containsAlias("sous.secret.gemini_api_key"))
    }

    @Test
    fun aDamagedFileReadsAsNullAndIsErased() = runTest {
        cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue)
        val baBlob = cBlob.readBytes()
        baBlob[baBlob.size - 1] = (baBlob.last().toInt() xor 0x01).toByte()
        cBlob.writeBytes(baBlob)

        assertEquals(Outcome.Success(null), cGateway.read(SecretName.GEMINI_API_KEY))
        assertFalse(cBlob.exists())
    }

    @Test
    fun aLostKeyReadsAsNullAndErasesTheFile() = runTest {
        cGateway.write(SecretName.GEMINI_API_KEY, sFakeValue)
        keyStore().deleteEntry("sous.secret.gemini_api_key")

        assertEquals(Outcome.Success(null), cGateway.read(SecretName.GEMINI_API_KEY))
        assertFalse(cBlob.exists())
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
}
