package com.hazem.itqan.data

/**
 * Search in the Quran by words or part of an ayah, typed in everyday spelling, with or without tashkeel.
 *
 * The Mushaf's Uthmani spelling differs from everyday spelling (ٱلْكِتَٰبُ for الكتاب, ٱلصَّلَوٰةَ for الصلاة,
 * يَٰٓأَيُّهَا for يا أيها, ءَامَنُوا۟ for آمنوا), so both the ayahs and what is typed are reduced to the same skeleton:
 * tashkeel and Quranic marks go, every alef goes (ا أ إ ٱ and the small alef, and a waw written for an alef as in
 * صلوٰة), ة is read as ه, ى and the small yeh as ي, ؤ as و, and the spaces go, so that يا أيها matches يَٰٓأَيُّهَا.
 * A match has to start at the start of a word. Hamza (ء آ ئ and the hamza above) is kept when the search has one,
 * so شيء does not find شيطان; without one, or when that finds nothing, hamza is left out too, so امنوا finds ءَامَنُوا۟.
 * The tashkeel typed is not compared: the Mushaf's marks are written differently from everyday tashkeel.
 */
object QuranSearch {
    data class Hit(val surah: Int, val ayah: Int, val text: String, val ranges: List<IntRange>)
    data class Result(val hits: List<Hit>, val total: Int, val limited: Boolean)

    /** One ayah reduced to its skeleton: [chars], where each came from in the text ([src]), and which start a word. */
    internal class Skeleton(val chars: String, val src: IntArray, val wordStart: BooleanArray)

    internal class Entry(val surah: Int, val ayah: Int, val text: String, val strict: Skeleton, val loose: Skeleton)

    /** Ayahs ready to search: Hafs, or one of the riwayat's Mushafs (see [index]). */
    class Index internal constructor(internal val entries: List<Entry>)

    @Volatile private var hafs: Index? = null
    @Volatile private var hafsMarked: Index? = null

    private fun entries(quran: Quran): Index = hafs ?: synchronized(this) {
        hafs ?: index(quran.surahs.flatMap { s -> quran.ayahsOf(s.number) }.map { a -> Triple(a.surah, a.number, a.text) })
            .also { hafs = it }
    }

    /** Hafs with the Mushaf's pause marks after their words (see [AyahText]), so the results show them; the marks are not searched. */
    private fun marked(quran: Quran, marks: Map<Long, Map<Int, String>>): Index = hafsMarked ?: synchronized(this) {
        hafsMarked ?: index(quran.surahs.flatMap { s -> quran.ayahsOf(s.number) }.map { a -> Triple(a.surah, a.number, AyahText.text(a, marks)) })
            .also { hafsMarked = it }
    }

    /** An index of other ayahs: (surah, ayah, text as that Mushaf writes it), in the Mushaf's order. */
    fun index(ayahs: List<Triple<Int, Int, String>>): Index =
        Index(ayahs.map { (s, a, t) -> Entry(s, a, t, skeleton(t, true), skeleton(t, false)) })

    private const val HAMZA = "ءآئٔ"

    /** What [c] at [i] becomes in the skeleton, or null when it is left out. */
    private fun map(t: String, i: Int, keepHamza: Boolean): Char? {
        val c = t[i]
        if (c == 'و' && i + 1 < t.length && t[i + 1] == 'ٰ') return null
        return when (c) {
            'ة' -> 'ه'
            'ى', 'ی', 'ۧ', 'ۦ', 'ے' -> 'ي'  // ے: the riwayat's Mushafs write some final yehs so
            'ؤ' -> 'و'
            'ء', 'آ', 'ئ', 'ٔ' -> if (keepHamza) 'ء' else null
            'ا', 'أ', 'إ', 'ٱ', 'ـ' -> null
            else -> if (c in 'ء'..'ي') c else null
        }
    }

    internal fun skeleton(t: String, keepHamza: Boolean): Skeleton {
        val out = StringBuilder()
        val src = ArrayList<Int>()
        val starts = ArrayList<Boolean>()
        var word = true
        for (i in t.indices) {
            if (t[i].isWhitespace()) { word = true; continue }
            val o = map(t, i, keepHamza) ?: continue
            out.append(o); src.add(i); starts.add(word); word = false
        }
        return Skeleton(out.toString(), src.toIntArray(), starts.toBooleanArray())
    }

    private fun kept(t: String, i: Int, keepHamza: Boolean) = !t[i].isWhitespace() && map(t, i, keepHamza) != null

    /** Where [q] is found in [s], as ranges of the ayah's text: whole marks and the letters left out are included. */
    private fun find(e: Entry, s: Skeleton, q: String, keepHamza: Boolean): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        var p = s.chars.indexOf(q)
        while (p >= 0) {
            if (s.wordStart[p]) {
                var from = s.src[p]
                while (from > 0 && !e.text[from - 1].isWhitespace() && !kept(e.text, from - 1, keepHamza)) from--
                var to = s.src[p + q.length - 1]
                while (to + 1 < e.text.length && !e.text[to + 1].isWhitespace() && !kept(e.text, to + 1, keepHamza)) to++
                ranges.add(from..to)
            }
            p = s.chars.indexOf(q, p + 1)
        }
        return ranges
    }

    /** The ayahs with [query], in the Mushaf's order: the first [limit] of them, and how many there are. */
    fun search(quran: Quran, query: String, limit: Int = 300): Result = search(entries(quran), query, limit)

    /** The same search, with the results showing the Mushaf's pause marks ([marks] from [AyahText.load]). */
    fun search(quran: Quran, query: String, marks: Map<Long, Map<Int, String>>, limit: Int = 300): Result =
        if (marks.isEmpty()) search(quran, query, limit) else search(marked(quran, marks), query, limit)

    /** The same search in [index]. */
    fun search(index: Index, query: String, limit: Int = 300): Result {
        val all = index.entries
        val hamza = query.any { it in HAMZA }
        for (keep in if (hamza) listOf(true, false) else listOf(false)) {
            val q = skeleton(query, keep).chars
            if (q.isEmpty()) return Result(emptyList(), 0, false)
            var total = 0
            val hits = ArrayList<Hit>()
            for (e in all) {
                val r = find(e, if (keep) e.strict else e.loose, q, keep)
                if (r.isEmpty()) continue
                total++
                if (hits.size < limit) hits.add(Hit(e.surah, e.ayah, e.text, r))
            }
            if (total > 0) return Result(hits, total, total > hits.size)
        }
        return Result(emptyList(), 0, false)
    }
}
