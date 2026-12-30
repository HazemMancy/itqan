package com.hazem.itqan.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/**
 * The app itself looks for the official statement of each new Hijri month, around each day the month can end: from
 * the 29th of the month until two days after the 30th. In Egypt that is Dar al-Ifta's crescent statement
 * (www.dar-alifta.org), in Saudi Arabia the Supreme Court's statement as published by the Umm al-Qura gazette
 * (www.uqn.gov.sa). It reads only those two sites, over https, and only for the country the reader's settings point to.
 *
 * A first day is taken from a page only when all of these hold: the page is on that official site; it is a crescent
 * statement for the month that is due, of the year that is due; and the day it names is the 30th or the 31st day after
 * the month began (so the month that ends has 29 or 30 days), with its weekday and date, as the statement writes them,
 * both matching that day. A page that names no such day, or a day that doesn't fit, is passed over and the date
 * carries on as before (by the Umm al-Qura calendar, see [HijriMonths]).
 *
 * The months found are kept on the phone (filesDir/hijri/found.json) and used with the months in our repository; where
 * both have a month, the repository's (reviewed) entry is used.
 */
object HijriWatch {
    private const val FILE = "hijri/found.json"
    private const val EVERY_MS = 2 * 3_600_000L
    private const val MAX_BYTES = 2_000_000
    private val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

    /** The official sites, by country: the hosts a statement may come from, and the pages that list the newest items. */
    val HOSTS = mapOf(
        HijriMonths.SOURCE_EGYPT to setOf("www.dar-alifta.org", "dar-alifta.org"),
        HijriMonths.SOURCE_SAUDI to setOf("www.uqn.gov.sa", "uqn.gov.sa", "portal.uqn.gov.sa"),
    )
    val LISTS = mapOf(
        HijriMonths.SOURCE_EGYPT to listOf("https://www.dar-alifta.org/ar/articles", "https://www.dar-alifta.org/ar/mediacenter"),
        HijriMonths.SOURCE_SAUDI to listOf("https://www.uqn.gov.sa/news/official-statements", "https://www.uqn.gov.sa/news"),
    )

    // ---------------------------------------------------------------------------------------------- Text (pure)

