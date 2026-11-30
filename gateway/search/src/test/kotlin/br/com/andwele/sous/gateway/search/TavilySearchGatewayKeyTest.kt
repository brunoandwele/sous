package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TavilySearchGatewayKeyTest {
    private object BrokenKey : SecretGateway {
        override suspend fun read(enName: SecretName): Outcome<String?> = Outcome.Success("bad\nkey")
        override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = Outcome.Success(Unit)
        override suspend fun clear(enName: SecretName): Outcome<Unit> = Outcome.Success(Unit)
    }

    @Test
    fun aKeyThatCannotBeAHeaderIsRefusedInsteadOfThrowing() = runBlocking {
        assertEquals(Outcome.Failure(FailureReason.UNAUTHORIZED), TavilySearchGateway(cSecrets = BrokenKey).search("q"))
    }
}
