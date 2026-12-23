package com.hazem.itqan.salah

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hazem.itqan.R
import com.hazem.itqan.data.Store

/**
 * Plays the adhan, or the sound the reader chose for a prayer, while its notification shows a Stop button. It runs only
 * for the length of the recording. Besides the Stop button, the adhan stops when its notification is swiped away or
 * tapped (which opens the prayer screen), when a volume key is pressed, and when the power button turns the screen off,
 * as an alarm clock does. With the phone on silent or vibrate it stays quiet or vibrates, unless the reader
 * asked for the adhan even then. If the sound can't be played (the file was deleted, say), the notification falls back
 * to Android's own notification sound.
 */
class AdhanService : Service() {
    companion object {
        private const val ACTION_PLAY = "com.hazem.itqan.ADHAN_PLAY"
        private const val ACTION_STOP = "com.hazem.itqan.ADHAN_STOP"

        /** Starts the adhan for prayer [prayer] (0..4) due at [at]; false when Android doesn't allow it now. */
        fun start(context: Context, prayer: Int, at: Long, sound: Uri): Boolean = try {
            ContextCompat.startForegroundService(
                context,
                // The sound goes as text, not as the intent's data: Android stops an app that hands a file:// link to a
                // service in an intent's data.
                Intent(context, AdhanService::class.java).setAction(ACTION_PLAY)
                    .putExtra("prayer", prayer).putExtra("at", at).putExtra("sound", sound.toString()),
            )
            true
        } catch (e: Exception) {
            false
        }

        /** Stops an adhan that is playing, from Itqan's own screen (the alert tapped while it plays). */
        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, AdhanService::class.java).setAction(ACTION_STOP)) }
        }

        /** Stops an adhan that is playing (the Stop button, or swiping the notification away). */
        fun stopIntent(context: Context, prayer: Int): PendingIntent = PendingIntent.getService(
            context, 140 + prayer, Intent(context, AdhanService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var prayer = -1
    private var startedAt = 0L
    private var session: android.media.session.MediaSession? = null
    private var at = 0L
    private var volumeWatch: android.database.ContentObserver? = null
    private var screenOff: android.content.BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || intent == null) {
            finish(fallback = false, why = "stop")
            return START_NOT_STICKY
        }
        // A new adhan replaces one still playing.
        release()
        prayer = intent.getIntExtra("prayer", 0).coerceIn(0, 4)
        startedAt = System.currentTimeMillis()
        at = intent.getLongExtra("at", System.currentTimeMillis())
        val sound = intent.getStringExtra("sound")?.let { Uri.parse(it) }
        try {
            ServiceCompat.startForeground(
                this, SalahAlarms.prayerNotificationId(prayer), notification(playing = true),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (e: Exception) {
            // Android didn't let the adhan play now (a battery saver, say): the prayer's alert comes anyway, with the
            // phone's own notification sound, and Itqan keeps running.
            android.util.Log.w("ItqanAdhan", "adhan not started", e)
            finish(fallback = true, why = "not started")
            return START_NOT_STICKY
        }
        val s = Store.get(this).current.settings.salah
        val am = getSystemService(AudioManager::class.java)
        val quiet = am.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter >
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        if (quiet && !s.adhanWhenSilent) {
            if (am.ringerMode == AudioManager.RINGER_MODE_VIBRATE) vibrate()
            finish(fallback = false, why = "phone silent")
            return START_NOT_STICKY
        }
        if (sound == null || !play(sound)) finish(fallback = true, why = "cannot play")
        return START_NOT_STICKY
    }

    private fun play(sound: Uri): Boolean = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS) finish(fallback = false, why = "focus lost") }
                .build()
            focus = req
            getSystemService(AudioManager::class.java).requestAudioFocus(req)
        }
        player = MediaPlayer().apply {
            setAudioAttributes(attrs)
            setDataSource(this@AdhanService, sound)
            setOnCompletionListener { finish(fallback = false, why = "complete") }
            setOnErrorListener { _, _, _ -> finish(fallback = true, why = "error"); true }
            setOnPreparedListener {
                startedAt = System.currentTimeMillis()
                android.util.Log.i("ItqanAdhan", "playing: ${it.duration} ms")
                it.start()
                watchStops()
            }
            prepareAsync()
        }
        true
    } catch (e: Exception) {
        false
    }

    /**
     * While the adhan plays: a volume key or the power button turning the screen off stops it. A volume key is seen as a
     * change of a stream's volume, which Android records in its settings. Without more, Android sends the keys to the ring
     * volume, and only shows its volume panel on the first press because the ring stream isn't playing, so it took two
     * presses; a media session that plays on the alarm stream ([volumeKeys]) sends the keys to the alarm volume, which
     * is playing, so the first press changes it and stops the adhan.
     */
    private fun watchStops() {
        if (session == null) session = runCatching { volumeKeys() }.onFailure { android.util.Log.w("ItqanAdhan", "no media session", it) }.getOrNull()
        if (volumeWatch == null) {
            // Only a real change of a volume counts, not any other setting that changes meanwhile (at full volume a key
            // pressed up changes nothing, and then the other ways stop the adhan).
            val am = getSystemService(AudioManager::class.java)
            val streams = intArrayOf(AudioManager.STREAM_ALARM, AudioManager.STREAM_RING, AudioManager.STREAM_MUSIC,
                AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)
            val before = streams.map { am.getStreamVolume(it) }
            android.util.Log.i("ItqanAdhan", "watching volumes $before")
            val w = object : android.database.ContentObserver(android.os.Handler(mainLooper)) {
                override fun onChange(selfChange: Boolean) {
                    val now = streams.map { am.getStreamVolume(it) }
                    android.util.Log.i("ItqanAdhan", "settings changed: volumes $before -> $now")
                    if (now != before) {
                        // The press only stops the adhan: each volume goes back to what it was, so the next adhan
                        // isn't a step quieter.
                        streams.forEachIndexed { i, st -> if (now[i] != before[i]) runCatching { am.setStreamVolume(st, before[i], 0) } }
                        finish(fallback = false, why = "volume key")
                    }
                }
            }
            contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, w)
            volumeWatch = w
        }
        if (screenOff == null) {
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = finish(fallback = false, why = "screen off")
            }
            ContextCompat.registerReceiver(this, r, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            screenOff = r
        }
    }

    private fun volumeKeys(): android.media.session.MediaSession = android.media.session.MediaSession(this, "ItqanAdhan").apply {
        // Local playback on the alarm stream: a volume key then changes the alarm volume, which is playing, so Android
        // changes it on the first press, and the change stops the adhan (see [watchStops]).
        setPlaybackToLocal(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        )
        setPlaybackState(
            android.media.session.PlaybackState.Builder()
                .setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f)
                .setActions(android.media.session.PlaybackState.ACTION_STOP)
                .build(),
        )
        setCallback(object : android.media.session.MediaSession.Callback() {
            override fun onStop() = finish(fallback = false, why = "media stop")
        })
        isActive = true
        android.util.Log.i("ItqanAdhan", "volume keys go to the alarm volume")
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(android.os.VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 300, 500), -1))
    }

    private fun notification(playing: Boolean): Notification {
        val n = SalahAlarms.prayerNotification(
            this,
            if (playing) SalahAlarms.CHANNEL_PRAYER_ADHAN else SalahAlarms.CHANNEL_PRAYER_SILENT,
            prayer, java.time.Instant.ofEpochMilli(at),
        )
        if (playing) {
            n.addAction(0, getString(R.string.adhan_stop), stopIntent(this, prayer))
                .setDeleteIntent(stopIntent(this, prayer))
                .setContentIntent(SalahAlarms.openIntent(this, "salah", SalahAlarms.prayerNotificationId(prayer), stopAdhan = true))
                .setOngoing(true)
                .setTimeoutAfter(0)
                // Shown at once, as a pop-up, not after Android's usual short wait for a service's notification.
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return n.build()
    }

    @Synchronized
    private fun finish(fallback: Boolean, why: String) {
        val had = prayer >= 0
        // One line in the log, for the screen checks: how the adhan ended and after how long.
        if (had) android.util.Log.i("ItqanAdhan", "finished: $why after ${System.currentTimeMillis() - startedAt} ms")
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (had) {
            // The prayer's notification stays, quiet; or, if the chosen sound couldn't play, with Android's own sound.
            val n = if (fallback) SalahAlarms.prayerNotification(this, SalahAlarms.CHANNEL_PRAYER, prayer, java.time.Instant.ofEpochMilli(at))
            else SalahAlarms.prayerNotification(this, SalahAlarms.CHANNEL_PRAYER_SILENT, prayer, java.time.Instant.ofEpochMilli(at))
            if (SalahAlarms.allowedToNotify(this)) {
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(this).notify(SalahAlarms.prayerNotificationId(prayer), n.build())
            }
        }
        prayer = -1
        stopSelf()
    }

    private fun release() {
        session?.let { runCatching { it.isActive = false; it.release() } }
        session = null
        volumeWatch?.let { contentResolver.unregisterContentObserver(it) }
        volumeWatch = null
        screenOff?.let { runCatching { unregisterReceiver(it) } }
        screenOff = null
        player?.runCatching { stop() }
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }
}
