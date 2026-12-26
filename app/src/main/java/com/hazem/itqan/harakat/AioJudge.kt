package com.hazem.itqan.harakat

/**
 * The known-text judge of the itqan-aio model (run 3), ported from aio-run3-app/judge.py (branch claude/aio-run3-app).
 * It scores, for each word the reader should be saying, how likely a mistake is and how sure the words heard are, from
 * the model's log-probabilities ([frames][43], 20 ms a frame, symbol 0 the CTC blank) and the ayah's words as the
 * King Fahd Complex writes them (assets quran/quran-kfgqpc.txt, with its sukoon and stop signs).
 *
 * A lattice of the expected letters and harakat, each with its alternatives (another haraka, none, another letter), is
 * scored with the CTC forward-backward over all the audio. Doubles throughout, as the reference asks.
 *
 * After an ayah: [verdict] on the two models' outputs (full and live), the plain mean of their [wordScores]; a word is
 * wrong when its mistake score is at least [WRONG], confirmed when its sureness is at least [SURE], otherwise nothing is
 * said. While the reader recites: [liveScores] on the live model alone, with an open end.
 */
object AioJudge {
    const val WRONG = 0.905
    const val SURE = 0.6
    private const val SMOOTH = 2e-3

    private const val FATHA = '\u064e'
    private const val DAMMA = '\u064f'
    private const val KASRA = '\u0650'
    private const val SHADDA = '\u0651'
    private const val SUKOON = '\u06e1'
    private const val HAMZA = '\u0621'

    /** The model's 43 outputs; index 0 is the blank. */
    val SYMBOLS: List<Char?> = listOf(null) + (
        "\u0621\u0628\u062a\u062b\u062c\u062d\u062e\u062f\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063a\u0641\u0642\u0643" +
            "\u0644\u0645\u0646\u0647\u0648\u064a\u0627\u06e6\u06e5\u064e\u064f\u0650\u06ea\u0640\u0672\u0687\u06ba\u06fe\u06dc\u0619"
        ).toList()
    private const val CONS = "\u0621\u0628\u062a\u062b\u062c\u062d\u062e\u062f\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063a\u0641\u0642\u0643\u0644\u0645\u0646\u0647\u0648\u064a"
    private const val HAMZA_SEATS = "\u0623\u0625\u0624\u0626\u0621"
    private const val CARRIERS = "\u0627\u0648\u0649\u064a\u0640"
    private const val HAMZA_MARKS = "\u0654\u0655"
    private val VOWEL_OF = mapOf(
        '\u064e' to 0, '\u064b' to 0, '\u08f0' to 0,
        '\u064f' to 1, '\u064c' to 1, '\u08f1' to 1,
        '\u0650' to 2, '\u064d' to 2, '\u08f2' to 2,
    )
    private const val TANWEEN = "\u064b\u08f0\u064c\u08f1\u064d\u08f2"
    /** The Complex's open tanween, read as tanween. */
    private val OPEN = mapOf('\u0657' to '\u064b', '\u065e' to '\u064c', '\u0656' to '\u064d')
    /** A permitted stop: the ending may be dropped. */
    private const val STOPS = "\u06d6\u06d7\u06d8\u06da\u06db\u06dc"

    private val ID: Map<Char, Int> = SYMBOLS.withIndex().filter { it.value != null }.associate { it.value!! to it.index }
    private val V = intArrayOf(ID.getValue(FATHA), ID.getValue(DAMMA), ID.getValue(KASRA))
    private val CI = CONS.map { ID.getValue(it) }.toIntArray()
    private val FILL = (listOf(0) + (1 until 43).filter { it !in CI && it !in V }).toIntArray()
    /** The vowel of each of the three short-vowel options: fatha, damma, kasra (index into [V]). */
    val VOWELS = charArrayOf(FATHA, DAMMA, KASRA)

    fun isMark(c: Char): Boolean =
        c in '\u064b'..'\u065f' || c == '\u0670' || c in '\u06d6'..'\u06ed' || c in '\u0610'..'\u061a' || c in '\u08f0'..'\u08ff'

