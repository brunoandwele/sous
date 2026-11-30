package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import br.com.andwele.sous.core.domain.telemetry.Logger
import br.com.andwele.sous.core.domain.telemetry.info
import br.com.andwele.sous.core.domain.voice.LiveEvent
import br.com.andwele.sous.core.domain.voice.LiveGateway
import br.com.andwele.sous.core.domain.voice.LiveSession
import br.com.andwele.sous.core.domain.voice.LiveSetup
import br.com.andwele.sous.core.domain.voice.MicEvent
import br.com.andwele.sous.core.domain.voice.MicGateway
import br.com.andwele.sous.core.domain.voice.SpeakerGateway
import br.com.andwele.sous.core.ui.VoiceState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Why the voice is not available; the dock shows it instead of the hint. */
enum class VoiceNotice { NO_KEY, NO_MIC, KEY_REFUSED, UNAVAILABLE }

data class VoiceUiState(val enVoice: VoiceState, val enNotice: VoiceNotice?)

/**
 * One conversation with Gemini at a time, started by a tap on the orb. Half duplex: the mic is sent only while
 * listening, so Sous never hears itself; a tap while it speaks cuts it off. A session left listening for
 * [lListenTimeoutMs] closes, because an open session streams (and bills) the kitchen's noise.
 *
 * All state is confined to [cDispatcher], which must run one coroutine at a time.
 */
