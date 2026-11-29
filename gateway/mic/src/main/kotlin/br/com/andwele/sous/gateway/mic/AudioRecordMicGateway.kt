package br.com.andwele.sous.gateway.mic

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.voice.MIC_FRAME_MS
import br.com.andwele.sous.core.domain.voice.MIC_SAMPLE_RATE_HZ
import br.com.andwele.sous.core.domain.voice.MicEvent
import br.com.andwele.sous.core.domain.voice.MicGateway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/**
 * Records with [MediaRecorder.AudioSource.VOICE_COMMUNICATION]: on the M10A that source turns on MTK speech
 * enhancement (echo cancellation and noise suppression) for its single microphone, so Sous can hear the cook while
 * it is speaking. The blocking reads run on [cDispatcher], one frame of [MIC_FRAME_MS] at a time.
 */
class AudioRecordMicGateway(
    private val cDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MicGateway {

    override fun capture(): Flow<MicEvent> = flow {
        val cRecord = openRecord()
        if (cRecord == null) {
            emit(MicEvent.Failed(FailureReason.UNAVAILABLE))
            return@flow
        }
        try {
            cRecord.startRecording()
            if (cRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                // Another app holds the microphone.
                emit(MicEvent.Failed(FailureReason.UNAVAILABLE))
                return@flow
            }
            while (currentCoroutineContext().isActive) {
                val baFrame = ByteArray(FRAME_BYTES)
                val iRead = cRecord.readFully(baFrame)
                if (iRead < 0) {
                    emit(MicEvent.Failed(FailureReason.UNAVAILABLE))
                    return@flow
                }
                emit(MicEvent.Frame(baPcm = baFrame))
            }
        } catch (eCause: IllegalStateException) {
            emit(MicEvent.Failed(FailureReason.UNKNOWN))
        } finally {
            // release() stops a running recording and never throws, whatever the state.
            cRecord.release()
        }
    }.flowOn(cDispatcher)

    /** Null when the permission is missing or the device refuses the format: both leave the record uninitialized. */
    private fun openRecord(): AudioRecord? {
        val iMinBytes = AudioRecord.getMinBufferSize(MIC_SAMPLE_RATE_HZ, CHANNEL, ENCODING)
        if (iMinBytes <= 0) return null
        val cRecord = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MIC_SAMPLE_RATE_HZ,
                CHANNEL,
                ENCODING,
                maxOf(iMinBytes, FRAME_BYTES * BUFFERED_FRAMES),
            )
        } catch (eCause: IllegalArgumentException) {
            return null
        }
        if (cRecord.state == AudioRecord.STATE_INITIALIZED) return cRecord
        cRecord.release()
        return null
    }
}

/** Fills the whole frame; a short read on API 23 only means the driver delivered less this time. */
private fun AudioRecord.readFully(baFrame: ByteArray): Int {
    var iFilled = 0
    while (iFilled < baFrame.size) {
        val iRead = read(baFrame, iFilled, baFrame.size - iFilled)
        if (iRead < 0) return iRead
        iFilled += iRead
    }
    return iFilled
}

private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
private const val BYTES_PER_SAMPLE = 2
internal const val FRAME_BYTES = MIC_SAMPLE_RATE_HZ / 1_000 * MIC_FRAME_MS * BYTES_PER_SAMPLE

/** Room for the driver to run ahead while a frame is sent: 400 ms. */
private const val BUFFERED_FRAMES = 4
