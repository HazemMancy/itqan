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
 * Two additions to itqan-aio's judge (not in judge.py), on Husary's own recitation from Itqan's audio mirror
 * (src/test/resources/aio-stops, made with the package's models):
 * - a taa marbuta that ends the ayah may be read as haa (96:15 and 56:1, read right, were marked wrong in 1.15.0);
 * - after a pause for breath of 0.2 s or more the ending may be dropped, as at a stop sign: two ayahs heard as one
 *   stretch pass where Husary paused between them, and a dropped ending with no pause (the same audio with the quiet
 *   cut out) is still wrong.
 */
class AioStopsTest {
    private val dir = File(javaClass.classLoader!!.getResource("aio-stops/cases.json")!!.toURI()).parentFile
    private val cases = JSONArray(File(dir, "cases.json").readText(Charsets.UTF_8))

    private fun lp(name: String, frames: Int): Array<FloatArray> {
        val b = ByteBuffer.wrap(File(dir, "$name.f32").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("$name size", frames * 43 * 4, b.capacity())
        return Array(frames) { FloatArray(43) { b.float } }
    }

    private fun audio(name: String): FloatArray {
        val b = ByteBuffer.wrap(File(dir, "$name.audio.s16").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(b.capacity() / 2) { b.short / 32767f }
    }

    private fun ints(a: JSONArray) = (0 until a.length()).map { a.getInt(it) }

    @Test fun taaMarbutaAndPausesForBreath() {
        val problems = ArrayList<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val w = c.getJSONArray("words").let { a -> (0 until a.length()).map { a.getString(it) } }
            val full = lp("$name.full", c.getInt("frames_full"))
            val live = lp("$name.live", c.getInt("frames_live"))
            val pauses = AioJudge.pausesAfter(full, audio(name), w, leadFrames = 20)
            val wrong = AioJudge.verdict(full, live, w, pauses = pauses).withIndex().filter { it.value.second == AioJudge.Verdict.WRONG }.map { it.index }
            println("$name: pauses after ${pauses.sorted()}, wrong $wrong (1.15.0: ${ints(c.getJSONArray("wrong_1150"))})")
            if (pauses.sorted() != ints(c.getJSONArray("pauses"))) problems += "$name: pauses ${pauses.sorted()}, want ${ints(c.getJSONArray("pauses"))}"
            if (wrong != ints(c.getJSONArray("wrong_now"))) problems += "$name: wrong $wrong, want ${ints(c.getJSONArray("wrong_now"))}"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun lastTaaMayBeHaaButNotInMidAyah() {
        // بِٱلنَّاصِيَةِ ending the list: its taa is not judged as a letter; the same word before another is.
        val last = AioJudge.slots(listOf("بِٱلنَّاصِيَةِ"))
        assertTrue(last.none { it.kind == 'c' && it.opts.size == 1 && AioJudge.SYMBOLS[it.opts[0].first] == '\u062a' })
        val mid = AioJudge.slots(listOf("بِٱلنَّاصِيَةِ", "نَاصِيَةٖ"))
        assertTrue(mid.any { it.word == 0 && it.kind == 'c' && AioJudge.SYMBOLS[it.opts[0].first] == '\u062a' })
        // After a pause, the same word's taa may be haa and its ending dropped.
        val paused = AioJudge.slots(listOf("بِٱلنَّاصِيَةِ", "نَاصِيَةٖ"), pauses = setOf(0))
        assertTrue(paused.none { it.word == 0 && it.kind == 'c' && AioJudge.SYMBOLS[it.opts[0].first] == '\u062a' })
    }
}
