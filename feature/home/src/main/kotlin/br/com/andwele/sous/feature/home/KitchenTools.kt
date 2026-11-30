package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.music.MusicGateway
import br.com.andwele.sous.core.domain.search.SearchGateway
import br.com.andwele.sous.core.domain.search.SearchResult
import br.com.andwele.sous.core.domain.timer.MAX_DURATION_MS
import br.com.andwele.sous.core.domain.timer.MAX_TIMERS
import br.com.andwele.sous.core.domain.timer.MIN_DURATION_MS
import br.com.andwele.sous.core.domain.timer.StartResult
import br.com.andwele.sous.core.domain.voice.ToolParam
import br.com.andwele.sous.core.domain.voice.ToolParamType
import br.com.andwele.sous.core.domain.voice.ToolSpec
import br.com.andwele.sous.core.domain.weather.WeatherGateway
import br.com.andwele.sous.core.domain.weather.WeatherReport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What the voice assistant can do in the kitchen, declared to the model and run when it asks. */
interface VoiceTools {
    val lsSpecs: List<ToolSpec>

    /** True when a tool searches the web, so the session leaves the model's own search off. */
    val blSearchesTheWeb: Boolean get() = false

    /** Never throws: a refusal is a result the model reads and explains to the cook. */
    suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?>
}

/** No tools: the model only talks. */
object NoVoiceTools : VoiceTools {
    override val lsSpecs: List<ToolSpec> = emptyList()
    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = refusal(REASON_UNKNOWN_TOOL)
}

/**
 * The home's timers, the weather, web search and radio, by voice. [TimersState] and [MusicGateway] are confined to
 * the main thread, so their calls hop to [cMainDispatcher]. Ids are the same the card uses, so "cancela o do arroz"
 * works after a list. Without [cWeather], [cSearch] or [cMusic] those tools are not declared at all.
 */
