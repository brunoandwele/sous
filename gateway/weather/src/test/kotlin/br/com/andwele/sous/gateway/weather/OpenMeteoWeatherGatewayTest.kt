package br.com.andwele.sous.gateway.weather

import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class OpenMeteoWeatherGatewayTest {
    @Test
    fun aPlaceWithoutACityIsNotFoundWithoutAskingTheNetwork() = runBlocking {
        val cOffline = OkHttpClient.Builder().addInterceptor { throw IOException("no network here") }.build()
        val cWeather = OpenMeteoWeatherGateway(cOffline)

        assertEquals(Outcome.Success(null), cWeather.forecast(""))
        assertEquals(Outcome.Success(null), cWeather.forecast("  , SP"))
    }
}
