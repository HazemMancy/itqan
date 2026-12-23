package com.hazem.itqan.salah

import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.AwradData
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.data.DHIKR_MINUTES_CHOICES
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What an alarm is for. */
/**
 * COUNTER: the prayer counter in the notification shade starts, turns from counting down to counting up, or ends.
 * READING, REVISION, HIFZ: the reminder of a wird, at the time the reader chose; TASK: of a task of the to-do list.
 * SUNRISE: sunrise has come, with sunrise in the counter (vibration, a soft sound or silent; never an adhan).
 */
enum class EventKind { PRAYER, SUNRISE, COUNTER, AFTER_PRAYER, MORNING, EVENING, SLEEP, DHIKR, WIRD, REFRESH, READING, REVISION, HIFZ, TASK }

/**
 * One moment something is due: a reminder, or (for the home screen widget) a new "next prayer". [prayer] 0..4 for the
 * five prayers, or [Salah.SUNRISE_CHOICE] for sunrise. [task]: the id of the task a TASK event is for.
 */
data class SalahEvent(val at: Instant, val kind: EventKind, val prayer: Int = -1, val task: String? = null)

/**
 * Every reminder and widget refresh the reader's settings call for, from [from] over the next day or two, in time
 * order. Only one alarm is ever set: for the first of these (see SalahAlarms). With every reminder off and no widget,
 * the list is empty and no alarm is set at all.
 */
object Events {
    val MORNING_AFTER_FAJR: Duration = Duration.ofMinutes(30)
    val EVENING_AFTER_ASR: Duration = Duration.ofMinutes(30)
    private val DHIKR_FROM: LocalTime = LocalTime.of(8, 0)
    private val DHIKR_UNTIL: LocalTime = LocalTime.of(22, 0)

    fun upcoming(
        s: SalahSettings,
        from: Instant,
        widget: Boolean,
        localZone: ZoneId = ZoneId.systemDefault(),
        ramadan: (LocalDate) -> Boolean = { false },
        awrad: AwradData? = null,
    ): List<SalahEvent> {
        val out = mutableListOf<SalahEvent>()
        val prayerZone = Salah.zone(s)
        val today = from.atZone(prayerZone).toLocalDate()
        val lat = s.lat
        val lon = s.lon
        if (lat != null && lon != null) {
            val method = Salah.method(s)
            for (d in 0L..2L) {
                val date = today.plusDays(d)
                val t = Salah.times(lat, lon, date, method, s.hanafi, s.adjust, ramadan(date))
                Salah.PRAYERS.forEachIndexed { p, i ->
                    if (s.prayerAlerts && p in s.alertPrayers) out += SalahEvent(t[i], EventKind.PRAYER, p)
                    if (s.countdown && p in s.countdownPrayers) {
                        out += SalahEvent(t[i].minus(Duration.ofMinutes(s.countdownBefore.toLong())), EventKind.COUNTER, p)
                        out += SalahEvent(t[i], EventKind.COUNTER, p)
                        out += SalahEvent(t[i].plus(Duration.ofMinutes(s.countdownAfter.toLong())), EventKind.COUNTER, p)
                    }
                    if (s.afterPrayer) out += SalahEvent(t[i].plus(Duration.ofMinutes(s.afterMinutes.toLong())), EventKind.AFTER_PRAYER, p)
                }
                if (s.countdown && Salah.SUNRISE_CHOICE in s.countdownPrayers) {
                    val sun = t[Salah.SUNRISE]
                    out += SalahEvent(sun.minus(Duration.ofMinutes(s.countdownBefore.toLong())), EventKind.COUNTER, Salah.SUNRISE_CHOICE)
                    out += SalahEvent(sun, EventKind.COUNTER, Salah.SUNRISE_CHOICE)
                    out += SalahEvent(sun.plus(Duration.ofMinutes(s.countdownAfter.toLong())), EventKind.COUNTER, Salah.SUNRISE_CHOICE)
                    out += SalahEvent(sun, EventKind.SUNRISE, Salah.SUNRISE_CHOICE)
                }
                if (s.morningEvening) {
                    out += SalahEvent(t[Salah.FAJR].plus(MORNING_AFTER_FAJR), EventKind.MORNING)
                    out += SalahEvent(t[Salah.ASR].plus(EVENING_AFTER_ASR), EventKind.EVENING)
                }
                if (s.wird) out += SalahEvent(t[Salah.FAJR].plus(Duration.ofMinutes(s.wirdMinutes.toLong())), EventKind.WIRD)
                if (widget) t.times.forEach { out += SalahEvent(it, EventKind.REFRESH) }
            }
        }
        val localToday = from.atZone(localZone).toLocalDate()
        for (d in 0L..2L) {
            val date = localToday.plusDays(d)
            if (s.sleep) out += SalahEvent(date.atTime(s.sleepHour, s.sleepMinute).atZone(localZone).toInstant(), EventKind.SLEEP)
            if (s.dhikr) {
                var t = DHIKR_FROM
                while (!t.isAfter(DHIKR_UNTIL)) {
                    out += SalahEvent(date.atTime(t).atZone(localZone).toInstant(), EventKind.DHIKR)
                    t = t.plusMinutes(s.dhikrMinutes.coerceAtLeast(DHIKR_MINUTES_CHOICES.first()).toLong())
                    if (t == LocalTime.MIDNIGHT || t.isBefore(DHIKR_FROM)) break
                }
            }
            if (awrad != null) {
                wirdTimes(s, awrad, date, localZone, ramadan).forEach { (k, at) -> out += SalahEvent(at, eventOf(k)) }
                for (t in awrad.tasks) {
                    if (!t.remind || Awrad.isWird(t.id) || !Awrad.shows(t, awrad, date.toEpochDay()) || date.toEpochDay() in awrad.done[t.id].orEmpty()) continue
                    timeOf(s, t.prayer, Task.AFTER_PRAYER_MINUTES, t.hour, t.minute, date, localZone, ramadan)?.let { out += SalahEvent(it, EventKind.TASK, task = t.id) }
                }
            }
            // The widget's Hijri date and today's times move on at midnight.
            if (widget) out += SalahEvent(date.atStartOfDay(localZone).toInstant(), EventKind.REFRESH)
        }
        return out.filter { it.at.isAfter(from) }.sortedWith(compareBy({ it.at }, { it.kind.ordinal }))
    }

