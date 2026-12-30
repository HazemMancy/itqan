package com.hazem.itqan.harakat

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import org.json.JSONObject

/**
 * itqan-aio 4's judge (judge 3, from tools/aio/judge3 on branch claude/itqan-aio4, Dec 30 2026), ported line for line:
 * the ayah's known text as it is said joined up (Tilawa's Quran reference, MIT), with a place for each thing a sheikh
 * corrects (a letter, a haraka, a shadda dropped or added, a long vowel dropped, a short one drawn out, a vowel added),
 * each place weighed from its surroundings by three small learned nets. [wordScores] gives each word's score: over 0
 * (or 1 at the live rule's first look) is a mistake. Checked against the package's vectors (HarakatJudge3Test).
 */
class Judge3(nets: JSONObject, private val ref: (Int, Int) -> Ayah?) {
    /** One ayah of the reference: its words, the sounds of each word (|-separated), doubled letters, qalqalah, its words said at a stop. */
    class Ayah(val w: List<String>, val p: String, val gem: String, val q: String, val waqf: List<String>)

    /** A place: kind, word, the sounds it may be heard as with their prior, how likely it is passed over, wild, extra sounds. */
    class Slot(val kind: Char, val word: Int, val syms: IntArray, val probs: DoubleArray, val eps: Double, val wild: Boolean, val ex: IntArray)

    private val V: List<String> = List(nets.getJSONArray("symbols").length()) { nets.getJSONArray("symbols").getString(it) }
    private val NSYM = V.size
    private fun id(c: Char): Int = V.indexOf(c.toString()).also { require(it >= 0) { "symbol $c" } }
    private val CON = "ءبتثجحخدذرزسشصضطظعغفقكلمنهوي"
    private val CI = CON.map { id(it) }.toIntArray()
    private val SH = mapOf('a' to '\u064E', 'i' to '\u0650', 'u' to '\u064F')
    private val LO = mapOf('a' to 'ا', 'i' to 'ۦ', 'u' to 'ۥ')
    private val THREE = "\u064E\u064F\u0650".map { id(it) }.toIntArray()
    private val LONG = "اۦۥ".map { id(it) }.toIntArray()
    private val BASE: IntArray = (listOf(0) + (1 until 43).filter { it !in CI && it !in THREE && it !in LONG }).toIntArray()
    private val BASESET = BASE.toHashSet()
    private val EPS = 2e-3
    private val KS = nets.getString("kinds")
    private val WORDKINDS = "cvogdmle"
    /** The marks judge 2 strips from a word's end before looking for its taa marbuta (exactly its set). */
    private val MARKS = "\u064B\u064C\u064D\u064E\u064F\u0650\u06ED\u06E2\u06D6\u06D7\u06DA\u06DB\u06D8"

    private class Net(private val o: JSONObject) {
        fun vec(k: String) = o.getJSONArray(k).let { a -> DoubleArray(a.length()) { a.getDouble(it) } }
        fun mat(k: String) = o.getJSONArray(k).let { a -> Array(a.length()) { i -> a.getJSONArray(i).let { r -> DoubleArray(r.length()) { r.getDouble(it) } } } }
        val m = vec("m"); val v = vec("v"); val k = mat("k.weight"); val e = mat("e.weight")
        val a = mat("a.weight"); val ab = vec("a.bias"); val b = mat("b.weight"); val bb = vec("b.bias"); val c = mat("c.weight"); val cb = vec("c.bias")
        fun run(kind: Int, sym: IntArray, x: DoubleArray, clamp: Double): Double {
            val z = DoubleArray(k[0].size + sym.size * e[0].size + x.size)
            var n = 0
            for (q in k[kind]) z[n++] = q
            for (s in sym) for (q in e[s]) z[n++] = q
            for (i in x.indices) z[n++] = ((x[i] - m[i]) / v[i]).coerceIn(-clamp, clamp)
            val h = DoubleArray(a.size) { i -> var s = ab[i]; for (j in z.indices) s += a[i][j] * z[j]; max(0.0, s) }
            val g = DoubleArray(b.size) { i -> var s = bb[i]; for (j in h.indices) s += b[i][j] * h[j]; max(0.0, s) }
            var s = cb[0]; for (j in g.indices) s += c[0][j] * g[j]; return s
        }
    }