class KitchenTools(
    private val cTimers: TimersState,
    private val cMainDispatcher: CoroutineDispatcher,
    private val cWeather: WeatherGateway? = null,
    private val cSearch: SearchGateway? = null,
    private val cMusic: MusicGateway? = null,
) : VoiceTools {
    private val lsTimerSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            sName = START_TIMER,
            sDescription = "Starts a kitchen timer on the tablet. Give the duration in any mix of hours, minutes and " +
                "seconds. At most $MAX_TIMERS timers run at once.",
            lsParams = listOf(
                ToolParam(sName = ARG_HOURS, enType = ToolParamType.INTEGER, sDescription = "Hours.", blRequired = false),
                ToolParam(sName = ARG_MINUTES, enType = ToolParamType.INTEGER, sDescription = "Minutes.", blRequired = false),
                ToolParam(sName = ARG_SECONDS, enType = ToolParamType.INTEGER, sDescription = "Seconds.", blRequired = false),
                ToolParam(
                    sName = ARG_LABEL,
                    enType = ToolParamType.STRING,
                    sDescription = "What is cooking, in the cook's words, such as \"arroz\".",
                    blRequired = false,
                ),
            ),
        ),
        ToolSpec(
            sName = LIST_TIMERS,
            sDescription = "Lists the timers with their id, label, seconds left and whether they already rang.",
            lsParams = emptyList(),
        ),
        ToolSpec(
            sName = CANCEL_TIMER,
            sDescription = "Cancels one timer. Call $LIST_TIMERS first if you do not know its id.",
            lsParams = listOf(ToolParam(sName = ARG_TIMER_ID, enType = ToolParamType.INTEGER, sDescription = "The timer id.")),
        ),
        ToolSpec(
            sName = CLEAR_FINISHED_TIMERS,
            sDescription = "Silences the alarm and removes the timers that already rang, like the \"Pronto\" button.",
            lsParams = emptyList(),
        ),
    )

    private val tWeatherSpec = ToolSpec(
        sName = GET_WEATHER,
        sDescription = "Gets the current weather and the forecast for today and the next two days in a city. " +
            "Temperatures are in degrees Celsius.",
        lsParams = listOf(
            ToolParam(
                sName = ARG_PLACE,
                enType = ToolParamType.STRING,
                sDescription = "The city name, such as \"Campinas\".",
            ),
        ),
    )

    private val tSearchSpec = ToolSpec(
        sName = WEB_SEARCH,
        sDescription = "Searches the web and returns a short answer with its sources. Use it for prices, news, " +
            "opening hours and anything that depends on today.",
        lsParams = listOf(
            ToolParam(
                sName = ARG_QUESTION,
                enType = ToolParamType.STRING,
                sDescription = "The question as a short search query in Portuguese, with the city when it matters.",
            ),
        ),
    )

    private val lsMusicSpecs = listOf(
        ToolSpec(
            sName = PLAY_MUSIC,
            sDescription = "Plays an internet radio station on the tablet, replacing what is playing. It is radio, " +
                "not Spotify: it cannot pick a song, an album or a playlist.",
            lsParams = listOf(
                ToolParam(
                    sName = ARG_QUERY,
                    enType = ToolParamType.STRING,
                    sDescription = "A genre or a station name in one or two words, such as \"mpb\", \"jazz\", " +
                        "\"samba\" or \"Jovem Pan\".",
                ),
            ),
        ),
        ToolSpec(sName = STOP_MUSIC, sDescription = "Stops the radio.", lsParams = emptyList()),
    )

    override val lsSpecs: List<ToolSpec> = lsTimerSpecs +
        listOfNotNull(tWeatherSpec.takeIf { cWeather != null }, tSearchSpec.takeIf { cSearch != null }) +
        lsMusicSpecs.takeIf { cMusic != null }.orEmpty()

    override val blSearchesTheWeb: Boolean = cSearch != null

    override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = when (sName) {
        GET_WEATHER -> weather(mpArgs[ARG_PLACE] as? String)
        WEB_SEARCH -> search(mpArgs[ARG_QUESTION] as? String)
        else -> withContext(cMainDispatcher) {
            when (sName) {
                PLAY_MUSIC -> play(mpArgs[ARG_QUERY] as? String)
                STOP_MUSIC -> stopMusic()
                START_TIMER -> start(mpArgs)
                LIST_TIMERS -> mapOf("status" to "ok", "timers" to cTimers.list().map { it.toResult() })
                CANCEL_TIMER -> cancel(mpArgs[ARG_TIMER_ID].asInt())
                CLEAR_FINISHED_TIMERS -> clearFinished()
                else -> refusal(REASON_UNKNOWN_TOOL)
            }
        }
    }

    /** Network work, so it stays off the main thread; the gateway picks its own dispatcher. */
    private suspend fun weather(sPlace: String?): Map<String, Any?> {
        val cGateway = cWeather ?: return refusal(REASON_UNKNOWN_TOOL)
        val sCity = sPlace?.trim()?.takeIf { it.isNotEmpty() } ?: return refusal("place_missing")
        return when (val cOutcome = cGateway.forecast(sCity)) {
            is Outcome.Success -> cOutcome.cValue?.toResult() ?: refusal("place_not_found")
            is Outcome.Failure -> refusal("weather_unavailable")
        }
    }

    /** The question leaves the tablet for the search service; it is never logged. */
    private suspend fun search(sQuestion: String?): Map<String, Any?> {
        val cGateway = cSearch ?: return refusal(REASON_UNKNOWN_TOOL)
        val sQuery = sQuestion?.trim()?.takeIf { it.isNotEmpty() } ?: return refusal("question_missing")
        return when (val cOutcome = cGateway.search(sQuery)) {
            is Outcome.Success -> cOutcome.cValue.toResult()
            is Outcome.Failure -> when (cOutcome.enReason) {
                FailureReason.UNAUTHORIZED -> refusal("search_key_missing_or_refused")
                FailureReason.UNAVAILABLE, FailureReason.UNKNOWN -> refusal("search_unavailable")
            }
        }
    }

    /** The query is what the cook said, so it is never logged. */
    private suspend fun play(sQuery: String?): Map<String, Any?> {
        val cGateway = cMusic ?: return refusal(REASON_UNKNOWN_TOOL)
        val sTerm = sQuery?.trim()?.takeIf { it.isNotEmpty() } ?: return refusal("query_missing")
        return when (val cOutcome = cGateway.play(sTerm)) {
            is Outcome.Success -> cOutcome.cValue?.let { mapOf("status" to "playing", "station" to it) }
                ?: refusal("no_station_found")
            is Outcome.Failure -> refusal("radio_unavailable")
        }
    }

    private fun stopMusic(): Map<String, Any?> {
        val cGateway = cMusic ?: return refusal(REASON_UNKNOWN_TOOL)
        return when (cGateway.stop()) {
            is Outcome.Success -> mapOf("status" to "stopped")
            is Outcome.Failure -> refusal("radio_unavailable")
        }
    }

    private fun start(mpArgs: Map<String, Any?>): Map<String, Any?> {
        val lsParts = listOf(
            mpArgs[ARG_HOURS].asDouble()?.times(3_600),
            mpArgs[ARG_MINUTES].asDouble()?.times(60),
            mpArgs[ARG_SECONDS].asDouble(),
        )
        if (lsParts.all { it == null }) return invalidDuration()
        val dSeconds = lsParts.sumOf { it ?: 0.0 }
        // Checked before turning it into milliseconds, which would overflow. NaN and infinities fail it too.
        if (dSeconds !in MIN_SECONDS..MAX_SECONDS) return invalidDuration()
        val lSeconds = dSeconds.roundToLong()
        val sLabel = (mpArgs[ARG_LABEL] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return when (val cResult = cTimers.start(lDurationMs = lSeconds * 1_000, sLabel = sLabel)) {
            is StartResult.Started -> mapOf(
                "status" to "started",
                "timer_id" to cResult.tTimer.cId.iValue,
                "duration_seconds" to lSeconds,
                "label" to sLabel,
            )
            StartResult.BoardFull -> refusal("board_full") + ("max_timers" to MAX_TIMERS)
            StartResult.InvalidDuration -> invalidDuration()
        }
    }

    private fun cancel(iId: Int?): Map<String, Any?> {
        val tInfo = cTimers.list().firstOrNull { it.cId.iValue == iId } ?: return refusal("not_found")
        cTimers.cancel(tInfo.cId)
        return mapOf("status" to "cancelled", "timer_id" to tInfo.cId.iValue)
    }

    private fun clearFinished(): Map<String, Any?> {
        val iCleared = cTimers.list().count { it.blIsDone }
        cTimers.clearDone()
        return mapOf("status" to "ok", "cleared" to iCleared)
    }
}

