package com.hazem.itqan.harakat

import java.io.InputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

/**
 * itqan-aio run 4: one model that listens as the reader goes (Hafs). Port of tools/aio/judge3 (Python) on branch
 * claude/itqan-aio4; checked against it on the vectors in aio4-run4-app/vectors.
 *
 * Sound -> [Mel] -> the ear ([Ear], a step of 0.24 s at a time, its past kept in two tensors) -> rows of 43 log-probabilities,
 * one for every 40 ms -> [Follower] (which word is being said; the reader may go back or skip) -> [Judge] (each letter, haraka,
 * shadda and length of a word that is over) -> [Alert]s.
 */
object Aio4 {
    /** The model's outputs: 0 is the blank. */
    const val SYMBOLS = "_ءبتثجحخدذرزسشصضطظعغفقكلمنهويا\u06E6\u06E5\u064E\u064F\u0650\u06EA\u0640\u0672\u0687\u06BA\u06FE\u06DC\u0619"
    const val NSYM = 43
    const val ROW_MS = 40
    private const val CON = "ءبتثجحخدذرزسشصضطظعغفقكلمنهوي"
    internal fun id(c: Char): Int = SYMBOLS.indexOf(c)
    private const val FA = '\u064E'
    private const val DA = '\u064F'
    private const val KA = '\u0650'
    private const val NG = '\u06BA'  // ں a hidden noon
    private const val MG = '\u06FE'  // ۾ a hidden meem
    private const val QQ = '\u0687'  // ڇ qalqalah
    private fun short(c: Char): Char = when (c.lowercaseChar()) { 'a' -> FA; 'i' -> KA; else -> DA }
    private fun long(c: Char): Char = when (c.lowercaseChar()) { 'a' -> 'ا'; 'i' -> '\u06E6'; else -> '\u06E5' }
    private val THREE = intArrayOf(id(FA), id(KA), id(DA))
    private val LONGS = intArrayOf(id('ا'), id('\u06E6'), id('\u06E5'))
    private val CI = CON.map { id(it) }.toIntArray()
    private val BASE = (0 until NSYM).filter { it == 0 || it !in CI && it !in THREE && it !in LONGS }.toIntArray()
    private fun longOf(shortId: Int): Int = LONGS[THREE.indexOf(shortId)]
    private const val EPS = 2e-3
    private const val KINDS = "cvogdmleAQHIW"
    /** The kinds that make a word wrong (the others are tajweed, told only where asked for). */
    private const val WORD_KINDS = "cvogdmle"
    /**
     * Tajweed: A a letter said that is merged into the next one, Q no qalqalah, H a noon said clear where it is hidden (ikhfa), I a
     * noon said where it turns into a meem (iqlab), W a meem said clear before a baa (ikhfa shafawi). By how long they were held
     * ([lengths]): T a long vowel before a hamza in its word cut short, L one before a doubled or still letter cut short, N a natural
     * long vowel drawn out, M a meem not held where it is merged with the meem before it (idgham shafawi).
     */
    const val TAJWEED_KINDS = "AQHIWTLNM"
    /** Each rule's limit, on the nets' own score (A, Q) or on the plain doubt (H, I, W). Set on people's recitations, Dec 30, 2026. */
    private val TAJWEED_LIMIT = doubleArrayOf(-2.0, 1.0, 0.0, -3.5, 3.75)

    // ---------------------------------------------------------------------------------------------------- the known text

    /** One ayah as it is said joined up: its words, their sounds, doubled and qalqalah marks for each sound, and each word's end at a stop. */
    class Ayah(val surah: Int, val ayah: Int, val words: List<String>, val sounds: List<String>, val gem: String, val qalqalah: String, val stops: List<String>)

