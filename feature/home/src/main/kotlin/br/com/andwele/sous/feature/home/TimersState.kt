package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.timer.MAX_TIMERS
import br.com.andwele.sous.core.domain.timer.StartResult
import br.com.andwele.sous.core.domain.timer.TimerBoard
import br.com.andwele.sous.core.domain.timer.TimerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import java.util.Locale

data class TimerRow(
    val cId: TimerId,
    val sRemaining: String,
    val lDurationMs: Long,
    val blIsDone: Boolean,
)

/** One timer as the voice assistant reads it. */
data class TimerInfo(
    val cId: TimerId,
    val sLabel: String?,
    val lRemainingSeconds: Long,
    val blIsDone: Boolean,
)

data class TimersUiState(val lsRows: List<TimerRow>, val blCanAdd: Boolean) {
    val blAnyDone: Boolean get() = lsRows.any { it.blIsDone }
}

/**
 * Kitchen timers shown on the home. Built by the app container and kept for the app's lifetime, so timers
 * survive leaving the screen. [fnNowMs] must be a monotonic clock (SystemClock.elapsedRealtime).
 *
 * The countdown wakes only when a visible second changes and stops when nothing runs.
 */
class TimersState(
    cScope: CoroutineScope,
    private val fnNowMs: () -> Long,
) {
    private val flBoard = MutableStateFlow(TimerBoard())

    @OptIn(ExperimentalCoroutinesApi::class)
    val flUiState: StateFlow<TimersUiState> = flBoard
        .transformLatest { tBoard ->
            while (true) {
                val lNowMs = fnNowMs()
                emit(uiStateAt(tBoard, lNowMs))
                delay(tBoard.msUntilNextSecond(lNowMs) ?: break)
            }
        }
        .stateIn(
            scope = cScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = STOP_TIMEOUT_MS),
            initialValue = uiStateAt(flBoard.value, fnNowMs()),
        )

    /**
     * True while a finished timer waits for "Pronto". It does not depend on the screen and wakes once per timer
     * end, not every second, so the app keeps it collected for the whole process to drive the alarm.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val flAnyDone: Flow<Boolean> = flBoard
        .transformLatest { tBoard ->
            while (true) {
                val lNowMs = fnNowMs()
                emit(tBoard.anyDone(lNowMs))
                delay(tBoard.msUntilNextDone(lNowMs) ?: break)
            }
        }
        .distinctUntilChanged()

    /** Everything here runs on the main thread, so reading and then writing the board cannot interleave. */
    fun start(lDurationMs: Long, sLabel: String? = null): StartResult {
        val cResult = flBoard.value.start(lDurationMs = lDurationMs, lNowMs = fnNowMs(), sLabel = sLabel)
        if (cResult is StartResult.Started) flBoard.value = cResult.tBoard
        return cResult
    }

    fun cancel(cId: TimerId) = flBoard.update { it.cancel(cId) }

    fun clearDone() = flBoard.update { it.clearDone(fnNowMs()) }

    /** The board right now, soonest to end first, read without waiting for the countdown to tick. */
    fun list(): List<TimerInfo> {
        val lNowMs = fnNowMs()
        return flBoard.value.ordered().map { tTimer ->
            TimerInfo(
                cId = tTimer.cId,
                sLabel = tTimer.sLabel,
                lRemainingSeconds = tTimer.remainingSeconds(lNowMs),
                blIsDone = tTimer.isDone(lNowMs),
            )
        }
    }

    private fun uiStateAt(tBoard: TimerBoard, lNowMs: Long) = TimersUiState(
        lsRows = tBoard.ordered().map { tTimer ->
            TimerRow(
                cId = tTimer.cId,
                sRemaining = formatRemaining(tTimer.remainingSeconds(lNowMs)),
                lDurationMs = tTimer.lDurationMs,
                blIsDone = tTimer.isDone(lNowMs),
            )
        },
        blCanAdd = tBoard.lsTimers.size < MAX_TIMERS,
    )
}

/** "4:59" under an hour, "1:04:59" from an hour up. */
internal fun formatRemaining(lSeconds: Long): String {
    val lHours = lSeconds / 3_600
    val lMinutes = lSeconds % 3_600 / 60
    val lRest = lSeconds % 60
    return if (lHours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", lHours, lMinutes, lRest)
    } else {
        String.format(Locale.ROOT, "%d:%02d", lMinutes, lRest)
    }
}

private const val STOP_TIMEOUT_MS = 5_000L
