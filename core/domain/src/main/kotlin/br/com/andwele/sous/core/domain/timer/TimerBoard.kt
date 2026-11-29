package br.com.andwele.sous.core.domain.timer

/** Most timers a kitchen hub shows at once; the card fits four rows. */
const val MAX_TIMERS = 4

/** Shortest timer accepted: one second. */
const val MIN_DURATION_MS = 1_000L

/** Longest timer accepted: one day. */
const val MAX_DURATION_MS = 24L * 60 * 60 * 1_000

/** Identifies one timer while it lives on the board. */
@JvmInline
value class TimerId(val iValue: Int)

/**
 * A countdown of [lDurationMs] that started at [lStartedAtMs].
 *
 * Every time in this file comes from a monotonic clock (SystemClock.elapsedRealtime on Android), so a wall
 * clock change never shortens or stretches a timer. Time is always passed in, which keeps the model pure.
 */
data class KitchenTimer(
    val cId: TimerId,
    val sLabel: String?,
    val lDurationMs: Long,
    val lStartedAtMs: Long,
) {
    val lEndsAtMs: Long get() = lStartedAtMs + lDurationMs

    fun remainingMs(lNowMs: Long): Long = (lEndsAtMs - lNowMs).coerceIn(0L, lDurationMs)

    fun isDone(lNowMs: Long): Boolean = lNowMs >= lEndsAtMs

    /** Whole seconds left, rounded up: a fresh 5 min timer reads 300, and 0 appears only when it is done. */
    fun remainingSeconds(lNowMs: Long): Long = (remainingMs(lNowMs) + 999) / 1_000
}

/** What happened when asking the board for a new timer. Expected refusals are values, not exceptions. */
sealed interface StartResult {
    data class Started(val tBoard: TimerBoard, val tTimer: KitchenTimer) : StartResult
    data object BoardFull : StartResult
    data object InvalidDuration : StartResult
}

/** The set of running and finished timers. Immutable: every change returns a new board. */
data class TimerBoard(
    val lsTimers: List<KitchenTimer> = emptyList(),
    private val iNextId: Int = 1,
) {
    fun start(lDurationMs: Long, lNowMs: Long, sLabel: String? = null): StartResult = when {
        lDurationMs !in MIN_DURATION_MS..MAX_DURATION_MS -> StartResult.InvalidDuration
        lsTimers.size >= MAX_TIMERS -> StartResult.BoardFull
        else -> {
            val tTimer = KitchenTimer(
                cId = TimerId(iNextId),
                sLabel = sLabel,
                lDurationMs = lDurationMs,
                lStartedAtMs = lNowMs,
            )
            StartResult.Started(tBoard = copy(lsTimers = lsTimers + tTimer, iNextId = iNextId + 1), tTimer = tTimer)
        }
    }

    fun cancel(cId: TimerId): TimerBoard = copy(lsTimers = lsTimers.filterNot { it.cId == cId })

    /** Removes the timers that already rang, after the cook dismisses them. */
    fun clearDone(lNowMs: Long): TimerBoard = copy(lsTimers = lsTimers.filterNot { it.isDone(lNowMs) })

    fun anyDone(lNowMs: Long): Boolean = lsTimers.any { it.isDone(lNowMs) }

    /** Soonest to end first, so a finished timer always tops the list. */
    fun ordered(): List<KitchenTimer> = lsTimers.sortedBy { it.lEndsAtMs }

    /**
     * Milliseconds until any running timer shows a different second, or null when nothing is running.
     * The UI sleeps exactly this long instead of polling, which matters on a Cortex-A7.
     */
    fun msUntilNextSecond(lNowMs: Long): Long? = lsTimers
        .filterNot { it.isDone(lNowMs) }
        .minOfOrNull { tTimer ->
            val lRest = tTimer.remainingMs(lNowMs) % 1_000
            if (lRest == 0L) 1_000L else lRest
        }

    /** Milliseconds until the next running timer ends, or null when nothing is running. Drives the alarm. */
    fun msUntilNextDone(lNowMs: Long): Long? = lsTimers
        .filterNot { it.isDone(lNowMs) }
        .minOfOrNull { it.lEndsAtMs - lNowMs }
}
