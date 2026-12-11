package com.hazem.itqan.recite

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.hazem.itqan.data.AlertStrength

/**
 * Tells the reciter about a mistake the moment it is caught: a vibration and a tone, each of which can be turned off in
 * Settings, at the strength chosen there. Alerts closer together than [GAP_MS] are merged, so a burst of events gives one
 * alert.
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
    private var toneFor: AlertStrength? = null
    private var last = 0L

    /** Returns true when an alert went out (false when merged into the one just before). */
    fun fire(vibrate: Boolean, sound: Boolean, strength: AlertStrength): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - last < GAP_MS) return false
        last = now
        if (vibrate) vibrate(strength)
        if (sound) beep(strength)
        return true
    }

    private fun vibrate(strength: AlertStrength) {
        val v = vibrator ?: return
        runCatching {
            if (!v.hasVibrator()) return
            val effect = when (strength) {
                AlertStrength.SOFT ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    else VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE)
                AlertStrength.MEDIUM ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                    else VibrationEffect.createWaveform(longArrayOf(0, 50, 70, 50), -1)
                // Two long, full-strength pulses: felt even with the phone on a table or in a pocket.
                AlertStrength.STRONG ->
                    if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(longArrayOf(0, 110, 80, 110), intArrayOf(0, 255, 0, 255), -1)
                    else VibrationEffect.createWaveform(longArrayOf(0, 110, 80, 110), -1)
            }
            v.vibrate(effect)
        }
    }

    private fun beep(strength: AlertStrength) {
        runCatching {
            if (toneFor != strength) {
                tone?.release()
                tone = null
            }
            val t = tone ?: ToneGenerator(stream(strength), volume(strength)).also {
                tone = it
                toneFor = strength
            }
            when (strength) {
                AlertStrength.STRONG -> t.startTone(ToneGenerator.TONE_PROP_BEEP2, 260)
                else -> t.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
            }
        }
    }

    fun release() {
        runCatching { tone?.release() }
        tone = null
        toneFor = null
    }

    private companion object {
        const val GAP_MS = 600L

        /** Strong uses the alarm volume, so a phone with its media volume down still beeps clearly. */
        fun stream(s: AlertStrength) = if (s == AlertStrength.STRONG) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC

        /** Percent of that stream's volume. */
        fun volume(s: AlertStrength) = when (s) {
            AlertStrength.SOFT -> 35
            AlertStrength.MEDIUM -> 70
            AlertStrength.STRONG -> 100
        }
    }
}
