package br.com.andwele.sous.core.domain.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerBoardTest {

    private val lFiveMinMs = 5 * 60_000L

    private fun TimerBoard.started(lDurationMs: Long, lNowMs: Long): StartResult.Started =
        start(lDurationMs = lDurationMs, lNowMs = lNowMs) as StartResult.Started

    @Test
    fun startGivesEachTimerItsOwnId() {
        val tFirst = TimerBoard().started(lDurationMs = lFiveMinMs, lNowMs = 0)
        val tSecond = tFirst.tBoard.started(lDurationMs = lFiveMinMs, lNowMs = 10)

        assertEquals(listOf(TimerId(1), TimerId(2)), tSecond.tBoard.lsTimers.map { it.cId })
    }

    @Test
    fun aFullBoardRefusesAnotherTimer() {
        var tBoard = TimerBoard()
        repeat(MAX_TIMERS) { tBoard = tBoard.started(lDurationMs = lFiveMinMs, lNowMs = 0).tBoard }

        assertEquals(StartResult.BoardFull, tBoard.start(lDurationMs = lFiveMinMs, lNowMs = 0))
    }

    @Test
    fun durationsOutsideOneSecondToOneDayAreRefused() {
        assertEquals(StartResult.InvalidDuration, TimerBoard().start(lDurationMs = 999, lNowMs = 0))
        assertEquals(StartResult.InvalidDuration, TimerBoard().start(lDurationMs = MAX_DURATION_MS + 1, lNowMs = 0))
    }

    @Test
    fun remainingSecondsRoundUpAndReachZeroOnlyWhenDone() {
        val tTimer = TimerBoard().started(lDurationMs = lFiveMinMs, lNowMs = 1_000).tTimer

        assertEquals(300, tTimer.remainingSeconds(lNowMs = 1_000))
        assertEquals(300, tTimer.remainingSeconds(lNowMs = 1_001))
        assertEquals(1, tTimer.remainingSeconds(lNowMs = 1_000 + lFiveMinMs - 1))
        assertFalse(tTimer.isDone(lNowMs = 1_000 + lFiveMinMs - 1))
        assertEquals(0, tTimer.remainingSeconds(lNowMs = 1_000 + lFiveMinMs))
        assertTrue(tTimer.isDone(lNowMs = 1_000 + lFiveMinMs))
        assertEquals(0, tTimer.remainingMs(lNowMs = 1_000 + lFiveMinMs + 60_000))
    }

    @Test
    fun cancelAndClearDoneRemoveOnlyWhatTheyShould() {
        val tShort = TimerBoard().started(lDurationMs = 2_000, lNowMs = 0)
        val tLong = tShort.tBoard.started(lDurationMs = lFiveMinMs, lNowMs = 0)

        assertEquals(listOf(tLong.tTimer), tLong.tBoard.cancel(tShort.tTimer.cId).lsTimers)
        assertTrue(tLong.tBoard.anyDone(lNowMs = 2_000))
        assertEquals(listOf(tLong.tTimer), tLong.tBoard.clearDone(lNowMs = 2_000).lsTimers)
    }

    @Test
    fun theSoonestToEndComesFirst() {
        val tLong = TimerBoard().started(lDurationMs = lFiveMinMs, lNowMs = 0)
        val tShort = tLong.tBoard.started(lDurationMs = 60_000, lNowMs = 30_000)

        assertEquals(listOf(tShort.tTimer, tLong.tTimer), tShort.tBoard.ordered())
    }

    @Test
    fun theUiWakesOnTheNextVisibleSecondAndSleepsWhenNothingRuns() {
        val tFirst = TimerBoard().started(lDurationMs = lFiveMinMs, lNowMs = 0)
        val tBoth = tFirst.tBoard.started(lDurationMs = lFiveMinMs, lNowMs = 300)

        assertEquals(1_000L, tFirst.tBoard.msUntilNextSecond(lNowMs = 0))
        assertEquals(400L, tBoth.tBoard.msUntilNextSecond(lNowMs = 600))
        assertNull(tBoth.tBoard.msUntilNextSecond(lNowMs = lFiveMinMs + 300))
        assertNull(TimerBoard().msUntilNextSecond(lNowMs = 0))
    }

    @Test
    fun theAlarmWakesWhenTheSoonestTimerEnds() {
        val tLong = TimerBoard().started(lDurationMs = lFiveMinMs, lNowMs = 0)
        val tShort = tLong.tBoard.started(lDurationMs = 60_000, lNowMs = 1_000)

        assertEquals(51_000L, tShort.tBoard.msUntilNextDone(lNowMs = 10_000))
        assertEquals(lFiveMinMs - 61_000, tShort.tBoard.msUntilNextDone(lNowMs = 61_000))
        assertNull(tShort.tBoard.msUntilNextDone(lNowMs = lFiveMinMs))
    }
}
