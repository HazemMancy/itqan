package com.hazem.itqan.harakat

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The port against the Python reference. Set the system property or environment variable AIO4_DIR to the folder that holds
 * aio4-ref.tsv, judge3-nets.json and vectors/; the last test also needs aio-run4-stream-int8.onnx there and a desktop ONNX Runtime.
 */
class Aio4Test {
    private val dir = File(System.getProperty("AIO4_DIR") ?: System.getenv("AIO4_DIR") ?: "src/test/resources/aio4")
    /** The app's own copies of the reference and the nets (src/main/assets/aio4), unless AIO4_DIR holds others. */
    private val assets = File(dir, "aio4-ref.tsv").takeIf { it.isFile }?.parentFile ?: File("src/main/assets/aio4")
    private val ref by lazy { Aio4.Reference(File(assets, "aio4-ref.tsv").inputStream()) }
    private val nets by lazy { Aio4.Nets(File(assets, "judge3-nets.json").readText()) }
    private val limits by lazy { Aio4.Limits(File(assets, "aio4-places.txt").inputStream()) }
    private val cases by lazy { JSONArray(File(dir, "vectors/vectors.json").readText()).let { a -> List(a.length()) { a.getJSONObject(it) } } }

    private fun session(o: org.json.JSONObject): Aio4.Session {
        val a = o.getJSONArray("ayahs")
        return Aio4.Session(ref, nets, List(a.length()) { a.getJSONArray(it).let { p -> p.getInt(0) to p.getInt(1) } }, o.getInt("start"),
            tajweed = o.optBoolean("tajweed"), leftOut = o.optBoolean("left_out"), limits = limits)
    }
    private fun rows(name: String): List<FloatArray> {
        val b = ByteBuffer.wrap(File(dir, "vectors/$name.f32").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return List(b.capacity() / Aio4.NSYM) { FloatArray(Aio4.NSYM).also { r -> b.get(r) } }
    }
    private fun sound(name: String): FloatArray {
        val b = ByteBuffer.wrap(File(dir, "vectors/$name.s16").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(b.capacity()) { b.get(it) / 32768f }
    }
    private fun same(name: String, want: JSONArray, got: List<Aio4.Alert>, tol: Double) {
        assertEquals(name, List(want.length()) { want.getJSONObject(it).let { w -> listOf(w.getInt("index"), w.getInt("ayah"), w.getInt("word"), w.getString("kind"), w.getBoolean("late"), w.getString("expected"), w.getInt("end_ms")) } },
            got.map { listOf(it.index, it.ayah, it.word, it.kind.toString(), it.late, it.expected.toString(), it.endMs) })
        for (i in got.indices) {
            assertEquals(name, want.getJSONObject(i).getDouble("score"), got[i].score, tol)
            assertEquals(name, want.getJSONObject(i).let { it.optInt("up_to", it.getInt("index")) }, got[i].upTo)
        }
    }

    @Test fun judgeAndFollowerMatchPython() {
        for (o in cases) {
            val name = o.getString("name")
            val s = session(o)
            val r = rows(name)
            val got = s.feed(r.take(2)).toMutableList()
            for (c in r.drop(2).chunked(6)) got += s.feed(c)
            same(name, o.getJSONArray("alerts"), got, 1e-3)
            val said = o.getJSONArray("said")
            assertEquals(name, List(said.length()) { said.getJSONArray(it).let { z -> listOf(z.getInt(0), z.getInt(1), z.getInt(2)) } }, s.said.map { listOf(it.word, it.first, it.last) })
        }
    }

    @Test fun ayahsReadRightGiveNoAlert() {
        for (o in cases.filter { it.getString("kind") == "right" }) assertEquals(o.getString("name"), 0, o.getJSONArray("alerts").length())
    }

    /** The same with everything on: no tajweed mistake and no word left out (الأعلى read on into الذي was lost by the path). */
    @Test fun ayahsReadRightGiveNoAlertWithEverythingOn() {
        for (o in cases.filter { it.getString("kind") == "right" }) {
            val a = o.getJSONArray("ayahs")
            val s = Aio4.Session(ref, nets, List(a.length()) { a.getJSONArray(it).let { p -> p.getInt(0) to p.getInt(1) } }, o.getInt("start"), tajweed = true, leftOut = true, limits = limits)
            assertEquals(o.getString("name"), emptyList<Char>(), rows(o.getString("name")).chunked(6).flatMap { s.feed(it) }.map { it.kind })
        }
    }

    @Test fun tajweedAndWordsLeftOut() {
        fun kinds(prefix: String) = cases.filter { it.getString("name").startsWith(prefix) }.associate { o -> o.getString("name") to o.getJSONArray("alerts").let { a -> List(a.length()) { a.getJSONObject(it).getString("kind") } } }
        val t = kinds("tajweed-")
        assertTrue(t.size >= 16)
        for ((n, k) in t) if (n.endsWith("-right")) assertTrue("$n $k", k.isEmpty())
        assertTrue(t.count { (n, k) -> n.endsWith("-wrong") && k.any { it[0] in Aio4.TAJWEED_KINDS } } >= 7)
        // the lengths, and the meem merged in a meem
        for ((clip, kind) in listOf("tabeei" to "N", "wajib" to "T", "lazem" to "L")) assertTrue(clip, t.any { (n, k) -> clip in n && n.endsWith("-wrong") && kind in k })
        assertTrue(t.any { (n, k) -> "idgham-shafawi" in n && n.endsWith("-wrong") && "M" in k })
        val l = kinds("left-")
        assertTrue(l.size >= 5 && l.values.all { k -> k.count { it == "S" } == 1 })
        assertEquals(listOf("S", "s"), l["left-husary-and-back"])
    }

    /** Asking for tajweed and words left out changes nothing in what is told of the words themselves; not asking tells neither. */
    @Test fun wordAlertsAreTheSameWithAndWithoutTheRest() {
        for (o in cases) {
            val a = o.getJSONArray("ayahs").let { a -> List(a.length()) { a.getJSONArray(it).let { p -> p.getInt(0) to p.getInt(1) } } }
            val r = rows(o.getString("name"))
            fun of(on: Boolean) = run(Aio4.Session(ref, nets, a, o.getInt("start"), tajweed = on, leftOut = on, limits = limits), r)
            fun key(x: Aio4.Alert) = listOf(x.index, x.kind, x.late, x.endMs, x.score)
            val plain = of(false)
            assertTrue(plain.none { it.tajweed || it.kind in "Ss" })
            assertEquals(o.getString("name"), plain.map(::key), of(true).filter { !it.tajweed && it.kind !in "Ss" }.map(::key))
        }
    }

    private fun run(s: Aio4.Session, r: List<FloatArray>) = r.chunked(6).flatMap { s.feed(it) }

    @Test fun sameAyahTwiceAndManyTimes() {
        val r = rows("right-husary-2_13")
        val twice = Aio4.Session(ref, nets, listOf(2 to 13, 2 to 13), limits = limits)
        assertEquals(0, run(twice, r + r).size)
        val again = Aio4.Session(ref, nets, (13..20).map { 2 to it }, limits = limits)
        assertEquals(0, run(again, List(6) { r }.flatten()).size)
    }

    @Test fun anotherTextGivesFewAlerts() {
        var n = 0
        var rows = 0
        for (o in cases.filter { it.getString("kind") == "right" }) {
            val r = rows(o.getString("name"))
            n += run(Aio4.Session(ref, nets, listOf(12 to 4, 12 to 5), limits = limits), r).size
            rows += r.size
        }
        println("another ayah: $n alerts in ${rows * .04 / 60} minutes")
        assertTrue(n / (rows * .04 / 60) < 5)
    }

    @Test fun istiadhaIsFollowedAndNotJudged() {
        val clips = cases.filter { it.getString("name").startsWith("istiadha-") }
        assertTrue(clips.size >= 5)
        for (o in clips) {
            val name = o.getString("name")
            val s = session(o)
            val at = ArrayList<Int?>()
            var alerts = 0
            for (c in rows(name).chunked(6)) { alerts += s.feed(c).size; at += s.position }
            assertEquals(name, 0, alerts)
            assertEquals("$name: no word of the ayah while the isti'adha is said", null, at[8])
            assertTrue("$name: then its words", at.last()!! >= 0)
        }
        // Without it, and from a word inside the ayah, the words' numbers are as they were.
        val r = rows("right-husary-2_13")
        val whole = Aio4.Session(ref, nets, listOf(2 to 13), limits = limits)
        assertEquals(0, run(whole, r).size)
        assertEquals(whole.words - 1, whole.position)
        val word5 = whole.said.first { it.word == whole.said.last().word - 4 }
        val inside = Aio4.Session(ref, nets, listOf(2 to 13), whole.words - 5, limits = limits)
        assertEquals(0, run(inside, r.drop(word5.first)).size)
        assertEquals(whole.words - 1, inside.position)
    }

    /** The table of places covers every ayah, one entry a word, and takes 3 or more off (which hides most mistakes) in few of them only. */
    @Test fun everyPlaceHasItsLimit() {
        val lines = File(assets, "aio4-places.txt").readLines().filter { it.isNotBlank() }
        assertEquals(6236, lines.size)
        for (l in lines) {
            val (s, a) = l.split(" ").take(2).map { it.toInt() }
            assertEquals("$s:$a", ref[s, a].words.size, l.split(" ").size - 2)
        }
        var words = 0
        var loose = 0
        for (l in lines) for (e in l.split(" ").drop(2)) {
            words++
            if (e != "-" && "cvogdmle".any { Aio4.Limits.of(e, it) + (if (it in "dl") 1 else 0) >= 3 }) loose++
        }
        println("places with 3 or more taken off: $loose of $words words")
        assertTrue(loose < words / 50)
        for (k in "cvogdmle") { assertTrue(Aio4.Limits.of(".", k) in -1.5..-.5); assertTrue(Aio4.Limits.of(null, k) >= .5) }
        for (k in "HIWTLNM") assertEquals(0.0, Aio4.Limits.of(".", k), 0.0)
    }

    @Test fun theIstiadhaIsKnownToHaveBeenSaid() {
        for (o in cases.filter { it.getString("name").startsWith("right-") }) {
            val s = session(o)
            run(s, rows(o.getString("name")))
            assertEquals(o.getString("name"), false, s.prelude)
        }
        for (o in cases.filter { it.getString("name").startsWith("istiadha-") }) {
            val s = session(o)
            run(s, rows(o.getString("name")))
            assertEquals(o.getString("name"), true, s.prelude)
        }
    }

    @Test fun longSilenceIsLetGo() {
        val quiet = FloatArray(Aio4.NSYM) { if (it == 0) -.001f else -11f }
        val r = rows("right-husary-2_13")
        val s = Aio4.Session(ref, nets, listOf(2 to 13, 2 to 14), limits = limits)
        assertEquals(0, run(s, List(15_000) { quiet } + r).size)
        val o = cases.first { it.getString("name") == "people-35" }
        val a = run(session(o), List(3000) { quiet } + rows("people-35"))
        assertEquals(1, a.size)
        assertEquals(o.getJSONArray("alerts").getJSONObject(0).getInt("end_ms") + 120_000, a[0].endMs)
    }

    @Test fun oddCallsDoNotCrash() {
        val rnd = java.util.Random(1)
        for ((a, st) in listOf(listOf(2 to 1) to 0, listOf(42 to 1, 42 to 2) to 1, listOf(114 to 6) to 99, listOf(108 to 1, 108 to 2, 108 to 3) to -5)) {
            val s = Aio4.Session(ref, nets, a, st, tajweed = true, leftOut = true, limits = limits)
            repeat(300) { k ->
                s.feed(List(6) { FloatArray(Aio4.NSYM) { ((rnd.nextGaussian() - 3) * 2).toFloat() } })
                if (k % 50 == 7) s.moveTo(rnd.nextInt(400) - 100, rnd.nextInt(200_000) - 1000)
            }
            s.feed(listOf(FloatArray(Aio4.NSYM) { Float.NaN }))
            s.feed(emptyList())
        }
    }

    @Test fun soundToAlerts() {
        val model = File(dir, "aio-run4-stream-int8.onnx")
        if (!model.exists()) return
        Aio4Ear(model.path).use { ear ->
            var worst = 0.0
            var all = 0.0
            var count = 0
            for (o in cases) {
                val name = o.getString("name")
                val heard = ArrayList<FloatArray>()
                val tap = object : Aio4.Ear { override fun step(mel: FloatArray) = ear.step(mel).also { heard += it }; override fun reset() = ear.reset() }
                val l = Aio4.Listener(tap, session(o))
                val x = sound(name)
                val got = ArrayList<Aio4.Alert>()
                var i = 0
                while (i < x.size) { val n = minOf(x.size - i, 800 + (i / 800 * 317) % 1400); got += l.push(x.copyOfRange(i, i + n)); i += n }
                got += l.finish()
                val want = rows(name)
                assertTrue(name, heard.size - 10 >= want.size)
                for (t in want.indices) for (k in 0 until Aio4.NSYM) { val d = abs(exp(want[t][k].toDouble()) - exp(heard[t + 10][k].toDouble())); worst = maxOf(worst, d); all += d; count++ }
                // 8-bit arithmetic differs a little between processors: only alerts well over their limit must be the same.
                val w = o.getJSONArray("alerts").let { a -> List(a.length()) { a.getJSONObject(it) } }
                fun clear(score: Double, late: Boolean) = score > (if (late) .5 else 1.5)
                val left = got.count { it.kind == 'S' }
                assertEquals(name, w.count { it.getString("kind") == "S" }, left)
                if (name.startsWith("left-")) continue          // where the sound was cut, the word beside the cut may go either way
                for (a in w) if (clear(a.getDouble("score"), a.getBoolean("late"))) assertTrue("$name ${a}", got.any { it.index == a.getInt("index") })
                for (a in got) if (clear(a.score, a.late)) assertTrue("$name ${a.index} ${a.kind} ${a.score}", w.any { it.getInt("index") == a.index })
            }
            println("largest difference in a probability: $worst, mean ${all / count}")
            assertTrue("$worst", worst < .3 && all / count < 5e-4)
        }
    }

    @Test fun speed() {
        val r = cases.flatMap { rows(it.getString("name")) }
        val o = cases.first()
        val t0 = System.nanoTime()
        for (c in cases) { val s = session(c); for (b in rows(c.getString("name")).chunked(6)) s.feed(b) }
        println("judging and following: %.2f ms for each 0.24 s".format((System.nanoTime() - t0) / 1e6 / (r.size / 6)))
        assertTrue(o.length() > 0)
    }
}