    /** aio4-ref.tsv (from Tilawa's Quran reference, MIT): surah, ayah, words, sounds, doubled, qalqalah, stops. */
    class Reference(input: InputStream) {
        private val all = HashMap<Int, Ayah>()
        init {
            input.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (l in lines) {
                    val f = l.split('\t')
                    if (f.size < 7) continue
                    val a = Ayah(f[0].toInt(), f[1].toInt(), f[2].split(' '), f[3].split('|'), f[4], f[5], f[6].split('|'))
                    all[a.surah * 1000 + a.ayah] = a
                }
            }
            require(all.size == 6236) { "aio4-ref.tsv: ${all.size} ayahs" }
        }
        operator fun get(surah: Int, ayah: Int): Ayah = all.getValue(surah * 1000 + ayah)
    }

    /** A place in the text where something is (or should not be) heard. [ids] with their priors [pr], [eps] the prior of nothing. */
    class Slot(val kind: Char, val word: Int, val ids: IntArray, val pr: DoubleArray, val eps: Double, val wild: Boolean, val extra: IntArray) {
        val top: Int get() { var b = 0; for (i in 1 until pr.size) if (pr[i] > pr[b]) b = i; return ids[b] }
    }

    private fun slot(kind: Char, w: Int, opts: List<Pair<Int, Double>>, eps: Double, wild: Boolean = false, extra: IntArray = IntArray(0)): Slot {
        val m = LinkedHashMap<Int, Double>()
        for ((k, v) in opts) m[k] = v
        return Slot(kind, w, m.keys.toIntArray(), m.values.toDoubleArray(), eps, wild, extra)
    }
    private fun three(p: Double) = THREE.map { it to p }
    private fun vowel(q: Int, main: Double, rest: Double) = listOf(q to main) + THREE.filter { it != q }.map { it to rest }
    private const val END_MARKS = "\u064B\u064C\u064D\u064E\u064F\u0650\u06ED\u06E2\u06D6\u06D7\u06DA\u06DB\u06D8"

    fun slots(x: Ayah, lo: Int, hi: Int): List<Slot> {
        val S = ArrayList<Slot>()
        val p0 = x.sounds
        var k = 0
        for (i in 0 until lo) k += p0[i].length + 1
        for (w in lo until hi) {
            val p = p0[w]
            val k0 = k
            k += p.length + 1
            val last = w == hi - 1
            val n = p.length
            if (p[0] != 'ء') {
                S += slot('x', w, listOf(id('ء') to .1), .9)
                S += slot('x', w, three(.04), .88)
            }
            val txt = x.words[w]
            val tan = txt.takeLast(4).any { it in "\u064B\u064C\u064D" }
            val wq = x.stops[w]
            val c0: Char? = if (tan) 'ن' else wq.lastOrNull()?.takeIf { it in CON }
            for (i in 0 until n) {
                val c = p[i]
                val end = i == n - 1
                val gm = x.gem[k0 + i] == '1'
                if (c in "aiu") {
                    val q = id(short(c))
                    if (end) S += slot(if (last) 'x' else 'e', w, vowel(q, .6, .05), .3)
                    else {
                        S += slot('v', w, vowel(q, .86, .05), .04)
                        S += slot('l', w, listOf(longOf(q) to .04), .96, extra = intArrayOf(longOf(q)))
                    }
                } else if (c in "AIU") {
                    val q = id(short(c))
                    val l = id(long(c))
                    S += slot('v', w, vowel(q, .86, .05), .04)
                    S += slot('m', w, listOf(l to .92), .08, extra = intArrayOf(l))
                } else if (c in CON || c == NG) {
                    val q = id(c)
                    if (end && c == 'م' && c0 == 'ن' && !last) {
                        S += slot('I', w, listOf(q to .4, id(MG) to .4, id('ن') to .15), .05, extra = intArrayOf(q, id(MG)))
                        continue
                    }
                    if (c == NG) {
                        S += slot('H', w, listOf(id(NG) to .6, id('ن') to .3), .1, extra = intArrayOf(q))
                        continue
                    }
                    if (last && c == 'ت' && txt.trimEnd { it in END_MARKS }.endsWith('ة') && p.substring(i + 1).all { it in "aiuن" }) {
                        S += slot('x', w, listOf(q to .45, id('ه') to .45), .1)
                        continue
                    }
                    val near = when (c) { 'م' -> id(MG); 'ن' -> id(NG); else -> -1 }
                    val before = if (n >= 2) p[n - 2] else null
                    val kind = if (last && end && c == 'ن' && (before == null || before in "aiu")) 'x' else 'c'
                    val nasal = c == 'م' || c == 'ن'
                    S += slot(kind, w, if (near < 0) listOf(q to .9) else listOf(q to .5, near to .4), .03, true, if (nasal) intArrayOf(q, near) else IntArray(0))
                    if (x.qalqalah[k0 + i] in "12") S += slot('Q', w, listOf(id(QQ) to .8), .2)
                    if (c == 'م' && end && !last && p0[w + 1].startsWith('ب')) S[S.size - 1] = slot('W', w, listOf(id(MG) to .6, q to .36), .04, extra = intArrayOf(q, id(MG)))
                    val wy = c == 'و' || c == 'ي'
                    if (gm) S += slot(if (nasal) 'x' else 'g', w, listOf(q to .9), .1, extra = intArrayOf(q))
                    else if (!nasal && !end && !wy && !(i == 0 && w == lo)) S += slot('d', w, listOf(q to .03), .97)
                    if ((!end && p[i + 1] !in "aiuAIU" || end && !last) && !gm && !wy) S += slot('o', w, three(.03), .91)
                }
            }
            if (!last && c0 != null && p.last() != c0 && p.last() != 'م' && p.last() != NG)
                S += slot('A', w, listOf(id(c0) to .3) + (if (c0 == 'ن') listOf(id(NG) to .1) else emptyList()), .6)
        }
        // A letter written but merged away inside a word: said anyway?
        for (w in lo until hi) {
            val t = x.words[w]
            val L = t.indices.filter { t[it] in CON }
            for (h in 0 until L.size - 1) {
                val i = L[h]
                val j = L[h + 1]
                if (j != i + 1 || t[i] in "لويءن" || j + 1 >= t.length || '\u0651' !in t.substring(j + 1, min(t.length, j + 3))) continue
                val at = S.indices.firstOrNull { S[it].word == w && S[it].kind in "cx" && id(t[j]) in S[it].ids && it > 0 && S[it - 1].kind in "lm" } ?: continue
                S.add(at, slot('A', w, listOf(id(t[i]) to .3, id(QQ) to .1), .6))
            }
        }
        // A word's last short vowel drawn out into a long one.
        val out = ArrayList<Slot>(S.size + 8)
        for (z in S) {
            out += z
            if (z.kind == 'e') longOf(z.top).let { out += slot('l', z.word, listOf(it to .04), .96, extra = intArrayOf(it)) }
        }
        // The hamza and haraka that open an ayah beginning with hamzat wasl: it may be joined to what came before.
        if (lo == 0 && x.words[0][0] == '\u0671' && x.sounds[0][0] == 'ء') for (i in 0 until 2) {
            val z = out[i]
            out[i] = Slot('x', z.word, z.ids, DoubleArray(z.pr.size) { z.pr[it] * .6 }, .4, false, z.extra)
        }
        return out
    }

    /**
     * Each place's own limit, from how the recitation of four professional readers (the whole Quran) scores there: aio4-places.txt,
     * a line for an ayah: surah, ayah, then for each word its kinds, each with a level (a, b, ...), "." none, "-" not measured.
     */
    class Limits(input: InputStream) {
        private val lines = HashMap<Int, String>()
        init {
            input.bufferedReader().forEachLine { l ->
                val a = l.indexOf(' ')
                val b = l.indexOf(' ', a + 1)
                if (b > 0) lines[l.substring(0, a).toInt() * 1000 + l.substring(a + 1, b).toInt()] = l.substring(b + 1)
            }
        }
        /** The words of an ayah, for [of]. */
        fun ayah(surah: Int, ayah: Int): List<String> = lines[surah * 1000 + ayah]?.split(' ') ?: emptyList()

        companion object {
            /** What is taken off the score of a place of [kind] in a word whose entry is [word] (null: none). */
            fun of(word: String?, kind: Char): Double {
                val t = if (word == null || word == "-") null else word
                var level = -1
                if (t != null) for (i in 0 until t.length - 1 step 2) if (t[i] == kind) level = t[i + 1] - 'a'
                if (kind == 'Q' || kind == 'A') return if (level < 0) 0.0 else -4 + .5 * level
                if (kind !in WORD_KINDS) return 0.0
                return (if (t == null) 1.5 else if (level < 0) -.5 else -.25 + .25 * level) - (if (kind == 'd' || kind == 'l') 1 else 0)
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------- lengths

    /** Something held in a word: [kind] T L N M as in [TAJWEED_KINDS], n a long vowel that ends the word (only a measure of the reader). */
    private class Held(val kind: Char, val rows: Double, val rate: Double, val nextWord: Boolean, val lastVowel: Double, val rest: String, val short: Boolean)

    /** The long vowels of word [w] of [x] whose length is judged: the sound's number in the word -> its kind. */
    private fun longs(x: Ayah, w: Int): Map<Int, Char> {
        val p = x.sounds[w]
        val t = x.words[w]
        val out = LinkedHashMap<Int, Char>()
        if (p.length > 3 && t.none { it in "\u064E\u064F\u0650\u064B\u064C\u064D" }) return out          // the letters that open a surah
        var k = 0
        for (i in 0 until w) k += x.sounds[i].length + 1
        for (i in p.indices) {
            if (p[i] !in "AIU") continue
            val r = p.substring(i + 1)
            if (r.isEmpty()) {                       // joined to a hamza it may be long or short
                if (w + 1 < x.sounds.size && x.sounds[w + 1][0] != 'ء') out[i] = 'n'
            } else if (r[0] == 'ء') {              // يا and ها are words of their own
                val apart = i in 1..3 && p[i - 1] in "يه" && ("\u064A\u064E\u0640\u0670\u0653" in t || "\u0647\u064E\u0640\u0670\u0653" in t)
                if (!apart) out[i] = 'T'
            } else if (x.gem[k + i + 1] == '1' || r.length > 1 && r[1] !in "aiuAIU") {
                if (!p.startsWith("ءA") || p.startsWith("ءAم")) out[i] = 'L'      // ءالذكرين and its like are read in two ways
            } else if (r.length > 1) out[i] = 'N'            // one still letter left: a stop
        }
        return out
    }

    /** How long things were held in word [i] of [x]. */
    private fun lengths(S: List<Slot>, h: Heard, x: Ayah, i: Int): List<Held> {
        fun sound(z: Slot) = z.eps < .3 && z.kind !in "mgQ"
        val out = ArrayList<Held>()
        val ok = S.indices.filter { sound(S[it]) && !h.at[it].isNaN() }
        if (ok.size < 3) return out
        val rate = (h.at[ok.last()] - h.at[ok[0]]) / (ok.size - 1)
        val want = longs(x, i)
        val p = x.sounds[i]
        val vowels = p.indices.filter { p[it] in "AIU" }
        val stop = x.stops[i]
        val meem = id('م')
        var n = 0
        for ((j, z) in S.withIndex()) {
            if (z.word != i) continue
            val nx = (j + 1 until S.size).firstOrNull { sound(S[it]) }
            if (z.kind == 'm') {
                val k = vowels[n++]
                val kind = want[k]
                if (nx == null || kind == null || h.said[j - 1] <= .5) continue
                val d = h.at[nx] - h.at[j - 1]
                if (d.isNaN()) continue
                val e = (nx + 1 until S.size).firstOrNull { S[it].word == i && S[it].kind in "eov" }
                out += Held(kind, d, rate, S[nx].word == i + 1, if (e != null) h.said[e] else 0.0, p.substring(k + 1),
                    // a stop on the word would draw this vowel out: one letter follows it then
                    p.length - k <= 3 || p.length - k == 4 && p.last() in "نںم" || stop.length == k + 2 && stop.startsWith(p.substring(0, k + 1)) || x.words[i] == ATANI)
            } else if (z.kind == 'c' && meem in z.ids && i > 0 && j + 1 < S.size && S[j + 1].kind == 'x' && meem in S[j + 1].ids && nx != null) {
                val pv = (j - 1 downTo 0).firstOrNull { sound(S[it]) }
                if (pv == null || S[pv].word != i - 1 || h.said[j] < .5) continue
                val d = h.at[nx] - h.at[pv]
                if (!d.isNaN() && x.words[i - 1].trimEnd { it in REST }.endsWith('م')) out += Held('M', d, rate, false, 0.0, "", false)
            }
        }
        return out
    }

    /** ءاتىٰنِۦَ (27:36) and سلاسلا (76:4): Hafs may stop on them in a second way. */
    private const val ATANI = "ءَاتَىٰنِۦَ"
    private val SECOND_STOP = mapOf(ATANI to "ءAتAن", "سَلَـٰسِلَا۟" to "سaلAسiلA")

    /** Pause marks and small signs that may follow a word's last letter. */
    private const val REST = "\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC\u06DF\u06E1\u06ED\u06E2\u0652 "

    // ------------------------------------------------------------------------------------------------------- the judge

    /** One judged place: its number, word, kind, the sounds around it (expected, before, after, strongest rival) and its numbers. */
    class Place(val at: Int, val word: Int, val kind: Char, val sym: IntArray, val x: DoubleArray)

    private fun lt(x: Double) = ln((x + 1e-4) / (1 - min(x, 1.0) + 1e-4))

    /** What was heard of the slots: how surely each was said, as expected ([said]) in all, and its mean row. */
    class Heard(val said: DoubleArray, val at: DoubleArray)

    /** [lp]: rows of log-probabilities, one every 40 ms, of the sound from the first of the slots' words on. [heard]: also gets the slots' [Heard]. */
    fun places(lp: List<FloatArray>, S: List<Slot>, heard: ((Heard) -> Unit)? = null): List<Place> {
        val T = lp.size
        val n = S.size
        val O = 5
        val P = Array(T) { t -> val r = DoubleArray(NSYM) { exp(lp[t][it].toDouble()) }; val s = r.sum(); for (i in r.indices) r[i] /= s; r }
        val Q = Array(T) { t -> DoubleArray(NSYM) { (1 - EPS) * P[t][it] + EPS / NSYM } }
        val B = DoubleArray(T) { t -> BASE.sumOf { Q[t][it] } }
        val any = DoubleArray(T) { t -> CI.sumOf { Q[t][it] } }
        val pr = Array(n) { s -> DoubleArray(O).also { r -> S[s].pr.copyInto(r); if (S[s].wild) r[4] = max(0.0, 1 - S[s].eps - r.sum()) } }
        val ep = DoubleArray(n) { max(S[it].eps, 1e-12) }
        val em = Array(T) { t -> Array(n) { s -> DoubleArray(O).also { r ->
            for (j in S[s].ids.indices) r[j] = Q[t][S[s].ids[j]]
            if (S[s].wild) r[4] = max(any[t] - (r[0] + r[1] + r[2] + r[3]), 1e-7) * .3
        } } }
        val G = Array(T) { t -> DoubleArray(n + 1) { B[t] }.also { g -> for (s in 0 until n) for (c in S[s].extra) if (c !in BASE) g[s + 1] += Q[t][c] } }
        fun skipOn(v: DoubleArray) { for (j in 1..n) v[j] += v[j - 1] * ep[j - 1] }
        fun skipBack(v: DoubleArray) { for (j in n - 1 downTo 0) v[j] += v[j + 1] * ep[j] }
        val E = Array(T) { Array(n) { DoubleArray(O) } }
        val Z = DoubleArray(T)
        var A = Array(n) { DoubleArray(O) }
        var H = DoubleArray(n + 1)
        var U = DoubleArray(n + 1).also { it[0] = 1.0 }
        for (t in 0 until T) {
            val hh = H.copyOf()
            if (t > 0) for (s in 0 until n) hh[s + 1] += A[s].sum()
            val rd = DoubleArray(n + 1) { hh[it] + U[it] }
            skipOn(rd)
            var z = 0.0
            val A1 = Array(n) { s -> DoubleArray(O) { o -> val e = rd[s] * pr[s][o] * em[t][s][o]; E[t][s][o] = e; val a = e + A[s][o] * em[t][s][o]; z += a; a } }
            val H1 = DoubleArray(n + 1) { if (t == 0) 0.0 else hh[it] * G[t][it] }
            val U1 = DoubleArray(n + 1) { U[it] * B[t] }
            z += H1.sum() + U1.sum()
            Z[t] = z
            for (s in 0 until n) for (o in 0 until O) { A1[s][o] /= z; E[t][s][o] /= z }
            for (s in 0..n) { H1[s] /= z; U1[s] /= z }
            A = A1; H = H1; U = U1
        }
        val fin = DoubleArray(n + 1).also { it[n] = 1.0; skipBack(it) }
        var bA = Array(n) { s -> DoubleArray(O) { fin[s + 1] } }
        var bH = fin.copyOf()
        var bU = fin.copyOf()
        var tot = 0.0
        for (s in 0 until n) tot += A[s].sum() * fin[s + 1]
        for (s in 0..n) tot += (H[s] + U[s]) * fin[s]
        tot = max(tot, 1e-300)
        val post = Array(n) { DoubleArray(O) }
        val tm = DoubleArray(n)
        for (t in T - 1 downTo 0) {
            for (s in 0 until n) { var g = 0.0; for (o in 0 until O) { val v = E[t][s][o] * bA[s][o]; post[s][o] += v; g += v }; tm[s] += t * g }
            if (t == 0) break
            val y = DoubleArray(n + 1)
            for (s in 0 until n) { var v = 0.0; for (o in 0 until O) v += pr[s][o] * em[t][s][o] * bA[s][o]; y[s] = v }
            skipBack(y)
            val h = DoubleArray(n + 1) { y[it] + G[t][it] * bH[it] }
            val u = DoubleArray(n + 1) { y[it] + B[t] * bU[it] }
            bA = Array(n) { s -> DoubleArray(O) { o -> (em[t][s][o] * bA[s][o] + h[s + 1]) / Z[t] } }
            for (s in 0..n) { h[s] /= Z[t]; u[s] /= Z[t] }
            bH = h; bU = u
        }
        val said = BooleanArray(n)
        for (s in 0 until n) { val sm = post[s].sum(); said[s] = sm > 1e-3 * tot; tm[s] = if (said[s]) tm[s] / max(sm, 1e-300) else Double.NaN }
        for (r in post) for (o in 0 until O) r[o] /= tot
        heard?.invoke(Heard(DoubleArray(n) { post[it].sum() }, tm.copyOf()))
        // ---- the numbers of each place
        val ok = (0 until n).filter { said[it] }
        if (ok.size < 2) return emptyList()
        val at = DoubleArray(n)
        var c = 0
        for (i in 0 until n) {
            while (c + 1 < ok.size && ok[c + 1] <= i) c++
            at[i] = when {
                i <= ok[0] -> tm[ok[0]]
                i >= ok.last() -> tm[ok.last()]
                else -> { val a = ok[c]; val b = ok[c + 1]; tm[a] + (tm[b] - tm[a]) * (i - a) / (b - a) }
            }
        }
        val top = IntArray(n) { S[it].top }
        val sure = (0 until n).filter { S[it].eps < .3 }
        val dd = DoubleArray(n) { if (S[it].kind in KINDS) doubt(S[it].kind, post[it]) else 0.0 }
        val rate = (at[n - 1] - at[0]) / max(1, sure.size)
        val mess = P.sumOf { r -> -r.sumOf { it * ln(it + 1e-9) } } / T
        val lastWord = S[n - 1].word
        val out = ArrayList<Place>()
        for (i in 0 until n) {
            val kd = S[i].kind
            if (kd !in KINDS) continue
            val a = sure.lastOrNull { it < i }
            val b = sure.firstOrNull { it > i }
            val ta = if (a != null) at[a] else at[i] - 3
            val tb = if (b != null) at[b] else at[i] + 3
            val u = max(0.0, floor(ta)).toInt()
            val v = min(T.toDouble(), ceil(tb) + 1).toInt()
            val from = if (v > u) u else min(T, max(0, u - 1))
            val to = if (v > u) v else min(T, u + 1)
            val sm = DoubleArray(NSYM)
            val mx = DoubleArray(NSYM)
            for (t in from until to) for (q in 0 until NSYM) { sm[q] += P[t][q]; if (P[t][q] > mx[q]) mx[q] = P[t][q] }
            val e = top[i]
            val sa = if (a != null) top[a] else -1
            val sb = if (b != null) top[b] else -1
            var r = 0
            var best = 0.0
            for (q in 1 until NSYM) if (q != e && q != sa && q != sb && sm[q] > best) { best = sm[q]; r = q }
            val x = dd[i]
            val near = (max(0, i - 8)..min(n - 1, i + 8)).filter { it != i }.map { dd[it] }.sorted()
            out += Place(i, S[i].word, kd, intArrayOf(e, max(0, sa), max(0, sb), r), doubleArrayOf(
                lt(x), lt(post[i].sum()), lt(post[i][0]), ln(sm[e] + 1e-4), mx[e], ln(sm[r].let { if (r == 0) sm[0] else it } + 1e-4), mx[r],
                ln(THREE.sumOf { sm[it] } + 1e-4), ln(1e-4 + CI.sumOf { if (it != sa && it != sb) sm[it] else 0.0 }),
                (tb - ta) / 8, rate / 4, (tb - ta) / max(rate, .5) / 2, mess, if (near.size > 2) near.takeLast(3).average() else 0.0,
                if (i < 4) 1.0 else 0.0, if (i > n - 6) 1.0 else 0.0, if (S[i].word == lastWord) 1.0 else 0.0,
            ))
        }
        return out
    }

    private fun doubt(k: Char, p: DoubleArray): Double {
        val s = p.sum()
        val no = max(0.0, 1 - s)
        return when (k) {
            'c' -> max(p[4], no)
            'e' -> max(p[1], p[2])
            'v' -> max(max(p[1], p[2]), no)
            'g', 'm', 'Q' -> no
            'd', 'l', 'o', 'A' -> s
            'I' -> p[2]
            else -> p[1]
        }
    }

    /** The three small nets of judge3-nets.json: how likely a place is a mistake (over 0 is one). */
    class Nets(json: String) {
        private class Net(o: JSONObject) {
            val k = mat(o.getJSONArray("k.weight")); val e = mat(o.getJSONArray("e.weight"))
            val aw = mat(o.getJSONArray("a.weight")); val ab = vec(o.getJSONArray("a.bias"))
            val bw = mat(o.getJSONArray("b.weight")); val bb = vec(o.getJSONArray("b.bias"))
            val cw = mat(o.getJSONArray("c.weight")); val cb = vec(o.getJSONArray("c.bias"))
            val m = vec(o.getJSONArray("m")); val v = vec(o.getJSONArray("v"))
        }
        private val nets: List<Net>
        private val share: Double
        private val limit: DoubleArray
        private val less: DoubleArray
        init {
            val o = JSONObject(json)
            nets = o.getJSONArray("nets").let { a -> List(a.length()) { Net(a.getJSONObject(it)) } }
            share = o.getDouble("judge2_share")
            val l = o.getJSONObject("judge2_limits")
            limit = DoubleArray(KINDS.length) { val q = l.optDouble(KINDS[it].toString(), .5); ln((q + 1e-4) / (1 - q + 1e-4)) }
            val f = o.getJSONObject("offsets")
            less = DoubleArray(KINDS.length) { f.optDouble(KINDS[it].toString(), 0.0) }
            require(o.getJSONArray("symbols").length() == NSYM && o.getString("kinds") == KINDS) { "judge3-nets.json is of another version" }
        }
        fun score(p: Place): Double {
            val k = KINDS.indexOf(p.kind)
            return (1 - share) * plain(p) + share * (p.x[0] - limit[k]) - less[k]
        }

        /** The nets' own word, without judge 2's share and the kinds' offsets. */
        fun plain(p: Place): Double {
            val k = KINDS.indexOf(p.kind)
            var a = 0.0
            for (n in nets) {
                var z = n.k[k]
                for (s in p.sym) z = z + n.e[s]
                z = z + DoubleArray(p.x.size) { ((p.x[it] - n.m[it]) / n.v[it]).coerceIn(-6.0, 6.0) }
                z = lin(n.aw, n.ab, z, true)
                z = lin(n.bw, n.bb, z, true)
                a += lin(n.cw, n.cb, z, false)[0]
            }
            return a / nets.size
        }
        private companion object {
            fun vec(a: JSONArray) = DoubleArray(a.length()) { a.getDouble(it) }
            fun mat(a: JSONArray) = Array(a.length()) { vec(a.getJSONArray(it)) }
            fun lin(w: Array<DoubleArray>, b: DoubleArray, x: DoubleArray, relu: Boolean) = DoubleArray(w.size) { i ->
                var s = b[i]; val r = w[i]; for (j in x.indices) s += r[j] * x[j]; if (relu && s < 0) 0.0 else s
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------- the follower

    /** Words said, in order: the word, its first and last row, and how far into its sounds it got. */
    class Said(val word: Int, val first: Int, var last: Int, var sound: Int)

    /** The best path through [words] (their sounds), a row at a time. Going on to the next word is free; going back or skipping has a price. */
    class Follower(words: List<String>, starts: Set<Int>, private val jump: Double = 4.0, private val back: Double = 5.0, private val far: Double = .25, private val skip: Double = 2.5) {
        private val syms = ArrayList<IntArray>()
        private val wordOf: IntArray
        private val firstOf = IntArray(words.size)
        val lastOf = IntArray(words.size)
        private val n = words.size
        private val N: Int
        private var sc: DoubleArray
        private var sg: DoubleArray
        private val bp = ArrayList<IntArray>()
        private val bg = ArrayList<ByteArray>()
        private val st0 = DoubleArray(n) { if (it in starts) 0.0 else -12.0 }
        private var quiet = 0.0
        private val best = ArrayList<Double>()     // the best path's score after each row, and what the best of any text would have
        private val free = ArrayList<Double>()
        init {
            val o = ArrayList<Int>()
            for ((i, p) in words.withIndex()) {
                firstOf[i] = syms.size
                for (c in p) when {
                    c in "aiu" -> syms += intArrayOf(id(short(c)))
                    c in "AIU" -> { syms += intArrayOf(id(short(c))); syms += intArrayOf(id(long(c))) }
                    c == NG -> syms += intArrayOf(id(NG), id('ن'))
                    c == 'م' -> syms += intArrayOf(id('م'), id(MG))
                    c == 'ن' -> syms += intArrayOf(id('ن'), id(NG))
                    id(c) > 0 -> syms += intArrayOf(id(c))
                }
                while (o.size < syms.size) o += i
                lastOf[i] = syms.size - 1
            }
            N = syms.size
            wordOf = o.toIntArray()
            sc = DoubleArray(N) { -1e9 }
            sg = DoubleArray(N) { -1e9 }
        }

        fun step(row: FloatArray) {
            val p = DoubleArray(NSYM) { exp(row[it].toDouble()) }
            val s0 = p.sum()
            for (i in p.indices) p[i] /= s0
            val g = ln(BASE.sumOf { p[it] } + 1e-4)
            val now = DoubleArray(N) { max(sc[it], sg[it]) }
            val src = IntArray(N) { if (sc[it] >= sg[it]) 0 else 1 }
            val prev = DoubleArray(N) { if (it > 0) now[it - 1] else -1e9 }
            val from = IntArray(N) { if (it > 0) (it - 1) * 2 + src[it - 1] else -1 }
            for (i in 2 until N) { val v = now[i - 2] - skip; if (v > prev[i]) { prev[i] = v; from[i] = (i - 2) * 2 + src[i - 2] } }
            // the best end of each word, and from it the best way into every other word
            val e = DoubleArray(n)
            val es = IntArray(n)
            for (w in 0 until n) {
                val l = lastOf[w]
                val l2 = max(l - 1, firstOf[w])
                if (now[l] >= now[l2] - skip) { e[w] = now[l]; es[w] = l } else { e[w] = now[l2] - skip; es[w] = l2 }
            }
            for (w in 0 until n) {
                var b = -1
                var bv = Double.NEGATIVE_INFINITY
                for (i in 0 until n) {
                    val d = w - i
                    val v = e[i] - (if (d == 1) 0.0 else if (d > 1) jump + far * (d - 2) else back + far * -d)
                    if (v > bv) { bv = v; b = i }
                }
                val z = st0[w] + quiet
                val f = firstOf[w]
                if (z > bv) { prev[f] = z; from[f] = -1 } else { prev[f] = bv; from[f] = es[b] * 2 + src[es[b]] }
            }
            val lg = ln(exp(g) + .02)
            val gap = ByteArray(N) { src[it].toByte() }
            val nsc = DoubleArray(N)
            for (i in 0 until N) {
                val stay = sc[i] >= prev[i]
                if (stay) from[i] = i * 2
                var q = 0.0
                for (c in syms[i]) q += p[c]
                nsc[i] = (if (stay) sc[i] else prev[i]) + ln(q + 1e-4)
                sg[i] = now[i] + lg
            }
            sc = nsc
            bp += from
            bg += gap
            quiet += g
            var b = quiet
            for (i in 0 until N) b = max(b, max(sc[i], sg[i]))
            best += b
            free += (free.lastOrNull() ?: 0.0) + ln(p.max())
        }

        /** How well the known text follows what was heard, a row (0: as well as any text could), over the last 60 rows or from [row] on. */
        fun fit(row: Int): Double {
            val t = best.size
            val u = max(0, min(t - 61, row))
            val k = t - 1 - u
            return if (k < 5) 0.0 else (best[t - 1] - best[u] - free[t - 1] + free[u]) / k
        }

        /** The last words said (rows counted from this follower's first). */
        fun said(most: Int = 9): List<Said> {
            var i = 0
            for (j in 1 until N) if (max(sc[j], sg[j]) > max(sc[i], sg[i])) i = j
            if (quiet > max(sc[i], sg[i])) return emptyList()
            var k = if (sc[i] >= sg[i]) 0 else 1
            var t = bp.size - 1
            val vi = ArrayList<Int>()
            val vt = ArrayList<Int>()
            while (t >= 0 && i >= 0) {
                if (k == 1) { k = bg[t][i].toInt(); t--; continue }
                vi += i; vt += t
                val b = bp[t][i]
                t--
                if (b < 0) break
                i = b / 2; k = b % 2
            }
            val out = ArrayList<Said>()
            for (a in vi.indices.reversed()) {
                val s = vi[a]
                val w = wordOf[s]
                val lastSaid = out.lastOrNull()
                if (lastSaid == null || lastSaid.word != w || s == firstOf[w] && vi[a + 1] != s) out += Said(w, vt[a], vt[a], s)
                out.last().last = vt[a]
                out.last().sound = s
            }
            return out.takeLast(most)
        }
    }

    // ----------------------------------------------------------------------------------------------------- the session

    /**
     * A mistake in a word: [index] counts from the first word of the session's ayahs. [kind]: c another letter or none, v another
     * haraka or none, e another haraka at the word's end, o a haraka on a letter that has none, g a shadda left out, d a letter
     * doubled, m a long vowel cut short, l a short vowel drawn out. [expected] and [heard] are symbols (heard null when unclear).
     * [endMs]: when the word ended, in the session's sound.
     *
     * With tajweed asked for, a rule broken in the word too ([TAJWEED_KINDS]). With words left out asked for, S: the words from
     * [index] to [upTo] were left out ([endMs]: when the word after them began), and s: those words are taken back, since they
     * were said after all.
     */
    class Alert(val index: Int, val surah: Int, val ayah: Int, val word: Int, val kind: Char, val expected: Char, val heard: Char?, val score: Double, val endMs: Int, val late: Boolean, val upTo: Int = index) {
        val tajweed: Boolean get() = kind in TAJWEED_KINDS
    }

    /**
     * One recitation of [ayahs] in order, from word [start] (counted from the first ayah's first word). The basmala before a surah's
     * first ayah, and the isti'adha and basmala before the first word of the recitation, may be said or not; they are never judged and
     * have no index. [strict] moves both limits: 0 is as measured; 0.5 has about a
     * third fewer false alerts and catches a little less. [tajweed] and [leftOut]: tell those too (see [Alert]);
     * a word with a mistake of its own isn't told a rule as well, unless [rulesAlways] (when the caller shows no mistakes of words); what is told of the
     * words themselves is the same with and without them. Not thread-safe: one thread at a time.
     */
    class Session(
        ref: Reference, private val nets: Nets, ayahs: List<Pair<Int, Int>>, start: Int = 0, private val strict: Double = 0.0,
        private val tajweed: Boolean = false, private val leftOut: Boolean = false,
        private val rulesAlways: Boolean = false, private val limits: Limits? = null,
    ) {
        private class Mark(val word: Int, val at: Int) { var stage = 0; var told = false; var paused = false; var rules = "" }
        /** The path goes from word [from] on to word [to], further on, past the text's words from [first] on: seen how many looks, told, and since when. */
        private class Jump(val from: Int, val to: Int, val first: Int) { var at = 0; var since = 0; var looks = 0; var told = false; var back = false }
        private var jumps: List<Jump> = emptyList()
        /** [before]: the isti'adha or basmala before the recitation's first word. */
        private class Part(val text: Ayah, val before: Boolean = false)
        /** A word of the session: the ayah said (its turn in the list), the word in it, and its index for the caller (-1 in an isti'adha or basmala). */
        private class Place1(val part: Part, val word: Int, val index: Int)
        private val where = ArrayList<Place1>()
        private val sounds = ArrayList<String>()
        private val rows = ArrayList<FloatArray>()
        private val times = ArrayList<Int>()     // each kept row's own number (a long silence is not kept)
        private var now = 0
        private var still = 0
        private var marks = ArrayList<Mark>()
        private var base = 0
        private var top = 0
        private var f0 = 0
        private lateinit var fol: Follower
        /** The last words said: numbers and rows inside this session (for the tests); see [position]. */
        internal var said: List<Said> = emptyList(); private set
        /** Whether the isti'adha or the basmala was heard before the recitation's first word (two of its words). */
        var prelude = false; private set
        /** How many words the ayahs have. */
        val words: Int
        /** The word being said or just said, -1 in a surah's basmala; null before a word of the ayahs (or that basmala) is heard. */
        val position: Int? get() = said.lastOrNull()?.let { where[it.word] }?.takeIf { !it.part.before }?.index

        init {
            require(ayahs.isNotEmpty()) { "no ayahs" }
            var n = 0
            fun unjudged(p: Part) { for (w in p.text.words.indices) where += Place1(p, w, -1) }
            if (start <= 0) {
                unjudged(Part(ISTIADHA, true))
                if (ayahs[0].second != 1) unjudged(Part(ref[1, 1], true))
            }
            for ((s, a) in ayahs) {
                if (a == 1 && s != 1 && s != 9) unjudged(Part(ref[1, 1]))
                Part(ref[s, a]).let { p -> for (w in p.text.words.indices) where += Place1(p, w, n++) }
            }
            words = n
            for (w in where) sounds += w.part.text.sounds[w.word]
            // It may begin at the isti'adha, at the basmala or at the ayah itself.
            if (start <= 0) open(0, 0, setOf(0, ISTIADHA.words.size, inner(0))) else open(inner(start), 0)
        }

        private fun inner(index: Int): Int { val i = index.coerceIn(0, words - 1); return where.indexOfFirst { it.index == i } }

        private fun open(w: Int, f: Int, starts: Set<Int> = emptySet()) {
            base = max(0, min(w - BACK, w - where[w].word))
            top = min(sounds.size, w + AHEAD)
            fol = Follower(sounds.subList(base, top), starts.ifEmpty { setOf(w - base) })
            f0 = f
            for (i in f until rows.size) fol.step(rows[i])
        }

        /** The reader began word [index] at [ms] of the session's sound (for when the recognition engine places the reader elsewhere). */
        fun moveTo(index: Int, ms: Int) = open(inner(index), times.indexOfFirst { it * ROW_MS >= ms }.let { if (it < 0) rows.size else it })

        private class Found(val score: Double, val kind: Char, val sym: IntArray)
        /** What was held in the word judged last, and the reader's own natural long vowels so far. */
        private var held: List<Held> = emptyList()
        private val natural = ArrayList<Double>()
        private val entries = HashMap<Part, List<String>>()
        private fun limit(w: Int, kind: Char): Double {
            val l = limits ?: return 0.0
            val p = where[w].part
            return Limits.of(entries.getOrPut(p) { l.ayah(p.text.surah, p.text.ayah) }.getOrNull(where[w].word), kind)
        }
        /** The rules broken in the word judged last ([judge]). */
        private var broken: List<Found> = emptyList()

        /** Whether [word] ends with a letter that is merged away when read on: written bare, or a tanween (not before hamzat wasl). */
        private fun merges(word: String, next: String): Boolean =
            !next.startsWith('\u0671') && (word.trimEnd { it in REST }.lastOrNull()?.let { it in CON } == true || word.takeLast(4).any { it in "\u064B\u064C\u064D" })

        /** The tajweed places of word [i] of [text] done wrong, the clearest of each rule. [next]: the next word's sounds, [joined]: said on into it. */
        private fun rules(here: List<Place>, text: Ayah, i: Int, next: String?, joined: Boolean): List<Found> {
            val p = text.sounds[i]
            val lastHidden = here.lastOrNull { it.kind == 'H' }?.at ?: -1
            val out = arrayOfNulls<Found>(TAJWEED_KINDS.length)
            for (z in here) {
                val k = TAJWEED_KINDS.indexOf(z.kind)
                if (k < 0) continue
                val e = SYMBOLS[z.sym[0]]
                val end = z.kind == 'I' || z.kind == 'W' || z.kind == 'H' && p.last() == NG && z.at == lastHidden || z.kind == 'A' && here.none { it.at > z.at && it.kind in "cgve" }
                if (end && !joined) continue
                if (z.kind == 'A' && (if (end) !merges(text.words[i], text.words[i + 1]) else e == 'ق')) continue          // نخلقكم may keep some of its qaf
                // A taa marbuta read as at a stop, or a long vowel, isn't a letter merged into the next.
                if (z.kind == 'A' && e in "هويء" && !(end && next?.firstOrNull() == e)) continue
                val v = (if (z.kind == 'A' || z.kind == 'Q') nets.plain(z) else z.x[0]) - TAJWEED_LIMIT[k]
                if (out[k] == null || v > out[k]!!.score) out[k] = Found(v, z.kind, z.sym)
            }
            return out.filterNotNull()
        }

        /** How many rows of nothing before word [w] are a stop. */
        private fun stop(w: Int): Int {
            val i = where[w].word
            if (i == 0) return STOP
            val x = where[w].part.text
            if (x.gem.isEmpty()) return STOP
            val p = x.sounds[i]
            val t = x.words[i - 1].trimEnd { it in REST }
            var k = 0
            for (z in 0 until i) k += x.sounds[z].length + 1
            val nasal = p[0] in "من" || p[0] in "يو" && (t.endsWith('ن') || t.takeLast(3).any { it in "\u064B\u064C\u064D" })
            return if (x.gem[k] == '1' && nasal) HELD else STOP
        }

        /** Word [w] as heard up to row [to]; [run]: the words said one after the other up to it; [hi]: the text goes to here. Null: nothing to judge. */
        private fun look(run: List<Said>, w: Int, hi: Int, to: Int, joined: Boolean, text: Ayah): Found? {
            broken = emptyList()
            held = emptyList()
            val part = where[w].part
            val i = where[w].word
            val r = run.first { where[it.word].part === part && it.word in w - 3..w }
            val f = max(0, r.first - 6)
            if (to - f < 4) return null
            val S = slots(text, i - (w - r.word), i + (hi - w))
            var heard: Heard? = null
            val here = places(rows.subList(f, to), S) { heard = it }.filter { it.word == i }
            if (tajweed) {
                broken = rules(here, text, i, if (hi > w + 1) sounds[w + 1] else null, joined)
                held = heard?.let { lengths(S, it, text, i) } ?: emptyList()
            }
            var best: Found? = null
            for (p in here) {
                if (p.kind !in WORD_KINDS) continue
                val v = nets.score(p) - limit(w, p.kind)
                if (best == null || v > best.score) best = Found(v, p.kind, p.sym)
            }
            return best
        }

        /** As [look]; what was said before a stop is not joined to this word, and before a stop the word as it is said when stopped on is as good. */
        private fun judge(all: List<Said>, w: Int, hi: Int, to: Int, joined: Boolean): Found? {
            broken = emptyList()
            held = emptyList()
            if (where[w].index < 0) return null
            var k = all.indexOfFirst { it.word == w }
            var b = k
            while (b > 0 && all[b].first - all[b - 1].last < stop(all[b].word) && where[all[b - 1].word].index >= 0) b--
            val run = all.subList(b, all.size)
            k -= b
            val nx = run.getOrNull(k + 1)
            val text = where[w].part.text
            val first = look(run, w, hi, to, joined, text)
            if (nx == null || nx.first - run[k].last < stop(nx.word)) return first
            val rules = broken
            val lengths = held
            val end = min(to, nx.first - 1)
            val i = where[w].word
            val q = text.stops[i]
            val upTo = run.subList(0, k + 1)
            val alone = look(upTo, w, w + 1, end, joined, text)
            val stopped = if (q != text.sounds[i]) look(upTo, w, w + 1, end, joined,
                Ayah(text.surah, text.ayah, text.words, text.sounds.toMutableList().also { it[i] = q }, text.gem, text.qalqalah, text.stops)) else null
            val second = SECOND_STOP[text.words[i]]?.let { p -> look(upTo, w, w + 1, end, joined,
                Ayah(text.surah, text.ayah, text.words, text.sounds.toMutableList().also { it[i] = p }, text.gem, text.qalqalah, text.stops)) to p }
            broken = rules
            held = lengths
            var best = first
            fun or(x: Found?) { if (x != null && (best == null || x.score < best!!.score)) best = x }
            if (second != null) or(second.first)
            if (q.last() in "AIU") { or(stopped); return best }          // stopped on a long vowel: its own form is judged in full
            // The ending may be dropped; a vowel sounded after the last letter is judged as joined.
            var from = run[k].first
            for (t in run[k].first..run[k].last) if (CI.sumOf { exp(rows[t][it].toDouble()) } > .4) from = t + 1
            if ((from until end).none { t -> (THREE + LONGS).sumOf { exp(rows[t][it].toDouble()) } > .1 }) { or(alone); or(stopped) }
            return best
        }

        /** The lengths of the word just judged against this reader's own natural long vowels before it. [gap]: rows from its end to the next word (null: none yet). */
        private fun lengthRules(gap: Int?, stop: Int): List<Found> {
            val n = if (natural.size > 1) natural.takeLast(12).sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 } else null
            val out = LinkedHashMap<Char, Found>()
            fun tell(k: Char) { if (k !in out) out[k] = Found(1.0, k, IntArray(4)) }
            for (h in held) {
                val d = h.rows
                when (h.kind) {
                    'T' -> if (d < (if (n != null) min(1.45 * n, 14.0) else 11.5) && d / h.rate < 3.4) tell('T')
                    'L' -> if (d < (if (n != null) min(2.6 * n, 24.0) else 17.0)) tell('L')
                    'M' -> if (d < 13.2 && d / h.rate < 3.15 && (n == null || d / n < 1.6)) tell('M')
                    'n' -> if (h.nextWord && gap != null && gap <= JOIN && d < 20) natural += d
                    'N' -> {
                        val on = gap != null && gap < stop
                        if ((!h.short || on && h.lastVowel > .8 && h.rest.last() != 'ه') && d > (if (n != null) max(2.6 * n, 20.0) else 24.0) && d <= (if (h.short) 45 else 90)) tell('N')
                        if (d < 20 && (on || !h.short)) natural += d
                    }
                }
            }
            return out.values.toList()
        }

        /** New rows from the ear, 6 at a time; what they show. */
        fun feed(new: List<FloatArray>): List<Alert> {
            for (r in new) {
                now++
                if (r.any { it.isNaN() }) continue
                still = if (r[0] > -.1f) still + 1 else 0
                if (still > STILL) continue
                rows += r
                times += now - 1
                fol.step(r)
            }
            if (rows.isEmpty()) return emptyList()
            val T = rows.size
            val seg = fol.said().map { Said(it.word + base, it.first + f0, it.last + f0, it.sound) }
            val out = ArrayList<Alert>()
            for ((q, s) in seg.withIndex()) {
                val w = s.word
                val run = ArrayList<Said>()
                run += s
                var z = q - 1
                while (z >= 0 && seg[z].word == run[0].word - 1) run.add(0, seg[z--])
                val m = marks.firstOrNull { it.word == w && abs(it.at - s.first) < 25 } ?: Mark(w, s.first).also { marks += it }
                if (m.stage == 2) continue
                val nx = seg.getOrNull(q + 1)
                val lastSound = fol.lastOf[w - base]
                val same = w + 1 < where.size && where[w + 1].part === where[w].part
                val gap = T - 1 - s.last
                val over = nx != null && T - 1 - nx.first >= 2 || s.sound >= lastSound && gap >= 3 || s.sound >= lastSound - 1 && gap >= 12 && sounds[w].last() in "aiu"
                if (!over) continue
                val joined = nx != null && nx.word == w + 1 && same
                val close = joined && nx!!.first - s.last <= JOIN          // no stop between the two words
                fun tell(x: Found?, late: Boolean) {
                    if (x == null || m.told || where[w].index < 0 || x.score <= (if (late) LATE else FIRST) + strict) return
                    if (fol.fit(s.first - f0) < FIT) return          // what is heard is not this text at all
                    m.told = true
                    val t = where[w].part.text
                    out += Alert(where[w].index, t.surah, t.ayah, where[w].word, x.kind, SYMBOLS[x.sym[0]], x.sym[3].takeIf { it > 0 }?.let { SYMBOLS[it] }, x.score, (times[s.last] + 1) * ROW_MS, late)
                }
                fun tellRules() {
                    if (!tajweed || where[w].index < 0 || fol.fit(s.first - f0) < FIT) return
                    val all = broken.filter { it.score > limit(w, it.kind) } + lengthRules(if (nx != null) nx.first - s.last else null, if (nx != null) stop(nx.word) else STOP)
                    if (m.told && !rulesAlways) return
                    val t = where[w].part.text
                    for (x in all) if (x.kind !in m.rules) {
                        m.rules += x.kind
                        out += Alert(where[w].index, t.surah, t.ayah, where[w].word, x.kind, SYMBOLS[x.sym[0]], x.sym[3].takeIf { it > 0 }?.let { SYMBOLS[it] }, x.score, (times[s.last] + 1) * ROW_MS, true)
                    }
                }
                if (m.stage == 0) {
                    tell(judge(if (joined) run + nx!! else run, w, if (joined) w + 2 else w + 1, if (joined || nx == null) T else min(T, s.last + 4), close), false)
                    m.stage = 1
                }
                if (nx != null && (q + 2 < seg.size || nx.sound >= fol.lastOf[nx.word - base] && T - 1 - nx.last >= 6 || T - 1 - nx.last >= 12)) {
                    tell(judge(if (joined) run + nx else run, w, if (joined) w + 2 else w + 1, min(T, (if (joined) nx.last else s.last) + 7), close), true)
                    tellRules()
                    m.stage = 2
                } else if (nx == null && gap >= PAUSE && !m.paused) {
                    tell(judge(run, w, w + 1, min(T, s.last + 13), false), true)
                    tellRules()
                    m.paused = true
                    if (w == where.size - 1) m.stage = 2
                }
            }
            if (leftOut) out += jumped(seg)
            said = seg
            if (!prelude && seg.count { where[it.word].part.before } >= 2) prelude = true
            if (seg.size > 3 && (top - seg.last().word < 36 && top < sounds.size || T - f0 > 1500) &&
                seg[seg.size - 1].word == seg[seg.size - 2].word + 1 && seg[seg.size - 2].word == seg[seg.size - 3].word + 1
            ) {
                open(seg[seg.size - 3].word, max(0, seg[seg.size - 3].first - 2))
                marks = ArrayList(marks.filter { it.at > f0 - 1500 })
            }
            return out
        }

        /**
         * Whether what was heard after [u] reads better with the words from [first] to [v] in it than without them (edits; the text may
         * go on past it): the path can lose a word whose end runs into the next one, as الأعلى read on into الذي.
         */
        private fun heardSaid(u: Said, first: Int, v: Said): Boolean {
            fun flat(t: CharSequence) = buildString { for (c in t) if (isEmpty() || last() != c) append(c) }
            val heard = flat(buildString {
                for (t in u.last + 1 until rows.size) {
                    val r = rows[t]
                    var k = 0
                    for (q in 1 until r.size) if (r[q] > r[k]) k = q
                    if (k != 0) append(SYMBOLS[k])
                }
            })
            fun edits(text: String): Int {
                var d = IntArray(text.length + 1) { it }
                for ((i, c) in heard.withIndex()) {
                    val q = IntArray(text.length + 1)
                    q[0] = i + 1
                    for (j in text.indices) q[j + 1] = minOf(d[j] + (if (c != text[j]) 1 else 0), d[j + 1] + 1, q[j] + 1)
                    d = q
                }
                return d.min()
            }
            val left = sounds.subList(first, v.word).joinToString("")
            val after = sounds.subList(v.word, min(sounds.size, v.word + 4)).joinToString("")
            return edits(flat(left + after)) < edits(flat(after))
        }

        /** Words left out: the path goes on from one word to a word further on, two looks running. */
        private fun jumped(seg: List<Said>): List<Alert> {
            val out = ArrayList<Alert>()
            val now = ArrayList<Jump>()
            fun alert(j: Jump, kind: Char) = where[j.first].let { p ->
                Alert(p.index, p.part.text.surah, p.part.text.ayah, p.word, kind, SYMBOLS[0], null, 0.0, (times[j.at] + 1) * ROW_MS, false, where[j.to - 1].index)
            }
            for ((u, v) in seg.zipWithNext()) {
                // The first word of the text among them; after the isti'adha or the basmala, the words from the text's own first on.
                val first = (u.word + 1 until v.word).firstOrNull { where[it].index >= 0 } ?: continue
                if ((first..v.word).any { where[it].index < 0 } || first != u.word + 1 && where[u.word].index >= 0) continue
                val j = jumps.firstOrNull { it.from == u.word && it.to == v.word && abs(it.at - v.first) < 12 } ?: Jump(u.word, v.word, first)
                j.at = v.first
                j.since = u.first
                j.looks++
                if (j !in now) now += j
                if (j.looks >= 2 && !j.told && !j.back && !heardSaid(u, first, v) && fol.fit(u.first - f0) >= FIT) { j.told = true; out += alert(j, 'S') }
            }
            for (j in jumps + now.filter { it !in jumps }) {
                if (!j.told || j.back) continue
                val on = j in now
                val gone = !on && seg.isNotEmpty() && seg[0].first <= j.since
                if (gone || seg.any { it.word >= j.first && it.word < j.to && it.first > j.at }) { j.back = true; out += alert(j, 's') } else if (!on) now += j
            }
            jumps = now
            return out
        }

        private companion object {
            /** Only followed: its letters' lengths and stops are not needed. */
            val ISTIADHA = Ayah(0, 1, listOf("أعوذ", "بالله", "من", "الشيطان", "الرجيم"), listOf("ءaعUذu", "بiلAهi", "مiنa", "شaيطAنi", "رaجIم"), "", "", emptyList())
            const val FIRST = 1.0; const val LATE = 0.0; const val PAUSE = 12; const val STILL = 75; const val FIT = -.4; const val BACK = 12; const val AHEAD = 60; const val JOIN = 12
            /** Rows of nothing that are a stop; more before a letter held through the nose, merged with the word before. */
            const val STOP = 18; const val HELD = 45
        }
    }

    // ------------------------------------------------------------------------------------------------------- the sound

    /** The ear's features as the sound comes: 80 log-mel numbers every 10 ms (window 25 ms, 512-point FFT, pre-emphasis 0.97). */
    class Mel {
        private var buf = FloatArray(1 shl 16)
        private var have = LEAD + HALF           // zeros: half a window, then the quiet before the sound
        private var frame = 0
        private var dropped = 0                 // samples already let go of
        private var prev = 0f

        fun push(x: FloatArray) {
            val need = have - dropped + x.size
            if (need > buf.size) buf = buf.copyOf(max(need, buf.size * 2))
            var o = have - dropped
            for (v in x) { buf[o++] = v - PRE * prev; prev = v }
            have += x.size
        }

        /** The frames whose sound is all here, each 80 numbers. */
        fun take(): List<FloatArray> {
            val out = ArrayList<FloatArray>()
            while (frame * HOP + 2 * HALF <= have) {
                val re = DoubleArray(NFFT)
                val im = DoubleArray(NFFT)
                val at = frame * HOP - dropped
                for (i in 0 until WIN) re[i] = buf[at + i] * HANN[i]
                fft(re, im)
                val pw = DoubleArray(NFFT / 2 + 1) { re[it] * re[it] + im[it] * im[it] }
                out += FloatArray(N) { b -> var s = 0.0; for (k in FROM[b] until TO[b]) s += FB[b][k] * pw[k]; ln(s + FLOOR).toFloat() }
                frame++
            }
            val keep = frame * HOP - dropped
            if (keep > 1 shl 15) { buf.copyInto(buf, 0, keep, have - dropped); java.util.Arrays.fill(buf, have - dropped - keep, buf.size, 0f); dropped += keep }
            return out
        }

        companion object {
            const val N = 80
            const val LEAD = 6400
            private const val NFFT = 512
            private const val WIN = 400
            private const val HALF = WIN / 2
            private const val HOP = 160
            private const val PRE = .97f
            private const val FLOOR = 1.0 / (1 shl 24)
            private val HANN = DoubleArray(WIN) { .5 - .5 * cos(2 * PI * it / (WIN - 1)) }
            private fun hz(m: Double) = if (m >= 15.0) 1000.0 * exp(ln(6.4) / 27.0 * (m - 15.0)) else m * 200.0 / 3
            private val FB: Array<DoubleArray> = run {
                val top = 15.0 + ln(8000.0 / 1000.0) / (ln(6.4) / 27.0)
                val f = DoubleArray(N + 2) { hz(top * it / (N + 1)) }
                Array(N) { b -> DoubleArray(NFFT / 2 + 1) { k ->
                    val h = k * 16000.0 / NFFT
                    max(0.0, min((h - f[b]) / (f[b + 1] - f[b]), (f[b + 2] - h) / (f[b + 2] - f[b + 1]))) * 2 / (f[b + 2] - f[b])
                } }
            }
            private val FROM = IntArray(N) { b -> FB[b].indexOfFirst { it > 0 }.coerceAtLeast(0) }
            private val TO = IntArray(N) { b -> FB[b].indexOfLast { it > 0 } + 1 }
            private val COS = DoubleArray(NFFT / 2) { cos(2 * PI * it / NFFT) }
            private val SIN = DoubleArray(NFFT / 2) { -sin(2 * PI * it / NFFT) }
            private fun fft(re: DoubleArray, im: DoubleArray) {
                val n = NFFT
                var j = 0
                for (i in 1 until n) {
                    var b = n shr 1
                    while (j and b != 0) { j = j xor b; b = b shr 1 }
                    j = j or b
                    if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val c = im[i]; im[i] = im[j]; im[j] = c }
                }
                var len = 2
                while (len <= n) {
                    val st = n / len
                    var i = 0
                    while (i < n) {
                        for (k in 0 until len / 2) {
                            val a = i + k; val b = a + len / 2
                            val xr = re[b] * COS[k * st] - im[b] * SIN[k * st]; val xi = re[b] * SIN[k * st] + im[b] * COS[k * st]
                            re[b] = re[a] - xr; im[b] = im[a] - xi; re[a] += xr; im[a] += xi
                        }
                        i += len
                    }
                    len = len shl 1
                }
            }
        }
    }

    /** The model, a step at a time: 27 frames of 80 numbers in, 6 rows of [NSYM] out; it keeps its own past until [reset]. */
    interface Ear { fun step(mel: FloatArray): List<FloatArray>; fun reset() }

    /** Sound in, alerts out: [push] the microphone's 16 kHz samples as they come, in pieces of any size; [finish] at the end. */
    class Listener(private val ear: Ear, val session: Session) {
        private val mel = Mel()
        private val frames = ArrayList<FloatArray>()
        private var row = 0          // the next row the ear gives, the quiet before the sound included
        init { ear.reset(); repeat(6) { frames += FloatArray(Mel.N) } }

        fun push(sound: FloatArray): List<Alert> {
            mel.push(sound)
            frames += mel.take()
            val out = ArrayList<Alert>()
            while (frames.size >= 27) {
                val x = FloatArray(27 * Mel.N)
                for (i in 0 until 27) frames[i].copyInto(x, i * Mel.N)
                val r = ear.step(x)
                frames.subList(0, 24).clear()
                val skip = (Mel.LEAD / 640 - row).coerceIn(0, r.size)
                row += r.size
                if (skip < r.size) out += session.feed(r.subList(skip, r.size))
            }
            return out
        }

        /** A second of quiet, so that the last sounds are read and judged. */
        fun finish(): List<Alert> = push(FloatArray(16_000))
    }
}
