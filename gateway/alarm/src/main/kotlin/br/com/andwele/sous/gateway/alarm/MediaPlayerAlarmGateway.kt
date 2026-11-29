package br.com.andwele.sous.gateway.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.alarm.AlarmGateway
import java.io.IOException

/**
 * Loops the device's alarm sound on the alarm stream, so it follows the alarm volume and plays even when media
 * is muted. On the M10A the default alarm resolves to /system/media/audio/alarms/Alarm_Classic.ogg through the
 * internal media provider. Call from the main thread only.
 */
class MediaPlayerAlarmGateway(private val cContext: Context) : AlarmGateway {
    private var cPlayer: MediaPlayer? = null

    override fun start(): Outcome<Unit> {
        if (cPlayer != null) return Outcome.Success(Unit)
        val cUri = alarmUri() ?: return Outcome.Failure(FailureReason.UNAVAILABLE)
        val cNewPlayer = MediaPlayer()
        return try {
            cNewPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            cNewPlayer.setDataSource(cContext, cUri)
            cNewPlayer.isLooping = true
            // A local ogg of a few kB: preparing synchronously takes milliseconds.
            cNewPlayer.prepare()
            cNewPlayer.start()
            cPlayer = cNewPlayer
            Outcome.Success(Unit)
        } catch (eCause: IOException) {
            failed(cNewPlayer, FailureReason.UNAVAILABLE)
        } catch (eCause: SecurityException) {
            failed(cNewPlayer, FailureReason.UNAVAILABLE)
        } catch (eCause: IllegalArgumentException) {
            failed(cNewPlayer, FailureReason.UNAVAILABLE)
        } catch (eCause: IllegalStateException) {
            failed(cNewPlayer, FailureReason.UNKNOWN)
        }
    }

    override fun stop(): Outcome<Unit> {
        val cCurrent = cPlayer ?: return Outcome.Success(Unit)
        cPlayer = null
        // release() also stops playback and never throws, whatever state the player is in.
        cCurrent.release()
        return Outcome.Success(Unit)
    }

    private fun alarmUri(): Uri? =
        RingtoneManager.getActualDefaultRingtoneUri(cContext, RingtoneManager.TYPE_ALARM)
            ?: Settings.System.DEFAULT_ALARM_ALERT_URI

    private fun failed(cNewPlayer: MediaPlayer, enReason: FailureReason): Outcome<Unit> {
        cNewPlayer.release()
        return Outcome.Failure(enReason)
    }
}
