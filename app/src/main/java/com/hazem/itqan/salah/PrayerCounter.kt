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
    /** The Hide button of counters posted before 1.10.0; it now only brings the counter back. */
    const val ACTION_HIDE = "com.hazem.itqan.COUNTER_HIDE"
    /** The counter was swiped away or cleared: it comes back until its time is over (1.10.0). */
    const val ACTION_DISMISSED = "com.hazem.itqan.COUNTER_DISMISSED"
    private const val ID = 130
    private const val PREFS = "prayer_counter"

    /** For tests only (CounterTest): the counter due now, in place of the prayer times'. */
    @androidx.annotation.VisibleForTesting
    @Volatile internal var testDue: Triple<Int, Instant, Boolean>? = null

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

    /**
     * Shows, turns round or takes away the counter, as the time and the settings call for now. From 1.10.0 it can't be
     * put away before its time is over (the adhan plus the minutes after it set in the prayer settings): Android 14 and
     * later let any notification be swiped away, so a counter swiped away or cleared is posted again at once, quietly
     * ([quiet]).
     */
    fun refresh(context: Context, now: Instant = Instant.now(), quiet: Boolean = false) {
        val nm = NotificationManagerCompat.from(context)
        val s = Store.get(context).current.settings.salah
        val c = testDue ?: Events.counterNow(s, now, SalahAlarms.isRamadan)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Debug builds only: a counter the screen check showed on purpose stays for its few minutes, though the real
        // clock has none due (the app's own refresh would otherwise take it away while it is photographed).
        if (BuildConfig.DEBUG && c == null && prefs.getLong("demoUntil", 0) > now.toEpochMilli()) return
        if (c == null || !allowed(context)) {
            nm.cancel(ID)
            return
        }
        val (p, at, up) = c
        val arabic = context.resources.configuration.locales[0].language == "ar"
        post(context, p, at, up, at.plusSeconds(s.countdownAfter * 60L), Salah.zone(s), s.placeName(arabic), now, quiet)
    }

    /**
     * Posts the counter for prayer [p] (or sunrise) at [at], counting down before it and up after it ([up]), until [end].
     *
     * Every Android version, 8 to 16 and on, and every maker's shade get the same layout of Itqan's own: the prayer,
     * its adhan time, and the count in a red box with a minus before the adhan or a green box with a plus after it.
     * Android draws only the frame around it (the app's icon and name, the corners, the buttons) in its own style. The
     * system's standard counter was used on Android 16 until 1.9.8, but makers draw that one their own way (Samsung's
     * One UI 9 showed it with no sign and no colour, pressed against the title), so it is no longer used.
     */
    internal fun post(
        context: Context, p: Int, at: Instant, up: Boolean, end: Instant, zone: java.time.ZoneId, place: String,
        now: Instant = Instant.now(), quiet: Boolean = false,
    ) {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val name = context.getString(Salah.nameOf(p))
        val sunrise = p == Salah.SUNRISE_CHOICE
        val title = context.getString(R.string.counter_title, name, SalahAlarms.timeText(context, at, zone))
        val hijri = localDigits(HijriDate.of(now.atZone(zone).toLocalDate()).format(arabic), arabic)
        val line1 = listOf(place, hijri).filter { it.isNotBlank() }.joinToString(" | ")
        val base = SystemClock.elapsedRealtime() + (at.toEpochMilli() - now.toEpochMilli())
        val own = com.hazem.itqan.widget.SalahWidget.ownDigits(context)

        // Closed: the prayer, its adhan time and the count. Open: the place and the Hijri date too, and what the count counts.
        fun views(layout: Int, big: Boolean) = RemoteViews(context.packageName, layout).also { v ->
            if (big) v.setTextViewText(R.id.counter_line1, line1)
            v.setTextViewText(R.id.counter_prayer, name)
            val adhan = context.getString(if (sunrise) R.string.counter_sunrise_at else R.string.counter_adhan_at, SalahAlarms.timeText(context, at, zone))
            v.setTextViewText(R.id.counter_time, if (big) adhan else listOf(adhan, place).filter { it.isNotBlank() }.joinToString(" · "))
            // The clock always counts up from the adhan. Before it, Android writes the time left with its own single
            // minus (red); after it, a plus (green). Counting down instead made Android add a second minus whenever the
            // turn round at the adhan came a little late ("−−00:46").
            if (own) {
                // The phone's digits differ from the app's: the app writes the count itself, each minute, in hours and
                // minutes, so its digits are the app's (SystemUI would write a Chronometer's in the phone's language).
                v.setViewVisibility(R.id.counter_clock, android.view.View.GONE)
                v.setViewVisibility(R.id.counter_clock_own, android.view.View.VISIBLE)
                v.setTextViewText(R.id.counter_clock_own, ownCount(at, now, up, arabic))
            } else {
                v.setChronometer(R.id.counter_clock, base, if (up) "+%s" else null, true)
                v.setChronometerCountDown(R.id.counter_clock, false)
            }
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
            for (id in if (big) intArrayOf(R.id.counter_clock, R.id.counter_clock_own, R.id.counter_label) else intArrayOf(R.id.counter_clock, R.id.counter_clock_own)) {
                if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setTextColor", color)
                else v.setTextColor(id, context.getColor(color))
            }
        }

        if (Build.VERSION.SDK_INT >= 36 && !up) {
            postLive(context, title, line1, at, now, own, arabic, quiet)
            return
        }
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            // The title and text are what Android reads aloud and shows where it can't draw the layout (a watch, a car).
            .setContentTitle(title)
            .setContentText(line1)
            .setContentIntent(SalahAlarms.openIntent(context, "salah", 131))
            .setOngoing(true)
            // It vibrates when it first shows; turning round at the adhan and later refreshes are quiet.
            .setOnlyAlertOnce(true)
            // The adhan time is in the layout; Android's own time in the header would only differ from phone to phone.
            .setShowWhen(false)
            .setWhen(at.toEpochMilli())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Its own group, so Android never folds it into the bundle it makes of an app's other notifications.
            .setGroup(GROUP)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Before the adhan, the counter ends at the adhan itself: Android takes it away then, on its own clock, and
            // sends the delete intent, which posts it again turned round. So even when a phone's battery manager holds
            // back Itqan's alarm at the adhan, the counter never goes on saying "left until the adhan" after it (1.12.1).
            .setTimeoutAfter(((if (up) end else at).toEpochMilli() - now.toEpochMilli()).coerceAtLeast(1_000L))
            .addAction(0, context.getString(R.string.counter_open), SalahAlarms.openIntent(context, "salah", 132))
            // Swiped away or cleared before its time is over: posted again (no Hide button from 1.10.0).
            .setDeleteIntent(dismissedIntent(context))
            .setSilent(quiet)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views(R.layout.notif_counter, false))
            .setCustomBigContentView(views(R.layout.notif_counter_big, true))
        // For the screen check on GitHub, which photographs the counter before and after the adhan.
        if (BuildConfig.DEBUG) android.util.Log.i("ItqanCounter", if (up) "after" else "before")
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(ID, b.build())
        if (own) com.hazem.itqan.widget.SalahWidget.scheduleTick(context)
    }

    /** "−0:14" before the adhan, "+0:05" after it: hours and minutes in the app's digits. */
    private fun ownCount(at: Instant, now: Instant, up: Boolean, arabic: Boolean): String {
        val ms = if (up) now.toEpochMilli() - at.toEpochMilli() else at.toEpochMilli() - now.toEpochMilli()
        // Before the adhan rounded up (never 0:00 while it is still to come), after it rounded down.
        val mins = (if (up) ms / 60_000 else (ms + 59_999) / 60_000).coerceAtLeast(0)
        val text = "%d:%02d".format(java.util.Locale.ROOT, mins / 60, mins % 60)
        return (if (up) "+" else "\u2212") + localDigits(text, arabic)
    }

    /**
     * Android 16 and later, before the adhan: a Live Update, which Android shows at the top of the shade, on the lock
     * screen and as a chip in the status bar (and Samsung in its Now Bar, where its One UI lets apps in). Android draws
     * it in its own style and allows no layout of the app's, so it carries the prayer, its time and the count. It is
     * meant for something about to happen, which the counter's minutes before the adhan are. After the adhan the
     * counter turns round as the app's own layout.
     */
    private fun postLive(context: Context, title: String, line1: String, at: Instant, now: Instant, own: Boolean, arabic: Boolean, quiet: Boolean) {
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line1)
            .setContentIntent(SalahAlarms.openIntent(context, "salah", 131))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter((at.toEpochMilli() - now.toEpochMilli()).coerceAtLeast(1_000L))
            .setDeleteIntent(dismissedIntent(context))
            .setSilent(quiet)
        if (own) {
            // The count in the app's digits, written each minute (a chronometer would take the phone's).
            val count = ownCount(at, now, false, arabic)
            b.setShowWhen(false).setSubText(count)
            b.extras.putString("android.shortCriticalText", count)
        } else {
            b.setWhen(at.toEpochMilli()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        }
        // Asks Android to show it as a Live Update (Notification.EXTRA_REQUEST_PROMOTED_ONGOING, Android 16).
        b.extras.putBoolean("android.requestPromotedOngoing", true)
        if (BuildConfig.DEBUG) android.util.Log.i("ItqanCounter", "before live")
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(ID, b.build())
        if (own) com.hazem.itqan.widget.SalahWidget.scheduleTick(context)
    }

    /** Whether the counter is on show now (for the minute's count written by the app). */
    fun showing(context: Context): Boolean = runCatching {
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == ID }
    }.getOrDefault(false)

    private fun dismissedIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 134,
        Intent(context, SalahAlarmReceiver::class.java).setAction(ACTION_DISMISSED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