    private val netsList = nets.getJSONArray("nets").let { a -> List(a.length()) { Net(a.getJSONObject(it)) } }
    private val share = nets.getDouble("judge2_share")
    private val clamp = nets.getDouble("numbers_clamp")
    private val th = DoubleArray(KS.length) { i ->
        val l = nets.getJSONObject("judge2_limits"); val x = if (l.has(KS[i].toString())) l.getDouble(KS[i].toString()) else l.getDouble("other")
        ln((x + 1e-4) / (1 - x + 1e-4))
    }
    private val off = DoubleArray(KS.length) { i -> nets.getJSONObject("offsets").optDouble(KS[i].toString(), 0.0) }

    private fun vowel(sh: Int, p: Double, other: Double): Pair<IntArray, DoubleArray> {
        val s = ArrayList<Int>(); val q = ArrayList<Double>()
        s += sh; q += p
        for (t in THREE) if (t != sh) { s += t; q += other }
        return s.toIntArray() to q.toDoubleArray()
    }

    private fun slot(kind: Char, w: Int, d: Pair<IntArray, DoubleArray>, e: Double, wild: Boolean = false, ex: IntArray = IntArray(0)) =
        Slot(kind, w, d.first, d.second, e, wild, ex)

    private fun one(vararg sp: Pair<Int, Double>) = sp.map { it.first }.toIntArray() to sp.map { it.second }.toDoubleArray()

    /** judge2.slots */
    private fun slots2(s: Int, a: Int, lo: Int, hi: Int): MutableList<Slot>? {
        val x = ref(s, a) ?: return null
        val P = x.p.split("|")
        val S = ArrayList<Slot>()
        var k = P.take(lo).sumOf { it.length + 1 }
        for (w in lo until hi) {
            val p = P[w]; val k0 = k; val gem = x.gem.substring(k, min(x.gem.length, k + p.length)); k += p.length + 1
            val last = w == hi - 1; val n = p.length
            if (p[0] != 'ء') {
                S += slot('x', w, one(id('ء') to .1), .9)
                S += slot('x', w, THREE to DoubleArray(3) { .04 }, .88)
            }
            val txt = x.w[w]
            val tan = txt.takeLast(4).any { it in "\u064B\u064C\u064D" }
            val wq = x.waqf[w]
            val c0 = if (tan) "ن" else if (wq.last() in CON) wq.last().toString() else ""
            val tail = last
            var i = 0
            while (i < n) {
                val c = p[i]
                val endv = i == n - 1
                val gm = gem.getOrNull(i) == '1'
                if (c in "aiu") {
                    val sh = id(SH.getValue(c))
                    if (endv) S += slot(if (tail) 'x' else 'e', w, vowel(sh, .6, .05), .3)
                    else {
                        S += slot('v', w, vowel(sh, .86, .05), .04)
                        val l = id(LO.getValue(c)); S += slot('l', w, one(l to .04), .96, ex = intArrayOf(l))
                    }
                } else if (c in "AIU") {
                    val v = c.lowercaseChar(); val sh = id(SH.getValue(v)); val l = id(LO.getValue(v))
                    S += slot('v', w, vowel(sh, .86, .05), .04)
                    S += slot('m', w, one(l to .92), .08, ex = intArrayOf(l))
                } else if (c in CON || c == 'ں') {
                    val q = id(c); val rest = p.substring(i + 1)
                    if (i == n - 1 && c == 'م' && c0 == "ن" && !last) {
                        S += slot('I', w, one(q to .4, id('۾') to .4, id('ن') to .15), .05, ex = intArrayOf(q, id('۾'))); i++; continue
                    }
                    if (c == 'ں') { S += slot('H', w, one(id('ں') to .6, id('ن') to .3), .1, ex = intArrayOf(q)); i++; continue }
                    val near = when (c) { 'م' -> "۾"; 'ن' -> "ں"; 'ں' -> "ن"; else -> "" }
                    if (tail && c == 'ت' && txt.trimEnd { it in MARKS }.takeLast(1) == "ة" && rest.all { it in "aiuن" }) {
                        S += slot('x', w, one(q to .45, id('ه') to .45), .1); i++; continue
                    }
                    val o = ArrayList<Pair<Int, Double>>(); o += q to (if (near.isEmpty()) .9 else .5); for (t in near) o += id(t) to .4
                    val prev2 = if (n >= 2) p.substring(n - 2, n - 1) else ""
                    val kind = if (c == 'ں' || (tail && i == n - 1 && c == 'ن' && "aiu".contains(prev2))) 'x' else 'c'
                    val ex = if (c in "منں") (listOf(q) + near.map { id(it) }).toIntArray() else IntArray(0)
                    S += Slot(kind, w, o.map { it.first }.toIntArray(), o.map { it.second }.toDoubleArray(), .03, true, ex)
                    val nasal = c in "منں"
                    if (x.q.getOrNull(k0 + i) in listOf('1', '2')) S += slot('Q', w, one(id('ڇ') to .8), .2)
                    if (c == 'م' && i == n - 1 && !last && P[w + 1].take(1) == "ب") S[S.size - 1] = slot('W', w, one(id('۾') to .6, q to .36), .04, ex = intArrayOf(q, id('۾')))
                    if (gm) S += slot(if (nasal) 'x' else 'g', w, one(q to .9), .1, ex = intArrayOf(q))
                    else if (!nasal && i < n - 1 && c !in "وي" && !(i == 0 && w == lo)) S += slot('d', w, one(q to .03), .97)
                    if (((i < n - 1 && p[i + 1] !in "aiuAIU") || (i == n - 1 && !last)) && !gm && c !in "وي") S += slot('o', w, THREE to DoubleArray(3) { .03 }, .91)
                }
                i++
            }
            if (!last && c0.isNotEmpty() && p.last().toString() != c0 && p.last() !in "مں") {
                val o = ArrayList<Pair<Int, Double>>(); o += id(c0[0]) to .3; if (c0 == "ن") o += id('ں') to .1
                S += Slot('A', w, o.map { it.first }.toIntArray(), o.map { it.second }.toDoubleArray(), .6, false, IntArray(0))
            }
        }
        return S
    }

