package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.timer.MAX_TIMERS
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KitchenToolsTest {

    private fun TestScope.tools(): Pair<KitchenTools, TimersState> {
        val cTimers = TimersState(cScope = backgroundScope, fnNowMs = { testScheduler.currentTime })
        return KitchenTools(cTimers = cTimers, cMainDispatcher = StandardTestDispatcher(testScheduler)) to cTimers
    }

    @Test
    fun everyDeclaredToolIsHandled() = runTest {
        val (cTools, _) = tools()

        cTools.lsSpecs.forEach { tSpec ->
            val mpResult = cTools.call(sName = tSpec.sName, mpArgs = mapOf("minutes" to 1, "timer_id" to 1))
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
}
