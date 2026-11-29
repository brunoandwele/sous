package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TavilySearchGatewayCancelTest {

    private object OneKey : SecretGateway {
        override suspend fun read(enName: SecretName): Outcome<String?> = Outcome.Success("tvly-" + "x".repeat(20))
        override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = Outcome.Success(Unit)
        override suspend fun clear(enName: SecretName): Outcome<Unit> = Outcome.Success(Unit)
    }

    /** A tap on the orb cancels the session; a search still waiting on the network must not hold it open. */
    @Test
    fun cancellingTheCallerStopsWaitingForTheNetwork() = runBlocking {
        val cEntered = CountDownLatch(1)
        val cRelease = CountDownLatch(1)
        val cClient = OkHttpClient.Builder()
            .addInterceptor { cChain ->
                cEntered.countDown()
                cRelease.await(30, TimeUnit.SECONDS)
                cChain.proceed(cChain.request())
            }
            .build()
        try {
            val cJob = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                TavilySearchGateway(cSecrets = OneKey, cClient = cClient).search("q")
            }
            assertTrue(cEntered.await(5, TimeUnit.SECONDS))

            withTimeout(2_000) { cJob.cancelAndJoin() }
        } finally {
            cRelease.countDown()
        }
    }
}
