package com.hazem.itqan.salah

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.R
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
import com.hazem.itqan.ui.localDigits
import java.time.Instant

/**
 * The prayer counter: one quiet notification, in the shade and on the lock screen, from some minutes before a prayer
 * (counting down to the adhan, in red, with a minus) to some minutes after it (counting up, in green, with a plus). Android counts the seconds
 * itself; the app only posts it at the start, turns it round at the adhan and takes it away at the end, by the same
 * single alarm as the reminders ([Events.counterNow], [SalahAlarms]).
 */
object PrayerCounter {
    /**
     * From 1.9.8 the counter vibrates once, briefly, when it first shows, and stays in the shade with no pop-up and no
     * sound. A channel's sound and vibration can't change once it's made, so this is a new channel; the old silent one
     * ([OLD_CHANNEL]) is removed.
     */
    const val CHANNEL = "prayer_counter_v2"
    private const val OLD_CHANNEL = "prayer_counter"
    private const val GROUP = "itqan_prayer_counter"
    const val ACTION_HIDE = "com.hazem.itqan.COUNTER_HIDE"
    private const val ID = 130
    private const val PREFS = "prayer_counter"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(OLD_CHANNEL) != null) nm.deleteNotificationChannel(OLD_CHANNEL)
        nm.createNotificationChannel(
            // Default importance: in the shade and on the lock screen, never popping up over the screen.
            NotificationChannel(CHANNEL, context.getString(R.string.channel_counter), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_counter_desc)
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    /** Shows, turns round or takes away the counter, as the time and the settings call for now. */
    fun refresh(context: Context, now: Instant = Instant.now()) {
        val nm = NotificationManagerCompat.from(context)
        val s = Store.get(context).current.settings.salah
        val c = Events.counterNow(s, now, SalahAlarms.isRamadan)
        val hiddenFor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("hiddenFor", 0)
        if (c == null || c.second.toEpochMilli() == hiddenFor || !allowed(context)) {
            nm.cancel(ID)
            return
        }
        val (p, at, up) = c
        val end = at.plusSeconds(s.countdownAfter * 60L)
        val zone = Salah.zone(s)
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val name = context.getString(Salah.nameOf(p))
        val sunrise = p == Salah.SUNRISE_CHOICE
        val title = context.getString(R.string.counter_title, name, SalahAlarms.timeText(context, at, zone))
        val hijri = localDigits(HijriDate.of(now.atZone(zone).toLocalDate()).format(arabic), arabic)
        val line1 = listOf(s.placeName(arabic), hijri).filter { it.isNotBlank() }.joinToString(" | ")
        val base = SystemClock.elapsedRealtime() + (at.toEpochMilli() - now.toEpochMilli())

        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line1)
            .setContentIntent(SalahAlarms.openIntent(context, "salah", 131))
            .setOngoing(true)
            // It vibrates when it first shows; turning round at the adhan and later refreshes are quiet.
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(at.toEpochMilli())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Its own group, so Android never folds it into the bundle it makes of an app's other notifications.
            .setGroup(GROUP)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter((end.toEpochMilli() - now.toEpochMilli()).coerceAtLeast(1_000L))
            .addAction(0, context.getString(R.string.counter_open), SalahAlarms.openIntent(context, "salah", 132))
            .addAction(0, context.getString(R.string.counter_hide), hideIntent(context, at))
        if (Build.VERSION.SDK_INT >= 36) {
            // Android 16+: a standard notification, which Android can also show as a live chip in the status bar. A
            // notification with its own layout can't be shown there.
            b.setUsesChronometer(true)
                .setChronometerCountDown(false)
                .addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
        } else {
            // Closed: the prayer, its adhan time and the count. Open: the place and the Hijri date too, and what the count counts.
            fun views(layout: Int, big: Boolean) = RemoteViews(context.packageName, layout).also { v ->
                if (big) v.setTextViewText(R.id.counter_line1, line1)
                v.setTextViewText(R.id.counter_prayer, name)
                val adhan = context.getString(if (sunrise) R.string.counter_sunrise_at else R.string.counter_adhan_at, SalahAlarms.timeText(context, at, zone))
                v.setTextViewText(R.id.counter_time, if (big) adhan else listOf(adhan, s.placeName(arabic)).filter { it.isNotBlank() }.joinToString(" · "))
                // The clock always counts up from the adhan. Before it, Android writes the time left with its own single
                // minus (red); after it, a plus (green). Counting down instead made Android add a second minus whenever the
                // turn round at the adhan came a little late ("−−00:46").
                v.setChronometer(R.id.counter_clock, base, if (up) "+%s" else null, true)
                v.setChronometerCountDown(R.id.counter_clock, false)
                val label = when {
                    sunrise && up -> R.string.counter_label_after_sunrise
                    sunrise -> R.string.counter_label_before_sunrise
                    up -> R.string.counter_label_after
                    else -> R.string.counter_label_before
                }
                if (big) v.setTextViewText(R.id.counter_label, context.getString(label))
                v.setInt(R.id.counter_pill, "setBackgroundResource", if (up) R.drawable.counter_pill_after else R.drawable.counter_pill_before)
                val color = if (up) R.color.counter_after else R.color.counter_before
                // Android 12+ looks the colour up when it draws, so it follows the shade's light or dark mode.
                for (id in if (big) intArrayOf(R.id.counter_clock, R.id.counter_label) else intArrayOf(R.id.counter_clock)) {
                    if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setTextColor", color)
                    else v.setTextColor(id, context.getColor(color))
                }
            }
            b.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(views(R.layout.notif_counter, false))
                .setCustomBigContentView(views(R.layout.notif_counter_big, true))
            // For the screen check on GitHub, which photographs the counter before and after the adhan.
            if (BuildConfig.DEBUG) android.util.Log.i("ItqanCounter", if (up) "after" else "before")
        }
        @Suppress("MissingPermission")
        nm.notify(ID, b.build())
    }

    /** "Hide" on the counter: gone for this prayer; the next prayer's counter comes as usual. */
    fun hide(context: Context, prayerAt: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("hiddenFor", prayerAt).apply()
        NotificationManagerCompat.from(context).cancel(ID)
    }

    private fun hideIntent(context: Context, at: Instant): PendingIntent = PendingIntent.getBroadcast(
        context, 133,
        Intent(context, SalahAlarmReceiver::class.java).setAction(ACTION_HIDE).putExtra("at", at.toEpochMilli()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