    /**
     * What may be heard, in order. [kind]: c a letter, v a haraka, w a haraka before a permitted stop, s a letter with a
     * sukoon; x, a and h are in the lattice but not judged. [opts] are (symbol, prior) pairs, [eps] the prior of nothing,
     * [word] the word's index and [vowel] the written haraka (0 fatha, 1 damma, 2 kasra) for v and w.
     */
    class Slot(val kind: Char, val opts: List<Pair<Int, Double>>, val eps: Double, val word: Int, val vowel: Int?)

    private fun three(p: Double) = V.map { it to p }

    fun slots(words: List<String>, pauses: Set<Int> = emptySet()): List<Slot> {
        val out = ArrayList<Slot>()
        for ((w, raw) in words.withIndex()) {
            val word = raw.map { OPEN[it] ?: it }.joinToString("")
            var i = 0
            while (i < word.length) {
                val b = word[i]
                var j = i + 1
                while (j < word.length && isMark(word[j])) j++
                val m = word.substring(i + 1, j)
                val end = j >= word.length
                i = j
                val last = end && w == words.size - 1
                val hamza = b in HAMZA_SEATS || (b in CARRIERS && m.any { it in HAMZA_MARKS })
                val v = m.firstOrNull { it in VOWEL_OF }?.let { VOWEL_OF.getValue(it) }
                if (b == '\u0671') { // hamzat wasl
                    out += Slot('x', listOf(ID.getValue(HAMZA) to .3), .7, w, null)
                    out += Slot('x', three(.1), .7, w, null)
                    continue
                }
                val c = when {
                    hamza -> HAMZA
                    b == '\u0629' -> '\u062a'
                    b in CONS -> b
                    else -> null
                } ?: continue
                val k = ID.getValue(c)
                if (SHADDA in m) out += Slot('x', listOf(k to .5), .5, w, null)
                // A permitted stop: a stop sign, or (an addition for the app, not in judge.py) a pause the reader made
                // after the word for breath ([pausesAfter]). There the ending may be dropped.
                val stop = end && (m.any { it in STOPS } || w in pauses)
                // A taa marbuta at a stop, or ending the ayah (also not in judge.py), may be read as haa: Husary's
                // 96:15 and 56:1, read right, were marked wrong when the taa had to be heard.
                if (b == '\u0629' && (stop || last)) {
                    out += Slot('x', listOf(k to .45, ID.getValue('\u0647') to .45), .1, w, null)
                    out += Slot('x', three(.2), .4, w, null)
                    out += Slot('x', listOf(ID.getValue('\u0646') to .4), .6, w, null)
                } else if (v != null) {
                    out += Slot('c', listOf(k to .9), .03, w, null)
                    out += when {
                        last -> Slot('x', three(.1), .7, w, null)
                        stop -> Slot('w', three(.2), .4, w, v)
                        else -> Slot('v', three(.3), .1, w, v)
                    }
                    if (m.any { it in TANWEEN }) out += Slot('x', listOf(ID.getValue('\u0646') to .4), .4, w, null)
                } else if (SUKOON in m && c != '\u0648' && c != '\u064a') {
                    out += Slot('s', listOf(k to .9), .03, w, null)
                    out += Slot('a', three(.03), .91, w, null)
                    if (c == '\u0645' || c == '\u0646') {
                        out += Slot('h', listOf(k to .05), .95, w, null)
                        out += Slot('h', listOf(k to .5), .5, w, null)
                    }
                } else {
                    out += Slot('x', listOf(k to .6), .3, w, null)
                }
            }
        }
        return out
    }

