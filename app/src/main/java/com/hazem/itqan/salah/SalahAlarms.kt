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
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hazem.itqan.CrashLog
import com.hazem.itqan.MainActivity
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.SOUND_DEFAULT
import com.hazem.itqan.data.SOUND_SILENT
import com.hazem.itqan.data.SOUND_SOFT
import com.hazem.itqan.data.SOUND_VIBRATE
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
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
    /** The prayer alert while the adhan (or the reader's chosen sound) plays: its sound comes from [AdhanService]. */
    const val CHANNEL_PRAYER_ADHAN = "prayer_adhan"
    const val CHANNEL_PRAYER_VIBRATE = "prayer_vibrate"
    const val CHANNEL_PRAYER_SILENT = "prayer_silent"
    const val CHANNEL_ADHKAR = "adhkar"
    /** The dhikr reminder through the day: it pops up on the screen, with no sound and no vibration. */
    const val CHANNEL_DHIKR = "dhikr_popup"
    /** The sunrise alert with Itqan's own soft chime (res/raw/sunrise_chime.ogg, made by tools/sounds). */
    const val CHANNEL_SUNRISE_SOFT = "sunrise_soft"
    const val ACTION_FIRE = "com.hazem.itqan.SALAH_ALARM"
    /** What a notification opens: "salah", "adhkar:<chapter id>", "tasbih", "tasbih:<reminder>" or "wird". */
    const val EXTRA_OPEN = "itqan.open"
    /** Set on the alert's tap while the adhan plays: opening Itqan from it stops the adhan. */
    const val EXTRA_STOP_ADHAN = "com.hazem.itqan.STOP_ADHAN"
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
        // A channel's sound can't be changed once made, so each way a prayer can sound has its own channel.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PRAYER_ADHAN, context.getString(R.string.channel_prayer_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_prayer_adhan_desc)
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PRAYER_VIBRATE, context.getString(R.string.channel_prayer_vibrate), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_prayer_vibrate_desc)
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PRAYER_SILENT, context.getString(R.string.channel_prayer_silent), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_prayer_silent_desc)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUNRISE_SOFT, context.getString(R.string.channel_sunrise_soft), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_sunrise_soft_desc)
                setSound(
                    Uri.parse("android.resource://${context.packageName}/${R.raw.sunrise_chime}"),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(false)
            },
        )
        PrayerCounter.createChannel(context)
        WirdAlarms.createChannel(context)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ADHKAR, context.getString(R.string.channel_adhkar), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_adhkar_desc)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DHIKR, context.getString(R.string.channel_dhikr), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_dhikr_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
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
        val data = Store.get(context).current
        val s = data.settings.salah
        val now = Instant.now()
        val handled = handledUntil(context, now)
        val from = if (handled.isAfter(now)) handled else now
        val first = Events.upcoming(s, from, SalahWidget.has(context) || com.hazem.itqan.widget.LockWidget.has(context), ramadan = isRamadan, awrad = data.awrad).firstOrNull()
        // The counter's own moments (start, the adhan, end) are never skipped, even when a reminder up to a minute before
        // one of them already counted that minute as shown.
        val counter = Events.upcoming(s, now, widget = false, ramadan = isRamadan).firstOrNull { it.kind == EventKind.COUNTER }
        // A wird or a task the reader put off ("Later").
        val later = WirdAlarms.nextLater(context, now)?.let { SalahEvent(it, EventKind.TASK) }
        val next = listOfNotNull(first, counter, later).minByOrNull { it.at }
        PrayerCounter.refresh(context, now)
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context)
        if (next == null) {
            am.cancel(pi)
            return null
        }
        val at = next.at.toEpochMilli()
        // A prayer's own time (its adhan, or its counter turning round) is set as an alarm clock: Android rings those at
        // the exact second even when the phone sleeps, saves battery or has used up its quota of exact alarms, and makers'
        // battery managers (Xiaomi's above all) hold them back far less than other alarms. Since 1.12.1 for every prayer;
        // before, only while the counter was showing, so with the counter off or not yet shown the adhan was an ordinary
        // exact alarm that a battery saver could delay by minutes.
        val prayerTime = Events.upcoming(s, now, widget = false, ramadan = isRamadan)
            .any { it.at == next.at && (it.kind == EventKind.PRAYER || it.kind == EventKind.SUNRISE || (it.kind == EventKind.COUNTER && isPrayerInstant(s, it))) }
        when {
            prayerTime && canExact(context) ->
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openIntent(context, "salah", 134)), pi)
            canExact(context) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("setFor", at).putBoolean("setForPrayer", prayerTime).apply()
        return next
    }

    /** True when the counter event [e] is the prayer's own time (the counter turning round), not its start or end. */
    private fun isPrayerInstant(s: com.hazem.itqan.data.SalahSettings, e: SalahEvent): Boolean {
        val c = Events.counterNow(s, e.at, isRamadan) ?: return false
        return c.third && c.second == e.at
    }

    /**
     * How late the last alarm at a prayer's time rang, in seconds, and when; noted when it was a minute or more late, so
     * Itqan can offer the reader the steps that keep the adhan on time ([AdhanReliability]). Null when none was late.
     */
    fun lastLate(context: Context): Pair<Long, Long>? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val by = p.getLong("lateBy", 0)
        return if (by > 0) by to p.getLong("lateAt", 0) else null
    }

    fun clearLate(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("lateBy").remove("lateAt").apply()
    }

    /** Up to when reminders were shown; forgotten if the clock was set back since, so none is skipped. */
    private fun handledUntil(context: Context, now: Instant): Instant {
        val at = Instant.ofEpochMilli(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("handledUntil", 0))
        return if (at.isAfter(now.plusSeconds(120))) Instant.EPOCH else at
    }

    /** The alarm rang: show what's due now (not anything more than 15 minutes late), refresh the widget, set the next. */
    fun fire(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = Store.get(context).current
        val s = data.settings.salah
        val now = Instant.now()
        val handled = handledUntil(context, now)
        val start = maxOf(handled, now.minusSeconds(15 * 60))
        val until = now.plusSeconds(60)
        val due = Events.upcoming(s, start, widget = false, ramadan = isRamadan, awrad = data.awrad).filter { !it.at.isAfter(until) }
        prefs.edit().putLong("handledUntil", until.toEpochMilli()).apply()
        // An alarm at a prayer's time that rang a minute or more late: noted for the reliability steps.
        val setFor = prefs.getLong("setFor", 0)
        if (prefs.getBoolean("setForPrayer", false) && setFor > 0 && now.toEpochMilli() - setFor >= 60_000L && now.toEpochMilli() - setFor < 6 * 3_600_000L) {
            prefs.edit().putLong("lateBy", (now.toEpochMilli() - setFor) / 1000).putLong("lateAt", setFor).apply()
            if (com.hazem.itqan.BuildConfig.DEBUG) android.util.Log.i("ItqanAlarm", "late by ${(now.toEpochMilli() - setFor) / 1000} s")
        }
        if (com.hazem.itqan.BuildConfig.DEBUG) android.util.Log.i("ItqanAlarm", "fired ${now.toEpochMilli() - setFor} ms after its time")
        // A wird or a task isn't tied to its minute as a prayer is: one held back by a battery saver still shows, up to
        // three hours late (not once it is done).
        val awrad = Events.upcoming(s, maxOf(handled, now.minusSeconds(3 * 3600)), widget = false, ramadan = isRamadan, awrad = data.awrad)
            .filter { !it.at.isAfter(until) && (it.kind == EventKind.TASK || WirdAlarms.kindOf(it.kind) != null) }
        due.filter { it.kind != EventKind.COUNTER }.distinctBy { it.kind to it.prayer }.forEach { notify(context, it) }
        // While the adhan may be playing, a wird's reminder comes without a sound of its own.
        val adhan = Events.upcoming(s, now.minusSeconds(5 * 60), widget = false, ramadan = isRamadan).any { it.kind == EventKind.PRAYER && !it.at.isAfter(until) }
        WirdAlarms.fire(context, awrad, now, until, quiet = adhan)
        SalahWidget.update(context)
        schedule(context)
    }

    fun allowedToNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openIntent(context: Context, open: String, code: Int, stopAdhan: Boolean = false): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN, open)
            .putExtra(EXTRA_STOP_ADHAN, stopAdhan)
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
        val prayerName = if (e.prayer >= 0) context.getString(
            // The reminder after a prayer comes some minutes after it, on the prayer's own day.
            nameAt(context, e.prayer, if (e.kind == EventKind.AFTER_PRAYER) e.at.minusSeconds(60L * Store.get(context).current.settings.salah.afterMinutes) else e.at, short = true),
        ) else ""
        val (channel, id, title, text, open) = when (e.kind) {
            EventKind.PRAYER -> {
                prayer(context, e.prayer, e.at)
                return
            }
            EventKind.SUNRISE -> {
                sunrise(context, e.at)
                return
            }
            EventKind.COUNTER -> return
            EventKind.AFTER_PRAYER -> Quint(
                CHANNEL_ADHKAR, 110 + e.prayer, context.getString(R.string.notif_after_title),
                context.getString(R.string.notif_after_text, prayerName), "adhkar:${Adhkar.AFTER_PRAYER}",
            )
            EventKind.MORNING -> Quint(CHANNEL_ADHKAR, 120, context.getString(R.string.notif_morning_title), context.getString(R.string.notif_morning_text), "adhkar:${Adhkar.MORNING}")
            EventKind.EVENING -> Quint(CHANNEL_ADHKAR, 121, context.getString(R.string.notif_evening_title), context.getString(R.string.notif_evening_text), "adhkar:${Adhkar.EVENING}")
            EventKind.SLEEP -> Quint(CHANNEL_ADHKAR, 122, context.getString(R.string.notif_sleep_title), context.getString(R.string.notif_sleep_text), "adhkar:${Adhkar.SLEEP}")
            EventKind.DHIKR -> {
                dhikr(context, e.at)
                return
            }
            EventKind.WIRD -> Quint(
                CHANNEL_ADHKAR, 124, context.getString(R.string.notif_wird_title),
                SalahWidget.wird(context)?.let { context.getString(R.string.notif_wird_text, it) } ?: context.getString(R.string.notif_wird_text_plain), "wird",
            )
            EventKind.REFRESH, EventKind.READING, EventKind.REVISION, EventKind.HIFZ, EventKind.TASK -> return
        }
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(context, open, id))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setWhen(e.at.toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            // Each reminder goes away once its time has passed.
            .setTimeoutAfter(2 * 3_600_000L)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /** The name of choice [p] (see [Salah.timeIndex]) at [at], by the day there: Friday's Dhuhr is Jumu'ah. */
    fun nameAt(context: Context, p: Int, at: Instant, short: Boolean = false): Int =
        Salah.nameOn(Salah.timeIndex(p), at.atZone(Salah.zone(Store.get(context).current.settings.salah)).toLocalDate(), short)

    fun prayerNotificationId(prayer: Int) = 100 + prayer

    /** A prayer's alert on [channel]: its name, time and place; tapping it opens the prayer screen. */
    fun prayerNotification(context: Context, channel: String, prayer: Int, at: Instant): NotificationCompat.Builder {
        val s = Store.get(context).current.settings.salah
        val name = context.getString(nameAt(context, prayer, at, short = true))
        val text = listOf(timeText(context, at, Salah.zone(s)), s.placeName(context)).filter { it.isNotBlank() }.joinToString(" · ")
        // One short line to encourage the prayer, with its source and the time and place when the alert is opened.
        val line = PrayerLines.of(Salah.PRAYERS[prayer], at.atZone(Salah.zone(s)).toLocalDate())
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val big = if (line == null) text
        else listOf(line.text, if (arabic) line.sourceAr else line.sourceEn, text).filter { it.isNotBlank() }.joinToString("\n")
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_prayer_title, name))
            .setContentText(line?.text ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setContentIntent(openIntent(context, "salah", prayerNotificationId(prayer)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (channel == CHANNEL_PRAYER_SILENT) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(at.toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setTimeoutAfter(3 * 3_600_000L)
    }

    /**
     * A prayer's time has come: the alert with the sound the reader chose for it. A chosen adhan, ringtone or file plays
     * in [AdhanService]; if that can't start, or the file is gone, Android's notification sound is used instead.
     */
    internal fun prayer(context: Context, p: Int, at: Instant) {
        val s = Store.get(context).current.settings.salah
        val sound = s.sounds.getOrElse(p) { SOUND_DEFAULT }
        val uri: Uri? = when {
            sound.startsWith("adhan:") -> Adhans.playable(context, sound.removePrefix("adhan:"))
            sound.startsWith("ringtone:") -> Uri.parse(sound.removePrefix("ringtone:"))
            sound.startsWith("file:") -> Uri.parse(sound.removePrefix("file:"))
            else -> null
        }
        if (uri != null && AdhanService.start(context, p, at.toEpochMilli(), uri)) return
        val channel = when (sound) {
            SOUND_VIBRATE -> CHANNEL_PRAYER_VIBRATE
            SOUND_SILENT -> CHANNEL_PRAYER_SILENT
            else -> CHANNEL_PRAYER
        }
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(prayerNotificationId(p), prayerNotification(context, channel, p, at).build())
    }

    /**
     * Sunrise has come: a short alert by vibration, Itqan's soft chime, or silent, as the reader chose. It never plays an
     * adhan and never goes through [AdhanService].
     */
    private fun sunrise(context: Context, at: Instant) {
        val s = Store.get(context).current.settings.salah
        val channel = when (s.sunriseSound) {
            SOUND_SOFT -> CHANNEL_SUNRISE_SOFT
            SOUND_SILENT -> CHANNEL_PRAYER_SILENT
            else -> CHANNEL_PRAYER_VIBRATE
        }
        val text = listOf(timeText(context, at, Salah.zone(s)), s.placeName(context)).filter { it.isNotBlank() }.joinToString(" · ")
        val id = prayerNotificationId(Salah.SUNRISE_CHOICE)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_sunrise_title))
            .setContentText(text)
            .setContentIntent(openIntent(context, "salah", id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (channel == CHANNEL_PRAYER_SILENT) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(at.toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setTimeoutAfter(3_600_000L)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /**
     * The dhikr reminder: one of [Adhkar.REMINDERS], each time the next, as a pop-up with no sound and no vibration that
     * goes away by itself after a while. Tapping it opens the tasbih counter on that dhikr.
     */
    private fun dhikr(context: Context, at: Instant) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = prefs.getInt("dhikrIndex", 0).coerceAtLeast(0)
        prefs.edit().putInt("dhikrIndex", n + 1).apply()
        val index = n % Adhkar.REMINDERS.size
        val text = Adhkar.REMINDERS[index]
        val minutes = Store.get(context).current.settings.salah.dhikrMinutes.toLong()
        val n2 = NotificationCompat.Builder(context, CHANNEL_DHIKR)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text)
            .setContentIntent(openIntent(context, "tasbih:$index", DHIKR_ID))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(at.toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            // Gone before the next one comes.
            .setTimeoutAfter((minutes * 60_000L - 60_000L).coerceIn(10 * 60_000L, 2 * 3_600_000L))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(DHIKR_ID, n2)
    }

    /** Whether Android leaves Itqan out of its battery saving (true before Android 6, which has none). */
    fun unrestricted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || context.getSystemService(android.os.PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Android's own question to leave Itqan out of battery saving; its battery settings page where that isn't offered. */
    fun askUnrestricted(context: Context) {
        if (Build.VERSION.SDK_INT < 23) return
        val ask = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            android.net.Uri.parse("package:" + context.packageName))
        val list = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { context.startActivity(ask) }.recoverCatching { context.startActivity(list) }
    }

    private const val DHIKR_ID = 123

    private data class Quint(val channel: String, val id: Int, val title: String, val text: String, val open: String)
}

/** The alarm set by [SalahAlarms.schedule]. */
class SalahAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PrayerCounter.ACTION_DISMISSED || intent.action == PrayerCounter.ACTION_HIDE) {
            runCatching { PrayerCounter.refresh(context.applicationContext, quiet = true) }.onFailure { CrashLog.note(context, it) }
            return
        }
        if (intent.action == WirdAlarms.ACTION_LATER || intent.action == WirdAlarms.ACTION_DONE) {
            runCatching { WirdAlarms.onAction(context.applicationContext, intent) }.onFailure { CrashLog.note(context, it) }
            return
        }
        if (com.hazem.itqan.widget.SalahWidget.isTick(intent)) {
            // The widget's own clock, each minute while the phone's digits differ from the app's (1.16.0).
            val done = goAsync()
            Thread {
                try { com.hazem.itqan.widget.SalahWidget.tick(context.applicationContext) } catch (t: Throwable) { CrashLog.note(context, t) } finally { done.finish() }
            }.start()
            return
        }
        if (intent.action != SalahAlarms.ACTION_FIRE) return
        val done = goAsync()
        Thread {
            try {
                SalahAlarms.fire(context.applicationContext)
                com.hazem.itqan.data.HijriMonths.refresh(context.applicationContext) {
                    com.hazem.itqan.widget.SalahWidget.update(context.applicationContext)
                }
            } catch (t: Throwable) {
                // A reminder that fails must never stop the app: it is noted, and the next alarm is set as usual.
                CrashLog.note(context, t)
                runCatching { SalahAlarms.schedule(context.applicationContext) }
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
                com.hazem.itqan.data.HijriMonths.refresh(context.applicationContext) {
                    com.hazem.itqan.widget.SalahWidget.update(context.applicationContext)
                }
            } catch (t: Throwable) {
                // A reminder that fails must never stop the app: it is noted, and the next alarm is set as usual.
                CrashLog.note(context, t)
                runCatching { SalahAlarms.schedule(context.applicationContext) }
            } finally {
                done.finish()
            }
        }.start()
    }
}
