package com.hazem.itqan.adhkar

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The plain logic behind the dhikr counts, kept apart from the phone so it can be tested: how two writings of one dhikr
 * become one key, the periods of the statistics page, the totals in a period, and the backup file's dhikr part.
 */
object DhikrStats {

    /**
     * The adhkar to pick from in the tasbih, in full tashkeel. The first seven are the dhikr reminder's; the rest are
     * in Hisn al-Muslim (the morning adhkar and the adhkar after the prayer).
     */
    val CHOICES: List<String> = Adhkar.REMINDERS + listOf(
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
        "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
        "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
        "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ",
    )

    /** The longest dhikr a reader may type in, in characters. */
    const val MAX_OWN = 300

    /**
     * One dhikr's key: the letters alone, so that "سُبْحانَ اللهِ" in Hisn al-Muslim and "سُبْحَانَ اللَّهِ" in the tasbih
     * count as one. The tashkeel, the tatweel, the punctuation and extra spaces are left out, the hamza forms of alif
     * become a bare alif, alif maqsura becomes ya, and Latin letters are lower case.
     */
    fun key(text: String): String {
        val sb = StringBuilder(text.length)
        var space = false
        for (ch in text) {
            val c = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                else -> ch
            }
            val diacritic = c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06ED' || c == '\u0640'
            when {
                diacritic -> {}
                c.isLetterOrDigit() -> {
                    if (space && sb.isNotEmpty()) sb.append(' ')
                    space = false
                    sb.append(c.lowercaseChar())
                }
                else -> space = true
            }
        }
        return sb.toString()
    }

    /**
     * The key a count goes under now. The corrected copy of the adhkar (version 2) changed the letters or the spaces of a
     * few words, which makes another key for their dhikr; what was said before belongs to the new one. Every other
     * correction was in the tashkeel, which a key leaves out.
     */
    fun currentKey(key: String): String = REWRITTEN.firstOrNull { it.old in key && it.isOf(key) }?.let { key.replace(it.old, it.new) } ?: key

    /** [old] words written as [new] now, in the dhikr that begins with [starts] and ends with [ends] and in no other. */
    private class Rewritten(val old: String, val new: String, val starts: String, val ends: String) {
        fun isOf(key: String) = key.startsWith(starts) && key.endsWith(ends)
    }

    private val REWRITTEN = listOf(
        // Surat an-Nas, before sleep and after the prayer.
        Rewritten("من الجنة و الناس", "من الجنة والناس", "يجمع كفيه ثم ينفث", ""),
        Rewritten("من الجنة و الناس", "من الجنة والناس", "", "بعد كل صلاة"),
        // Morning, evening, and sayyid al-istighfar in both.
        Rewritten("اعوذبك من الكسل", "اعوذ بك من الكسل", "اصبحنا واصبح الملك لله", "وعذاب في القبر"),
        Rewritten("اعوذبك من الكسل", "اعوذ بك من الكسل", "امسينا وامسي الملك لله", "وعذاب في القبر"),
        Rewritten("اعوذبك من شر ما صنعت", "اعوذ بك من شر ما صنعت", "اللهم انت ربي لا اله الا انت خلقتني", "الذنوب الا انت"),
        // The prayer for rain.
        Rewritten("واحيي بلدك", "واحي بلدك", "اللهم اسق عبادك", "الميت"),
    )

    /**
     * What was kept, as the adhkar are written [now] (each key's writings in the app): the counts under today's keys, and the
     * corrected words in place of the ones a dhikr was first said with. No count is lost or changed.
     */
    fun renewed(s: Snapshot, now: Map<String, List<String>>): Snapshot {
        val counts =
            if (s.counts.none { currentKey(it.key) != it.key }) s.counts
            else s.counts.groupBy { it.day to currentKey(it.key) }.map { (k, list) -> Count(k.first, k.second, list.sumOf { it.n }) }
        val texts = s.texts.entries.associate { (k, t) ->
            val key = currentKey(k)
            key to (now[key]?.let { if (t in it) t else it.first() } ?: t)
        }
        return s.copy(counts = counts, texts = texts)
    }

    /** A dhikr the reader typed, cleaned: one line, no extra spaces, at most [MAX_OWN] characters; null when empty. */
    fun cleanOwn(text: String): String? {
        val t = text.replace(Regex("\\s+"), " ").trim().take(MAX_OWN).trim()
        return if (key(t).isEmpty()) null else t
    }

    enum class Period { DAY, WEEK, MONTH, YEAR }

    /**
     * The days of a period, first and last: the period that holds [today], moved back [back] periods. A week starts on
     * [weekStart] (Saturday in Egypt).
     */
    fun range(period: Period, today: LocalDate, back: Int, weekStart: DayOfWeek): ClosedRange<LocalDate> = when (period) {
        Period.DAY -> today.minusDays(back.toLong()).let { it..it }
        Period.WEEK -> {
            val first = today.with(TemporalAdjusters.previousOrSame(weekStart)).minusWeeks(back.toLong())
            first..first.plusDays(6)
        }
        Period.MONTH -> {
            val first = today.withDayOfMonth(1).minusMonths(back.toLong())
            first..first.plusMonths(1).minusDays(1)
        }
        Period.YEAR -> {
            val first = today.withDayOfYear(1).minusYears(back.toLong())
            first..first.plusYears(1).minusDays(1)
        }
    }

    /** One day's count of one dhikr. */
    data class Count(val day: LocalDate, val key: String, val n: Int)

    /** A period's totals: all of it, the days with any dhikr, the chart's bars and the adhkar said most, most first. */
    data class Summary(val total: Long, val days: Int, val bars: List<Long>, val top: List<Pair<String, Long>>)

    /**
     * The totals of the days in [range]. The bars are one per day for a week or a month, one per month for a year, and
     * none for a single day (its list of adhkar is its chart).
     */
    fun summarize(counts: List<Count>, period: Period, range: ClosedRange<LocalDate>): Summary {
        val inside = counts.filter { it.n > 0 && it.day in range }
        val byKey = HashMap<String, Long>()
        val days = HashSet<LocalDate>()
        for (c in inside) {
            byKey[c.key] = (byKey[c.key] ?: 0L) + c.n
            days += c.day
        }
        val bars = when (period) {
            Period.DAY -> emptyList()
            Period.WEEK, Period.MONTH -> {
                val n = (range.endInclusive.toEpochDay() - range.start.toEpochDay() + 1).toInt()
                val b = LongArray(n)
                for (c in inside) b[(c.day.toEpochDay() - range.start.toEpochDay()).toInt()] += c.n.toLong()
                b.toList()
            }
            Period.YEAR -> {
                val b = LongArray(12)
                for (c in inside) b[c.day.monthValue - 1] += c.n.toLong()
                b.toList()
            }
        }
        val top = byKey.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key }).map { it.key to it.value }
        return Summary(byKey.values.sum(), days.size, bars, top)
    }

    /** Everything kept about the adhkar, as it goes into a backup file. */
    data class Snapshot(
        val counts: List<Count> = emptyList(),
        /** The words shown for each key, as first said. */
        val texts: Map<String, String> = emptyMap(),
        /** The reader's own adhkar, in the order added. */
        val own: List<String> = emptyList(),
        /** The tasbih's count for each dhikr, kept until Restart. */
        val running: Map<String, Int> = emptyMap(),
        /** The dhikr picked in the tasbih, by its words. */
        val selected: String? = null,
    )

    const val FORMAT = 1

    fun toJson(s: Snapshot): JSONObject = JSONObject().apply {
        put("format", FORMAT)
        put("counts", JSONArray().apply { s.counts.forEach { put(JSONArray().put(it.day.toString()).put(it.key).put(it.n)) } })
        put("texts", JSONObject().apply { s.texts.forEach { (k, v) -> put(k, v) } })
        put("own", JSONArray(s.own))
        put("running", JSONObject().apply { s.running.forEach { (k, v) -> put(k, v) } })
        s.selected?.let { put("selected", it) }
    }

    /** Reads a backup file's dhikr part; what can't be read is left out, and null means it isn't one at all. */
    fun fromJson(o: JSONObject?): Snapshot? {
        if (o == null || o.optInt("format", 0) !in 1..FORMAT) return null
        val counts = ArrayList<Count>()
        o.optJSONArray("counts")?.let { a ->
            for (i in 0 until a.length()) {
                val r = a.optJSONArray(i) ?: continue
                val day = runCatching { LocalDate.parse(r.optString(0)) }.getOrNull() ?: continue
                val k = r.optString(1)
                val n = r.optInt(2, 0)
                if (k.isNotEmpty() && n > 0) counts += Count(day, k, n)
            }
        }
        fun strings(name: String): Map<String, String> = buildMap {
            o.optJSONObject(name)?.let { t -> t.keys().forEach { k -> t.optString(k).takeIf { it.isNotEmpty() }?.let { put(k, it) } } }
        }
        val running = buildMap {
            o.optJSONObject("running")?.let { t -> t.keys().forEach { k -> t.optInt(k, 0).takeIf { it > 0 }?.let { put(k, it) } } }
        }
        val own = buildList {
            o.optJSONArray("own")?.let { a -> for (i in 0 until a.length()) cleanOwn(a.optString(i))?.let { if (none { x -> key(x) == key(it) }) add(it) } }
        }
        return Snapshot(counts, strings("texts"), own, running, o.optString("selected").takeIf { it.isNotEmpty() })
    }
}
