package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.ui.VoiceState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class HomeStateTest {

    private val cZone: TimeZone = TimeZone.getTimeZone("America/Fortaleza")
    private val cLocale = Locale.forLanguageTag("pt-BR")

    // 2026-11-29 14:32:40 in Fortaleza (UTC-3).
    private val lStartMs = 1_795_973_560_000L

    private fun TestScope.homeState(): HomeState =
        HomeState(
            cScope = backgroundScope,
            fnNowMs = { lStartMs + testScheduler.currentTime },
            cZone = cZone,
            cLocale = cLocale,
        )

    @Test
    fun formatsTheTimeAndTheDateInPortuguese() = runTest {
        val tUiState = homeState().flUiState.first()

        assertEquals("14:32", tUiState.sTime)
        assertEquals("domingo, 29 de novembro", tUiState.sDate)
        assertEquals(Greeting.AFTERNOON, tUiState.enGreeting)
        assertEquals(VoiceState.IDLE, tUiState.enVoice)
    }

    @Test
    fun ticksOnTheMinuteBoundaryNotAMinuteAfterStart() = runTest {
        val cState = homeState()
        val lsTimes = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            cState.flUiState.collect { tUiState -> lsTimes += tUiState.sTime }
        }

        advanceTimeBy(19_999L)
        assertEquals(listOf("14:32"), lsTimes)
        advanceTimeBy(2L)
        assertEquals(listOf("14:32", "14:33"), lsTimes)
    }

    @Test
    fun greetsByTheHourOfTheDay() {
        assertEquals(Greeting.EVENING, greetingAt(4))
        assertEquals(Greeting.MORNING, greetingAt(5))
        assertEquals(Greeting.MORNING, greetingAt(11))
        assertEquals(Greeting.AFTERNOON, greetingAt(12))
        assertEquals(Greeting.AFTERNOON, greetingAt(17))
        assertEquals(Greeting.EVENING, greetingAt(18))
    }
}
