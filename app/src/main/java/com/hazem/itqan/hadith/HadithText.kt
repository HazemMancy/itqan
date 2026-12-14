package com.hazem.itqan.hadith

import java.text.Normalizer

/** Searching and quoting hadith text. */
object HadithText {
    /** Tashkeel, Quranic marks and tatweel: what a search without tashkeel ignores. */
    internal fun isMark(c: Char): Boolean =
        c in 'ؐ'..'ؚ' || c in 'ً'..'ٟ' || c == 'ٰ' || c in 'ۖ'..'ۭ' || c == 'ـ'

    /** One spelling for letters often written more than one way: alef with hamza or madda, alef maqsura, ta marbuta, hamza seats. */
    private fun fold(c: Char): Char = when (c) {
        'آ', 'أ', 'إ', 'ٱ' -> 'ا'
        'ى' -> 'ي'
        'ة' -> 'ه'
        'ؤ' -> 'و'
        'ئ' -> 'ي'
        else -> c
    }

    private fun isLetter(c: Char): Boolean = c in 'ء'..'ي' || c in '0'..'9'

    /**
     * The form the search index holds: no tashkeel, one spelling for the letters above, and only Arabic letters and
     * digits, one space between words. Must match normalize() in .github/scripts/hadith.py, which built the index.
     */
    fun normalize(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFC)
        val out = StringBuilder(n.length)
        var space = false
        for (c in n) {
            if (isMark(c)) continue
            val f = fold(c)
            if (isLetter(f)) {
                if (space && out.isNotEmpty()) out.append(' ')
                space = false
                out.append(f)
            } else {
                space = true
            }
        }
        return out.toString()
    }

    /** One word of a text as [normalize] writes it, and where it stands in the text ([start] until [end]). */
    data class Word(val norm: String, val start: Int, val end: Int)

    /** The words of [text] as [normalize] reads them, each with its place in [text] (tashkeel included). */
    fun words(text: String): List<Word> {
        val out = ArrayList<Word>()
        val cur = StringBuilder()
        var start = -1
        var end = -1
        fun flush() {
            if (cur.isNotEmpty()) out.add(Word(cur.toString(), start, end))
            cur.clear()
            start = -1
        }
        for (i in text.indices) {
            val c = text[i]
            if (isMark(c)) { if (start >= 0) end = i + 1; continue }
            val f = fold(c)
            if (isLetter(f)) {
                if (start < 0) start = i
                cur.append(f)
                end = i + 1
            } else {
                flush()
            }
        }
        flush()
        return out
    }

    /** Whether [s] has any tashkeel (fatha, damma, kasra, sukun, shadda, tanween...). */
    fun hasTashkeel(s: String): Boolean = s.any { it in 'ً'..'ْ' }

    private fun isHaraka(c: Char) = c in 'ً'..'ٟ' || c == 'ٰ'

    /** One typed word: its letters (folded) and the marks typed after each. */
    private class Typed(val letters: CharArray, val marks: Array<Set<Char>>)

    private fun typedWords(query: String): List<Typed> {
        val q = Normalizer.normalize(query, Normalizer.Form.NFC)
        val words = ArrayList<Typed>()
        val letters = ArrayList<Char>()
        val marks = ArrayList<MutableSet<Char>>()
        fun flush() {
            if (letters.isNotEmpty()) words.add(Typed(letters.toCharArray(), marks.map { it.toSet() }.toTypedArray()))
            letters.clear()
            marks.clear()
        }
        for (c in q) {
            when {
                isHaraka(c) -> marks.lastOrNull()?.add(c)
                c == 'ـ' -> {}
                isLetter(fold(c)) -> {
                    letters.add(fold(c))
                    marks.add(mutableSetOf())
                }
                else -> flush()
            }
        }
        flush()
        return words
    }

    /** The text's letters (folded), where each starts in the text, and the marks after each. */
    private class Plain(val letters: CharArray, val starts: IntArray, val ends: IntArray, val marks: Array<Set<Char>>, val wordStart: BooleanArray)

    private fun plain(text: String): Plain {
        val letters = ArrayList<Char>()
        val starts = ArrayList<Int>()
        val ends = ArrayList<Int>()
        val marks = ArrayList<MutableSet<Char>>()
        val wordStart = ArrayList<Boolean>()
        var boundary = true
        for ((i, c) in text.withIndex()) {
            if (isMark(c)) {
                if (marks.isNotEmpty() && !boundary) {
                    if (isHaraka(c)) marks.last().add(c)
                    ends[ends.lastIndex] = i + 1
                }
                continue
            }
            val f = fold(c)
            if (isLetter(f)) {
                letters.add(f)
                starts.add(i)
                ends.add(i + 1)
                marks.add(mutableSetOf())
                wordStart.add(boundary)
                boundary = false
            } else {
                boundary = true
            }
        }
        return Plain(letters.toCharArray(), starts.toIntArray(), ends.toIntArray(), marks.map { it.toSet() }.toTypedArray(), wordStart.toBooleanArray())
    }

    /** Where [w] starts in [p], as a word or the start of one; with [tashkeel], the typed marks must be on those letters. */
    private fun find(p: Plain, w: Typed, tashkeel: Boolean, from: Int = 0): Int {
        val n = w.letters.size
        var i = from
        while (i + n <= p.letters.size) {
            if (p.wordStart[i]) {
                var ok = true
                for (k in 0 until n) {
                    if (p.letters[i + k] != w.letters[k] || (k > 0 && p.wordStart[i + k])) { ok = false; break }
                    if (tashkeel && w.marks[k].isNotEmpty() && !p.marks[i + k].containsAll(w.marks[k])) { ok = false; break }
                }
                if (ok) return i
            }
            i++
        }
        return -1
    }

    /**
     * Whether every word of [query] appears in [text] with the tashkeel typed on it (a letter typed without tashkeel
     * matches any). Each word may be the start of a longer word.
     */
    fun matchesWithTashkeel(text: String, query: String): Boolean {
        val p = plain(text)
        return typedWords(query).all { find(p, it, tashkeel = true) >= 0 }
    }

    /** The places in [text] that match [query]'s words, as ranges of [text] (tashkeel included), for highlighting. */
    fun highlights(text: String, query: String): List<IntRange> {
        val words = typedWords(query)
        if (words.isEmpty()) return emptyList()
        val tashkeel = hasTashkeel(query)
        val p = plain(text)
        val out = ArrayList<IntRange>()
        for (w in words) {
            var from = 0
            while (true) {
                val i = find(p, w, tashkeel, from)
                if (i < 0) break
                val last = i + w.letters.size - 1
                out.add(p.starts[i] until p.ends[last])
                from = i + 1
            }
        }
        return out.sortedBy { it.first }
    }

    /** The number people cite: Muslim by the Arabic edition's numbering, every book without a sub-number (5051.2 is 5051). */
    fun citedNumber(h: Hadith, bookKey: String): String {
        val n = if (bookKey == "muslim" && h.arabicNum.isNotBlank()) h.arabicNum else h.num
        return n.substringBefore('.')
    }

    /** A second number to show beside [citedNumber]: al-Darimi's number in the Dar al-Bashair edition, when known. */
    fun otherNumber(h: Hadith, bookKey: String): String? =
        if (bookKey == "darimi") h.arabicNum.takeIf { it.isNotBlank() } else null

    /** The text to copy or share: the hadith with its tashkeel, then its book, section and number. */
    fun shareText(h: Hadith, book: HadithBook, sectionName: String?): String = buildString {
        append(h.text.trim())
        append("\n[")
        append(book.nameAr)
        if (!sectionName.isNullOrBlank() && sectionName != book.nameAr) append("، ").append(sectionName)
        append("، رقم ").append(arabicDigits(citedNumber(h, book.key)))
        otherNumber(h, book.key)?.let { append("، البشائر ").append(arabicDigits(it)) }
        append("]")
        HadithGrades.of(h.grades).forEach { g -> append("\nحكم ").append(g.scholar.ar).append(": ").append(g.text(true)) }
    }

    fun arabicDigits(s: String): String = buildString { s.forEach { c -> append(if (c in '0'..'9') "٠١٢٣٤٥٦٧٨٩"[c - '0'] else c) } }
}