    /**
     * post[slot][option]: how likely each thing was said, given all the audio (forward-backward). With [openEnd] the
     * recitation may stop anywhere in the text. [lp] is [frames][43] log-probabilities. With [startUpTo] above 0 (an
     * addition for the app, not in judge.py) the audio may also start at any of the first [startUpTo] slots, alike: for
     * audio cut from the middle of an ayah, whose first sound is known only roughly.
     */
    fun posterior(lp: Array<FloatArray>, S: List<Slot>, openEnd: Boolean = false, startUpTo: Int = 0, entered: Array<DoubleArray>? = null): Array<DoubleArray> {
        val nt = lp.size
        val n = S.size
        val post = Array(n) { DoubleArray(4) }
        if (nt == 0 || n == 0) return post
        val nsym = lp[0].size
        // P: probabilities, renormalized and smoothed.
        val P = Array(nt) { t ->
            val row = DoubleArray(nsym) { kotlin.math.exp(lp[t][it].toDouble()) }
            val sum = row.sum()
            for (k in row.indices) row[k] = (1 - SMOOTH) * (row[k] / sum) + SMOOTH / nsym
            row
        }
        val F = DoubleArray(nt) { t -> FILL.sumOf { P[t][it] } }
        val anyc = DoubleArray(nt) { t -> CI.sumOf { P[t][it] } }
        val pr = Array(n) { DoubleArray(4) }
        val ep = DoubleArray(n)
        // em[t][s][o]
        val em = Array(nt) { Array(n) { DoubleArray(4) } }
        for ((s, slot) in S.withIndex()) {
            ep[s] = slot.eps
            for ((o, opt) in slot.opts.withIndex()) {
                pr[s][o] = opt.second
                for (t in 0 until nt) em[t][s][o] = P[t][opt.first]
            }
            if (slot.opts.size == 1) {
                for (t in 0 until nt) em[t][s][3] = maxOf(anyc[t] - em[t][s][0], 1e-7) * .3
                pr[s][3] = maxOf(0.0, 1 - slot.eps - pr[s][0])
            }
        }
        var a = Array(n) { DoubleArray(4) }
        var g = DoubleArray(n + 1)
        val ent = Array(nt) { Array(n) { DoubleArray(4) } }
        val c = DoubleArray(nt)
        for (t in 0 until nt) {
            val ready = DoubleArray(n + 1)
            if (t == 0) {
                val m = startUpTo.coerceIn(0, n)
                for (s in 0..m) ready[s] = 1.0 / (m + 1)
            } else {
                for (s in 0..n) ready[s] = g[s]
                for (s in 0 until n) ready[s + 1] += a[s].sum()
            }
            val base = ready.copyOf()
            for (s in 0 until n) ready[s + 1] += ready[s] * ep[s]
            val na = Array(n) { DoubleArray(4) }
            for (s in 0 until n) for (o in 0 until 4) {
                val e = ready[s] * pr[s][o] * em[t][s][o]
                ent[t][s][o] = e
                na[s][o] = e + a[s][o] * em[t][s][o]
            }
            val ng = DoubleArray(n + 1) { base[it] * F[t] }
            var z = 0.0
            for (s in 0 until n) z += na[s].sum()
            z += ng.sum()
            c[t] = z
            for (s in 0 until n) for (o in 0 until 4) { na[s][o] /= z; ent[t][s][o] /= z }
            for (s in 0..n) ng[s] /= z
            a = na
            g = ng
        }
        val end = DoubleArray(n + 1)
        if (openEnd) end.fill(1.0)
        else {
            end[n] = 1.0
            for (s in n - 1 downTo 0) end[s] += end[s + 1] * ep[s]
        }
        var bA = Array(n) { s -> DoubleArray(4) { end[s + 1] } }
        var bG = end.copyOf()
        var total = 0.0
        for (s in 0 until n) for (o in 0 until 4) total += a[s][o] * bA[s][o]
        for (s in 0..n) total += g[s] * bG[s]
        for (t in nt - 1 downTo 0) {
            for (s in 0 until n) for (o in 0 until 4) post[s][o] += ent[t][s][o] * bA[s][o]
            // With [entered] ([frames][slots]): how likely each slot is entered at frame t, for [pausesAfter].
            if (entered != null) for (s in 0 until n) { var v = 0.0; for (o in 0 until 4) v += ent[t][s][o] * bA[s][o]; entered[t][s] = v }
            if (t == 0) break
            val x = DoubleArray(n + 1)
            for (s in 0 until n) {
                var v = 0.0
                for (o in 0 until 4) v += pr[s][o] * em[t][s][o] * bA[s][o]
                x[s] = v
            }
            for (s in n - 1 downTo 0) x[s] += x[s + 1] * ep[s]
            val gap = DoubleArray(n + 1) { F[t] * bG[it] }
            val nA = Array(n) { s -> DoubleArray(4) { o -> (em[t][s][o] * bA[s][o] + x[s + 1] + gap[s + 1]) / c[t] } }
            val nG = DoubleArray(n + 1) { (x[it] + gap[it]) / c[t] }
            bA = nA
            bG = nG
        }
        val div = maxOf(total, 1e-300)
        for (s in 0 until n) for (o in 0 until 4) post[s][o] /= div
        return post
    }