private fun TimerInfo.toResult(): Map<String, Any?> = mapOf(
    "timer_id" to cId.iValue,
    "label" to sLabel,
    "remaining_seconds" to lRemainingSeconds,
    "done" to blIsDone,
)

private fun WeatherReport.toResult(): Map<String, Any?> = mapOf(
    "status" to "ok",
    "place" to sPlace,
    "now" to mapOf(
        "temperature_c" to tNow.fTemperatureC,
        "feels_like_c" to tNow.fFeelsLikeC,
        "condition" to tNow.sCondition,
    ),
    "days" to lsDays.map { tDay ->
        mapOf(
            "date" to tDay.sDate,
            "min_c" to tDay.fMinC,
            "max_c" to tDay.fMaxC,
            "rain_chance_percent" to tDay.iRainChancePercent,
            "condition" to tDay.sCondition,
        )
    },
)

/** Links are left out: the model speaks, and a URL read aloud helps nobody. */
private fun SearchResult.toResult(): Map<String, Any?> = mapOf(
    "status" to "ok",
    "answer" to sAnswer,
    "sources" to lsSources.map { mapOf("title" to it.sTitle, "snippet" to it.sSnippet) },
)

private fun invalidDuration(): Map<String, Any?> = refusal("invalid_duration") + mapOf(
    "min_seconds" to MIN_DURATION_MS / 1_000,
    "max_seconds" to MAX_DURATION_MS / 1_000,
)

private fun refusal(sReason: String): Map<String, Any?> = mapOf("status" to "error", "reason" to sReason)

/** org.json gives Integer, Long or Double, and models sometimes quote a number. */
private fun Any?.asDouble(): Double? = when (this) {
    is Number -> toDouble()
    is String -> trim().toDoubleOrNull()
    else -> null
}?.takeIf { it.isFinite() }

/** Null past the Int range instead of wrapping around to another valid number. */
internal fun Any?.asInt(): Int? =
    asDouble()?.takeIf { it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() }?.roundToInt()

private const val MIN_SECONDS = MIN_DURATION_MS / 1_000.0
private const val MAX_SECONDS = MAX_DURATION_MS / 1_000.0
private const val START_TIMER = "start_timer"
private const val LIST_TIMERS = "list_timers"
private const val CANCEL_TIMER = "cancel_timer"
private const val CLEAR_FINISHED_TIMERS = "clear_finished_timers"
private const val ARG_HOURS = "hours"
private const val ARG_MINUTES = "minutes"
private const val ARG_SECONDS = "seconds"
private const val ARG_LABEL = "label"
private const val ARG_TIMER_ID = "timer_id"
private const val GET_WEATHER = "get_weather"
private const val ARG_PLACE = "place"
private const val WEB_SEARCH = "web_search"
private const val ARG_QUESTION = "question"
private const val PLAY_MUSIC = "play_music"
private const val STOP_MUSIC = "stop_music"
private const val ARG_QUERY = "query"
private const val REASON_UNKNOWN_TOOL = "unknown_tool"