    /** judge3.inword: letters merged away inside a word (عَبَدتُّمْ). */
    private fun inword(txt: String): List<Pair<Char, Char>> {
        val out = ArrayList<Pair<Char, Char>>()
        val L = txt.withIndex().filter { it.value in CON }
        for (z in 0 until L.size - 1) {
            val (i, c) = L[z]; val (j, d) = L[z + 1]
            if (j == i + 1 && c !in "لويءن" && j + 1 < txt.length && txt.substring(j + 1, min(txt.length, j + 3)).contains('\u0651')) out += c to d
        }
        return out
    }

    private fun Slot.best(): Int { var b = 0; for (j in probs.indices) if (probs[j] > probs[b]) b = j; return syms[b] }

    /** judge3.slots */
    fun slots(s: Int, a: Int, lo: Int, hi: Int): List<Slot>? {
        val S = slots2(s, a, lo, hi) ?: return null
        val x = ref(s, a) ?: return null
        for (w in lo until hi) {
            for ((c, d) in inword(x.w[w])) {
                val di = id(d)
                val i = S.indices.firstOrNull { i -> S[i].word == w && S[i].kind in "cx" && di in S[i].syms && i != 0 && S[i - 1].kind in "lm" }
                if (i != null && i != 0) S.add(i, slot('A', w, one(id(c) to .3, id('ڇ') to .1), .6))
            }
        }
        val lowOf = "aiu".associate { id(SH.getValue(it)) to id(LO.getValue(it)) }
        var i = 0
        while (i < S.size) {
            val z = S[i]
            if (z.kind == 'e') {
                val l = lowOf.getValue(z.best())
                S.add(i + 1, slot('l', z.word, one(l to .04), .96, ex = intArrayOf(l))); i++
            }
            i++
        }
        return S
    }

    /** judge3.post: each place's posterior over its sounds, when it is said (NaN where it isn't), and the frames' probabilities. */
    class Post(val q: Array<DoubleArray>, val tm: DoubleArray, val P: Array<DoubleArray>)

