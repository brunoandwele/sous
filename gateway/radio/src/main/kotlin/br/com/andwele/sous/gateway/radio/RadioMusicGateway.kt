package br.com.andwele.sous.gateway.radio

import android.media.AudioAttributes
import android.media.MediaPlayer
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.music.MusicGateway
import br.com.andwele.sous.core.domain.music.MusicHold
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Internet radio: Radio Browser finds the stations and the platform MediaPlayer streams them on the media stream.
 * The player and its callbacks live on the main thread. Streams use the system CA store, which on the M10A holds
 * the modern roots from the kitchenhub module.
 */
class RadioMusicGateway(
    private val cClient: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build(),
) : MusicGateway {
    private var cPlayer: MediaPlayer? = null
    private var enHold = MusicHold.NONE

    /** For the instrumented test: whether a stream is actually playing now. */
    internal val blIsPlaying: Boolean get() = cPlayer?.isPlaying == true

    override suspend fun play(sQuery: String): Outcome<String?> = withContext(Dispatchers.Main.immediate) {
        val lsStations = try {
            withContext(Dispatchers.IO) { find(sQuery) }
        } catch (eCause: IOException) {
            return@withContext Outcome.Failure(FailureReason.UNAVAILABLE)
        } catch (eCause: JSONException) {
            return@withContext Outcome.Failure(FailureReason.UNKNOWN)
        }
        stop()
        // A listed station can still be down or slow: try a few before giving up.
        for (tStation in lsStations.take(MAX_STATIONS_TRIED)) {
            val cStarted = withTimeoutOrNull(PREPARE_TIMEOUT_MS) { prepared(tStation.sUrl) } ?: continue
            // Another play may have prepared its own player meanwhile: the last one to start wins.
            stop()
            cPlayer = cStarted
            try {
                applyVolume()
                cStarted.start()
            } catch (eCause: IllegalStateException) {
                stop()
                continue
            }
            return@withContext Outcome.Success(tStation.sName)
        }
        Outcome.Success(null)
    }

    override fun stop(): Outcome<Unit> {
        val cCurrent = cPlayer ?: return Outcome.Success(Unit)
        cPlayer = null
        // release() also stops playback and never throws, whatever state the player is in.
        cCurrent.release()
        return Outcome.Success(Unit)
    }

    override fun hold(enHold: MusicHold): Outcome<Unit> {
        this.enHold = enHold
        applyVolume()
        return Outcome.Success(Unit)
    }

    /** Lowered rather than paused: a live stream paused for a minute often does not come back. */
    private fun applyVolume() {
        val fVolume = holdVolume(enHold)
        cPlayer?.setVolume(fVolume, fVolume)
    }

    private suspend fun find(sQuery: String): List<Station> = RadioBrowser.searchUrls(sQuery)
        .flatMap { cUrl -> RadioBrowser.stations(get(cUrl)) }
        .distinctBy { it.sUrl }

    private suspend fun get(cUrl: HttpUrl): String {
        val cRequest = Request.Builder().url(cUrl).header("User-Agent", USER_AGENT).build()
        return cClient.newCall(cRequest).await().use { cResponse ->
            if (!cResponse.isSuccessful) throw IOException("HTTP ${cResponse.code}")
            cResponse.body.string()
        }
    }

    /** A player that finished preparing [sUrl], or null when the stream failed. Released if the wait is cancelled. */
    private suspend fun prepared(sUrl: String): MediaPlayer? = suspendCancellableCoroutine { cContinuation ->
        val cNewPlayer = MediaPlayer()
        cContinuation.invokeOnCancellation { cNewPlayer.release() }
        cNewPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        cNewPlayer.setOnPreparedListener {
            if (cContinuation.isActive) cContinuation.resume(it) { _, cUnused, _ -> cUnused.release() } else it.release()
        }
        cNewPlayer.setOnErrorListener { cFailed, _, _ ->
            cFailed.release()
            if (cPlayer === cFailed) cPlayer = null
            if (cContinuation.isActive) cContinuation.resume(null)
            true
        }
        try {
            cNewPlayer.setDataSource(sUrl)
            cNewPlayer.prepareAsync()
        } catch (eCause: IOException) {
            giveUp(cNewPlayer, cContinuation)
        } catch (eCause: IllegalArgumentException) {
            giveUp(cNewPlayer, cContinuation)
        } catch (eCause: IllegalStateException) {
            giveUp(cNewPlayer, cContinuation)
        } catch (eCause: SecurityException) {
            giveUp(cNewPlayer, cContinuation)
        }
    }

    private fun giveUp(cFailed: MediaPlayer, cContinuation: CancellableContinuation<MediaPlayer?>) {
        cFailed.release()
        if (cContinuation.isActive) cContinuation.resume(null)
    }
}

/** Waits without blocking a thread, and cancels the HTTP call when the caller is cancelled. */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cContinuation ->
    cContinuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                cContinuation.resume(response) { _, cUnread, _ -> cUnread.close() }
            }

            override fun onFailure(call: Call, e: IOException) {
                cContinuation.resumeWithException(e)
            }
        },
    )
}

/** Radio Browser asks clients to name themselves; no version or device detail goes with it. */
private const val USER_AGENT = "Sous"
private const val CALL_TIMEOUT_SECONDS = 10L
private const val MAX_STATIONS_TRIED = 3
private const val PREPARE_TIMEOUT_MS = 8_000L

/**
 * Player volume for each hold. Ducked keeps the music audible under the voice. Whether the mic still hears it at
 * this level has not been measured on the tablet.
 */
internal fun holdVolume(enHold: MusicHold): Float = when (enHold) {
    MusicHold.NONE -> 1f
    MusicHold.DUCKED -> DUCKED_VOLUME
    MusicHold.SILENT -> 0f
}

private const val DUCKED_VOLUME = 0.15f