    private fun eventOf(k: WirdKind) = when (k) {
        WirdKind.READING -> EventKind.READING
        WirdKind.REVISION -> EventKind.REVISION
        WirdKind.HIFZ -> EventKind.HIFZ
    }

    /** When each wird's reminder comes on [date]: only those turned on, for a wird the reader has, on a day they chose. */
    fun wirdTimes(
        s: SalahSettings, awrad: AwradData, date: LocalDate, localZone: ZoneId, ramadan: (LocalDate) -> Boolean = { false },
    ): Map<WirdKind, Instant> {
        val out = LinkedHashMap<WirdKind, Instant>()
        for (k in WirdKind.entries) {
            val r = awrad.reminder(k)
            if (!r.on || date.dayOfWeek.value !in r.days) continue
            if (k == WirdKind.READING && awrad.reading == null || k == WirdKind.REVISION && awrad.revision == null) continue
            timeOf(s, if (r.prayer < 0) Task.AT_CLOCK else r.prayer, r.minutes, r.hour, r.minute, date, localZone, ramadan)?.let { out[k] = it }
        }
        return out
    }

    /** [minutes] after prayer [prayer] on [date], or [hour]:[minute] for [Task.AT_CLOCK]; null with no time or no place set. */
    private fun timeOf(
        s: SalahSettings, prayer: Int, minutes: Int, hour: Int, minute: Int, date: LocalDate, localZone: ZoneId, ramadan: (LocalDate) -> Boolean,
    ): Instant? {
        if (prayer == Task.AT_CLOCK) return date.atTime(hour, minute).atZone(localZone).toInstant()
        if (prayer !in 0..4) return null
        val lat = s.lat ?: return null
        val lon = s.lon ?: return null
        val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, ramadan(date))
        return t[Salah.PRAYERS[prayer]].plus(Duration.ofMinutes(minutes.toLong()))
    }

    /** The next prayer (or sunrise excluded) after [now]: its index 0..4 in [Salah.PRAYERS] and time. */
    fun nextPrayer(s: SalahSettings, now: Instant, ramadan: (LocalDate) -> Boolean = { false }): Pair<Int, Instant>? {
        val lat = s.lat ?: return null
        val lon = s.lon ?: return null
        val zone = Salah.zone(s)
        val today = now.atZone(zone).toLocalDate()
        for (d in 0L..1L) {
            val date = today.plusDays(d)
            val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, ramadan(date))
            Salah.PRAYERS.forEachIndexed { p, i -> if (t[i].isAfter(now)) return p to t[i] }
        }
        return null
    }

    /**
     * The prayer (or sunrise) whose counter shows now, if any: from [SalahSettings.countdownBefore] minutes before its
     * time (counting down) to [SalahSettings.countdownAfter] minutes after it (counting up). Its index (0..4, or
     * [Salah.SUNRISE_CHOICE]), its time, and true once the time has come.
     */
    fun counterNow(s: SalahSettings, now: Instant, ramadan: (LocalDate) -> Boolean = { false }): Triple<Int, Instant, Boolean>? {
        if (!s.countdown) return null
        val lat = s.lat ?: return null
        val lon = s.lon ?: return null
        val zone = Salah.zone(s)
        val today = now.atZone(zone).toLocalDate()
        val before = Duration.ofMinutes(s.countdownBefore.toLong())
        val after = Duration.ofMinutes(s.countdownAfter.toLong())
        for (d in -1L..1L) {
            val date = today.plusDays(d)
            val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, ramadan(date))
            for (p in Salah.COUNTER_CHOICES) {
                if (p !in s.countdownPrayers) continue
                val at = t[Salah.timeIndex(p)]
                if (!now.isBefore(at.minus(before)) && now.isBefore(at)) return Triple(p, at, false)
                if (!now.isBefore(at) && now.isBefore(at.plus(after))) return Triple(p, at, true)
            }
        }
        return null
    }
}
