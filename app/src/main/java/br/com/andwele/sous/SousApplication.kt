package br.com.andwele.sous

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import br.com.andwele.sous.core.domain.telemetry.LogLevel
import br.com.andwele.sous.core.domain.telemetry.Logger
import br.com.andwele.sous.core.domain.telemetry.Tracer
import br.com.andwele.sous.core.telemetry.AndroidxTracer
import br.com.andwele.sous.core.telemetry.CrashJournal
import br.com.andwele.sous.core.telemetry.LogcatLogger
import br.com.andwele.sous.feature.home.HomeState
import br.com.andwele.sous.feature.home.TimersState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.Locale
import java.util.TimeZone

/** Hand-written DI: the only place that picks implementations. Features and gateways receive these by constructor. */
class AppContainer(blIsDebuggable: Boolean, blForceAppTracing: Boolean, cFilesDir: File) {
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
}

class SousApplication : Application() {
    val cContainer: AppContainer by lazy {
        AppContainer(
            blIsDebuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            blForceAppTracing = BuildConfig.FORCE_APP_TRACING,
            cFilesDir = filesDir,
        )
    }

    override fun onCreate() {
        super.onCreate()
        cContainer.cCrashJournal.install()
    }
}