    fun post(lp: Array<FloatArray>, S: List<Slot>): Post {
        val T = lp.size; val n = S.size; val O = 5; val C = NSYM
        val P = Array(T) { t -> val r = DoubleArray(C) { exp(lp[t][it].toDouble()) }; val s = r.sum(); for (j in r.indices) r[j] /= s; r }
        val Q = Array(T) { t -> DoubleArray(C) { (1 - EPS) * P[t][it] + EPS / C } }
        val em = Array(T) { Array(n) { DoubleArray(O) } }
        val pr = Array(n) { DoubleArray(O) }
        val ep = DoubleArray(n) { S[it].eps }
        val anyc = DoubleArray(T) { t -> CI.sumOf { Q[t][it] } }
        val B = DoubleArray(T) { t -> BASE.sumOf { Q[t][it] } }
        val G = Array(T) { t -> DoubleArray(n + 1) { B[t] } }
        for ((s, z) in S.withIndex()) {
            for (j in z.syms.indices) { for (t in 0 until T) em[t][s][j] = Q[t][z.syms[j]]; pr[s][j] = z.probs[j] }
            if (z.wild) {
                for (t in 0 until T) em[t][s][4] = max(anyc[t] - (em[t][s][0] + em[t][s][1] + em[t][s][2] + em[t][s][3]), 1e-7) * .3
                pr[s][4] = max(0.0, 1 - z.eps - pr[s].sum())
            }
            for (c in z.ex) if (c !in BASESET) for (t in 0 until T) G[t][s + 1] += Q[t][c]
        }
        val lg = DoubleArray(n + 1); for (i in 0 until n) lg[i + 1] = lg[i] + ln(max(ep[i], 1e-12))
        // SK[j][i] = exp(lg[j]-lg[i]) for j >= i
        val SK = Array(n + 1) { j -> DoubleArray(n + 1) { i -> if (j >= i) exp(lg[j] - lg[i]) else 0.0 } }
        val A = Array(T) { Array(n) { DoubleArray(O) } }; val H = Array(T) { DoubleArray(n + 1) }; val U = Array(T) { DoubleArray(n + 1) }
        val E = Array(T) { Array(n) { DoubleArray(O) } }; val Z = DoubleArray(T)
        for (t in 0 until T) {
            val hh: DoubleArray; val uu: DoubleArray; val st: Array<DoubleArray>?
            if (t == 0) { hh = DoubleArray(n + 1); uu = DoubleArray(n + 1).also { it[0] = 1.0 }; st = null }
            else { hh = H[t - 1].copyOf(); for (s in 0 until n) hh[s + 1] += A[t - 1][s].sum(); uu = U[t - 1]; st = A[t - 1] }
            val v = DoubleArray(n + 1) { hh[it] + uu[it] }
            val rd = DoubleArray(n + 1) { j -> var acc = 0.0; for (i in 0..j) acc += SK[j][i] * v[i]; acc }
            var z = 0.0
            for (s in 0 until n) for (o in 0 until O) {
                val e = rd[s] * pr[s][o] * em[t][s][o]; E[t][s][o] = e
                A[t][s][o] = e + (st?.get(s)?.get(o) ?: 0.0) * em[t][s][o]; z += A[t][s][o]
            }
            for (s in 0..n) { H[t][s] = if (t == 0) 0.0 else hh[s] * G[t][s]; U[t][s] = uu[s] * B[t]; z += H[t][s] + U[t][s] }
            Z[t] = z
            for (s in 0 until n) for (o in 0 until O) { A[t][s][o] /= z; E[t][s][o] /= z }
            for (s in 0..n) { H[t][s] /= z; U[t][s] /= z }
        }
        val fin = SK[n]
        var bA = Array(n) { s -> DoubleArray(O) { fin[s + 1] } }; var bH = fin.copyOf(); var bU = fin.copyOf()
        val out = Array(n) { DoubleArray(O) }; val tm = DoubleArray(n)
        for (t in T - 1 downTo 0) {
            for (s in 0 until n) { var gs = 0.0; for (o in 0 until O) { val g = E[t][s][o] * bA[s][o]; out[s][o] += g; gs += g }; tm[s] += t * gs }
            if (t == 0) break
            val xv = DoubleArray(n + 1); for (s in 0 until n) { var a = 0.0; for (o in 0 until O) a += pr[s][o] * em[t][s][o] * bA[s][o]; xv[s] = a }
            // x @ SK: x2[i] = sum_j x[j] * SK[j][i]
            val x2 = DoubleArray(n + 1) { i -> var acc = 0.0; for (j in i..n) acc += xv[j] * SK[j][i]; acc }
            val h = DoubleArray(n + 1) { x2[it] + G[t][it] * bH[it] }; val u = DoubleArray(n + 1) { x2[it] + B[t] * bU[it] }
            val nA = Array(n) { s -> DoubleArray(O) { o -> (em[t][s][o] * bA[s][o] + h[s + 1]) / Z[t] } }
            bA = nA; bH = DoubleArray(n + 1) { h[it] / Z[t] }; bU = DoubleArray(n + 1) { u[it] / Z[t] }
        }
        var tot = 0.0
        for (s in 0 until n) for (o in 0 until O) tot += A[T - 1][s][o] * fin[s + 1]
        for (s in 0..n) tot += (H[T - 1][s] + U[T - 1][s]) * fin[s]
        tot = max(tot, 1e-300)
        val tmo = DoubleArray(n) { s -> val sm = out[s].sum(); if (sm > 1e-3 * tot) tm[s] / max(sm, 1e-300) else Double.NaN }
        return Post(Array(n) { s -> DoubleArray(O) { out[s][it] / tot } }, tmo, P)
    }

