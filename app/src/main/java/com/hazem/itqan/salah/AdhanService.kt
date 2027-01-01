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
 * for the length of the recording, and only the Stop button stops it before the end (Hazem, 24 Dec 2026): a volume key
 * changes the adhan's volume (the alarm volume) and the power button only turns the screen off; tapping the
 * notification opens the prayer screen and the adhan goes on; a notification swiped away comes back at once, so the Stop
 * button stays. Where Android can't show the notification at all (notifications turned off for Itqan), opening Itqan
 * stops the adhan instead ([MainActivity]). Android itself still ends it when another app takes the sound for good
 * (audio focus lost), as before. With the phone on silent or vibrate it stays quiet or vibrates, unless the reader
 * asked for the adhan even then. If the sound can't be played (the file was deleted, say), the notification falls back
 * to Android's own notification sound.
 */
class AdhanService : Service() {
    companion object {
        private const val ACTION_PLAY = "com.hazem.itqan.ADHAN_PLAY"
        private const val ACTION_STOP = "com.hazem.itqan.ADHAN_STOP"
        private const val ACTION_SHOW = "com.hazem.itqan.ADHAN_SHOW"

        /** True while an adhan plays. */
        @Volatile var playing: Boolean = false
            private set

        /**
         * Whether the adhan's notification, with its Stop button, can show: Itqan may post notifications and the reader
         * hasn't turned off the adhan's channel.
         */
        fun canShowStop(context: Context): Boolean {
            val nm = NotificationManagerCompat.from(context)
            if (!nm.areNotificationsEnabled() || !SalahAlarms.allowedToNotify(context)) return false
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = context.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(SalahAlarms.CHANNEL_PRAYER_ADHAN)
                if (ch != null && ch.importance == android.app.NotificationManager.IMPORTANCE_NONE) return false
            }
            return true
        }

        /** The notification swiped away while the adhan plays: it is posted again, so the Stop button stays. */
        private fun showIntent(context: Context, prayer: Int): PendingIntent = PendingIntent.getService(
            context, 150 + prayer, Intent(context, AdhanService::class.java).setAction(ACTION_SHOW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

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

        /** Stops an adhan that is playing, from Itqan's own screen (only when its notification can't show). */
        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, AdhanService::class.java).setAction(ACTION_STOP)) }
        }

        /** Stops an adhan that is playing: the Stop button. */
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SHOW) {
            if (prayer >= 0 && SalahAlarms.allowedToNotify(this)) {
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(this).notify(SalahAlarms.prayerNotificationId(prayer), notification(playing = true))
            }
            return START_NOT_STICKY
        }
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
                playing = true
                watchStops()
            }
            prepareAsync()
        }
        true
    } catch (e: Exception) {
        false
    }

    /**
     * While the adhan plays, the volume keys change its volume: a media session that plays on the alarm stream
     * ([volumeKeys]) sends them to the alarm volume, which is playing, so the first press changes it. Nothing but the
     * Stop button stops the adhan.
     */
    private fun watchStops() {
        if (session == null) session = runCatching { volumeKeys() }.onFailure { android.util.Log.w("ItqanAdhan", "no media session", it) }.getOrNull()
    }

    private fun volumeKeys(): android.media.session.MediaSession = android.media.session.MediaSession(this, "ItqanAdhan").apply {
        // Local playback on the alarm stream: a volume key then changes the alarm volume, which is playing, so Android
        // changes it on the first press. No action is offered, so a headset button or a media control can't stop it.
        setPlaybackToLocal(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        )
        setPlaybackState(
            android.media.session.PlaybackState.Builder()
                .setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f)
                .setActions(0)
                .build(),
        )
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
            // Android shows a closed notification without its buttons (on the lock screen, often in the shade too), so the
            // closed view carries the Stop button itself; opened, Stop is the action under it.
            val title = getString(R.string.notif_prayer_title, getString(SalahAlarms.nameAt(this, prayer, java.time.Instant.ofEpochMilli(at), short = true)))
            val extras = n.build().extras
            val big = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT) ?: extras.getCharSequence(NotificationCompat.EXTRA_TEXT)
            val first = big?.toString()?.lineSequence()?.firstOrNull().orEmpty()
            val closed = android.widget.RemoteViews(packageName, R.layout.notif_adhan).apply {
                setTextViewText(R.id.adhan_title, title)
                setTextViewText(R.id.adhan_line, first)
                setTextViewText(R.id.adhan_stop, getString(R.string.adhan_stop))
                setOnClickPendingIntent(R.id.adhan_stop, stopIntent(this@AdhanService, prayer))
            }
            val open = android.widget.RemoteViews(packageName, R.layout.notif_adhan_big).apply {
                setTextViewText(R.id.adhan_title, title)
                setTextViewText(R.id.adhan_line, big ?: "")
            }
            n.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(closed)
                .setCustomHeadsUpContentView(closed)
                .setCustomBigContentView(open)
            n.addAction(0, getString(R.string.adhan_stop), stopIntent(this, prayer))
                .setDeleteIntent(showIntent(this, prayer))
                .setContentIntent(SalahAlarms.openIntent(this, "salah", SalahAlarms.prayerNotificationId(prayer)))
                .setAutoCancel(false)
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
        playing = false
        session?.let { runCatching { it.isActive = false; it.release() } }
        session = null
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
