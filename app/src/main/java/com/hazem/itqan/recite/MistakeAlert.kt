package com.hazem.itqan.recite

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tells the reciter about a mistake the moment it is caught: a short vibration and a quiet tone, each of which can be
 * turned off in Settings. Alerts closer together than [GAP_MS] are merged, so a burst of events gives one alert.
 */
class MistakeAlert(context: Context) {
    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }.getOrNull()

    private var tone: ToneGenerator? = null
    private var last = 0L

    fun fire(vibrate: Boolean, sound: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (now - last < GAP_MS) return
        last = now
        if (vibrate) vibrate()
        if (sound) beep()
    }

    private fun vibrate() {
        val v = vibrator ?: return
        runCatching {
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
            } else {
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 40, 70, 40), -1))
            }
        }
    }

    private fun beep() {
        runCatching {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME).also { tone = it }
            t.startTone(ToneGenerator.TONE_PROP_BEEP, TONE_MS)
        }
    }

    fun release() {
        runCatching { tone?.release() }
        tone = null
    }

    private companion object {
        const val GAP_MS = 600L
        /** Percent of the media volume: soft, so it doesn't drown the recitation. */
        const val VOLUME = 35
        const val TONE_MS = 120
    }
}
