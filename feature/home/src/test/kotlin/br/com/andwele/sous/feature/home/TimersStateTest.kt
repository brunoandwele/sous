package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.timer.MAX_TIMERS
import br.com.andwele.sous.core.domain.timer.StartResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimersStateTest {

    private fun TestScope.timersState(): TimersState =
        TimersState(cScope = backgroundScope, fnNowMs = { testScheduler.currentTime })

    private fun TestScope.collected(cState: TimersState): MutableList<TimersUiState> {
        val lsStates = mutableListOf<TimersUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            cState.flUiState.collect { tUiState -> lsStates += tUiState }
        }
        return lsStates
    }

    @Test
    fun countsDownOncePerSecondAndFinishes() = runTest {
        val cState = timersState()
        val lsStates = collected(cState)

        cState.start(lDurationMs = 3_000)
        advanceTimeBy(3_001)

        val lsShown = lsStates.mapNotNull { it.lsRows.firstOrNull()?.sRemaining }
        assertEquals(listOf("0:03", "0:02", "0:01", "0:00"), lsShown)
        assertTrue(lsStates.last().blAnyDone)
    }

    @Test
    fun staysQuietWhenNothingRuns() = runTest {
        val cState = timersState()
        val lsStates = collected(cState)

        advanceTimeBy(60_000)

        assertEquals(1, lsStates.size)
        assertTrue(lsStates.single().lsRows.isEmpty())
    }

    @Test
    fun cancelAndDismissRemoveTheRows() = runTest {
        val cState = timersState()
        val lsStates = collected(cState)
        val cLong = cState.start(lDurationMs = 600_000) as StartResult.Started
        cState.start(lDurationMs = 1_000)

        advanceTimeBy(1_001)
        cState.clearDone()
        runCurrent()
        assertEquals(listOf(cLong.tTimer.cId), lsStates.last().lsRows.map { it.cId })

        cState.cancel(cLong.tTimer.cId)
        runCurrent()
        assertTrue(lsStates.last().lsRows.isEmpty())
    }

    @Test
    fun hidesThePresetsWhenTheBoardIsFull() = runTest {
        val cState = timersState()
        val lsStates = collected(cState)

        repeat(MAX_TIMERS) { cState.start(lDurationMs = 60_000) }
        runCurrent()

        assertFalse(lsStates.last().blCanAdd)
        assertEquals(StartResult.BoardFull, cState.start(lDurationMs = 60_000))
    }

    @Test
    fun signalsTheAlarmWithoutAnyScreenAndOnlyWhenSomethingEnds() {
        runTest {
            val cState = timersState()
            val lsSignals = mutableListOf<Boolean>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                cState.flAnyDone.collect { blAnyDone -> lsSignals += blAnyDone }
            }

            cState.start(lDurationMs = 2_000)
            cState.start(lDurationMs = 60_000)
            advanceTimeBy(2_001)
            assertEquals(listOf(false, true), lsSignals)

            cState.clearDone()
            runCurrent()
            assertEquals(listOf(false, true, false), lsSignals)

            advanceTimeBy(58_000)
            assertEquals(listOf(false, true, false, true), lsSignals)
        }
    }

    @Test
    fun formatsMinutesAndHours() {
        assertEquals("0:00", formatRemaining(0))
        assertEquals("4:59", formatRemaining(299))
        assertEquals("59:59", formatRemaining(3_599))
        assertEquals("1:00:00", formatRemaining(3_600))
    }
}
