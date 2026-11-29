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
        return guarded {
            cNew.play()
            cTrack = cNew
        }
    }

    override suspend fun write(baPcm: ByteArray): Outcome<Unit> = withContext(cDispatcher) {
        val cOpen = cTrack ?: return@withContext Outcome.Failure(FailureReason.UNAVAILABLE)
        // Blocking mode waits for room in the buffer, which is what paces the caller.
        val iWritten = cOpen.write(baPcm, 0, baPcm.size, AudioTrack.WRITE_BLOCKING)
        if (iWritten < 0) Outcome.Failure(FailureReason.UNAVAILABLE) else Outcome.Success(Unit)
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
        // release() stops the track and never throws, whatever the state.
        cTrack?.release()
        cTrack = null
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
