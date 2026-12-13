package com.hazem.itqan.harakat

/**
 * The harakat (tashkeel) comparison: the vowel the reader gave each letter, against the vowel the Mushaf writes on it.
 *
 * The expected side comes straight from the Tanzil Uthmani text: every letter that carries a mark (a haraka, tanween,
 * shadda or sukun) is pronounced, with the haraka written on it; unmarked letters are long vowels, silent, or merged into
 * the next letter (idgham), and are left out. The heard side is the Tajweed v2 model's phonetic script, where a letter is
 * followed by its short vowel and a doubled letter is a shadda.
 *
 * The two letter sequences are aligned, and only a letter heard clearly with a different short vowel counts: a dropped
 * vowel (a stop, waqf) or another letter is not judged here, so pausing mid-ayah or at its end doesn't raise a false
 * mistake. Tanween is judged by its vowel only.
 */
object Harakat {
    const val FATHA = '\u064E'
    const val DAMMA = '\u064F'
    const val KASRA = '\u0650'
    private const val SHADDA = '\u0651'
    private const val SUKUN = '\u0652'
    private const val SMALL_SUKUN = '\u06E1'
    private const val HAMZA_ABOVE = '\u0654'
    private const val HAMZA_BELOW = '\u0655'
    private const val HAMZA = '\u0621'

    /** The model's 42 symbols, in output order (index 0 of the output is the CTC blank). */
    val SYMBOLS: List<Char> = listOf(
        '\u0621', '\u0628', '\u062A', '\u062B', '\u062C', '\u062D', '\u062E', '\u062F', '\u0630', '\u0631', '\u0632',
        '\u0633', '\u0634', '\u0635', '\u0636', '\u0637', '\u0638', '\u0639', '\u063A', '\u0641', '\u0642', '\u0643',
        '\u0644', '\u0645', '\u0646', '\u0647', '\u0648', '\u064A', '\u0627', '\u06E6', '\u06E5', '\u064E', '\u064F',
        '\u0650', '\u06EA', '\u0640', '\u0672', '\u0687', '\u06BA', '\u06FE', '\u06DC', '\u0619',
    )

    private const val CONSONANTS = "\u0621\u0628\u062A\u062B\u062C\u062D\u062E\u062F\u0630\u0631\u0632\u0633\u0634\u0635" +
        "\u0636\u0637\u0638\u0639\u063A\u0641\u0642\u0643\u0644\u0645\u0646\u0647\u0648\u064A"
    private const val HAMZA_SEATS = "\u0623\u0625\u0624\u0626\u0621"
    private const val CARRIERS = "\u0627\u0648\u0649\u064A\u0640"

    private val VOWEL_OF = mapOf(
        '\u064E' to FATHA, '\u064B' to FATHA, '\u08F0' to FATHA,
        '\u064F' to DAMMA, '\u064C' to DAMMA, '\u08F1' to DAMMA,
        '\u0650' to KASRA, '\u064D' to KASRA, '\u08F2' to KASRA,
    )

    /** One pronounced letter: its sound, its short vowel (null for none), the word it is in, and how sure the model was. */
    data class Tok(val c: Char, val v: Char?, val word: Int, val p: Float = 1f)

    /** A letter read with another haraka: the word (0-based in the ayah), the haraka written and the one heard. */
    data class Wrong(val word: Int, val expected: Char, val heard: Char) {
        /** The letter itself, as pronounced (a hamza for any hamza seat), for telling the reader which one. */
        var letter: Char? = null
    }

    private fun isMark(ch: Char) = ch in '\u064B'..'\u065F' || ch == '\u0670' || ch in '\u06D6'..'\u06ED' ||
        ch in '\u0610'..'\u061A' || ch in '\u08F0'..'\u08FF'

