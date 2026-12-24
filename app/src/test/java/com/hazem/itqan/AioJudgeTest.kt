package com.hazem.itqan

import com.hazem.itqan.harakat.AioJudge
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The judge of the itqan-aio model, ported from aio-run3-app/judge.py, against the 28 reference clips of its package
 * (branch claude/aio-run3-app): each word's mistake score and sureness from either model and their mean within 0.001,
 * and the same verdict. The clips' log-probabilities are in src/test/resources/aio-run3 (float32 little endian,
 * frames x 43).
 */
class AioJudgeTest {
    private val dir = File(javaClass.classLoader!!.getResource("aio-run3/reference.json")!!.toURI()).parentFile
    private val ref = JSONArray(File(dir, "reference.json").readText(Charsets.UTF_8))

    private fun lp(name: String, frames: Int): Array<FloatArray> {
        val b = ByteBuffer.wrap(File(dir, "logp/$name.f32").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("$name size", frames * 43 * 4, b.capacity())
        return Array(frames) { FloatArray(43) { b.float } }
    }

    private fun words(c: org.json.JSONObject) = c.getJSONArray("words").let { a -> (0 until a.length()).map { a.getString(it) } }

    @Test fun scoresAndVerdictsMatchTheReference() {
        var worst = 0.0
        val flips = ArrayList<String>()
        var count = 0
        for (i in 0 until ref.length()) {
            val c = ref.getJSONObject(i)
            val clip = c.getString("clip")
            val w = words(c)
            val frames = c.getJSONObject("frames")
            val full = lp("$clip.full", frames.getInt("full"))
            val live = lp("$clip.live", frames.getInt("live"))
            val ms = c.getJSONObject("mistake_sure")
            val a = AioJudge.wordScores(full, w)
            val b = AioJudge.wordScores(live, w)
            val v = AioJudge.verdict(full, live, w)
            for (k in w.indices) {
                for ((name, got) in listOf("full" to a[k], "live" to b[k], "mean" to v[k].first)) {
                    val e = ms.getJSONArray(name).getJSONArray(k)
                    worst = maxOf(worst, Math.abs(got.mistake - e.getDouble(0)), Math.abs(got.sure - e.getDouble(1)))
                }
                val want = c.getJSONArray("verdict").getString(k)
                if (want != v[k].second.name.lowercase()) flips += "$clip word $k: want $want, got ${v[k].second} (${v[k].first.mistake}, ${v[k].first.sure})"
                count++
            }
        }
        println("aio judge: $count words, worst difference $worst, verdicts that differ: ${flips.size}")
        flips.forEach { println("  $it") }
        assertTrue("worst difference $worst", worst <= 0.001 + 1e-9)
        assertTrue(flips.joinToString("\n"), flips.isEmpty())
    }

    /**
     * The app feeds the judge the Complex's own words (quran-kfgqpc.txt). The reference's words differ from them only in
     * the open tanween, which it wrote as plain tanween and the judge reads as plain tanween anyway; the scores from the
     * app's own words are the reference's.
     */
    @Test fun theAppsWordsAreTheReferenceWords() {
        val open = mapOf('\u0657' to '\u064b', '\u065e' to '\u064c', '\u0656' to '\u064d')
        fun plain(w: List<String>) = w.map { x -> x.map { open[it] ?: it }.joinToString("") }
        val q = HashMap<Pair<Int, Int>, List<String>>()
        File("src/main/assets/quran/quran-kfgqpc.txt").forEachLine(Charsets.UTF_8) { l ->
            val p = l.split('|')
            if (p.size == 3) q[p[0].toInt() to p[1].toInt()] = p[2].split(' ')
        }
        for (i in 0 until ref.length()) {
            val c = ref.getJSONObject(i)
            val clip = c.getString("clip")
            val mine = q[c.getInt("surah") to c.getInt("ayah")]!!
            assertEquals(clip, plain(words(c)), plain(mine))
            val frames = c.getJSONObject("frames")
            val full = lp("$clip.full", frames.getInt("full"))
            val live = lp("$clip.live", frames.getInt("live"))
            val a = AioJudge.verdict(full, live, mine)
            val b = AioJudge.verdict(full, live, words(c))
            for (k in mine.indices) {
                assertEquals("$clip $k", b[k].first.mistake, a[k].first.mistake, 0.0)
                assertEquals("$clip $k", b[k].first.sure, a[k].first.sure, 0.0)
            }
        }
    }

    /** The model's symbols are the app's. */
    @Test fun symbolsAreTheApps() {
        assertEquals(43, AioJudge.SYMBOLS.size)
        assertEquals(com.hazem.itqan.harakat.Harakat.SYMBOLS, AioJudge.SYMBOLS.drop(1))
    }
}