    /** Arabic text made comparable: no harakat or tatweel, one form of alif, ya and taa marbuta, Western digits. */
    fun normalize(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                in '\u064B'..'\u065F', '\u0670', '\u0640', '\u06E1', '\u06E2' -> {}
                'أ', 'إ', 'آ', 'ٱ' -> b.append('ا')
                'ى' -> b.append('ي')
                'ة' -> b.append('ه')
                'ؤ' -> b.append('و')
                'ئ' -> b.append('ي')
                in '\u0660'..'\u0669' -> b.append('0' + (c - '\u0660'))
                in '\u06F0'..'\u06F9' -> b.append('0' + (c - '\u06F0'))
                '\u00A0', '\u200F', '\u200E', '\u200B', '\u202B', '\u202C' -> b.append(' ')
                else -> b.append(c)
            }
        }
        return b.toString().replace(Regex("\\s+"), " ").trim()
    }

    /** The readable text of an HTML page: scripts and styles dropped, tags made spaces, entities decoded. */
    fun htmlText(html: String): String {
        var t = html.replace(Regex("(?is)<(script|style|noscript)\\b.*?</\\1\\s*>"), " ")
        t = t.replace(Regex("(?s)<!--.*?-->"), " ")
        t = t.replace(Regex("<[^>]*>"), " ")
        return entities(t)
    }

    private fun entities(s: String): String = s
        .replace(Regex("&#[xX]([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: " " }
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: " " }
        .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    /** The links of an HTML page with their text, made absolute against [base]. */
    fun links(html: String, base: String): List<Pair<String, String>> =
        Regex("(?is)<a\\b[^>]*?href\\s*=\\s*([\"'])(.*?)\\1[^>]*>(.*?)</a>").findAll(html).mapNotNull { m ->
            val href = entities(m.groupValues[2]).trim()
            if (href.isEmpty() || href.startsWith("#") || href.startsWith("javascript:", ignoreCase = true)) return@mapNotNull null
            val abs = runCatching { URL(URL(base), href).toString() }.getOrNull() ?: return@mapNotNull null
            abs to htmlText(m.groupValues[3])
        }.distinctBy { it.first }.toList()

    /** True when [url] is https on one of [country]'s official hosts. */
    fun official(country: String, url: String): Boolean {
        val u = runCatching { URL(url) }.getOrNull() ?: return false
        return u.protocol == "https" && u.host.lowercase() in HOSTS[country].orEmpty()
    }

    /**
     * The statement pages worth opening among [links] of a list page of [country]'s site, for the month [month]: on the
     * official host, an article's own page, and with the month's name and a word of the statement in its link or text.
     */
    fun candidates(country: String, links: List<Pair<String, String>>, month: Int): List<String> {
        val names = MONTH_NAMES[month - 1]
        return links.filter { (url, text) ->
            if (!official(country, url)) return@filter false
            val path = URL(url).path
            val article = if (country == HijriMonths.SOURCE_EGYPT) Regex("^/ar/articles/details/\\d+(/.*)?$").matches(path)
            else Regex("^/(?:news|News)/(?:[a-z-]+/)?\\d+/?$").matches(path) || path == "/details"
            if (!article) return@filter false
            val words = normalize(java.net.URLDecoder.decode(path, "UTF-8").replace('-', ' ') + " " + text)
            names.any { words.contains(it) } && STATEMENT_WORDS.any { words.contains(it) }
        }.map { it.first }.take(4)
    }

    private val STATEMENT_WORDS = listOf("رويه هلال", "غره شهر", "اول ايام", "عيد", "المكمل", "المتمم")

    /** Hijri month names as statements write them, normalized, longest first within each month. */
    val MONTH_NAMES: List<List<String>> = listOf(
        listOf("المحرم", "محرم"),
        listOf("صفر"),
        listOf("ربيع الاول"),
        listOf("ربيع الاخر", "ربيع الثاني"),
        listOf("جمادي الاولي", "جمادي الاول"),
        listOf("جمادي الاخره", "جمادي الاخر", "جمادي الثانيه"),
        listOf("رجب"),
        listOf("شعبان"),
        listOf("رمضان"),
        listOf("شوال"),
        listOf("ذي القعده", "ذو القعده", "ذا القعده"),
        listOf("ذي الحجه", "ذو الحجه", "ذا الحجه"),
    )

    private val GREGORIAN = listOf(
        listOf("يناير", "كانون الثاني"), listOf("فبراير", "شباط"), listOf("مارس", "اذار"), listOf("ابريل", "نيسان"),
        listOf("مايو", "ايار"), listOf("يونيو", "حزيران"), listOf("يوليو", "تموز"), listOf("اغسطس", "اب"),
        listOf("سبتمبر", "ايلول"), listOf("اكتوبر", "تشرين الاول"), listOf("نوفمبر", "تشرين الثاني"), listOf("ديسمبر", "كانون الاول"),
    )

    private val WEEKDAYS = mapOf(
        "الاحد" to DayOfWeek.SUNDAY, "الاثنين" to DayOfWeek.MONDAY, "الثلاثاء" to DayOfWeek.TUESDAY,
        "الاربعاء" to DayOfWeek.WEDNESDAY, "الخميس" to DayOfWeek.THURSDAY, "الجمعه" to DayOfWeek.FRIDAY,
        "السبت" to DayOfWeek.SATURDAY,
    )

    private val UNITS = listOf("الاول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع")

    /** "الحادي عشر" → 11, "التاسع والعشرين" → 29, "العاشر" → 10, "15" → 15; null for anything else. */
    fun dayNumber(phrase: String): Int? {
        val p = normalize(phrase).replace(Regex("^(?:من |يوم )"), "").trim()
        p.toIntOrNull()?.let { return it.takeIf { d -> d in 1..31 } }
        val unit = { w: String -> UNITS.indexOf(if (w == "الحادي") "الاول" else w).takeIf { it >= 0 }?.plus(1) }
        return when {
            p == "العاشر" -> 10
            p == "العشرين" -> 20
            p == "الثلاثين" -> 30
            p.endsWith(" عشر") -> unit(p.removeSuffix(" عشر"))?.let { 10 + it }
            p.endsWith(" والعشرين") -> unit(p.removeSuffix(" والعشرين"))?.let { 20 + it }
            p.endsWith(" والثلاثين") -> unit(p.removeSuffix(" والثلاثين"))?.let { 30 + it }?.takeIf { it <= 31 }
            p == "الحادي" -> null
            else -> unit(p)
        }
    }

    private fun gregorianMonth(word: String): Int? {
        val w = normalize(word)
        GREGORIAN.forEachIndexed { i, names -> if (names.any { w.startsWith(it) }) return i + 1 }
        return null
    }

    /** What a statement says of the first day: its weekday and Gregorian day and month, where it gives them. */
    data class Said(val weekday: DayOfWeek?, val day: Int?, val month: Int?, val year: Int?) {
        fun fits(d: LocalDate) = (weekday == null || d.dayOfWeek == weekday) && (day == null || d.dayOfMonth == day) &&
            (month == null || d.monthValue == month) && (year == null || d.year == year) && (weekday != null || day != null)
    }

    /**
     * The first day of Hijri [month] of [year] that the statement [text] of [country] announces, among [days] (the days
     * the month can start on); null when the page is not such a statement, names no such day, or fits none or both.
     * Pure, for tests.
     */
    fun firstDay(country: String, text: String, year: Int, month: Int, days: List<LocalDate>): LocalDate? {
        val t = normalize(text)
        val names = MONTH_NAMES[month - 1]
        // A crescent statement of that month and year.
        if (!t.contains("هلال")) return null
        if (!names.any { t.contains(it) }) return null
        if (!t.contains("$year")) return null
        val said = when (country) {
            HijriMonths.SOURCE_EGYPT -> egypt(t, names)
            HijriMonths.SOURCE_SAUDI -> saudi(t, year, month, names)
            else -> emptyList()
        }
        val fit = days.filter { d -> said.isNotEmpty() && said.all { it.fits(d) } }
        return fit.singleOrNull()
    }

    /**
     * Dar al-Ifta: "يوم الأربعاء الموافق الحادي عشر من شهر نوفمبر لعام ... هو أول أيام شهر جمادى الآخرة". Also its
     * "... هو المتمم لشهر ..." sentence, the day before, is read where it is given, and must agree.
     */
    private fun egypt(t: String, names: List<String>): List<Said> {
        val out = mutableListOf<Said>()
        val name = names.joinToString("|") { Regex.escape(it) }
        val first = Regex("يوم (\\S+) الموافق (.{1,30}?) من (?:شهر )?(\\S+)(?: لعام [^.،]{0,45}?)? هو اول ايام شهر (?:$name)")
        first.findAll(t).forEach { m ->
            val wd = WEEKDAYS[m.groupValues[1]]
            out += Said(wd, dayNumber(m.groupValues[2]), gregorianMonth(m.groupValues[3]), null)
        }
        return out.distinct()
    }

    /**
     * The Supreme Court (Umm al-Qura gazette): "أن يوم الثلاثاء 1/ 1/ 1448هـ -حسب تقويم أم القرى- الموافق 16/ 6/ 2026م،
     * هو غرة شهر محرم", or "... 18 مايو 2026م", or, for the Eids, "... هو يوم عيد الفطر".
     */
    private fun saudi(t: String, year: Int, month: Int, names: List<String>): List<Said> {
        val out = mutableListOf<Said>()
        val hijri = Regex("(?:يوم (?:غد |غدا )?(\\S+) )?(?<!\\d)0?1 ?/ ?0?$month ?/ ?$year ?ه(.{0,40}?)الموافق ?(\\d{1,2}) ?(?:/ ?(\\d{1,2}) ?/ ?(\\d{4})|(\\S+)(?: \\S+)?? (\\d{4}))")
        hijri.findAll(t).forEach { m ->
            val wd = WEEKDAYS[m.groupValues[1]]
            val day = m.groupValues[3].toInt()
            val gm = m.groupValues[4].toIntOrNull() ?: gregorianMonth(m.groupValues[6])
            val gy = (m.groupValues[5].ifEmpty { m.groupValues[7] }).toIntOrNull()
            out += Said(wd, day, gm, gy)
        }
        if (out.isEmpty()) {
            // "أن يوم غد الإثنين 1/ 12/ 1447هـ" with no Gregorian date: the weekday alone, next to the Hijri first.
            Regex("يوم (?:غد |غدا )?(\\S+) (?<!\\d)0?1 ?/ ?0?$month ?/ ?$year ?ه").findAll(t).forEach { m ->
                WEEKDAYS[m.groupValues[1]]?.let { out += Said(it, null, null, null) }
            }
        }
        // The page must say this day begins the month (or is its Eid), not only mention the date.
        val name = names.joinToString("|") { Regex.escape(it) }
        val begins = Regex("(?:غره|اول ايام) (?:شهر )?(?:$name)").containsMatchIn(t) ||
            (month == 10 && t.contains("عيد الفطر"))
        return if (begins) out.distinct() else emptyList()
    }

    // ---------------------------------------------------------------------------------------------- When to look

    /** The month that is due next for [starts] on [today], with the two days it can begin on; null outside the window. */
    data class Due(val year: Int, val month: Int, val days: List<LocalDate>)

    fun due(today: LocalDate, starts: List<HijriMonths.Start>, calendar: (LocalDate) -> HijriDate): Due? {
        // The month today is in, and the day it began.
        val h = HijriMonths.resolve(today, starts, calendar)
        val begin = today.minusDays(h.day - 1L)
        return when {
            // From the 29th: the next month begins on the 30th or the 31st day.
            h.day >= 29 -> {
                val next = h.year * 12 + h.month
                if (starts.any { it.index == next }) null else Due(next / 12, next % 12 + 1, listOf(begin.plusDays(29), begin.plusDays(30)))
            }
            // The first two days of a month that no statement has announced yet: its statement may still come.
            h.day <= 2 -> {
                val index = h.year * 12 + h.month - 1
                if (starts.any { it.index == index }) return null
                val prev = HijriMonths.resolve(begin.minusDays(1), starts, calendar)
                val prevBegin = begin.minusDays(prev.day.toLong())
                Due(h.year, h.month, listOf(prevBegin.plusDays(29), prevBegin.plusDays(30)))
            }
            else -> null
        }
    }

    // ---------------------------------------------------------------------------------------------- On the phone

    @Volatile private var found: Map<String, List<HijriMonths.Start>>? = null

    private fun file(c: Context) = File(c.filesDir, FILE)

    /** The months the app found itself, by country. */
    fun found(c: Context?): Map<String, List<HijriMonths.Start>> {
        found?.let { return it }
        val ctx = c ?: return emptyMap()
        val m = runCatching { read(file(ctx).readText()) }.getOrDefault(emptyMap())
        found = m
        return m
    }

    fun read(json: String): Map<String, List<HijriMonths.Start>> {
        val o = JSONObject(json).getJSONObject("countries")
        return o.keys().asSequence().associateWith { k ->
            val a = o.getJSONArray(k)
            List(a.length()) { i ->
                val m = a.getJSONObject(i)
                HijriMonths.Start(m.getInt("year"), m.getInt("month"), LocalDate.parse(m.getString("start")), m.getString("source"))
            }
        }
    }

    private fun write(c: Context, m: Map<String, List<HijriMonths.Start>>) {
        val countries = JSONObject()
        m.forEach { (k, list) ->
            countries.put(k, JSONArray(list.map {
                JSONObject().put("year", it.year).put("month", it.month).put("start", it.start.toString()).put("source", it.source)
            }))
        }
        val f = file(c)
        f.parentFile?.mkdirs()
        val part = File(f.path + ".part")
        part.writeText(JSONObject().put("format", 1).put("countries", countries).toString())
        if (part.renameTo(f)) found = m
    }

    /**
     * [base] (our repository's months) with the months found on the phone added where the repository has none, for
     * each country whose list then still passes [HijriMonths.check]. Pure, for tests.
     */
    fun merge(base: Map<String, List<HijriMonths.Start>>, extra: Map<String, List<HijriMonths.Start>>): Map<String, List<HijriMonths.Start>> {
        if (extra.isEmpty()) return base
        val out = base.toMutableMap()
        for ((k, list) in extra) {
            val have = base[k].orEmpty()
            val add = list.filter { e -> have.none { it.index == e.index } }
            if (add.isEmpty()) continue
            val merged = (have + add).sortedBy { it.index }
            if (runCatching { HijriMonths.check(mapOf(k to merged)) }.isSuccess) out[k] = merged
        }
        return out
    }

    private fun get(url: String): Pair<String, String>? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
            conn.setRequestProperty("Accept-Language", "ar")
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { s ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16_384)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
                out.toByteArray()
            }
            return conn.url.toString() to bytes.decodeToString()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Looks for the statement of the month that is due, for the reader's country, at most every two hours and only
     * around a month's end; off the main thread. [onNew] runs when a new month was found.
     */
    fun check(context: Context, onNew: () -> Unit = {}) {
        val c = context.applicationContext
        val s = HijriMonths.settings()
        val country = HijriMonths.country(s.hijriSource, s.country) ?: return
        if (country !in HOSTS) return
        val prefs = c.getSharedPreferences("hijri_watch", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("checked_$country", 0) < EVERY_MS) return
        val today = LocalDate.now(CAIRO)
        val starts = HijriMonths.table(c)?.countries?.get(country).orEmpty()
        val due = due(today, starts, { HijriDate.ummAlQura(it) }) ?: return
        prefs.edit().putLong("checked_$country", now).apply()
        Thread {
            runCatching {
                val pages = LISTS[country].orEmpty().flatMap { list ->
                    val got = runCatching { get(list) }.getOrNull() ?: return@flatMap emptyList()
                    if (!official(country, got.first)) emptyList() else candidates(country, links(got.second, got.first), due.month)
                }.distinct().take(6)
                for (page in pages) {
                    val got = runCatching { get(page) }.getOrNull() ?: continue
                    // The page as it was finally served must still be on the official site.
                    if (!official(country, got.first)) continue
                    val day = firstDay(country, htmlText(got.second), due.year, due.month, due.days) ?: continue
                    val start = HijriMonths.Start(due.year, due.month, day, got.first)
                    val all = found(c).toMutableMap()
                    all[country] = (all[country].orEmpty().filter { it.index != start.index } + start).sortedBy { it.index }.takeLast(24)
                    write(c, all)
                    HijriMonths.reset()
                    onNew()
                    break
                }
            }
        }.start()
    }
}
