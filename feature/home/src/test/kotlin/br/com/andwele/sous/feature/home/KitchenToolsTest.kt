package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.music.MusicGateway
import br.com.andwele.sous.core.domain.music.MusicHold
import br.com.andwele.sous.core.domain.search.SearchGateway
import br.com.andwele.sous.core.domain.search.SearchResult
import br.com.andwele.sous.core.domain.search.SearchSource
import br.com.andwele.sous.core.domain.timer.MAX_TIMERS
import br.com.andwele.sous.core.domain.weather.WeatherDay
import br.com.andwele.sous.core.domain.weather.WeatherGateway
import br.com.andwele.sous.core.domain.weather.WeatherNow
import br.com.andwele.sous.core.domain.weather.WeatherReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KitchenToolsTest {

    private fun TestScope.tools(
        cWeather: WeatherGateway? = null,
        cSearch: SearchGateway? = null,
        cMusic: MusicGateway? = null,
    ): Pair<KitchenTools, TimersState> {
        val cTimers = TimersState(cScope = backgroundScope, fnNowMs = { testScheduler.currentTime })
        val cTools = KitchenTools(
            cTimers = cTimers,
            cMainDispatcher = StandardTestDispatcher(testScheduler),
            cWeather = cWeather,
            cSearch = cSearch,
            cMusic = cMusic,
        )
        return cTools to cTimers
    }

    private class FakeWeather(private val cOutcome: Outcome<WeatherReport?>) : WeatherGateway {
        val lsAsked = mutableListOf<String>()

        override suspend fun forecast(sPlace: String): Outcome<WeatherReport?> {
            lsAsked += sPlace
            return cOutcome
        }
    }

    private class FakeSearch(private val cOutcome: Outcome<SearchResult>) : SearchGateway {
        val lsAsked = mutableListOf<String>()

        override suspend fun search(sQuestion: String): Outcome<SearchResult> {
            lsAsked += sQuestion
            return cOutcome
        }
    }

    private class FakeMusic(private val cPlayed: Outcome<String?>) : MusicGateway {
        val lsAsked = mutableListOf<String>()
        var iStops = 0

        override suspend fun play(sQuery: String): Outcome<String?> {
            lsAsked += sQuery
            return cPlayed
        }

        override fun stop(): Outcome<Unit> {
            iStops++
            return Outcome.Success(Unit)
        }

        override fun hold(enHold: MusicHold): Outcome<Unit> = Outcome.Success(Unit)
    }

    @Test
    fun everyDeclaredToolIsHandled() = runTest {
        val (cTools, _) = tools(
            cWeather = FakeWeather(Outcome.Success(null)),
            cSearch = FakeSearch(Outcome.Success(SearchResult(sAnswer = null, lsSources = emptyList()))),
            cMusic = FakeMusic(Outcome.Success(null)),
        )

        cTools.lsSpecs.forEach { tSpec ->
            val mpArgs = mapOf("minutes" to 1, "timer_id" to 1, "place" to "X", "question" to "Q", "query" to "mpb")
            val mpResult = cTools.call(sName = tSpec.sName, mpArgs = mpArgs)
            assertTrue(tSpec.sName, mpResult["reason"] != "unknown_tool")
        }
    }

    @Test
    fun startsATimerFromMinutesAndSeconds() = runTest {
        val (cTools, cTimers) = tools()

        val mpResult = cTools.call(sName = "start_timer", mpArgs = mapOf("minutes" to 2, "seconds" to 30, "label" to "arroz"))

        assertEquals("started", mpResult["status"])
        assertEquals(150L, mpResult["duration_seconds"])
        val tInfo = cTimers.list().single()
        assertEquals("arroz", tInfo.sLabel)
        assertEquals(150L, tInfo.lRemainingSeconds)
    }

    @Test
    fun acceptsNumbersInAnyShapeTheModelSends() = runTest {
        val (cTools, _) = tools()

        // org.json hands over Integer, Long or Double, and models sometimes quote numbers.
        assertEquals(90L, cTools.call("start_timer", mapOf("minutes" to 1.5))["duration_seconds"])
        assertEquals(3_600L, cTools.call("start_timer", mapOf("hours" to 1L))["duration_seconds"])
        assertEquals(45L, cTools.call("start_timer", mapOf("seconds" to "45"))["duration_seconds"])
    }

    @Test
    fun aDurationThatIsNotAUsableNumberIsRefused() = runTest {
        val (cTools, cTimers) = tools()

        // "NaN" and "Infinity" parse as Double; the last two overflow a Long once turned into milliseconds.
        val lsArgs = listOf(
            mapOf("minutes" to "NaN"),
            mapOf("minutes" to Double.NaN),
            mapOf("hours" to "Infinity", "seconds" to "-Infinity"),
            mapOf("hours" to "Infinity"),
            mapOf("seconds" to 1e300),
            mapOf("seconds" to 18_446_744_073_709_700.0),
        )
        lsArgs.forEach { mpArgs ->
            assertEquals("$mpArgs", "invalid_duration", cTools.call("start_timer", mpArgs)["reason"])
        }
        assertTrue(cTimers.list().isEmpty())
    }

    @Test
    fun listingTimersSaysItWorked() = runTest {
        val (cTools, _) = tools()

        assertEquals("ok", cTools.call("list_timers", emptyMap())["status"])
    }

    @Test
    fun anIdBeyondIntDoesNotCancelAnotherTimer() = runTest {
        val (cTools, cTimers) = tools()
        val iId = cTools.call("start_timer", mapOf("minutes" to 1))["timer_id"] as Int

        assertEquals("not_found", cTools.call("cancel_timer", mapOf("timer_id" to iId + 4_294_967_296L))["reason"])
        assertEquals(1, cTimers.list().size)
    }

    @Test
    fun refusesATimerWithoutADuration() = runTest {
        val (cTools, cTimers) = tools()

        val mpResult = cTools.call(sName = "start_timer", mpArgs = mapOf("label" to "ovo"))

        assertEquals("error", mpResult["status"])
        assertEquals("invalid_duration", mpResult["reason"])
        assertTrue(cTimers.list().isEmpty())
    }

    @Test
    fun saysWhenTheBoardIsFull() = runTest {
        val (cTools, _) = tools()
        repeat(MAX_TIMERS) { cTools.call("start_timer", mapOf("minutes" to 5)) }

        val mpResult = cTools.call("start_timer", mapOf("minutes" to 5))

        assertEquals("board_full", mpResult["reason"])
        assertEquals(MAX_TIMERS, mpResult["max_timers"])
    }

    @Test
    fun listsAndCancelsByTheIdItReported() = runTest {
        val (cTools, cTimers) = tools()
        val iId = cTools.call("start_timer", mapOf("minutes" to 10, "label" to "feijão"))["timer_id"] as Int
        advanceTimeBy(60_000)

        val lsTimers = cTools.call("list_timers", emptyMap())["timers"] as List<*>
        val mpTimer = lsTimers.single() as Map<*, *>
        assertEquals(iId, mpTimer["timer_id"])
        assertEquals("feijão", mpTimer["label"])
        assertEquals(540L, mpTimer["remaining_seconds"])
        assertEquals(false, mpTimer["done"])

        assertEquals("cancelled", cTools.call("cancel_timer", mapOf("timer_id" to iId.toDouble()))["status"])
        assertTrue(cTimers.list().isEmpty())
        assertEquals("not_found", cTools.call("cancel_timer", mapOf("timer_id" to iId))["reason"])
    }

    @Test
    fun clearsOnlyTheTimersThatRang() = runTest {
        val (cTools, cTimers) = tools()
        cTools.call("start_timer", mapOf("minutes" to 1))
        cTools.call("start_timer", mapOf("minutes" to 5))
        advanceTimeBy(61_000)

        val mpResult = cTools.call("clear_finished_timers", emptyMap())

        assertEquals(1, mpResult["cleared"])
        assertEquals(1, cTimers.list().size)
    }

    @Test
    fun anUnknownToolIsAnErrorTheModelCanRead() = runTest {
        val (cTools, _) = tools()

        val mpResult = cTools.call("play_music", emptyMap())

        assertEquals("error", mpResult["status"])
        assertEquals("unknown_tool", mpResult["reason"])
    }

    @Test
    fun theWeatherToolExistsOnlyWithAGateway() = runTest {
        assertFalse(tools().first.lsSpecs.any { it.sName == "get_weather" })
        assertEquals("unknown_tool", tools().first.call("get_weather", mapOf("place" to "Campinas"))["reason"])
        assertTrue(tools(cWeather = FakeWeather(Outcome.Success(null))).first.lsSpecs.any { it.sName == "get_weather" })
    }

    @Test
    fun theWeatherComesBackForTheModelToSay() = runTest {
        val tReport = WeatherReport(
            sPlace = "Campinas, São Paulo, Brasil",
            tNow = WeatherNow(fTemperatureC = 22.4f, fFeelsLikeC = 25.8f, sCondition = "rain showers"),
            lsDays = listOf(
                WeatherDay(sDate = "2026-11-30", fMinC = 19.3f, fMaxC = 28.2f, iRainChancePercent = 100, sCondition = "thunderstorm"),
            ),
        )
        val cWeather = FakeWeather(Outcome.Success(tReport))
        val (cTools, _) = tools(cWeather = cWeather)

        val mpResult = cTools.call("get_weather", mapOf("place" to " Campinas "))

        assertEquals(listOf("Campinas"), cWeather.lsAsked)
        assertEquals("ok", mpResult["status"])
        assertEquals("Campinas, São Paulo, Brasil", mpResult["place"])
        assertEquals(22.4f, (mpResult["now"] as Map<*, *>)["temperature_c"])
        val mpDay = (mpResult["days"] as List<*>).single() as Map<*, *>
        assertEquals("2026-11-30", mpDay["date"])
        assertEquals(100, mpDay["rain_chance_percent"])
        assertEquals("thunderstorm", mpDay["condition"])
    }

    @Test
    fun weatherRefusalsSayWhy() = runTest {
        val cNotFound = tools(cWeather = FakeWeather(Outcome.Success(null))).first
        val cOffline = tools(cWeather = FakeWeather(Outcome.Failure(FailureReason.UNAVAILABLE))).first

        assertEquals("place_not_found", cNotFound.call("get_weather", mapOf("place" to "Xyzzy"))["reason"])
        assertEquals("place_missing", cNotFound.call("get_weather", mapOf("place" to "  "))["reason"])
        assertEquals("weather_unavailable", cOffline.call("get_weather", mapOf("place" to "Campinas"))["reason"])
    }

    @Test
    fun theSearchToolExistsOnlyWithAGatewayAndThenReplacesTheBuiltInSearch() = runTest {
        val cWithout = tools().first
        val cWith = tools(cSearch = FakeSearch(Outcome.Failure(FailureReason.UNKNOWN))).first

        assertFalse(cWithout.lsSpecs.any { it.sName == "web_search" })
        assertFalse(cWithout.blSearchesTheWeb)
        assertTrue(cWith.lsSpecs.any { it.sName == "web_search" })
        assertTrue(cWith.blSearchesTheWeb)
    }

    @Test
    fun aSearchAnswersWithoutLinks() = runTest {
        val cSearch = FakeSearch(
            Outcome.Success(
                SearchResult(
                    sAnswer = "O tomate está em torno de 8 reais o quilo.",
                    lsSources = listOf(SearchSource(sTitle = "Ceagesp", sUrl = "https://x.example", sSnippet = "Tomate R$ 8")),
                ),
            ),
        )
        val (cTools, _) = tools(cSearch = cSearch)

        val mpResult = cTools.call("web_search", mapOf("question" to " preço do tomate em Campinas "))

        assertEquals(listOf("preço do tomate em Campinas"), cSearch.lsAsked)
        assertEquals("ok", mpResult["status"])
        assertEquals("O tomate está em torno de 8 reais o quilo.", mpResult["answer"])
        assertEquals(listOf(mapOf("title" to "Ceagesp", "snippet" to "Tomate R$ 8")), mpResult["sources"])
    }

    @Test
    fun searchRefusalsSayWhy() = runTest {
        val cNoKey = tools(cSearch = FakeSearch(Outcome.Failure(FailureReason.UNAUTHORIZED))).first
        val cOffline = tools(cSearch = FakeSearch(Outcome.Failure(FailureReason.UNAVAILABLE))).first

        assertEquals("search_key_missing_or_refused", cNoKey.call("web_search", mapOf("question" to "q"))["reason"])
        assertEquals("question_missing", cNoKey.call("web_search", mapOf("question" to " "))["reason"])
        assertEquals("search_unavailable", cOffline.call("web_search", mapOf("question" to "q"))["reason"])
    }

    @Test
    fun theMusicToolsExistOnlyWithAGateway() = runTest {
        assertFalse(tools().first.lsSpecs.any { it.sName == "play_music" || it.sName == "stop_music" })
        val lsNames = tools(cMusic = FakeMusic(Outcome.Success(null))).first.lsSpecs.map { it.sName }
        assertTrue(lsNames.containsAll(listOf("play_music", "stop_music")))
    }

    @Test
    fun playsTheStationTheGatewayFoundAndStopsIt() = runTest {
        val cMusic = FakeMusic(Outcome.Success("Rádio MPB FM"))
        val (cTools, _) = tools(cMusic = cMusic)

        val mpPlayed = cTools.call("play_music", mapOf("query" to " mpb "))
        val mpStopped = cTools.call("stop_music", emptyMap())

        assertEquals(listOf("mpb"), cMusic.lsAsked)
        assertEquals(mapOf("status" to "playing", "station" to "Rádio MPB FM"), mpPlayed)
        assertEquals("stopped", mpStopped["status"])
        assertEquals(1, cMusic.iStops)
    }

    @Test
    fun musicRefusalsSayWhy() = runTest {
        val cNothing = tools(cMusic = FakeMusic(Outcome.Success(null))).first
        val cOffline = tools(cMusic = FakeMusic(Outcome.Failure(FailureReason.UNAVAILABLE))).first

        assertEquals("no_station_found", cNothing.call("play_music", mapOf("query" to "xyzzy"))["reason"])
        assertEquals("query_missing", cNothing.call("play_music", mapOf("query" to " "))["reason"])
        assertEquals("radio_unavailable", cOffline.call("play_music", mapOf("query" to "jazz"))["reason"])
    }
}
