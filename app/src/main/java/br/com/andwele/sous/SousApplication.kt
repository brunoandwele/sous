package br.com.andwele.sous

import android.app.Application
import android.content.pm.ApplicationInfo
import br.com.andwele.sous.core.domain.telemetry.LogLevel
import br.com.andwele.sous.core.domain.telemetry.Logger
import br.com.andwele.sous.core.domain.telemetry.Tracer
import br.com.andwele.sous.core.telemetry.AndroidxTracer
import br.com.andwele.sous.core.telemetry.LogcatLogger

/** Hand-written DI: the only place that picks implementations. Features and gateways receive these by constructor. */
class AppContainer(blIsDebuggable: Boolean, blForceAppTracing: Boolean) {
    val cLogger: Logger = LogcatLogger(enMinLevel = if (blIsDebuggable) LogLevel.DEBUG else LogLevel.WARN)
    val cTracer: Tracer = AndroidxTracer(blForceAppTracing = blForceAppTracing)
}

class SousApplication : Application() {
    val cContainer: AppContainer by lazy {
        AppContainer(
            blIsDebuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            blForceAppTracing = BuildConfig.FORCE_APP_TRACING,
        )
    }
}