    private fun doubt(k: Char, p: DoubleArray): Double {
        val no = max(0.0, 1 - p.sum())
        return when (k) {
            'c' -> max(p[4], no)
            'e' -> max(p[1], p[2])
            'v' -> maxOf(p[1], p[2], no)
            'g', 'm', 'Q' -> no
            'd', 'l', 'o', 'A' -> p.sum()
            'I' -> p[2]
            else -> p[1]
        }
    }

    private fun lt(x: Double) = ln((x + 1e-4) / (1 - min(x, 1.0) + 1e-4))

    /** One judged place: its index, word, kind, [expected, before, after, strongest rival] and its 17 numbers. */
    class Feat(val index: Int, val word: Int, val kind: Char, val syms: IntArray, val x: DoubleArray)

    fun feats(lp: Array<FloatArray>, S: List<Slot>): Pair<List<Feat>, Post>? {
        if (lp.isEmpty() || S.isEmpty()) return null
        val post = post(lp, S); val q = post.q; val tm = post.tm; val P = post.P
        val n = S.size; val T = P.size
        val okIdx = (0 until n).filter { !tm[it].isNaN() }
        if (okIdx.size < 2) return null
        val t = DoubleArray(n) { interp(it.toDouble(), okIdx, tm) }
        val ab = IntArray(n) { S[it].best() }
        val sure = (0 until n).filter { S[it].eps < .3 }
        val rate = (t[n - 1] - t[0]) / max(1, sure.size)
        val dd = DoubleArray(n) { if (S[it].kind in KS) doubt(S[it].kind, q[it]) else 0.0 }
        var mess = 0.0
        for (f in P) { var h = 0.0; for (v in f) h -= v * ln(v + 1e-9); mess += h }
        mess /= T
        val out = ArrayList<Feat>()
        for ((i, z) in S.withIndex()) {
            if (z.kind !in KS) continue
            val a = sure.lastOrNull { it < i }; val b = sure.firstOrNull { it > i }
            val ta = if (a != null) t[a] else t[i] - 3; val tb = if (b != null) t[b] else t[i] + 3
            val u = max(0.0, floor(ta)).toInt(); val v = min(T.toDouble(), ceil(tb) + 1).toInt()
            val (x0, x1) = if (v > u) u to v else max(0, u - 1) to min(T, u + 1)
            val e = ab[i]
            val sm = DoubleArray(NSYM); val mx = DoubleArray(NSYM)
            for (r in x0 until x1) for (c in 0 until NSYM) { sm[c] += P[r][c]; if (P[r][c] > mx[c]) mx[c] = P[r][c] }
            val R = sm.copyOf(); R[0] = 0.0; R[e] = 0.0
            if (a != null) R[ab[a]] = 0.0
            if (b != null) R[ab[b]] = 0.0
            var r = 0; for (c in R.indices) if (R[c] > R[r]) r = c
            val near = ArrayList<Double>(); for (j in max(0, i - 8) until min(n, i + 9)) if (j != i) near += dd[j]
            val ea = if (a != null) ab[a] else -1; val eb = if (b != null) ab[b] else -1
            var con = 1e-4; for (c in CI) if (c != ea && c != eb) con += sm[c]
            val x = doubleArrayOf(
                lt(dd[i]), lt(q[i].sum()), lt(q[i][0]), ln(sm[e] + 1e-4), mx[e], ln(sm[r] + 1e-4), mx[r],
                ln(THREE.sumOf { sm[it] } + 1e-4), ln(con),
                (tb - ta) / 8, rate / 4, (tb - ta) / max(rate, .5) / 2, mess,
                if (near.size > 2) near.sorted().takeLast(3).average() else 0.0,
                if (i < 4) 1.0 else 0.0, if (i > n - 6) 1.0 else 0.0, if (z.word == S[n - 1].word) 1.0 else 0.0,
            )
            out += Feat(i, z.word, z.kind, intArrayOf(e, if (a != null) ab[a] else 0, if (b != null) ab[b] else 0, r), x)
        }
        return out to post
    }

