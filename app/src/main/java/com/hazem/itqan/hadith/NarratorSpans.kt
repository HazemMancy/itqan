package com.hazem.itqan.hadith

/**
 * Where each name of a chain stands in the hadith's text, so the names can be coloured and tapped. [names] are the
 * chain's names as [NarratorText.isnad] read them (normalised words joined by spaces), in order; the result has one
 * range for each (or null when it couldn't be placed), as a range of [text] with its tashkeel.
 */
object NarratorSpans {
    fun find(text: String, names: List<String>): List<IntRange?> {
        val words = HadithText.words(text)
        var from = 0
        return names.map { name ->
            val want = name.split(' ').filter { it.isNotEmpty() }
            if (want.isEmpty()) return@map null
            val at = (from..words.size - want.size).firstOrNull { i -> want.indices.all { k -> words[i + k].norm == want[k] } }
            if (at == null) null
            else {
                from = at + want.size
                words[at].start until words[at + want.size - 1].end
            }
        }
    }
}

/**
 * The texts in other books with the same wording, split by the companion who narrates each (the last name of its chain):
 * the same companion as this hadith (mutaba'at, as the app reads them) or another companion (shawahid). Made by the app
 * from the wording and the chain's last name, never a scholar's takhrij.
 */
object Takhrij {
    class Split(val same: List<SimilarHadith>, val other: List<SimilarHadith>, val unknown: List<SimilarHadith>)

    /** "ابي هريره" and "ابو هريره" are one kunya; "ال" is dropped. */
    private fun word(w: String): String = when (w) {
        "ابي", "ابا" -> "ابو"
        else -> if (w.startsWith("ال") && w.length > 3) w.substring(2) else w
    }

    /** A key for the companion at the end of [text]'s chain (his first two words), or null when the chain isn't clear. */
    fun companion(text: String): String? {
        val last = NarratorText.isnad(text).lastOrNull() ?: return null
        val w = last.filter { it != "بن" && it != "ابن" }.map(::word)
        if (w.isEmpty()) return null
        return w.take(2).joinToString(" ")
    }

    private fun same(a: String, b: String): Boolean {
        if (a == b) return true
        val x = a.split(' ')
        val y = b.split(' ')
        // "عائشه" and "عائشه ام": one word is enough when one of them has only one.
        return (x.size == 1 || y.size == 1) && x[0] == y[0]
    }

    fun split(h: Hadith, similar: List<SimilarHadith>): Split {
        val mine = companion(h.text)
        val same = ArrayList<SimilarHadith>()
        val other = ArrayList<SimilarHadith>()
        val unknown = ArrayList<SimilarHadith>()
        for (s in similar) {
            val theirs = companion(s.hadith.text)
            when {
                mine == null || theirs == null -> unknown.add(s)
                same(mine, theirs) -> same.add(s)
                else -> other.add(s)
            }
        }
        return Split(same, other, unknown)
    }
}
