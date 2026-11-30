package br.com.andwele.sous.core.domain.secret

import br.com.andwele.sous.core.domain.Outcome

/** The secrets Sous keeps. Each one is typed on the device and never lives in the repository, the APK or a log. */
enum class SecretName { GEMINI_API_KEY, TAVILY_API_KEY }

/**
 * Keeps secrets encrypted on the device. Implementations live in `:gateway:keystore`.
 *
 * Every call may block on the device keystore for hundreds of milliseconds, so the functions suspend and the
 * implementation moves the work off the main thread.
 */
interface SecretGateway {
    /** The stored value, or null when there is none or it can no longer be decrypted (then it is also erased). */
    suspend fun read(enName: SecretName): Outcome<String?>

    /** Replaces the stored value. */
    suspend fun write(enName: SecretName, sValue: String): Outcome<Unit>

    /** Erases the value and its key. Clearing what is not stored changes nothing. */
    suspend fun clear(enName: SecretName): Outcome<Unit>
}
