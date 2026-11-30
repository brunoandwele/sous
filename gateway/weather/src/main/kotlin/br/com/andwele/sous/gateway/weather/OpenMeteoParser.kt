package br.com.andwele.sous.gateway.weather

import br.com.andwele.sous.core.domain.weather.WeatherDay
import br.com.andwele.sous.core.domain.weather.WeatherNow
import br.com.andwele.sous.core.domain.weather.WeatherReport
import org.json.JSONObject

/** The first match of the geocoding search, named as the cook would say it. */
internal data class Place(val sName: String, val dLatitude: Double, val dLongitude: Double)

/** Reads the JSON of the two Open-Meteo endpoints. Pure, so it runs in unit tests. Throws JSONException on a bad body. */
internal object OpenMeteoParser {
    fun place(sJson: String): Place? {
        val cFirst = JSONObject(sJson).optJSONArray("results")?.optJSONObject(0) ?: return null
        val sName = listOf(cFirst.getString("name"), cFirst.text("admin1"), cFirst.text("country"))
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
        return Place(sName = sName, dLatitude = cFirst.getDouble("latitude"), dLongitude = cFirst.getDouble("longitude"))
    }

    fun report(sPlace: String, sJson: String): WeatherReport {
        val cRoot = JSONObject(sJson)
        val cCurrent = cRoot.getJSONObject("current")
        val cDaily = cRoot.getJSONObject("daily")
        val cDates = cDaily.getJSONArray("time")
        val cRain = cDaily.optJSONArray("precipitation_probability_max")
        return WeatherReport(
            sPlace = sPlace,
            tNow = WeatherNow(
                fTemperatureC = cCurrent.getDouble("temperature_2m").toFloat(),
                fFeelsLikeC = cCurrent.getDouble("apparent_temperature").toFloat(),
                sCondition = condition(cCurrent.getInt("weather_code")),
            ),
            lsDays = (0 until cDates.length()).map { iDay ->
                WeatherDay(
                    sDate = cDates.getString(iDay),
                    fMinC = cDaily.getJSONArray("temperature_2m_min").getDouble(iDay).toFloat(),
                    fMaxC = cDaily.getJSONArray("temperature_2m_max").getDouble(iDay).toFloat(),
                    iRainChancePercent = cRain?.takeUnless { it.isNull(iDay) }?.getInt(iDay),
                    sCondition = condition(cDaily.getJSONArray("weather_code").getInt(iDay)),
                )
            },
        )
    }

    /** WMO weather interpretation codes, as listed in the Open-Meteo forecast docs. */
    fun condition(iCode: Int): String = when (iCode) {
        0 -> "clear sky"
        1 -> "mainly clear"
        2 -> "partly cloudy"
        3 -> "overcast"
        45, 48 -> "fog"
        51, 53, 55 -> "drizzle"
        56, 57 -> "freezing drizzle"
        61 -> "light rain"
        63 -> "rain"
        65 -> "heavy rain"
        66, 67 -> "freezing rain"
        71, 73, 75, 77 -> "snow"
        80, 81 -> "rain showers"
        82 -> "violent rain showers"
        85, 86 -> "snow showers"
        95 -> "thunderstorm"
        96, 99 -> "thunderstorm with hail"
        else -> "unknown"
    }
}

/** On Android, optString turns a JSON null into the word "null". */
private fun JSONObject.text(sKey: String): String = if (isNull(sKey)) "" else optString(sKey)