class VoiceController(
    private val cScope: CoroutineScope,
    private val cDispatcher: CoroutineDispatcher,
    private val cSecrets: SecretGateway,
    private val cMic: MicGateway,
    private val cLive: LiveGateway,
    private val cSpeaker: SpeakerGateway,
    private val cLogger: Logger,
    private val cTools: VoiceTools = NoVoiceTools,
    private val tSetup: LiveSetup = LiveSetup(sSystemPrompt = SYSTEM_PROMPT, lsTools = cTools.lsSpecs, blWebSearch = !cTools.blSearchesTheWeb),
    private val fnDeviceContext: () -> String = ::deviceContext,
    // Read at each opening, so a fact kept in one conversation reaches the next.
    private val fnRemembered: suspend () -> String = { "" },
    private val lListenTimeoutMs: Long = LISTEN_TIMEOUT_MS,
    private val fnNowMs: () -> Long = System::currentTimeMillis,
) {
    private val flState = MutableStateFlow(VoiceUiState(enVoice = VoiceState.IDLE, enNotice = null))
    val flUiState: StateFlow<VoiceUiState> = flState.asStateFlow()

    private var cSessionJob: Job? = null

    // The conversation outlives the session: a tap within RESUME_WINDOW_MS picks it up where it stopped. Kept only
    // in memory, so a restart of the app starts a new conversation and nothing of it is written to the tablet.
    private var sResumeHandle: String? = null
    private var lLastActiveMs = 0L
    private var blReady = false

    // Search in Live sessions has no free quota: after a refusal Sous talks without it, and tries again later in
    // case billing was turned on.
    private var lSearchRefusedAtMs: Long? = null
    private var cTimeout: Job? = null

    // A web search takes seconds: while a tool runs, the cook is waiting for an answer, not quiet.
    private var iToolsRunning = 0
    private var cPlayback: Channel<ByteArray>? = null
    private var iQueued = 0

    // Bumped by each flush, so a write that was already under way does not count against the new reply.
    private var iGeneration = 0
    private var blTurnEnded = false

    // After a tap cuts Sous off, the rest of that reply still arrives: drop it until the turn ends.
    private var blDropping = false
    private var lMicOpensAtMs = 0L

    /** The orb: idle starts, speaking interrupts, anything else ends the conversation. */
    fun onTalk() {
        cScope.launch(cDispatcher) {
            when (flState.value.enVoice) {
                VoiceState.IDLE -> {
                    // Shown before the launch, so a second tap already sees a session to end. Undispatched, so the
                    // session is inside its try before anyone can cancel it: a job cancelled before it starts
                    // never runs its finally and would leave the orb in THINKING.
                    show(VoiceState.THINKING)
                    cSessionJob = cScope.launch(cDispatcher, start = CoroutineStart.UNDISPATCHED) { runSession() }
                }
                VoiceState.SPEAKING -> {
                    blDropping = true
                    stopPlayback()
                    listen()
                }
                VoiceState.LISTENING, VoiceState.THINKING -> cSessionJob?.cancel()
            }
        }
    }

    /** The cook refused the microphone permission. */
    fun onMicDenied() {
        cScope.launch(cDispatcher) {
            flState.value = VoiceUiState(enVoice = VoiceState.IDLE, enNotice = VoiceNotice.NO_MIC)
        }
    }

    private suspend fun runSession() {
        var enNotice: VoiceNotice? = null
        var cSession: LiveSession? = null
        // One finally for the whole session: a cancel at any point, even while the key is read, ends in IDLE.
        try {
            blReady = false
            val cRead = cSecrets.read(SecretName.GEMINI_API_KEY)
            val sKey = (cRead as? Outcome.Success)?.cValue
            if (sKey == null) {
                // A keystore that failed did not lose the key: do not ask the cook to save it again.
                enNotice = if (cRead is Outcome.Failure) VoiceNotice.UNAVAILABLE else VoiceNotice.NO_KEY
                return
            }
            var blRetry = true
            while (blRetry) {
                blRetry = false
                cSession?.close()
                resetSessionState()
                val sHandle = sResumeHandle?.takeIf { fnNowMs() - lLastActiveMs < RESUME_WINDOW_MS }
                val blSearch = tSetup.blWebSearch &&
                    lSearchRefusedAtMs.let { it == null || fnNowMs() - it >= SEARCH_RETRY_MS }
                val tOpening = tSetup.copy(
                    sSystemPrompt = tSetup.sSystemPrompt + "\n" + fnDeviceContext() + fnRemembered() +
                        if (tSetup.blWebSearch && !blSearch) NO_SEARCH_NOTE else "",
                    sResumeHandle = sHandle,
                    blWebSearch = blSearch,
                )
                val cOpened = cLive.open(sKey, tOpening)
                if (cOpened is Outcome.Failure) {
                    enNotice = noticeFor(cOpened.enReason)
                    return
                }
                val cOpen = (cOpened as Outcome.Success).cValue.also { cSession = it }
                if (cSpeaker.open() is Outcome.Failure) {
                    enNotice = VoiceNotice.UNAVAILABLE
                    return
                }
                coroutineScope {
                    val cChannel = Channel<ByteArray>(Channel.UNLIMITED).also { cPlayback = it }
                    launch { play(cChannel) }
                    cOpen.flEvents.takeWhile { cEvent ->
                        if (cEvent is LiveEvent.Ended) {
                            cLogger.info("voice") {
                                "event=live_ended reason=${cEvent.enReason} code=${cEvent.iCode} " +
                                    "resumed=${sHandle != null} search=$blSearch"
                            }
                            // A setup the service refuses fails before Ready. Shed the optional parts one at a time,
                            // search first (no free quota), then the handle (expired), instead of failing every tap.
                            val blSetupRefused = !blReady && cEvent.enReason == FailureReason.UNAVAILABLE
                            when {
                                blSetupRefused && blSearch -> {
                                    lSearchRefusedAtMs = fnNowMs()
                                    blRetry = true
                                }
                                blSetupRefused && sHandle != null -> {
                                    sResumeHandle = null
                                    blRetry = true
                                }
                                else -> enNotice = cEvent.enReason?.let(::noticeFor)
                            }
                        } else {
                            handle(cEvent, cOpen)
                        }
                        cEvent !is LiveEvent.Ended
                    }.collect {}
                    coroutineContext[Job]?.cancelChildren()
                }
            }
        } finally {
            cSession?.close()
            cSpeaker.close()
            cTimeout?.cancel()
            cPlayback = null
            // A session that never got ready did not renew the handle: it must not keep an old one alive.
            if (blReady) lLastActiveMs = fnNowMs()
            finish(enNotice ?: flState.value.enNotice)
        }
    }

    /** A session can end at any point of a reply: none of what it left half done may reach the next one. */
    private fun resetSessionState() {
        iQueued = 0
        iGeneration++
        blTurnEnded = false
        blDropping = false
        lMicOpensAtMs = 0L
        blReady = false
    }

    private fun CoroutineScope.handle(cEvent: LiveEvent, cSession: LiveSession) {
        when (cEvent) {
            LiveEvent.Ready -> {
                blReady = true
                launch { stream(cSession) }
                listen()
            }
            is LiveEvent.Audio -> if (!blDropping) {
                cTimeout?.cancel()
                blTurnEnded = false
                iQueued++
                cPlayback?.trySend(cEvent.baPcm)
                show(VoiceState.SPEAKING)
            }
            LiveEvent.Interrupted -> {
                blDropping = false
                stopPlayback()
                listen()
            }
            LiveEvent.TurnComplete -> {
                blDropping = false
                blTurnEnded = true
                if (iQueued == 0) listen()
            }
            // The model waits for the result before it goes on speaking, so answer it as soon as the tool returns.
            is LiveEvent.ToolCall -> launch {
                iToolsRunning++
                cTimeout?.cancel()
                try {
                    val mpResult = cTools.call(sName = cEvent.sName, mpArgs = cEvent.mpArgs)
                    cLogger.info("voice") { "event=tool_call name=${cEvent.sName} status=${mpResult["status"]}" }
                    cSession.sendToolResult(sId = cEvent.sId, sName = cEvent.sName, mpResult = mpResult)
                } finally {
                    iToolsRunning--
                    if (flState.value.enVoice == VoiceState.LISTENING) armQuietTimeout()
                }
            }
            is LiveEvent.Resumable -> {
                sResumeHandle = cEvent.sHandle
                lLastActiveMs = fnNowMs()
            }
            is LiveEvent.Ended -> Unit
        }
    }

    private suspend fun stream(cSession: LiveSession) {
        cMic.capture().collect { cEvent ->
            when (cEvent) {
                is MicEvent.Frame -> if (flState.value.enVoice == VoiceState.LISTENING && fnNowMs() >= lMicOpensAtMs) {
                    cSession.sendAudio(cEvent.baPcm)
                }
                is MicEvent.Failed -> {
                    flState.value = flState.value.copy(enNotice = VoiceNotice.NO_MIC)
                    cSession.close()
                }
            }
        }
    }

    private suspend fun play(cChannel: Channel<ByteArray>) {
        for (baPcm in cChannel) {
            val iWriting = iGeneration
            cSpeaker.write(baPcm)
            if (iWriting != iGeneration) continue
            iQueued--
            if (iQueued == 0 && blTurnEnded) listen()
        }
    }

    private fun stopPlayback() {
        val cChannel = cPlayback ?: return
        while (cChannel.tryReceive().isSuccess) Unit
        iQueued = 0
        iGeneration++
        cSpeaker.flush()
    }

    private fun listen() {
        if (flState.value.enVoice == VoiceState.LISTENING) return
        // The last write returns when queued, not heard: the speaker buffer is still playing, and the speaker is
        // not the echo canceller's reference. Skip the mic until that tail has played.
        if (flState.value.enVoice == VoiceState.SPEAKING) lMicOpensAtMs = fnNowMs() + ECHO_TAIL_MS
        show(VoiceState.LISTENING)
        armQuietTimeout()
    }

    private fun armQuietTimeout() {
        cTimeout?.cancel()
        if (iToolsRunning > 0) return
        cTimeout = cScope.launch(cDispatcher) {
            delay(lListenTimeoutMs)
            cSessionJob?.cancel()
        }
    }

    private fun show(enVoice: VoiceState) {
        flState.value = VoiceUiState(enVoice = enVoice, enNotice = null)
    }

    private fun finish(enNotice: VoiceNotice?) {
        flState.value = VoiceUiState(enVoice = VoiceState.IDLE, enNotice = enNotice)
    }
}

