package br.com.andwele.sous

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.alarm.AlarmGateway
import br.com.andwele.sous.core.domain.memory.MemoryBook
import br.com.andwele.sous.core.domain.music.MusicGateway
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.search.SearchGateway
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.telemetry.LogLevel
import br.com.andwele.sous.core.domain.telemetry.Logger
import br.com.andwele.sous.core.domain.telemetry.Tracer
import br.com.andwele.sous.core.domain.telemetry.info
import br.com.andwele.sous.core.domain.telemetry.warn
import br.com.andwele.sous.core.domain.voice.LiveGateway
import br.com.andwele.sous.core.domain.voice.MicGateway
import br.com.andwele.sous.core.domain.voice.SpeakerGateway
import br.com.andwele.sous.core.telemetry.AndroidxTracer
import br.com.andwele.sous.core.telemetry.CrashJournal
import br.com.andwele.sous.core.telemetry.LogcatLogger
import br.com.andwele.sous.core.ui.VoiceState
import br.com.andwele.sous.feature.home.HomeState
import br.com.andwele.sous.feature.home.KitchenTools
import br.com.andwele.sous.feature.home.MemoryVoiceTools
import br.com.andwele.sous.feature.home.RecipeBookVoiceTools
import br.com.andwele.sous.feature.home.RecipeVoiceTools
import br.com.andwele.sous.feature.home.ShoppingListVoiceTools
import br.com.andwele.sous.feature.home.TimersState
import br.com.andwele.sous.feature.home.VoiceController
import br.com.andwele.sous.feature.home.VoiceToolGroup
import br.com.andwele.sous.feature.home.rememberedContext
import br.com.andwele.sous.feature.recipes.RecipeBookState
import br.com.andwele.sous.feature.recipes.RecipeState
import br.com.andwele.sous.feature.settings.SettingsState
import br.com.andwele.sous.gateway.alarm.MediaPlayerAlarmGateway
import br.com.andwele.sous.gateway.gemini.OkHttpLiveGateway
import br.com.andwele.sous.gateway.keystore.KeystoreSecretGateway
import br.com.andwele.sous.gateway.mic.AudioRecordMicGateway
import br.com.andwele.sous.gateway.radio.RadioMusicGateway
import br.com.andwele.sous.gateway.search.PhotoLoader
import br.com.andwele.sous.gateway.search.TavilySearchGateway
import br.com.andwele.sous.gateway.speaker.AudioTrackSpeakerGateway
import br.com.andwele.sous.gateway.storage.FileMemoryBook
import br.com.andwele.sous.gateway.storage.FileShoppingList
import br.com.andwele.sous.gateway.storage.SqliteRecipeBook
import br.com.andwele.sous.gateway.weather.OpenMeteoWeatherGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.TimeZone

