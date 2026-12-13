package com.hazem.itqan.salah

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hazem.itqan.MainActivity
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Store
import com.hazem.itqan.widget.SalahWidget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Prayer and adhkar reminders, and the widget's refreshes, with a single alarm at a time: when it rings, what is due is
 * shown, and the alarm is set again for the next event (see [Events]). Nothing runs in between.
 */
object SalahAlarms {
    const val CHANNEL_PRAYER = "prayer"
    const val CHANNEL_ADHKAR = "adhkar"
    const val ACTION_FIRE = "com.hazem.itqan.SALAH_ALARM"
    /** What a notification opens: "salah", "adhkar:<chapter id>", "tasbih" or "wird". */
    const val EXTRA_OPEN = "itqan.open"
    private const val PREFS = "salah_alarm"

    val isRamadan: (LocalDate) -> Boolean = { HijriDate.of(it).month == 9 }

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PRAYER, context.getString(R.string.channel_prayer), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_prayer_desc)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ADHKAR, context.getString(R.string.channel_adhkar), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_adhkar_desc)
            },
        )
    }

    /** True when Android lets reminders come at the exact minute (Android 12+ asks the reader once). */
    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 7, Intent(context, SalahAlarmReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets the one alarm for the next event, or none when nothing is due. Call after any change to the settings. */
    fun schedule(context: Context): SalahEvent? {
        val s = Store.get(context).current.settings.salah
        val now = Instant.now()
        val handled = handledUntil(context, now)
        val from = if (handled.isAfter(now)) handled else now
        val next = Events.upcoming(s, from, SalahWidget.has(context), ramadan = isRamadan).firstOrNull()
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context)
        if (next == null) {
            am.cancel(pi)
            return null
        }
        val at = next.at.toEpochMilli()
        if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        return next
    }

    /** Up to when reminders were shown; forgotten if the clock was set back since, so none is skipped. */
    private fun handledUntil(context: Context, now: Instant): Instant {
        val at = Instant.ofEpochMilli(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("handledUntil", 0))
        return if (at.isAfter(now.plusSeconds(120))) Instant.EPOCH else at
    }

    /** The alarm rang: show what's due now (not anything more than 15 minutes late), refresh the widget, set the next. */
    fun fire(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = Store.get(context).current.settings.salah
        val now = Instant.now()
        val handled = handledUntil(context, now)
        val start = maxOf(handled, now.minusSeconds(15 * 60))
        val until = now.plusSeconds(60)
        val due = Events.upcoming(s, start, widget = false, ramadan = isRamadan).filter { !it.at.isAfter(until) }
        prefs.edit().putLong("handledUntil", until.toEpochMilli()).apply()
        due.distinctBy { it.kind to it.prayer }.forEach { notify(context, it) }
        SalahWidget.update(context)
        schedule(context)
    }

    private fun allowedToNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openIntent(context: Context, open: String, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN, open)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** A time as the phone shows times (12 or 24 hours); [short] leaves out AM/PM, for the widget's row of five. */
    fun timeText(context: Context, at: Instant, zone: ZoneId, short: Boolean = false): String {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val h24 = android.text.format.DateFormat.is24HourFormat(context)
        val f = DateTimeFormatter.ofPattern(if (h24) "HH:mm" else if (short) "h:mm" else "h:mm a", if (arabic) Locale("ar") else Locale.ENGLISH)
        val text = at.atZone(zone).format(f)
        return if (arabic) com.hazem.itqan.ui.localDigits(text, true) else text
    }

    fun notify(context: Context, e: SalahEvent) {
        if (!allowedToNotify(context)) return
        val s = Store.get(context).current.settings.salah
        val prayerName = if (e.prayer >= 0) context.getString(Salah.NAMES[Salah.PRAYERS[e.prayer]]) else ""
        val (channel, id, title, text, open) = when (e.kind) {
            EventKind.PRAYER -> Quint(
                CHANNEL_PRAYER, 100 + e.prayer, context.getString(R.string.notif_prayer_title, prayerName),
                listOf(timeText(context, e.at, Salah.zone(s)), s.place).filter { it.isNotBlank() }.joinToString(" · "), "salah",
            )
            EventKind.AFTER_PRAYER -> Quint(
                CHANNEL_ADHKAR, 110 + e.prayer, context.getString(R.string.notif_after_title),
                context.getString(R.string.notif_after_text, prayerName), "adhkar:${Adhkar.AFTER_PRAYER}",
            )
            EventKind.MORNING -> Quint(CHANNEL_ADHKAR, 120, context.getString(R.string.notif_morning_title), context.getString(R.string.notif_morning_text), "adhkar:${Adhkar.MORNING}")
            EventKind.EVENING -> Quint(CHANNEL_ADHKAR, 121, context.getString(R.string.notif_evening_title), context.getString(R.string.notif_evening_text), "adhkar:${Adhkar.EVENING}")
            EventKind.SLEEP -> Quint(CHANNEL_ADHKAR, 122, context.getString(R.string.notif_sleep_title), context.getString(R.string.notif_sleep_text), "adhkar:${Adhkar.SLEEP}")
            EventKind.DHIKR -> {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val n = prefs.getInt("dhikrIndex", 0)
                prefs.edit().putInt("dhikrIndex", n + 1).apply()
                val (dhikr, ref) = Adhkar.SHORT[n % Adhkar.SHORT.size]
                Quint(CHANNEL_ADHKAR, 123, context.getString(R.string.notif_dhikr_title), "$dhikr\n($ref)", "tasbih")
            }
            EventKind.WIRD -> Quint(
                CHANNEL_ADHKAR, 124, context.getString(R.string.notif_wird_title),
                SalahWidget.wird(context)?.let { context.getString(R.string.notif_wird_text, it) } ?: context.getString(R.string.notif_wird_text_plain), "wird",
            )
            EventKind.REFRESH -> return
        }
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(context, open, id))
            .setCategory(if (e.kind == EventKind.PRAYER) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(if (e.kind == EventKind.PRAYER) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setWhen(e.at.toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            // Each reminder goes away once its time has passed (the next prayer's reminder replaces a prayer's).
            .setTimeoutAfter(if (e.kind == EventKind.PRAYER) 3 * 3_600_000L else 2 * 3_600_000L)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, n)
    }

    private data class Quint(val channel: String, val id: Int, val title: String, val text: String, val open: String)
}

/** The alarm set by [SalahAlarms.schedule]. */
class SalahAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SalahAlarms.ACTION_FIRE) return
        val done = goAsync()
        Thread {
            try {
                SalahAlarms.fire(context.applicationContext)
            } finally {
                done.finish()
            }
        }.start()
    }
}

/**
 * Sets the alarm again after a restart, an app update, a clock or time zone change, or exact alarms being allowed. A
 * reminder that fell due in the last 15 minutes while the phone was off (or the clock jumped past it) is shown now.
 */
class SalahRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        Thread {
            try {
                SalahAlarms.fire(context.applicationContext)
            } finally {
                done.finish()
            }
        }.start()
    }
}