    /**
     * A word's mistake score and sureness, with what made the score: [expected] the written haraka (null for a letter)
     * and [heard] the haraka most likely heard instead (null when it was left out or was another letter).
     */
    class WordScore(val mistake: Double, val sure: Double, val expected: Char? = null, val heard: Char? = null, val letter: Boolean = false)

    /** The first slot of word [w] (or the end): the audio may start anywhere before it, for [openWords]. */
    private fun firstSlotOf(S: List<Slot>, w: Int): Int = S.indexOfFirst { it.word >= w }.let { if (it < 0) S.size else it }

    /**
     * [words] scores of a finished stretch, from one model. With [openWords] above 0 the audio may start anywhere in the
     * first [openWords] words, which aren't judged (their scores are none: 0 and 1).
     */
    fun wordScores(lp: Array<FloatArray>, words: List<String>, openWords: Int = 0, pauses: Set<Int> = emptySet()): List<WordScore> {
        val S = slots(words, pauses)
        val post = posterior(lp, S, startUpTo = if (openWords > 0) firstSlotOf(S, openWords) else 0)
        val bad = DoubleArray(words.size)
        val good = DoubleArray(words.size) { 1.0 }
        val exp = arrayOfNulls<Char>(words.size)
        val heard = arrayOfNulls<Char>(words.size)
        val letter = BooleanArray(words.size)
        for ((s, slot) in S.withIndex()) {
            val none = maxOf(0.0, 1 - post[s].sum())
            val w = slot.word
            if (w < openWords) continue
            var b: Double
            val gd: Double
            var h: Char? = null
            var isLetter = false
            when (slot.kind) {
                'c' -> { b = maxOf(post[s][3], none); gd = post[s][0]; isLetter = true }
                'v', 'w' -> {
                    val x = slot.vowel!!
                    b = if (slot.kind == 'v') none else Double.NEGATIVE_INFINITY
                    for (o in 0 until 3) if (o != x && post[s][o] > b) { b = post[s][o]; h = VOWELS[o] }
                    gd = if (slot.kind == 'v') post[s][x] else post[s][x] + none
                }
                else -> continue
            }
            if (b > bad[w]) {
                bad[w] = b
                letter[w] = isLetter
                exp[w] = if (isLetter) null else VOWELS[slot.vowel!!]
                heard[w] = h
            }
            good[w] = minOf(good[w], gd)
        }
        return words.indices.map { WordScore(bad[it], good[it], exp[it], heard[it], letter[it]) }
    }

    enum class Verdict { WRONG, OK, UNSURE }

