package br.com.andwele.sous.gateway.search

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Needs the network. A made-up key makes Tavily answer 401, which only arrives if the TLS handshake with
 * api.tavily.com worked on the tablet's Android 6 CA store; a TLS failure would read as UNAVAILABLE.
 */
@RunWith(AndroidJUnit4::class)
class TavilySearchGatewayTest {

    private class FixedSecrets(private val sValue: String?) : SecretGateway {
        override suspend fun read(enName: SecretName): Outcome<String?> = Outcome.Success(sValue)
        override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = Outcome.Success(Unit)
        override suspend fun clear(enName: SecretName): Outcome<Unit> = Outcome.Success(Unit)
    }

    @Test
    fun aMadeUpKeyIsRefusedOverTls() = runTest {
        val cGateway = TavilySearchGateway(cSecrets = FixedSecrets("tvly-" + "not-a-real-key-0000000000"))

        assertEquals(Outcome.Failure(FailureReason.UNAUTHORIZED), cGateway.search("teste"))
    }

    @Test
    fun withoutAKeyNothingIsSent() = runTest {
        assertEquals(Outcome.Failure(FailureReason.UNAUTHORIZED), TavilySearchGateway(FixedSecrets(null)).search("teste"))
    }
}
