package br.com.andwele.sous.gateway.keystore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts each secret with its own AES-256/GCM key that never leaves the Android keystore (API 23+), and keeps
 * only the IV and ciphertext in [cDir]. Pass a folder under `Context.noBackupFilesDir`: the ciphertext is useless
 * on another device, so it must never reach a backup. No user authentication is required, because the kiosk has
 * no lock screen.
 *
 * Nothing here is logged: the caller gets an [Outcome] and decides what an event without the value looks like.
 */
class KeystoreSecretGateway(
    private val cDir: File,
    private val cDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SecretGateway {
    private val cMutex = Mutex()

    override suspend fun read(enName: SecretName): Outcome<String?> = guarded {
        val cFile = blobFile(enName)
        val baBlob = try {
            cFile.readFully()
        } catch (eCause: FileNotFoundException) {
            return@guarded Outcome.Success(null)
        }
        try {
            val cKey = existingKey(alias(enName)) ?: throw UnrecoverableKeyException("key missing")
            Outcome.Success(decrypt(cKey = cKey, baBlob = baBlob))
        } catch (eCause: GeneralSecurityException) {
            if (!eCause.meansLost()) throw eCause
            // The key was wiped (factory reset of the keystore, OS update) or the file is damaged: ask again.
            erase(enName)
            Outcome.Success(null)
        }
    }

    override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = guarded {
        val sAlias = alias(enName)
        val cKey = existingKey(sAlias) ?: newKey(sAlias)
        val baBlob = encrypt(cKey = cKey, baPlain = sValue.toByteArray(Charsets.UTF_8))
        cDir.mkdirs()
        val cFile = blobFile(enName)
        val cStream = cFile.startWrite()
        try {
            cStream.write(baBlob)
            cFile.finishWrite(cStream)
        } catch (eCause: IOException) {
            cFile.failWrite(cStream)
            throw eCause
        }
        Outcome.Success(Unit)
    }

    override suspend fun clear(enName: SecretName): Outcome<Unit> = guarded {
        erase(enName)
        Outcome.Success(Unit)
    }

    /** One call at a time, off the main thread; expected keystore and disk failures become values. */
    private suspend fun <T> guarded(fnBlock: () -> Outcome<T>): Outcome<T> = withContext(cDispatcher) {
        cMutex.withLock {
            try {
                fnBlock()
            } catch (eCause: GeneralSecurityException) {
                Outcome.Failure(FailureReason.UNAVAILABLE)
            } catch (eCause: IOException) {
                Outcome.Failure(FailureReason.UNAVAILABLE)
            } catch (eCause: ProviderException) {
                // Thrown by the keystore daemon itself, for example while it is still starting after boot.
                Outcome.Failure(FailureReason.UNAVAILABLE)
            }
        }
    }

    private fun erase(enName: SecretName) {
        blobFile(enName).delete()
        keyStore().deleteEntry(alias(enName))
    }

    private fun blobFile(enName: SecretName) = AtomicFile(File(cDir, "${enName.name.lowercase()}.bin"))

    private fun alias(enName: SecretName) = "sous.secret.${enName.name.lowercase()}"

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun existingKey(sAlias: String): SecretKey? = keyStore().getKey(sAlias, null) as SecretKey?

    private fun newKey(sAlias: String): SecretKey {
        val cGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        cGenerator.init(
            KeyGenParameterSpec.Builder(sAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return cGenerator.generateKey()
    }
}

private const val KEYSTORE = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val KEY_BITS = 256
private const val TAG_BITS = 128

/** Blob layout: one byte with the IV length, the IV, then the ciphertext with its GCM tag. */
internal fun encrypt(cKey: SecretKey, baPlain: ByteArray): ByteArray {
    // The keystore picks a fresh random IV and refuses one from the caller.
    val cCipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, cKey) }
    val baIv = cCipher.iv
    return byteArrayOf(baIv.size.toByte()) + baIv + cCipher.doFinal(baPlain)
}

internal fun decrypt(cKey: SecretKey, baBlob: ByteArray): String {
    val iIvSize = baBlob.firstOrNull()?.toInt() ?: throw BadPaddingException("empty blob")
    if (iIvSize <= 0 || baBlob.size <= 1 + iIvSize) throw BadPaddingException("short blob")
    val cCipher = Cipher.getInstance(TRANSFORMATION).apply {
        init(Cipher.DECRYPT_MODE, cKey, GCMParameterSpec(TAG_BITS, baBlob, 1, iIvSize))
    }
    return String(cCipher.doFinal(baBlob, 1 + iIvSize, baBlob.size - 1 - iIvSize), Charsets.UTF_8)
}

/**
 * The secret cannot come back: the key is gone or invalidated, or the blob was tampered with or cut short.
 * AEADBadTagException extends BadPaddingException; KeyPermanentlyInvalidatedException extends InvalidKeyException.
 */
private fun GeneralSecurityException.meansLost(): Boolean =
    this is UnrecoverableKeyException || this is InvalidKeyException || this is BadPaddingException