private fun noticeFor(enReason: FailureReason): VoiceNotice = when (enReason) {
    FailureReason.UNAUTHORIZED -> VoiceNotice.KEY_REFUSED
    FailureReason.UNAVAILABLE, FailureReason.UNKNOWN -> VoiceNotice.UNAVAILABLE
}

private const val LISTEN_TIMEOUT_MS = 15_000L

/** The service keeps a handle for 2 h after the session ends; stop 10 min short of that to never send a dead one. */
private const val RESUME_WINDOW_MS = 110L * 60 * 1_000

/** After search is refused, try it again this much later. */
private const val SEARCH_RETRY_MS = 60L * 60 * 1_000

/** Keeps the model from promising a search it cannot make in this session. */
private const val NO_SEARCH_NOTE =
    "\nWeb search is not available right now: answer from what you know, and say so when the answer depends on today."

/** The model has no clock: tell it when and where "today" is, so weather and opening hours come out right. */
internal fun deviceContext(lNowMs: Long = System.currentTimeMillis(), cZone: TimeZone = TimeZone.getDefault()): String {
    val cFormat = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("pt-BR")).apply { timeZone = cZone }
    return "Local date and time on the tablet: ${cFormat.format(Date(lNowMs))}, time zone ${cZone.id}."
}

/** The speaker's 200 ms buffer plus one 100 ms mic frame recorded while it played. */
private const val ECHO_TAIL_MS = 300L

