package com.hazem.itqan.recite

/**
 * The words a reciter may say before an ayah that are not part of it: the isti'adha (أعوذ بالله من الشيطان الرجيم) and
 * the basmala. Tilawa doesn't know them, so it reports them as words added before the first ayah. Here what it heard
 * (its phonemes: Arabic consonants with Latin vowel letters) is compared, consonants only, with the two formulas.
 *
 * Where they are accepted ([accepted]): the basmala before the first ayah of any surah but at-Tawba (which has none),
 * and before any ayah a take starts at in the middle of a surah (the reader's choice); the isti'adha before any ayah a
 * take starts at. Al-Fatiha's first ayah is the basmala itself, so there only the isti'adha comes before it.
 */
object Preamble {
    private const val ISTIADHA = "ءعذبلهمنشيطنرجم"
    /** Its long form: أعوذ بالله السميع العليم من الشيطان الرجيم. */
    private const val ISTIADHA_LONG = "ءعذبلهسمعلعلممنشيطنرجم"
    private const val BASMALA = "بسملهرحمنرحم"

    /** The consonants of [text], hamza forms as ء, ں as ن, alif and alif maqsura left out. */
    fun skeleton(text: String): String = buildString {
        for (c in text) {
            when (c) {
                'أ', 'إ', 'آ', 'ؤ', 'ئ', 'ء' -> append('ء')
                'ں' -> append('ن')
                'ا', 'ى', 'ٱ' -> Unit
                'ة' -> append('ه')
                '\u0640' -> Unit
                in '\u0628'..'\u064A' -> append(c)
            }
        }
    }

    /**
     * True when [heard] is (part of) the basmala or, with [istiadha], the isti'adha (or both one after the other), with
     * at least [minConsonants] consonants and, from six consonants on, at most one wrong consonant in six.
     */
    fun matches(heard: String?, basmala: Boolean, istiadha: Boolean, minConsonants: Int = 4): Boolean {
        val sk = skeleton(heard ?: return false)
        if (sk.length < minConsonants) return false
        val refs = buildList {
            if (basmala) add(BASMALA)
            if (istiadha) {
                add(ISTIADHA)
                add(ISTIADHA_LONG)
            }
            if (basmala && istiadha) add(ISTIADHA + BASMALA)
        }
        val allowed = sk.length / 6
        return refs.any { within(sk, it) <= allowed }
    }

    /**
     * Whether [heard] opens with the isti'adha's first two words, «أعوذ بالله» (its consonants ءعذبله, the hamza or the
     * lam that the engine may not write left out), with more after them. The engine doesn't know the longer isti'adha,
     * «أعوذ بالله السميع العليم من الشيطان الرجيم», and writes its middle words as sounds that match nothing (Husary's
     * words joined, Dec 30: "عUذuبiAهiءaءa" for the first word of 2:255), so only its opening is compared here; it is
     * asked only of a "wrong" first word where the isti'adha may come ([accepted]).
     */
    fun opensWithIstiadha(heard: String?): Boolean {
        // A doubled letter once (the engine may write «بالله» with one lam or two).
        val sk = skeleton(heard ?: return false).fold(StringBuilder()) { b, c -> if (b.isEmpty() || b.last() != c) b.append(c); b }.toString()
        // Its first sounds may be cut off when the engine starts listening late (Husary before the basmala and 67:1: "ذuبiAهiءaءa").
        // ...with more heard after them.
        return listOf("ءعذبله", "عذبله", "ذبله", "ءعذبه", "عذبه", "ذبه").any { sk.startsWith(it) && sk.length > it.length }
    }

    /**
     * True when [heard] begins with a piece of the isti'adha or, where it may be said, the basmala: its first three consonants
     * follow one another there (laam aside, which the engine often leaves out: "ذُ بِاهِ"). Too little by itself: only where they are known to have been said.
     */
    fun begins(heard: String?, basmala: Boolean, istiadha: Boolean): Boolean {
        val first = skeleton(heard ?: return false).replace("ل", "").take(3)
        if (first.length < 3) return false
        val said = listOfNotNull(ISTIADHA.takeIf { istiadha }, ISTIADHA_LONG.takeIf { istiadha }, BASMALA.takeIf { basmala })
        return said.any { first in it.replace("ل", "") }
    }

    /** Whether the basmala and the isti'adha may come before word [word] of [surah]:[ayah] when a take starts at [takeStart]. */
    fun accepted(surah: Int, ayah: Int, word: Int, takeStart: WordPos?): Pair<Boolean, Boolean> {
        if (word != 1) return false to false
        val opens = ayah == 1 || (takeStart != null && takeStart.surah == surah && takeStart.ayah == ayah && takeStart.word == 1)
        if (!opens) return false to false
        val basmala = when {
            surah == 1 && ayah == 1 -> false // it is the ayah itself
            surah == 9 && ayah == 1 -> false // at-Tawba begins without it
            else -> true
        }
        return basmala to true
    }

    /** The fewest edits that turn [s] into some stretch of [ref]. */
    private fun within(s: String, ref: String): Int {
        var prev = IntArray(ref.length + 1) // a match may start anywhere in ref: row 0 is all zeros
        for (i in 1..s.length) {
            val cur = IntArray(ref.length + 1)
            cur[0] = i
            for (j in 1..ref.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (s[i - 1] == ref[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev.min()
    }
}
