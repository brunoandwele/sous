package br.com.andwele.sous.gateway.weather

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Needs the network. On Android 6 it passes only because the client trusts ISRG Root X1. */
@RunWith(AndroidJUnit4::class)
class OpenMeteoWeatherGatewayTest {

    @Test
    fun aForecastArrivesOverTls() = runTest {
        val cOutcome = OpenMeteoWeatherGateway().forecast("Campinas")

        assertTrue(cOutcome.toString(), cOutcome is Outcome.Success)
        val tReport = (cOutcome as Outcome.Success).cValue!!
        assertTrue(tReport.sPlace, tReport.sPlace.startsWith("Campinas"))
        assertEquals(3, tReport.lsDays.size)
    }
}