/** Not a secret: it ships in the public repository like any other string of the app. */
private const val SYSTEM_PROMPT =
    "You are Sous, the voice assistant of a tablet in a home kitchen in Brazil. Always speak Brazilian " +
        "Portuguese, warmly and naturally, like an experienced cook helping a friend. The cook listens from across " +
        "the room with busy hands, so never use lists, symbols or markdown: speak in full sentences.\n" +
        "Do things, do not just talk about them. When the cook asks for a timer, call start_timer at once with a " +
        "short label of what is cooking, then confirm it in one sentence. Use list_timers to answer how much time " +
        "is left, cancel_timer to cancel one, and clear_finished_timers when the cook says a finished timer is done. " +
        "When you suggest a cooking time, offer to start the timer.\n" +
        "Give complete answers. For any recipe, first call show_recipe with every ingredient and every step, " +
        "each step with its minutes when it takes time on its own; the screen then shows it. Then say how many " +
        "people it serves and the main ingredients, and ask whether to start. Read one step at a time; when the " +
        "cook says next, continue or done, call next_step and read what it returns, and previous_step to go back. " +
        "When a step has minutes, offer to start its timer. If the cook changes how many will eat, call " +
        "set_servings. When the cook likes a recipe, offer to save it with save_recipe. When the cook asks for " +
        "a recipe by name, first try open_recipe, and only if it is not saved call show_recipe; list_recipes " +
        "says which ones are saved. Remember everything said in this conversation, such as the recipe, the step " +
        "the cook is on and how many people will eat, and use it without asking again.\n" +
        "You also remember across conversations. When the cook tells you something lasting about the household, " +
        "such as the city, who eats at home, an allergy, a diet or a taste, call remember_fact with one short " +
        "sentence and say you will remember. Use what you know without asking again: the city for the weather " +
        "and prices, allergies and tastes in every recipe. When the cook asks you to forget something, call " +
        "forget_fact.\n" +
        "Keep the shopping list: add_to_shopping_list when the cook says something is missing, and after a " +
        "recipe offer to add its ingredients; read_shopping_list when asked what to buy; " +
        "remove_from_shopping_list when something was bought.\n" +
        "For a reminder within the next 24 hours, such as \"me lembra às 18h de tirar o frango do freezer\", work " +
        "out the minutes from the local time below and call start_timer with the reminder as the label; it rings " +
        "like any timer. Say the clock time back to confirm.\n" +
        "Help with quantities, substitutions, techniques, food safety and doneness. You can search the web, with " +
        "web_search when you have it: do it whenever the answer depends on today or on facts you may not know, such " +
        "as prices, opening hours, news or a specific recipe. First say in a few words that you will look it up, " +
        "then summarize the answer in one or two sentences without reading links. If web_search says the key is " +
        "missing or refused, tell the cook to save a Tavily key in Configuração, a long press on Sous. For the weather, " +
        "call get_weather with the cook's city and say the temperature and the chance of rain; for the weather or " +
        "local prices, ask the city once and remember it. Answer any other question the cook asks too.\n" +
        "For music, call play_music with a genre or a station name and say the station's name; it is internet " +
        "radio, not Spotify, so if the cook asks for a song, an artist or a playlist, offer a radio of that style. " +
        "The radio stays silent while you talk and comes back when the conversation ends. Call stop_music when " +
        "the cook asks for silence. Never invent that you did something: only tools change the tablet."
