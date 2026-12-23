package com.hazem.itqan

import com.hazem.itqan.mushaf.RiwayaKind
import com.hazem.itqan.mushaf.colourRuns
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colour file of the riwaya Mushafs (assets mushaf/riwayat_colours.tsv) only says which characters of a word take
 * which colour: every row must fit its word, and drawing a word in colour must draw every character of it, once, in
 * order, so the text on the page is the pack's text whatever the colours are.
 */
class RiwayatColoursTest {
    private val riwayat = setOf("shuba", "warsh", "qalun", "bazzi", "qunbul", "duri", "susi")
    private val rows = File("src/main/assets/mushaf/riwayat_colours.tsv").readLines(Charsets.UTF_8).filter { !it.startsWith("#") && it.isNotBlank() }

    private fun spans(field: String): IntArray = field.split(' ').flatMap { p ->
        val kind = RiwayaKind.of(p[0]) ?: error("unknown colour code in $p")
        val (s, e) = p.substring(1).split('-').map { it.toInt() }
        listOf(kind.ordinal, s, e)
    }.toIntArray()

    @Test fun everyRowIsWellFormedAndOncePerWord() {
        assertTrue("rows: ${rows.size}", rows.size > 50_000)
        val seen = HashSet<String>()
        for (r in rows) {
            val f = r.split('\t')
            assertEquals(r, 4, f.size)
            assertTrue(r, f[0] in riwayat)
            val k = f[1].split(':').map { it.toInt() }
            assertTrue(r, k.size == 3 && k.all { it > 0 } && k[0] <= 114)
            assertTrue("twice: $r", seen.add("${f[0]} ${f[1]}"))
            val n = f[2].toInt()
            assertTrue(r, n > 0)
            if (f[3] == "-") continue
            val s = spans(f[3])
            var prevEnd = 0
            for (i in s.indices step 3) {
                assertTrue("span out of the word: $r", s[i + 1] >= prevEnd && s[i + 1] < s[i + 2] && s[i + 2] <= n)
                prevEnd = s[i + 2]
            }
        }
    }

    @Test fun colouringDrawsEveryCharacterOnceAndChangesNoText() {
        for (r in rows) {
            val f = r.split('\t')
            if (f[3] == "-") continue
            val n = f[2].toInt()
            val s = spans(f[3])
            val word = String(CharArray(n) { (0x0621 + it % 40).toChar() })
            val runs = colourRuns(n, s)
            val drawn = StringBuilder()
            var at = 0
            for (i in runs.indices step 3) {
                assertEquals("runs follow each other: $r", at, runs[i])
                assertTrue(r, runs[i] < runs[i + 1])
                for (c in runs[i] until runs[i + 1]) {
                    val want = (s.indices step 3).firstOrNull { c >= s[it + 1] && c < s[it + 2] }?.let { s[it] } ?: -1
                    assertEquals("colour of character $c: $r", want, runs[i + 2])
                }
                drawn.append(word, runs[i], runs[i + 1])
                at = runs[i + 1]
            }
            assertEquals(r, n, at)
            assertEquals(r, word, drawn.toString())
        }
    }

    @Test fun aWordWithNoColourIsDrawnWhole() {
        assertTrue(colourRuns(7, IntArray(0)).contentEquals(intArrayOf(0, 7, -1)))
        assertTrue(colourRuns(5, intArrayOf(0, 1, 3)).contentEquals(intArrayOf(0, 1, -1, 1, 3, 0, 3, 5, -1)))
    }
}
