package br.com.andwele.sous.feature.settings

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the screen knows about one key. The key itself never leaves [KeyField] except as its last digits. */
sealed interface KeyStatus {
    data object Loading : KeyStatus
    data object Missing : KeyStatus
    data class Saved(val sTail: String) : KeyStatus
    data object Invalid : KeyStatus
    data object Unavailable : KeyStatus
}

/**
 * Reads, saves and erases one secret through [cSecrets]. Typing happens in the screen; only a key that
 * [fnIsPlausible] accepts reaches the gateway, so a typo never overwrites a good key.
 */
class KeyField internal constructor(
    private val cScope: CoroutineScope,
    private val cSecrets: SecretGateway,
    private val enName: SecretName,
    private val fnIsPlausible: (String) -> Boolean,
) {
    private val flStatus = MutableStateFlow<KeyStatus>(KeyStatus.Loading)
    val flKeyStatus: StateFlow<KeyStatus> = flStatus.asStateFlow()

    fun load() {
        cScope.launch { flStatus.value = statusOf(cSecrets.read(enName)) }
    }

    fun save(sInput: String) {
        val sKey = sInput.trim()
        if (!fnIsPlausible(sKey)) {
            flStatus.value = KeyStatus.Invalid
            return
        }
        cScope.launch {
            flStatus.value = when (cSecrets.write(enName, sKey)) {
                is Outcome.Success -> KeyStatus.Saved(sTail = sKey.takeLast(TAIL_LENGTH))
                is Outcome.Failure -> KeyStatus.Unavailable
            }
        }
    }

    fun clear() {
        cScope.launch {
            flStatus.value = when (cSecrets.clear(enName)) {
                is Outcome.Success -> KeyStatus.Missing
                is Outcome.Failure -> KeyStatus.Unavailable
            }
        }
    }

    private fun statusOf(cOutcome: Outcome<String?>): KeyStatus = when (cOutcome) {
        is Outcome.Success -> cOutcome.cValue?.let { KeyStatus.Saved(sTail = it.takeLast(TAIL_LENGTH)) }
            ?: KeyStatus.Missing
        is Outcome.Failure -> KeyStatus.Unavailable
    }
}

/** The keys typed on the tablet: Gemini for the voice, Tavily for web searches. */
class SettingsState(cScope: CoroutineScope, cSecrets: SecretGateway) {
    val cGeminiKey = KeyField(
        cScope = cScope,
        cSecrets = cSecrets,
        enName = SecretName.GEMINI_API_KEY,
        fnIsPlausible = ::isPlausibleGeminiKey,
    )
    val cSearchKey = KeyField(
        cScope = cScope,
        cSecrets = cSecrets,
        enName = SecretName.TAVILY_API_KEY,
        fnIsPlausible = ::isPlausibleTavilyKey,
    )

    fun load() {
        cGeminiKey.load()
        cSearchKey.load()
    }
}

/**
 * Two shapes: standard keys are "AIza" plus 35 URL-safe characters; auth keys, the only kind AI Studio has created
 * since May 2026, are "AQ." plus a token whose length is not documented. Anything else is a typo or a pasted sentence.
 */
internal fun isPlausibleGeminiKey(sKey: String): Boolean = when {
    sKey.startsWith(STANDARD_KEY_PREFIX) -> sKey.length == STANDARD_KEY_LENGTH && sKey.all(::isUrlSafe)
    sKey.startsWith(AUTH_KEY_PREFIX) -> sKey.length >= AUTH_KEY_MIN_LENGTH && sKey.all { isUrlSafe(it) || it == '.' }
    else -> false
}

/** Tavily documents only the "tvly-" prefix; the rest is URL-safe and its length is not documented. */
internal fun isPlausibleTavilyKey(sKey: String): Boolean =
    sKey.startsWith(TAVILY_KEY_PREFIX) && sKey.length >= TAVILY_KEY_MIN_LENGTH && sKey.all(::isUrlSafe)

private fun isUrlSafe(chValue: Char): Boolean =
    chValue in 'A'..'Z' || chValue in 'a'..'z' || chValue in '0'..'9' || chValue == '-' || chValue == '_'

private const val STANDARD_KEY_PREFIX = "AIza"
private const val STANDARD_KEY_LENGTH = 39
private const val AUTH_KEY_PREFIX = "AQ."

/** Real auth keys are about 50 characters; 20 still catches a half-pasted one. */
private const val AUTH_KEY_MIN_LENGTH = 20
private const val TAVILY_KEY_PREFIX = "tvly-"

/** Real Tavily keys are well over 30 characters; 20 still catches a half-pasted one. */
private const val TAVILY_KEY_MIN_LENGTH = 20
private const val TAIL_LENGTH = 4
