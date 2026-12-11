package com.hazem.itqan.recite

import com.hazem.itqan.data.Quran

object Words {
    /** Every word from [from] to [to] in reading order (at most 400), skipping refs the text doesn't have. */
    fun between(q: Quran, from: WordPos, to: WordPos): List<WordPos> {
        if (to < from) return listOf(to)
        val out = ArrayList<WordPos>()
        var s = from.surah
        var a = from.ayah
        var w = from.word
        while (out.size < 400 && s in 1..114) {
            val ayahs = q.surah(s).ayahCount
            if (a !in 1..ayahs) break
            val n = q.ayah(s, a).words.size
            if (w in 1..n) out += WordPos(s, a, w)
            if (s == to.surah && a == to.ayah && w >= to.word) break
            if (s > to.surah || (s == to.surah && a > to.ayah)) break
            w++
            if (w > n) {
                w = 1
                a++
                if (a > ayahs) {
                    a = 1
                    s++
                }
            }
        }
        return out
    }

    /**
     * The words the reader jumped over: the run of unheard words right before [spanStart], counted back from it, no
     * further than [takeStart]. Empty when fewer than [minRun] words were skipped.
     */
    fun skippedRun(q: Quran, takeStart: WordPos, spanStart: WordPos, recited: Set<WordPos>, minRun: Int): List<WordPos> {
        if (spanStart <= takeStart) return emptyList()
        val run = between(q, takeStart, spanStart).dropLast(1).takeLastWhile { it !in recited }
        return if (run.size >= minRun) run else emptyList()
    }
}
