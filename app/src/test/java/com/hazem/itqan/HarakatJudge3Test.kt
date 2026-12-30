package com.hazem.itqan

import com.hazem.itqan.harakat.Judge3
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * itqan-aio 4's judge (judge 3), ported from tools/aio/judge3 on branch claude/itqan-aio4, against the package's 12
 * check vectors (src/test/resources/aio4/judge3-vectors.json): the number of places, the first place's 17 numbers and
 * symbols, and each word's score within 0.002 (the vectors are rounded to 0.001).
 */
class HarakatJudge3Test {
    private val vectors = JSONArray(File(javaClass.classLoader!!.getResource("aio4/judge3-vectors.json")!!.toURI()).readText(Charsets.UTF_8))
    private val assets = File("src/main/assets/aio4")
    private val ref = Judge3.parseRef(GZIPInputStream(File(assets, "ref-v3.json.gz").inputStream()).readBytes().toString(Charsets.UTF_8))
    private val judge = Judge3(JSONObject(File(assets, "judge3-nets.json").readText(Charsets.UTF_8))) { s, a -> ref[Judge3.key(s, a)] }

    private fun half(h: Int): Float {
        val s = h shr 15 and 1; val e = h shr 10 and 0x1f; val m = h and 0x3ff
        val v = when (e) {
            0 -> m / 1024.0 * Math.pow(2.0, -14.0)
            31 -> if (m == 0) Double.POSITIVE_INFINITY else Double.NaN
            else -> (1 + m / 1024.0) * Math.pow(2.0, (e - 15).toDouble())
        }
        return (if (s == 1) -v else v).toFloat()
    }

    private fun logp(c: JSONObject): Array<FloatArray> {
        val b = Base64.getDecoder().decode(c.getString("logp_f16_base64"))
        val frames = c.getInt("frames")
        assertEquals(frames * 43 * 2, b.size)
        return Array(frames) { t -> FloatArray(43) { j -> val i = (t * 43 + j) * 2; half((b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)) } }
    }

    @Test fun matchesTheVectors() {
        var worst = 0.0
        for (n in 0 until vectors.length()) {
            val c = vectors.getJSONObject(n)
            val s = c.getInt("surah"); val a = c.getInt("ayah"); val lo = c.getInt("lo"); val hi = c.getInt("hi")
            val lp = logp(c)
            val slots = judge.slots(s, a, lo, hi)!!
            assertEquals("$s:$a places", c.getInt("places"), slots.size)
            val (feats, _) = judge.feats(lp, slots)!!
            val f0 = c.getJSONArray("first_features").getJSONArray(0)
            assertEquals("$s:$a first kind", f0.getString(0), feats[0].kind.toString())
            val sym = f0.getJSONArray(1)
            for (j in 0 until 4) assertEquals("$s:$a first symbol $j", sym.getInt(j), feats[0].syms[j])
            val x = f0.getJSONArray(2)
            for (j in 0 until 17) assertEquals("$s:$a first number $j", x.getDouble(j), feats[0].x[j], 2e-3 + 1e-3 * Math.abs(x.getDouble(j)))
            val want = c.getJSONArray("word_scores")
            val (got, _) = judge.wordScores(lp, s, a, lo, hi)
            for (w in 0 until hi - lo) {
                val d = Math.abs(want.getDouble(w) - got[w].score)
                worst = maxOf(worst, d)
                assertTrue("$s:$a word ${lo + w}: want ${want.getDouble(w)} got ${got[w].score}", d < 2e-3)
            }
        }
        println("judge 3: worst word score difference %.5f".format(worst))
    }
}
