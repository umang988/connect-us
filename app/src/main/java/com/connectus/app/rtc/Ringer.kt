package com.connectus.app.rtc

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Incoming ringtone + vibration, and the "ringing" tone the caller hears. */
class Ringer(context: Context) {
    private val ctx = context.applicationContext
    private val am = ctx.getSystemService(AudioManager::class.java)
    private var ringtone: Ringtone? = null
    private var tone: ToneGenerator? = null
    private var vibrating = false

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= 31) {
            ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun startIncoming() {
        stop()
        val mode = am.ringerMode
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            runCatching {
                val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ringtone = RingtoneManager.getRingtone(ctx, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= 28) isLooping = true
                    play()
                }
            }
        }
        if (mode != AudioManager.RINGER_MODE_SILENT) {
            vibrator?.let {
                vibrating = true
                it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 700), 0))
            }
        }
    }

    fun startRingback() {
        stop()
        runCatching {
            tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60).apply {
                startTone(ToneGenerator.TONE_SUP_RINGTONE)
            }
        }
    }

    fun stop() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { tone?.stopTone(); tone?.release() }
        tone = null
        if (vibrating) {
            vibrating = false
            runCatching { vibrator?.cancel() }
        }
    }
}
