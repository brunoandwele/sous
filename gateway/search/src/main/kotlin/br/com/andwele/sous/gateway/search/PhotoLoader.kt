package br.com.andwele.sous.gateway.search

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads a photo and decodes it small: a 4000 px JPEG decoded whole would take 64 MB of a 2 GB tablet. The HTTP
 * cache in [cCacheDir] keeps a reopened recipe from downloading its photo again.
 */
class PhotoLoader(
    cCacheDir: File,
    private val cClient: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .cache(Cache(cCacheDir, CACHE_BYTES))
        // Android 6 allows cleartext: an https address must not turn into http on the way.
        .followSslRedirects(false)
        .build(),
) {
    suspend fun load(sUrl: String, iMaxSide: Int = MAX_SIDE_PX): Outcome<Bitmap> = withContext(Dispatchers.IO) {
        // sampleSize would never stop halving.
        if (iMaxSide <= 0) return@withContext Outcome.Failure(FailureReason.UNKNOWN)
        try {
            val cRequest = Request.Builder().url(sUrl).build()
            val baPhoto = cClient.newCall(cRequest).await().use { cResponse ->
                val lLength = cResponse.body.contentLength()
                if (!cResponse.isSuccessful || lLength > MAX_DOWNLOAD_BYTES) {
                    return@withContext Outcome.Failure(FailureReason.UNAVAILABLE)
                }
                cResponse.body.byteStream().use { cStream ->
                    cStream.readNBytesCompat(MAX_DOWNLOAD_BYTES.toInt() + 1)
                }
            }
            if (baPhoto.size > MAX_DOWNLOAD_BYTES) return@withContext Outcome.Failure(FailureReason.UNAVAILABLE)
            decodeSmall(baPhoto, iMaxSide)?.let { Outcome.Success(it) } ?: Outcome.Failure(FailureReason.UNKNOWN)
        } catch (eCause: IOException) {
            Outcome.Failure(FailureReason.UNAVAILABLE)
        } catch (eCause: IllegalArgumentException) {
            // OkHttp rejects a malformed URL this way; the URL came from a web search.
            Outcome.Failure(FailureReason.UNKNOWN)
        } catch (eCause: OutOfMemoryError) {
            // A photo is never worth the launcher: the 2 GB tablet shows the recipe without it.
            Outcome.Failure(FailureReason.UNAVAILABLE)
        }
    }
}

/** Reads the size first, then decodes at the largest power-of-two step that keeps both sides ≥ [iMaxSide]. */
internal fun decodeSmall(baPhoto: ByteArray, iMaxSide: Int): Bitmap? {
    val cBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(baPhoto, 0, baPhoto.size, cBounds)
    if (cBounds.outWidth <= 0 || cBounds.outHeight <= 0) return null
    val cOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(cBounds.outWidth, cBounds.outHeight, iMaxSide)
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeByteArray(baPhoto, 0, baPhoto.size, cOptions)
}

/** Largest power of two that still leaves the shorter side at least [iMaxSide], so the photo stays sharp. */
internal fun sampleSize(iWidth: Int, iHeight: Int, iMaxSide: Int): Int {
    var iSample = 1
    while (minOf(iWidth, iHeight) / (iSample * 2) >= iMaxSide) iSample *= 2
    return iSample
}

/** InputStream.readNBytes is Java 11; Android 6 has none of it. */
private fun java.io.InputStream.readNBytesCompat(iLimit: Int): ByteArray {
    val cOut = java.io.ByteArrayOutputStream()
    val baBuffer = ByteArray(BUFFER_BYTES)
    while (cOut.size() < iLimit) {
        val iRead = read(baBuffer, 0, minOf(baBuffer.size, iLimit - cOut.size()))
        if (iRead < 0) break
        cOut.write(baBuffer, 0, iRead)
    }
    return cOut.toByteArray()
}

/** The recipe photo is 16:9 in a column about 500 px wide; 640 keeps it sharp with little memory. */
const val MAX_SIDE_PX = 640
private const val MAX_DOWNLOAD_BYTES = 4L * 1024 * 1024
private const val CACHE_BYTES = 16L * 1024 * 1024
private const val BUFFER_BYTES = 16 * 1024
private const val CALL_TIMEOUT_SECONDS = 20L
