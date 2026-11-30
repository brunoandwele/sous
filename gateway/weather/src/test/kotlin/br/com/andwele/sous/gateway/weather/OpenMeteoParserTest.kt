package br.com.andwele.sous.gateway.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenMeteoParserTest {

    @Test
    fun theFirstMatchIsNamedWithStateAndCountry() {
        val tPlace = OpenMeteoParser.place(GEOCODING_CAMPINAS)!!

        assertEquals("Campinas, São Paulo, Brasil", tPlace.sName)
        assertEquals(-22.90556, tPlace.dLatitude, 1e-6)
        assertEquals(-47.06083, tPlace.dLongitude, 1e-6)
    }

    @Test
    fun noMatchIsNull() {
        assertNull(OpenMeteoParser.place("""{"generationtime_ms":0.07}"""))
    }

    @Test
    fun aPartTheServiceLeftNullIsNotSpoken() {
        val sJson = GEOCODING_CAMPINAS.replace("\"admin1\":\"São Paulo\"", "\"admin1\":null")

        assertEquals("Campinas, Brasil", OpenMeteoParser.place(sJson)?.sName)
    }

    @Test
    fun theReportHasNowAndEachDay() {
        val tReport = OpenMeteoParser.report(sPlace = "Campinas", sJson = FORECAST_CAMPINAS)

        assertEquals("Campinas", tReport.sPlace)
        assertEquals(22.4f, tReport.tNow.fTemperatureC)
        assertEquals(25.8f, tReport.tNow.fFeelsLikeC)
        assertEquals("rain showers", tReport.tNow.sCondition)
        assertEquals(listOf("2026-11-29", "2026-11-30", "2026-12-01"), tReport.lsDays.map { it.sDate })
        val tTomorrow = tReport.lsDays[1]
        assertEquals(19.3f, tTomorrow.fMinC)
        assertEquals(28.2f, tTomorrow.fMaxC)
        assertEquals(100, tTomorrow.iRainChancePercent)
        assertEquals("thunderstorm", tTomorrow.sCondition)
    }

    @Test
    fun aMissingRainChanceIsNull() {
        val sJson = FORECAST_CAMPINAS.replace("[98,100,95]", "[null,100,95]")

        assertNull(OpenMeteoParser.report(sPlace = "Campinas", sJson = sJson).lsDays[0].iRainChancePercent)
    }

    @Test
    fun theSearchAsksForTheCityOnly() {
        val cUrl = geocodingUrl("Recife, PE")

        assertEquals("geocoding-api.open-meteo.com", cUrl.host)
        assertEquals("Recife", cUrl.queryParameter("name"))
        assertEquals("1", cUrl.queryParameter("count"))
    }

    @Test
    fun theForecastAsksForThePlaceCoordinates() {
        val cUrl = forecastUrl(Place(sName = "Campinas", dLatitude = -22.9, dLongitude = -47.06))

        assertEquals("api.open-meteo.com", cUrl.host)
        assertEquals("-22.9", cUrl.queryParameter("latitude"))
        assertEquals("-47.06", cUrl.queryParameter("longitude"))
        assertEquals("auto", cUrl.queryParameter("timezone"))
    }
}

private const val GEOCODING_CAMPINAS = """{"results":[{"id":3467865,"name":"Campinas","latitude":-22.90556,
"longitude":-47.06083,"elevation":686.0,"country_code":"BR","timezone":"America/Sao_Paulo","country":"Brasil",
"admin1":"São Paulo","admin2":"Campinas e Região"}],"generationtime_ms":0.06759167}"""

private const val FORECAST_CAMPINAS = """{"latitude":-22.88225,"longitude":-47.01773,"timezone":"America/Sao_Paulo",
"current":{"time":"2026-11-29T15:45","interval":900,"temperature_2m":22.4,"apparent_temperature":25.8,"weather_code":80},
"daily":{"time":["2026-11-29","2026-11-30","2026-12-01"],"weather_code":[80,95,96],
"temperature_2m_max":[27.6,28.2,27.2],"temperature_2m_min":[18.6,19.3,20.2],
"precipitation_probability_max":[98,100,95]}}"""