    /** The pronounced letters of [words] (an ayah's Uthmani words), in order. */
    fun expected(words: List<String>): List<Tok> {
        val out = ArrayList<Tok>()
        words.forEachIndexed { w, word ->
            var i = 0
            while (i < word.length) {
                val base = word[i]
                var j = i + 1
                while (j < word.length && isMark(word[j])) j++
                val marks = word.substring(i + 1, j)
                i = j
                val hamza = base in HAMZA_SEATS || (base in CARRIERS && (HAMZA_ABOVE in marks || HAMZA_BELOW in marks))
                val c = when {
                    hamza -> HAMZA
                    base == '\u0629' -> '\u062A' // ta marbuta, read as ta when it carries a vowel
                    base in CONSONANTS -> base
                    else -> null // alif, alif maqsura, alif wasla, tatweel: no letter of their own
                } ?: continue
                val vowel = marks.firstNotNullOfOrNull { VOWEL_OF[it] }
                val pronounced = vowel != null || SHADDA in marks || SUKUN in marks || SMALL_SUKUN in marks
                if (pronounced) out += Tok(c, vowel, w)
            }
        }
        return out
    }

    /**
     * The letters in the model's output ([symbols] with the probability of each), with the short vowel after each one.
     * A doubled letter (shadda, or idgham) counts once.
     */
    fun heard(symbols: List<Char>, probs: List<Float>): List<Tok> {
        val out = ArrayList<Tok>()
        for ((k, s) in symbols.withIndex()) {
            val p = probs.getOrElse(k) { 1f }
            when {
                s in CONSONANTS -> {
                    val last = out.lastOrNull()
                    if (last != null && last.c == s && last.v == null) out[out.size - 1] = last.copy(p = minOf(last.p, p))
                    else out += Tok(s, null, -1, p)
                }
                s == FATHA || s == DAMMA || s == KASRA -> {
                    val last = out.lastOrNull()
                    if (last != null && last.v == null) out[out.size - 1] = last.copy(v = s, p = p)
                }
                else -> {}
            }
        }
        return out
    }

    /**
     * Words of the ayah [words] that were read with another haraka, at most [limit], judged from what the model [heard].
     * Nothing is judged when too few of the ayah's letters were found in what was heard (the audio may not be this ayah).
     */
    fun compare(words: List<String>, heard: List<Tok>, minProb: Float = 0.7f, limit: Int = 2): List<Wrong> {
        val ref = expected(words)
        if (ref.isEmpty() || heard.isEmpty()) return emptyList()
        val pairs = align(ref, heard)
        if (pairs.size < ref.size * 0.6) return emptyList()
        val lastWord = words.size - 1
        val out = ArrayList<Wrong>()
        for ((r, h) in pairs) {
            if (r == 0) continue // the first sound of a breath is often clipped
            val e = ref[r]
            val got = heard[h]
            if (e.v == null || got.v == null || got.p < minProb || e.v == got.v) continue
            // The ayah's last letter takes the waqf form.
            if (e.word == lastWord && ref.subList(r + 1, ref.size).none { it.word == lastWord && it.v != null }) continue
            if (out.none { it.word == e.word }) out += Wrong(e.word, e.v, got.v).also { it.letter = e.c }
            if (out.size >= limit) break
        }
        return out
    }

    /**
     * Aligns the two letter sequences (edit distance on the letters alone, free extra letters before and after the ayah
     * in [heard]) and returns the pairs of indices where the same letter was heard.
     */
    fun align(ref: List<Tok>, heard: List<Tok>): List<Pair<Int, Int>> {
        val n = ref.size
        val m = heard.size
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) d[i][0] = i
        for (j in 0..m) d[0][j] = 0
        for (i in 1..n) for (j in 1..m) {
            val sub = d[i - 1][j - 1] + if (ref[i - 1].c == heard[j - 1].c) 0 else 1
            d[i][j] = minOf(sub, d[i - 1][j] + 1, d[i][j - 1] + 1)
        }
        var j = (0..m).minByOrNull { d[n][it] } ?: m
        var i = n
        val pairs = ArrayList<Pair<Int, Int>>()
        while (i > 0 && j > 0) {
            val same = ref[i - 1].c == heard[j - 1].c
            when {
                d[i][j] == d[i - 1][j - 1] + (if (same) 0 else 1) -> {
                    if (same) pairs += (i - 1) to (j - 1)
                    i--
                    j--
                }
                d[i][j] == d[i - 1][j] + 1 -> i--
                else -> j--
            }
        }
        return pairs.reversed()
    }
}