    /** numpy.interp over the known times: clamped at both ends. */
    private fun interp(x: Double, xs: List<Int>, tm: DoubleArray): Double {
        if (x <= xs.first()) return tm[xs.first()]
        if (x >= xs.last()) return tm[xs.last()]
        val k = xs.indexOfFirst { it >= x }
        val x1 = xs[k]; val x0 = xs[k - 1]
        if (x1.toDouble() == x) return tm[x1]
        return tm[x0] + (tm[x1] - tm[x0]) * (x - x0) / (x1 - x0)
    }

    /** One place's score: the three nets' mean, with judge 2's own rule at [share], less the kind's offset. */
    fun score(f: Feat): Double {
        val k = KS.indexOf(f.kind)
        val a = netsList.sumOf { it.run(k, f.syms, f.x, clamp) } / netsList.size
        return (1 - share) * a + share * (f.x[0] - th[k]) - off[k]
    }

    /** A word's score and the place that gave it. */
    class WordScore(val score: Double, val kind: Char, val feat: Feat?)

    /**
     * Each word's score for the audio [lp] of ayah [s]:[a], words [lo] to [hi] (0-based, hi excluded): the highest of its
     * letter, haraka, shadda and length places; -20 for a word with none judged.
     */
    fun wordScores(lp: Array<FloatArray>, s: Int, a: Int, lo: Int, hi: Int): Pair<List<WordScore>, Post?> {
        val none = List(hi - lo) { WordScore(-20.0, ' ', null) }
        if (lp.size < 4) return none to null
        val S = slots(s, a, lo, hi) ?: return none to null
        val (f, post) = feats(lp, S) ?: return none to null
        val best = arrayOfNulls<WordScore>(hi - lo)
        for (x in f) {
            if (x.kind !in WORDKINDS) continue
            val v = score(x)
            val cur = best[x.word - lo]
            if (cur == null || v > cur.score) best[x.word - lo] = WordScore(v, x.kind, x)
        }
        return List(hi - lo) { best[it] ?: none[it] } to post
    }

    /** Each word's last frame: the latest time of its sure places (judge 3's own timing), or null when it has none yet. */
    fun ends(post: Post, S: List<Slot>): Map<Int, Double> {
        val end = HashMap<Int, Double>()
        for ((i, z) in S.withIndex()) {
            val t = post.tm[i]
            if (!t.isNaN() && z.eps < .3) end[z.word] = max(end[z.word] ?: 0.0, t)
        }
        return end
    }

    fun symbol(i: Int): String = V.getOrElse(i) { "" }

    companion object {
        /** The reference as the package keeps it (training/ref-v3.json.gz): Tilawa's Quran reference, MIT. */
        fun parseRef(json: String): Map<Long, Ayah> {
            val a = JSONObject(json).getJSONArray("ayahs")
            val out = HashMap<Long, Ayah>(a.length() * 2)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val w = o.getJSONArray("w"); val wq = o.getJSONArray("waqf")
                out[key(o.getInt("s"), o.getInt("a"))] = Ayah(List(w.length()) { w.getString(it) }, o.getString("p"), o.getString("gem"), o.getString("q"), List(wq.length()) { wq.getString(it) })
            }
            return out
        }

        fun key(s: Int, a: Int): Long = s * 1000L + a
    }
}
