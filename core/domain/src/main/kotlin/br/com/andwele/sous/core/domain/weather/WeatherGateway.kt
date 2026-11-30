package br.com.andwele.sous.core.domain.weather

import br.com.andwele.sous.core.domain.Outcome

/** Conditions right now. Temperatures in degrees Celsius; [sCondition] is a short English phrase. */
data class WeatherNow(val fTemperatureC: Float, val fFeelsLikeC: Float, val sCondition: String)

/** One day of forecast; [sDate] is the local date as yyyy-MM-dd. */
data class WeatherDay(
    val sDate: String,
    val fMinC: Float,
    val fMaxC: Float,
    val iRainChancePercent: Int?,
    val sCondition: String,
)

/** The weather at [sPlace], as the service named it, now and for the next days. */
data class WeatherReport(val sPlace: String, val tNow: WeatherNow, val lsDays: List<WeatherDay>)

/** Weather by place name. Implementations live in `:gateway:weather`. */
interface WeatherGateway {
    /** [sPlace] is what the cook said, such as "Campinas". Success with null when no such place was found. */
    suspend fun forecast(sPlace: String): Outcome<WeatherReport?>
}
