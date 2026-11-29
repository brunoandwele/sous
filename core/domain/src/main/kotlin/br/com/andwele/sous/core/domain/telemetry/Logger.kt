package br.com.andwele.sous.core.domain.telemetry

enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/**
 * Structured log sink. Messages are `key=value` pairs (`event=wake_word score=0.82`), never audio,
 * transcripts, prompts, Gemini responses, tokens or e-mails. Call sites use the inline extensions below,
 * so a disabled level costs one branch and the message lambda is never built.
 */
interface Logger {
    fun isLoggable(enLevel: LogLevel): Boolean

    fun write(enLevel: LogLevel, sModule: String, sMessage: String, eCause: Throwable?)
}

/**
 * Build-wide switches. They are functions, not `const`, so the release keep rules can pin them to `false`
 * with `-assumevalues` and R8 removes every guarded call site, lambda and string.
 */
object TelemetryFlags {
    @JvmStatic
    fun logsEnabled(): Boolean = true

    @JvmStatic
    fun tracesEnabled(): Boolean = true
}

inline fun Logger.log(
    enLevel: LogLevel,
    sModule: String,
    eCause: Throwable? = null,
    fnMessage: () -> String,
) {
    if (TelemetryFlags.logsEnabled() && isLoggable(enLevel)) {
        write(enLevel = enLevel, sModule = sModule, sMessage = fnMessage(), eCause = eCause)
    }
}

inline fun Logger.debug(sModule: String, fnMessage: () -> String) =
    log(enLevel = LogLevel.DEBUG, sModule = sModule, fnMessage = fnMessage)

inline fun Logger.info(sModule: String, fnMessage: () -> String) =
    log(enLevel = LogLevel.INFO, sModule = sModule, fnMessage = fnMessage)

inline fun Logger.warn(sModule: String, eCause: Throwable? = null, fnMessage: () -> String) =
    log(enLevel = LogLevel.WARN, sModule = sModule, eCause = eCause, fnMessage = fnMessage)

inline fun Logger.error(sModule: String, eCause: Throwable? = null, fnMessage: () -> String) =
    log(enLevel = LogLevel.ERROR, sModule = sModule, eCause = eCause, fnMessage = fnMessage)
