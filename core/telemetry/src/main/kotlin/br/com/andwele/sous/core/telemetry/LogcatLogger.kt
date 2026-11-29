package br.com.andwele.sous.core.telemetry

import android.util.Log
import br.com.andwele.sous.core.domain.telemetry.LogLevel
import br.com.andwele.sous.core.domain.telemetry.Logger

// Android 6 rejects tags longer than 23 characters in Log.isLoggable.
private const val MAX_TAG_LENGTH = 23

internal fun logcatTag(sModule: String): String = "Sous/$sModule".take(MAX_TAG_LENGTH)

/** Writes to Logcat with the tag `Sous/<module>`. Release builds strip every call (see the app keep rules). */
class LogcatLogger(private val enMinLevel: LogLevel) : Logger {

    override fun isLoggable(enLevel: LogLevel): Boolean = enLevel >= enMinLevel

    override fun write(enLevel: LogLevel, sModule: String, sMessage: String, eCause: Throwable?) {
        val sTag = logcatTag(sModule)
        when (enLevel) {
            LogLevel.DEBUG -> Log.d(sTag, sMessage, eCause)
            LogLevel.INFO -> Log.i(sTag, sMessage, eCause)
            LogLevel.WARN -> Log.w(sTag, sMessage, eCause)
            LogLevel.ERROR -> Log.e(sTag, sMessage, eCause)
        }
    }
}
