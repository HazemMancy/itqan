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

    /**
     * One pronounced letter: its sound, its short vowel (null for none), the word it is in, and how sure the model was.
     * A heard letter also carries the model frame its vowel was heard at ([t], -1 when unknown) and the model's
     * probability for each short vowel there ([vp]: fatha, damma, kasra), so a reading can be judged against the vowel
     * written and not only against the one the model liked best.
     */
    data class Tok(val c: Char, val v: Char?, val word: Int, val p: Float = 1f, val t: Int = -1, val vp: FloatArray? = null)

    /** The index of a short vowel in [Tok.vp]. */
    fun vowelIndex(v: Char): Int = when (v) {
        FATHA -> 0
        DAMMA -> 1
        else -> 2
    }

    /** A letter read with another haraka: the word (0-based in the ayah), the haraka written and the one heard. */
    data class Wrong(val word: Int, val expected: Char, val heard: Char) {
        /** The letter itself, as pronounced (a hamza for any hamza seat), for telling the reader which one. */
        var letter: Char? = null
        /**
         * For itqan-aio's findings that aren't another haraka: [DETAIL_LETTER] (a letter not heard as written) or the
         * written haraka followed by [DETAIL_MISSING] (that haraka not heard). Null otherwise.
         */
        var detail: String? = null
    }

    /** See [Wrong.detail]. */
    const val DETAIL_LETTER = "L"
    /** Flagged by itqan-aio while reciting: another haraka or another letter, not told which until the ayah's end. */
    const val DETAIL_LIVE = "V"
    /** itqan-aio run 4's kinds of mistake (1.16.0): a shadda not heard, a letter doubled that isn't, a long vowel cut short, a short vowel drawn out, a letter with sukoon given a haraka, and a haraka (not told which). */
    const val DETAIL_SHADDA_MISSING = "S"
    const val DETAIL_SHADDA_ADDED = "D"
    const val DETAIL_LONG_CUT = "M"
    const val DETAIL_DRAWN_OUT = "N"
    const val DETAIL_SUKOON = "O"
    const val DETAIL_HARAKA = "H"
    const val DETAIL_MISSING = '-'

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
    fun heard(symbols: List<Char>, probs: List<Float>, frames: List<Int>? = null, vowels: List<FloatArray?>? = null): List<Tok> {
        val out = ArrayList<Tok>()
        for ((k, s) in symbols.withIndex()) {
            val p = probs.getOrElse(k) { 1f }
            val t = frames?.getOrNull(k) ?: -1
            when {
                s in CONSONANTS -> {
                    val last = out.lastOrNull()
                    if (last != null && last.c == s && last.v == null) out[out.size - 1] = last.copy(p = minOf(last.p, p), t = maxOf(last.t, t))
                    else out += Tok(s, null, -1, p, t)
                }
                s == FATHA || s == DAMMA || s == KASRA -> {
                    val last = out.lastOrNull()
                    if (last != null && last.v == null) out[out.size - 1] = last.copy(v = s, p = p, t = maxOf(last.t, t), vp = vowels?.getOrNull(k))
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
    fun compare(words: List<String>, heard: List<Tok>, minProb: Float = MIN_PROB, limit: Int = 2): List<Wrong> {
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
            if (!differs(e, got, minProb)) continue
            // The ayah's last letter takes the waqf form.
            if (e.word == lastWord && ref.subList(r + 1, ref.size).none { it.word == lastWord && it.v != null }) continue
            if (out.none { it.word == e.word }) out += Wrong(e.word, e.v!!, got.v!!).also { it.letter = e.c }
            if (out.size >= limit) break
        }
        return out
    }

    /** The vowel the model heard most likely is clearly not the one written: likely enough, and well ahead of it. */
    private fun differs(e: Tok, got: Tok, minProb: Float): Boolean {
        val ev = e.v ?: return false
        val gv = got.v ?: return false
        if (ev == gv) return false
        val vp = got.vp
        if (vp == null) return got.p >= maxOf(minProb, 0.7f)
        val heardP = vp[vowelIndex(gv)]
        return heardP >= minProb && heardP - vp[vowelIndex(ev)] >= MARGIN
    }

    /**
     * What [compareOpen] found: the words read with another haraka, the last word (0-based) fully judged (or -1), and the
     * words heard read right: every vowelled letter heard clearly with the haraka written. A word in neither list wasn't
     * heard well enough to say (a letter missed or unclear), which is not the same as read right.
     */
    data class Open(val wrong: List<Wrong>, val doneWord: Int, val right: Set<Int> = emptySet())

    /**
     * Like [compare], for audio that ends while the reader is still reciting: [words] may run past what was heard (the
     * words not reached yet are simply not judged), and only letters heard at model frame [cutoff] or earlier are judged
     * (the very end of the audio may be a letter cut in half). [lastIsAyahEnd]: [words] end at the ayah's end, whose last
     * letter takes the waqf form. With [skipFirst] the first word is a lead-in (already judged) and isn't judged again;
     * without it only its first letter is left out (the first sound of a breath is often clipped). With [fromFirstFound]
     * the audio may start inside the first words (a short slice cut from a longer recitation): enough letters must be
     * found from the first one found, not from the first word's start.
     */
    fun compareOpen(
        words: List<String>, heard: List<Tok>, cutoff: Int, lastIsAyahEnd: Boolean, skipFirst: Boolean = true,
        minProb: Float = MIN_PROB, limit: Int = 2, fromFirstFound: Boolean = false,
    ): Open {
        val ref = expected(words)
        if (ref.isEmpty() || heard.isEmpty()) return Open(emptyList(), -1)
        val pairs = alignOpen(ref, heard).filter { (_, h) -> heard[h].t in 0..cutoff }
        if (pairs.size < MIN_OPEN_PAIRS) return Open(emptyList(), -1)
        val lastRef = pairs.maxOf { it.first }
        val firstRef = if (fromFirstFound) pairs.minOf { it.first } else 0
        // Too few of the letters up to the last one found: the audio may not be these words.
        if (pairs.size < (lastRef - firstRef + 1) * 0.6) return Open(emptyList(), -1)
        val lastWord = words.size - 1
        val out = ArrayList<Wrong>()
        for ((r, h) in pairs) {
            val e = ref[r]
            if (e.word == 0 && (skipFirst || r == 0)) continue
            if (!differs(e, heard[h], minProb)) continue
            if (lastIsAyahEnd && e.word == lastWord && ref.subList(r + 1, ref.size).none { it.word == lastWord && it.v != null }) continue
            if (out.none { it.word == e.word }) out += Wrong(e.word, e.v!!, heard[h].v!!).also { it.letter = e.c }
            if (out.size >= limit) break
        }
        // The word of the last letter judged may go on after the audio; the words before it are done. When that letter is
        // the word's last pronounced one, the word is done too.
        val w = ref[lastRef].word
        val wordDone = ref.subList(lastRef + 1, ref.size).none { it.word == w }
        val done = if (wordDone) w else w - 1
        // Read right: each of the word's vowelled letters heard (before the cutoff) with the written haraka clearly likely,
        // leaving out only the letters not judged above (a breath's clipped first sound, the ayah's last letter at a stop).
        val heardAt = pairs.toMap()
        val right = HashSet<Int>()
        for (word in 0..done) {
            if (word == 0 && skipFirst) continue
            val letters = ref.indices.filter { ref[it].word == word && ref[it].v != null }
            if (letters.isEmpty() || out.any { it.word == word }) continue
            val ok = letters.all { r ->
                (word == 0 && r == 0) ||
                    (lastIsAyahEnd && word == lastWord && ref.subList(r + 1, ref.size).none { it.word == lastWord && it.v != null }) ||
                    heardAt[r]?.let { agrees(ref[r], heard[it], minProb) } == true
            }
            if (ok) right += word
        }
        return Open(out, done, right)
    }

    /** The model heard the written vowel on this letter, and clearly ([minProb] likely). */
    private fun agrees(e: Tok, got: Tok, minProb: Float): Boolean {
        val ev = e.v ?: return true
        val vp = got.vp ?: return got.v == ev && got.p >= minProb
        return got.v != null && vp[vowelIndex(ev)] >= minProb
    }

    /**
     * Local alignment of [ref] against [heard]: either may have extra letters before and after the part that matches
     * (the reader hasn't reached the last words yet, and the audio holds a bit of what came before). Returns the pairs of
     * indices where the same letter was heard.
     */
    fun alignOpen(ref: List<Tok>, heard: List<Tok>): List<Pair<Int, Int>> {
        val n = ref.size
        val m = heard.size
        val s = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) s[i][0] = -i
        var bi = 0
        var bj = 0
        for (i in 1..n) for (j in 1..m) {
            val diag = s[i - 1][j - 1] + if (ref[i - 1].c == heard[j - 1].c) 2 else -1
            s[i][j] = maxOf(diag, s[i - 1][j] - 1, s[i][j - 1] - 1)
            if (s[i][j] > s[bi][bj]) {
                bi = i
                bj = j
            }
        }
        var i = bi
        var j = bj
        val pairs = ArrayList<Pair<Int, Int>>()
        while (i > 0 && j > 0) {
            val same = ref[i - 1].c == heard[j - 1].c
            when {
                s[i][j] == s[i - 1][j - 1] + (if (same) 2 else -1) -> {
                    if (same) pairs += (i - 1) to (j - 1)
                    i--
                    j--
                }
                s[i][j] == s[i - 1][j] - 1 -> i--
                else -> j--
            }
        }
        return pairs.reversed()
    }

    /** A heard vowel this likely (by the model) can count against the vowel written. */
    const val MIN_PROB = 0.5f
    /** ... and it must be this far ahead of the written vowel's own probability. */
    const val MARGIN = 0.3f
    private const val MIN_OPEN_PAIRS = 4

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