    /** The check after an ayah: the mean of the two models' scores, and each word's verdict. */
    fun verdict(full: Array<FloatArray>, live: Array<FloatArray>, words: List<String>, openWords: Int = 0, pauses: Set<Int> = emptySet()): List<Pair<WordScore, Verdict>> {
        val a = wordScores(full, words, openWords, pauses)
        val b = wordScores(live, words, openWords, pauses)
        return words.indices.map { i ->
            val m = (a[i].mistake + b[i].mistake) / 2
            val s = (a[i].sure + b[i].sure) / 2
            // What was heard instead: from the model that found the bigger fault.
            val why = if (a[i].mistake >= b[i].mistake) a[i] else b[i]
            val score = WordScore(m, s, why.expected, why.heard, why.letter)
            score to when {
                m >= WRONG -> Verdict.WRONG
                s >= SURE -> Verdict.OK
                else -> Verdict.UNSURE
            }
        }
    }

    /**
     * [words] mistake scores while still reciting, from the live model alone. Only another haraka or another letter
     * counts: a sound that isn't there yet can't be told from one left out.
     */
    fun liveScores(lp: Array<FloatArray>, words: List<String>, openWords: Int = 0, pauses: Set<Int> = emptySet()): DoubleArray {
        val S = slots(words, pauses)
        val post = posterior(lp, S, openEnd = true, startUpTo = if (openWords > 0) firstSlotOf(S, openWords) else 0)
        val out = DoubleArray(words.size)
        for ((s, slot) in S.withIndex()) {
            val w = slot.word
            if (w < openWords) continue
            when (slot.kind) {
                'c' -> out[w] = maxOf(out[w], post[s][3])
                'v', 'w' -> for (o in 0 until 3) if (o != slot.vowel) out[w] = maxOf(out[w], post[s][o])
            }
        }
        return out
    }

    /** Seconds of quiet after a word that make it a stop for breath ([pausesAfter]). */
    const val PAUSE_S = 0.2

    /**
     * The words (0-based, not the last) after which the reader paused for breath: at least [PAUSE_S] of quiet in the
     * 0.6 s before the next word begins. The next word's start is where the model's alignment of [lp] most likely
     * enters it; [audio] is what [lp] heard, from its frame [leadFrames] on (20 ms a frame). Quiet is a frame at least
     * 26 dB below the loud end of [audio] (its 95th percentile). With [openEnd] the text may stop anywhere, and a word
     * the audio hasn't reached yet is left out. An addition for the app, not in judge.py: a pause there lets the ending
     * be dropped and a taa marbuta be read as haa, as at a stop sign, and a dropped ending with no pause is still wrong.
     */
    fun pausesAfter(lp: Array<FloatArray>, audio: FloatArray, words: List<String>, leadFrames: Int, openWords: Int = 0, openEnd: Boolean = false): Set<Int> {
        val nt = lp.size
        val frames = audio.size / FRAME
        if (nt == 0 || frames == 0 || words.size < 2) return emptySet()
        val S = slots(words)
        val entered = Array(nt) { DoubleArray(S.size) }
        val post = posterior(lp, S, openEnd, if (openWords > 0) firstSlotOf(S, openWords) else 0, entered)
        val rms = DoubleArray(frames) { f ->
            var sum = 0.0
            for (i in f * FRAME until (f + 1) * FRAME) sum += audio[i] * audio[i].toDouble()
            kotlin.math.sqrt(sum / FRAME + 1e-12)
        }
        val quietBelow = 0.05 * rms.sorted()[minOf(frames - 1, (frames * 0.95).toInt())]
        val need = (PAUSE_S / 0.02).toInt()
        val out = HashSet<Int>()
        for (w in maxOf(0, openWords - 1) until words.size - 1) {
            val first = S.indices.firstOrNull { S[it].word == w + 1 && S[it].kind in "csx" } ?: continue
            if (openEnd && post[first].sum() < 0.5) continue
            var best = 0
            for (t in 1 until nt) if (entered[t][first] > entered[best][first]) best = t
            val e = best - leadFrames
            var run = 0
            var longest = 0
            for (f in maxOf(0, e - 30) until minOf(frames, e + 2)) {
                run = if (rms[f] < quietBelow) run + 1 else 0
                longest = maxOf(longest, run)
            }
            if (longest >= need) out += w
        }
        return out
    }

    private const val FRAME = 320
}
