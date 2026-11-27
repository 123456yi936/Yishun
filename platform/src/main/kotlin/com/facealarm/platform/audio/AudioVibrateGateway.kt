package com.facealarm.platform.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AudioVibrateGateway(
    private val context: Context,
) {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var pausedByFocusLoss = false

    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                pausedByFocusLoss = true
                pause()
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByFocusLoss) {
                    pausedByFocusLoss = false
                    resume()
                }
            }

            else -> Unit
        }
    }

    var isPlaying: Boolean = false
        private set

    fun start(): Boolean {
        if (isPlaying && player?.isPlaying == true) return true
        requestFocus()
        val ok = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
            startVibration()
            isPlaying = true
        }.isSuccess
        return ok
    }

    fun pause() {
        runCatching { player?.pause() }
        runCatching { vibrator?.cancel() }
    }

    fun resume() {
        requestFocus()
        runCatching { player?.start() }
        startVibration()
    }

    fun stop() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        runCatching { audioManager?.abandonAudioFocus(focusListener) }
        isPlaying = false
    }

    private fun requestFocus() {
        runCatching {
            audioManager?.requestAudioFocus(
                focusListener,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
    }

    private fun startVibration() {
        val v = vibrator ?: resolveVibrator().also { vibrator = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600), 0))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(longArrayOf(0, 600, 400, 600), 0)
        }
    }

    private fun resolveVibrator(): Vibrator {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }
}