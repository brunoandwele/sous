package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.ui.VoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class Greeting { MORNING, AFTERNOON, EVENING }

data class HomeUiState(
    val sTime: String,
    val sDate: String,
    val enGreeting: Greeting,
    val enVoice: VoiceState,
)

/**
 * State of the home screen. Built by the app container; the clock ticks only while someone collects
 * [flUiState], once per minute, aligned to the minute boundary.
 */
class HomeState(
    cScope: CoroutineScope,
    private val fnNowMs: () -> Long,
    private val cZone: TimeZone,
    private val cLocale: Locale,
) {
    val flUiState: StateFlow<HomeUiState> = flow {
        while (true) {
            val lNowMs = fnNowMs()
            emit(uiStateAt(lNowMs))
            delay(MINUTE_MS - lNowMs.mod(MINUTE_MS))
        }
    }.stateIn(
        scope = cScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = STOP_TIMEOUT_MS),
        initialValue = uiStateAt(fnNowMs()),
    )

    internal fun uiStateAt(lNowMs: Long): HomeUiState {
        val cDate = Date(lNowMs)
        val cCalendar = Calendar.getInstance(cZone, cLocale).apply { timeInMillis = lNowMs }
        return HomeUiState(
            sTime = formatter("HH:mm").format(cDate),
            sDate = formatter("EEEE, d 'de' MMMM").format(cDate),
            enGreeting = greetingAt(cCalendar.get(Calendar.HOUR_OF_DAY)),
            enVoice = VoiceState.IDLE,
        )
    }

    // SimpleDateFormat is not thread-safe, so each call gets its own; it runs once a minute.
    private fun formatter(sPattern: String) = SimpleDateFormat(sPattern, cLocale).apply { timeZone = cZone }
}

internal fun greetingAt(iHour: Int): Greeting = when (iHour) {
    in 5..11 -> Greeting.MORNING
    in 12..17 -> Greeting.AFTERNOON
    else -> Greeting.EVENING
}

private const val MINUTE_MS = 60_000L
private const val STOP_TIMEOUT_MS = 5_000L