/** Hand-written DI: the only place that picks implementations. Features and gateways receive these by constructor. */
class AppContainer(
    blIsDebuggable: Boolean,
    blForceAppTracing: Boolean,
    cFilesDir: File,
    cAppContext: Context,
) {
    val cLogger: Logger = LogcatLogger(enMinLevel = if (blIsDebuggable) LogLevel.DEBUG else LogLevel.WARN)
    val cTracer: Tracer = AndroidxTracer(blForceAppTracing = blForceAppTracing)
    val cCrashJournal = CrashJournal(
        cFile = File(cFilesDir, "crash-journal.txt"),
        sVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
    )

    /** Lives as long as the process; screen state stops its work when nobody collects it. */
    private val cAppScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // The device zone is America/Fortaleza on purpose (device/README.md): its tzdata still has Brazilian DST.
    val cHomeState by lazy {
        HomeState(
            cScope = cAppScope,
            fnNowMs = System::currentTimeMillis,
            cZone = TimeZone.getDefault(),
            cLocale = Locale.forLanguageTag("pt-BR"),
        )
    }

    // Monotonic: a wall-clock change (NTP, manual) must never shorten or stretch a running timer.
    val cTimersState by lazy { TimersState(cScope = cAppScope, fnNowMs = SystemClock::elapsedRealtime) }

    private val cAlarm: AlarmGateway = MediaPlayerAlarmGateway(cContext = cAppContext)

    // noBackupFilesDir: the ciphertext only opens with this device's keystore, so it must never reach a backup.
    val cSecrets: SecretGateway by lazy { KeystoreSecretGateway(cDir = File(cAppContext.noBackupFilesDir, "secrets")) }

    val cMic: MicGateway by lazy { AudioRecordMicGateway() }

    val cLive: LiveGateway by lazy { OkHttpLiveGateway() }

    val cSpeaker: SpeakerGateway by lazy { AudioTrackSpeakerGateway() }

    val cSettingsState by lazy { SettingsState(cScope = cAppScope, cSecrets = cSecrets) }

    private val cMusic: MusicGateway by lazy { RadioMusicGateway() }

    /** The recipe on screen, shared by the voice tools and the recipe screen. Main thread only. */
    val cRecipeState by lazy { RecipeState().also(::findPhotos) }

    private val cSearch: SearchGateway by lazy { TavilySearchGateway(cSecrets = cSecrets) }

    val cPhotoLoader by lazy { PhotoLoader(cCacheDir = File(cAppContext.cacheDir, "photos")) }

    /** Recipes are not secrets: they live in the regular database directory and may go to a backup. */
    val cRecipeBook: RecipeBook by lazy { SqliteRecipeBook(cContext = cAppContext) }

    // Household facts the cook asked Sous to keep; personal, so never logged, but not secrets like the keys.
    val cMemory: MemoryBook by lazy { FileMemoryBook(cFile = File(cAppContext.filesDir, "memory/facts.txt")) }

    val cRecipeBookState by lazy { RecipeBookState(cScope = cAppScope, cBook = cRecipeBook) }

    // One coroutine at a time: VoiceController keeps its state unsynchronized. Off the main thread, because each
    // mic frame is Base64-encoded into JSON ten times a second.
    val cVoice by lazy {
        VoiceController(
            cScope = cAppScope,
            cDispatcher = Dispatchers.Default.limitedParallelism(1),
            cSecrets = cSecrets,
            cMic = cMic,
            cLive = cLive,
            cSpeaker = cSpeaker,
            cLogger = cLogger,
            cTools = VoiceToolGroup(
                listOf(
                    KitchenTools(
                        cTimers = cTimersState,
                        cMainDispatcher = Dispatchers.Main.immediate,
                        cWeather = OpenMeteoWeatherGateway(),
                        cSearch = cSearch,
                        cMusic = cMusic,
                    ),
                    RecipeVoiceTools(cDisplay = cRecipeState, cMainDispatcher = Dispatchers.Main.immediate),
                    RecipeBookVoiceTools(
                        cBook = cRecipeBook,
                        cDisplay = cRecipeState,
                        cMainDispatcher = Dispatchers.Main.immediate,
                    ),
                    MemoryVoiceTools(cMemory = cMemory),
                    ShoppingListVoiceTools(
                        cList = FileShoppingList(cFile = File(cAppContext.filesDir, "lists/shopping.txt")),
                    ),
                ),
            ),
            fnRemembered = { rememberedContext(cMemory) },
        ).also(::holdMusicWhileBusy)
    }

    /**
     * A recipe without a photo gets one from the web: one search credit per new dish, never for a saved recipe that
     * kept its photo. A newer recipe cancels the search for the older one. The dish leaves the tablet; no log.
     */
    private fun findPhotos(cState: RecipeState) {
        cAppScope.launch {
            cState.flUiState
                .map { it.tRecipe }
                .distinctUntilChangedBy { it?.sTitle }
                .collectLatest { tRecipe ->
                    if (tRecipe == null || tRecipe.sImageUrl != null) return@collectLatest
                    when (val cOutcome = cSearch.findImage(tRecipe.sTitle)) {
                        is Outcome.Success -> cOutcome.cValue?.let { sUrl ->
                            cState.setImage(sForTitle = tRecipe.sTitle, sUrl = sUrl)
                        }
                        is Outcome.Failure ->
                            cLogger.info("photo") { "event=photo_search_failed reason=${cOutcome.enReason}" }
                    }
                }
        }
    }

    /**
     * Only voice starts the radio, so this begins with the voice. The radio goes silent while Sous listens, thinks
     * or speaks, so the mic does not hear it, and while an alarm rings, so the alarm is heard.
     */
    private fun holdMusicWhileBusy(cVoice: VoiceController) {
        cAppScope.launch {
            combine(cVoice.flUiState, cTimersState.flAnyDone) { tUi, blAnyDone ->
                tUi.enVoice != VoiceState.IDLE || blAnyDone
            }
                .distinctUntilChanged()
                .collect { blHeld -> cMusic.hold(blHeld) }
        }
    }

    /**
     * Rings while a finished timer waits for "Pronto", whatever screen is showing. Runs for the whole process;
     * the signal wakes once per timer end, so it costs nothing while timers count down.
     */
    fun startAlarm() {
        cAppScope.launch {
            cTimersState.flAnyDone.collect { blAnyDone ->
                val cOutcome = if (blAnyDone) cAlarm.start() else cAlarm.stop()
                if (cOutcome is Outcome.Failure) {
                    cLogger.warn("alarm") { "event=alarm_failed ringing=$blAnyDone reason=${cOutcome.enReason}" }
                }
            }
        }
    }
}

class SousApplication : Application() {
    val cContainer: AppContainer by lazy {
        AppContainer(
            blIsDebuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            blForceAppTracing = BuildConfig.FORCE_APP_TRACING,
            cFilesDir = filesDir,
            cAppContext = this,
        )
    }

    override fun onCreate() {
        super.onCreate()
        cContainer.cCrashJournal.install()
        cContainer.startAlarm()
    }
}
