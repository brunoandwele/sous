package br.com.andwele.sous.gateway.speaker

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.voice.LIVE_OUTPUT_SAMPLE_RATE_HZ
import br.com.andwele.sous.core.domain.voice.SpeakerGateway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A streaming [AudioTrack]. Media usage, not voice communication: on Android 6 the volume keys only reach the
 * voice-call stream during a call, and the cook must be able to turn Sous up. The mic stays closed while Sous
 * speaks (see the voice feature), so the echo canceller does not need this stream as its reference.
 */
class AudioTrackSpeakerGateway(
    private val cDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SpeakerGateway {
    // Written by open and close on the caller's thread, read by write on cDispatcher.
    @Volatile
    private var cTrack: AudioTrack? = null

    // Held by a write for as long as it is inside the track, so close never releases it under a native call.
    private val cWriteLock = Any()

    override fun open(): Outcome<Unit> {
        close()
        val iMinBytes = AudioTrack.getMinBufferSize(LIVE_OUTPUT_SAMPLE_RATE_HZ, CHANNEL, ENCODING)
        if (iMinBytes <= 0) return Outcome.Failure(FailureReason.UNAVAILABLE)
        val cNew = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(LIVE_OUTPUT_SAMPLE_RATE_HZ)
                        .setChannelMask(CHANNEL)
                        .setEncoding(ENCODING)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(iMinBytes, BUFFER_BYTES))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (eCause: UnsupportedOperationException) {
            return Outcome.Failure(FailureReason.UNAVAILABLE)
        }
        if (cNew.state != AudioTrack.STATE_INITIALIZED) {
            cNew.release()
            return Outcome.Failure(FailureReason.UNAVAILABLE)
        }
        val cStarted = guarded { cNew.play() }
        if (cStarted is Outcome.Success) cTrack = cNew else cNew.release()
        return cStarted
    }

    override suspend fun write(baPcm: ByteArray): Outcome<Unit> = withContext(cDispatcher) {
        synchronized(cWriteLock) { writeBlocking(baPcm) }
    }

    private fun writeBlocking(baPcm: ByteArray): Outcome<Unit> {
        val cOpen = cTrack ?: return Outcome.Failure(FailureReason.UNAVAILABLE)
        // Blocking mode waits for room in the buffer, which is what paces the caller.
        var iWritten = AudioTrack.ERROR
        val cDone = guarded { iWritten = cOpen.write(baPcm, 0, baPcm.size, AudioTrack.WRITE_BLOCKING) }
        return if (cDone is Outcome.Success && iWritten < 0) Outcome.Failure(FailureReason.UNAVAILABLE) else cDone
    }

    override fun flush(): Outcome<Unit> = guarded {
        // pause() also releases a write blocked on a full buffer; flush() only works on a paused track.
        cTrack?.run {
            pause()
            flush()
            play()
        }
    }

    override fun close(): Outcome<Unit> {
        val cOld = cTrack ?: return Outcome.Success(Unit)
        cTrack = null
        // A paused track never blocks: a write that is waiting for room returns now, and one that starts late too.
        guarded { cOld.pause() }
        // release() stops the track and never throws, whatever the state.
        synchronized(cWriteLock) { cOld.release() }
        return Outcome.Success(Unit)
    }

    /** The track throws IllegalStateException when the audio server dropped it, as after a media server restart. */
    private fun guarded(fnBlock: () -> Unit): Outcome<Unit> = try {
        fnBlock()
        Outcome.Success(Unit)
    } catch (eCause: IllegalStateException) {
        Outcome.Failure(FailureReason.UNAVAILABLE)
    }
}

private const val CHANNEL = AudioFormat.CHANNEL_OUT_MONO
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
private const val BYTES_PER_SAMPLE = 2

/** 200 ms: enough to ride out a late network packet, short enough that an interruption is heard at once. */
private const val BUFFER_BYTES = LIVE_OUTPUT_SAMPLE_RATE_HZ / 5 * BYTES_PER_SAMPLE
