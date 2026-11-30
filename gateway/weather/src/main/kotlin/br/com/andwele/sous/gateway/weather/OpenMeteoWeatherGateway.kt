package br.com.andwele.sous.gateway.weather

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.weather.WeatherGateway
import br.com.andwele.sous.core.domain.weather.WeatherReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Open-Meteo: free, no key and no account, so nothing secret ships in the APK. It does not keep the place asked.
 * The tablet's CA store predates Let's Encrypt, which signs both hosts, so the client adds that one root.
 */
class OpenMeteoWeatherGateway(
    private val cClient: OkHttpClient = OkHttpClient.Builder()
        .withExtraRoots()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
) : WeatherGateway {
    override suspend fun forecast(sPlace: String): Outcome<WeatherReport?> = withContext(Dispatchers.IO) {
        if (cityOf(sPlace).isEmpty()) return@withContext Outcome.Success(null)
        try {
            val tPlace = OpenMeteoParser.place(get(geocodingUrl(sPlace))) ?: return@withContext Outcome.Success(null)
            Outcome.Success(OpenMeteoParser.report(tPlace.sName, get(forecastUrl(tPlace))))
        } catch (eCause: IOException) {
            Outcome.Failure(FailureReason.UNAVAILABLE)
        } catch (eCause: JSONException) {
            Outcome.Failure(FailureReason.UNKNOWN)
        }
    }

    private fun get(cUrl: HttpUrl): String = cClient.newCall(Request.Builder().url(cUrl).build()).execute().use { cResponse ->
        if (!cResponse.isSuccessful) throw IOException("HTTP ${cResponse.code}")
        cResponse.body.string()
    }
}

/** The search matches names only, so "Recife, PE" is asked as "Recife". */
internal fun geocodingUrl(sPlace: String): HttpUrl = GEOCODING_URL.toHttpUrl().newBuilder()
    .addQueryParameter("name", cityOf(sPlace))
    .addQueryParameter("count", "1")
    .addQueryParameter("language", "pt")
    .build()

private fun cityOf(sPlace: String): String = sPlace.substringBefore(',').trim()

internal fun forecastUrl(tPlace: Place): HttpUrl = FORECAST_URL.toHttpUrl().newBuilder()
    .addQueryParameter("latitude", tPlace.dLatitude.toString())
    .addQueryParameter("longitude", tPlace.dLongitude.toString())
    .addQueryParameter("current", "temperature_2m,apparent_temperature,weather_code")
    .addQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
    .addQueryParameter("timezone", "auto")
    .addQueryParameter("forecast_days", FORECAST_DAYS.toString())
    .build()

private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
private const val FORECAST_DAYS = 3
private const val CALL_TIMEOUT_SECONDS = 10L
