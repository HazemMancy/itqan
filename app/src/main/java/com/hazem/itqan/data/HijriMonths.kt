package com.hazem.itqan.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.json.JSONObject

/**
 * The first day of each Hijri month as officially announced: in Egypt by Dar al-Ifta's crescent statement, in Saudi
 * Arabia by the Umm al-Qura calendar and the Supreme Court's sighting statements, both published in the Umm al-Qura
 * gazette. The list is kept in our repository (assets/hijri/months.json), one copy in the app and the newest read
 * from the repository each day, so a month that starts a day earlier or later than the calendar shows the right date
 * without a new release.
 *
 * Between announced months, and past the last one, the date carries on from the last announced month by the Umm
 * al-Qura calendar, with no month shorter than 29 days or longer than 30.
 */
object HijriMonths {
    data class Start(val year: Int, val month: Int, val start: LocalDate, val source: String) {
        val index get() = year * 12 + (month - 1)
    }

    class Table(val updated: String, val countries: Map<String, List<Start>>)

    const val URL = "https://raw.githubusercontent.com/HazemMancy/itqan/main/app/src/main/assets/hijri/months.json"
    const val SOURCE_AUTO = "auto"
    const val SOURCE_EGYPT = "EG"
    const val SOURCE_SAUDI = "SA"
    /** The Umm al-Qura calendar alone, without the announcements. */
    const val SOURCE_CALENDAR = "UQ"

    private const val ASSET = "hijri/months.json"
    private const val REFRESH_EVERY_MS = 6 * 3_600_000L

    @Volatile private var app: Context? = null
    @Volatile private var table: Table? = null
    @Volatile private var base: Table? = null

    fun init(context: Context) {
        app = context.applicationContext
    }

    /**
     * The table to use: the downloaded copy when it is newer than the one in the app, with the months the app read
     * itself from the official statements ([HijriWatch]) added where our repository has none yet.
     */
    fun table(context: Context? = app): Table? {
        table?.let { return it }
        val c = context ?: return null
        val b = base ?: run {
            val inApp = runCatching { c.assets.open(ASSET).use { parse(it.readBytes().decodeToString()) } }.getOrNull()
            val saved = runCatching { parse(file(c).readText()) }.getOrNull()
            listOfNotNull(inApp, saved).maxByOrNull { it.updated }
        }
        base = b
        val t = b?.let { Table(it.updated, HijriWatch.merge(it.countries, HijriWatch.found(c))) }
            ?: HijriWatch.found(c).takeIf { it.isNotEmpty() }?.let { Table("", HijriWatch.merge(emptyMap(), it)) }
        table = t
        return t
    }

    /** Builds the table again on its next use, after [HijriWatch] found a month. */
    fun reset() {
        table = null
    }

    /** The prayer settings, read where no caller passes them. */
    fun settings(): SalahSettings = app?.let { Store.get(it).current.settings.salah } ?: SalahSettings()

    private fun file(context: Context) = File(context.filesDir, "hijri/months.json")

    /** Which country's announcements [source] and the place's [country] point to; null for the calendar alone. */
    fun country(source: String, country: String): String? = when (source) {
        SOURCE_CALENDAR -> null
        SOURCE_EGYPT -> SOURCE_EGYPT
        SOURCE_SAUDI -> SOURCE_SAUDI
        else -> if (country.equals("EG", ignoreCase = true)) SOURCE_EGYPT else SOURCE_SAUDI
    }

    /** The date of the civil day [date] by the reader's settings. */
    fun of(date: LocalDate, s: SalahSettings, t: Table? = table(), calendar: (LocalDate) -> HijriDate = { HijriDate.ummAlQura(it) }): HijriDate {
        val shifted = date.plusDays(s.hijriAdjust.toLong())
        val starts = country(s.hijriSource, s.country)?.let { t?.countries?.get(it) }.orEmpty()
        return resolve(shifted, starts, calendar)
    }

