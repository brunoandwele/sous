package br.com.andwele.sous.feature.settings

import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the screen knows about the Gemini key. The key itself never leaves this class except as its last digits. */
sealed interface KeyStatus {
    data object Loading : KeyStatus
    data object Missing : KeyStatus
    data class Saved(val sTail: String) : KeyStatus
    data object Invalid : KeyStatus
    data object Unavailable : KeyStatus
}

/**
 * Reads, saves and erases the Gemini key through [cSecrets]. Typing happens in the screen; only a plausible key
 * reaches the gateway, so a typo never overwrites a good key.
 */
class SettingsState(
    private val cScope: CoroutineScope,
    private val cSecrets: SecretGateway,
) {
    private val flStatus = MutableStateFlow<KeyStatus>(KeyStatus.Loading)
    val flKeyStatus: StateFlow<KeyStatus> = flStatus.asStateFlow()

    fun load() {
        cScope.launch { flStatus.value = statusOf(cSecrets.read(SecretName.GEMINI_API_KEY)) }
    }

    fun save(sInput: String) {
        val sKey = sInput.trim()
        if (!isPlausibleGeminiKey(sKey)) {
            flStatus.value = KeyStatus.Invalid
            return
        }
        cScope.launch {
            flStatus.value = when (cSecrets.write(SecretName.GEMINI_API_KEY, sKey)) {
                is Outcome.Success -> KeyStatus.Saved(sTail = sKey.takeLast(TAIL_LENGTH))
                is Outcome.Failure -> KeyStatus.Unavailable
            }
        }
    }

    fun clear() {
        cScope.launch {
            flStatus.value = when (cSecrets.clear(SecretName.GEMINI_API_KEY)) {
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

/** Google API keys are "AIza" plus 35 URL-safe characters. Anything else is a typo or a pasted sentence. */
internal fun isPlausibleGeminiKey(sKey: String): Boolean =
    sKey.length == KEY_LENGTH && sKey.startsWith(KEY_PREFIX) &&
        sKey.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }

private const val KEY_PREFIX = "AIza"
private const val KEY_LENGTH = 39
private const val TAIL_LENGTH = 4