    /**
     * The Hijri date of [date] from the announced month [starts] (sorted, checked by [check]) and, around them, the
     * [calendar]. Pure, for tests.
     */
    fun resolve(date: LocalDate, starts: List<Start>, calendar: (LocalDate) -> HijriDate): HijriDate {
        var cur = starts.lastOrNull { !it.start.isAfter(date) } ?: return before(date, starts.firstOrNull(), calendar)
        while (true) {
            val day = ChronoUnit.DAYS.between(cur.start, date).toInt() + 1
            if (day <= 29) return HijriDate(cur.year, cur.month, day)
            val nextIndex = cur.index + 1
            val announced = starts.firstOrNull { it.index == nextIndex }
            val nextStart = announced?.start ?: run {
                // 30 days if the calendar is still in this month the day after day 29, else 29: the next month starts
                // as close to the calendar's as a month of 29 or 30 days allows.
                val after = calendar(cur.start.plusDays(29))
                if (after.index <= cur.index) cur.start.plusDays(30) else cur.start.plusDays(29)
            }
            if (date.isBefore(nextStart)) return HijriDate(cur.year, cur.month, day)
            cur = Start(nextIndex / 12, nextIndex % 12 + 1, nextStart, "")
        }
    }

    /**
     * A day before the first announced month: in the month before it when that is near (its length as close to the
     * calendar's as 29 or 30 days allow), else the calendar's own date.
     */
    private fun before(date: LocalDate, first: Start?, calendar: (LocalDate) -> HijriDate): HijriDate {
        if (first == null) return calendar(date)
        val last = first.start.minusDays(1)
        val h = calendar(last)
        val length = if (h.index == first.index - 1) h.day.coerceIn(29, 30) else 30
        val day = length - ChronoUnit.DAYS.between(date, last).toInt()
        if (day < 1) return calendar(date)
        val prev = first.index - 1
        return HijriDate(prev / 12, prev % 12 + 1, day)
    }

    private val HijriDate.index get() = year * 12 + (month - 1)

    fun parse(json: String): Table {
        val o = JSONObject(json)
        require(o.optInt("format") == 1) { "format" }
        val updated = o.getString("updated")
        val c = o.getJSONObject("countries")
        val map = c.keys().asSequence().associateWith { k ->
            val a = c.getJSONArray(k)
            List(a.length()) { i ->
                val m = a.getJSONObject(i)
                Start(m.getInt("year"), m.getInt("month"), LocalDate.parse(m.getString("start")), m.getString("source"))
            }
        }
        check(map)
        return Table(updated, map)
    }

    /**
     * Refuses a table that can't be right: months out of order, a month that isn't 29 or 30 days long, a year or month
     * out of range, or a statement link that isn't https.
     */
    fun check(countries: Map<String, List<Start>>) {
        for ((k, list) in countries) {
            require(k.matches(Regex("[A-Z]{2}"))) { "country $k" }
            for (m in list) {
                require(m.year in 1400..1600 && m.month in 1..12) { "$k ${m.year}/${m.month}" }
                require(m.source.startsWith("https://")) { "$k ${m.year}/${m.month} source" }
            }
            list.zipWithNext().forEach { (a, b) ->
                val months = b.index - a.index
                val days = ChronoUnit.DAYS.between(a.start, b.start)
                require(months >= 1) { "$k ${b.year}/${b.month} out of order" }
                require(days in 29L * months..30L * months) { "$k ${a.year}/${a.month} to ${b.year}/${b.month}: $days days" }
            }
        }
    }

    /**
     * Reads the newest table from our repository, at most every six hours, off the main thread; [onNew] runs when it
     * brought a newer one.
     */
    fun refresh(context: Context, onNew: () -> Unit = {}) {
        val c = context.applicationContext
        // Around each possible month end the app also looks for the official statement itself.
        runCatching { HijriWatch.check(c) { table = null; onNew() } }
        val prefs = c.getSharedPreferences("hijri_months", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("checked", 0) < REFRESH_EVERY_MS) return
        prefs.edit().putLong("checked", now).apply()
        Thread {
            runCatching {
                val conn = URL(URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                if (conn.responseCode != 200) return@runCatching
                val text = conn.inputStream.use { it.readBytes().decodeToString() }
                val t = parse(text)
                val current = table(c)
                if (current == null || t.updated > (base?.updated ?: current.updated)) {
                    val f = file(c)
                    f.parentFile?.mkdirs()
                    val part = File(f.path + ".part")
                    part.writeText(text)
                    if (part.renameTo(f)) {
                        base = t
                        table = null
                        onNew()
                    }
                }
            }
        }.start()
    }
}
