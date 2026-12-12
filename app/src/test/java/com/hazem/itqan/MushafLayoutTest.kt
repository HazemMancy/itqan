package com.hazem.itqan

import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.mushaf.MushafLayout
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class MushafLayoutTest {
    companion object {
        lateinit var pages: List<MushafLayout.Page>

        @JvmStatic
        @BeforeClass
        fun load() {
            pages = MushafLayout.parse(File("src/main/assets/mushaf/layout.txt").readText(Charsets.UTF_8))
        }
    }

    @Test fun everyPageHasFifteenLines() {
        assertEquals(MushafLayout.PAGE_COUNT, pages.size)
        pages.forEachIndexed { i, p ->
            assertEquals(i + 1, p.number)
            assertEquals(MushafLayout.LINES, p.lines.size)
        }
    }

    @Test fun everyAyahHasOneEndMarkerInOrder() {
        val markers = pages.flatMap { p -> p.lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { l -> l.words.filter { it.marker } } }
        assertEquals(6236, markers.size)
        var prev = 0 to 0
        for (m in markers) {
            val cur = m.surah to m.ayah
            assertTrue("$cur after $prev", if (cur.first == prev.first) cur.second == prev.second + 1 else cur.first == prev.first + 1 && cur.second == 1)
            prev = cur
        }
        assertEquals(114 to 6, prev)
    }

    @Test fun titlesAndBasmalas() {
        val lines = pages.flatMap { it.lines }
        assertEquals((1..114).toList(), lines.filterIsInstance<MushafLayout.Line.SurahTitle>().map { it.surah })
        assertEquals(112, lines.count { it == MushafLayout.Line.Basmala })
        // Every word has a glyph from the page fonts' private range.
        lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words }.forEach { w ->
            assertTrue(w.glyph.isNotEmpty() && w.glyph.all { it == ' ' || it.code in 0xF000..0xFDFF })
        }
    }

    @Test fun pageStartsMatchTheLayout() {
        val seen = HashSet<Pair<Int, Int>>()
        pages.forEach { p ->
            val first = p.lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words }.map { it.surah to it.ayah }.first { it !in seen }
            assertEquals("page ${p.number}", Mushaf.PAGE_STARTS[p.number - 1], first)
            p.lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words }.forEach { seen += it.surah to it.ayah }
        }
    }

    @Test fun surahNameGlyphs() {
        assertEquals('\u005D', MushafLayout.surahNameGlyph(1))
        assertEquals('\u007F', MushafLayout.surahNameGlyph(35))
        assertEquals('\u00A1', MushafLayout.surahNameGlyph(36))
        assertEquals('\u00AC', MushafLayout.surahNameGlyph(47))
        assertEquals('\u00AE', MushafLayout.surahNameGlyph(48))
        assertEquals('\u00B6', MushafLayout.surahNameGlyph(56))
        assertEquals('\u00B8', MushafLayout.surahNameGlyph(57))
        assertEquals('\u00F1', MushafLayout.surahNameGlyph(114))
        assertEquals(114, (1..114).map { MushafLayout.surahNameGlyph(it) }.toSet().size)
    }

    @Test fun parsesSplitGlyphs() {
        val p = MushafLayout.parse("P1\n" + "E\n".repeat(14) + "T 7:47:w:\uFC81~\uFC82 7:47:m:\uFC83\n")
        val words = (p[0].lines[14] as MushafLayout.Line.Text).words
        assertEquals("\uFC81 \uFC82", words[0].glyph)
        assertTrue(words[1].marker)
    }

    @Test fun mushafWordsCoverTheTextWords() {
        val text = File("src/main/assets/quran/quran-uthmani.txt").readLines(Charsets.UTF_8).filter { it.isNotBlank() }.associate { line ->
            val parts = line.split('|', limit = 3)
            (parts[0].toInt() to parts[1].toInt()) to parts[2].split(' ').filter { it.isNotEmpty() }.size
        }
        val words = pages.flatMap { p -> p.lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words } }.filter { !it.marker }
        val byAyah = words.groupBy { it.surah to it.ayah }
        assertEquals(6236, byAyah.size)
        for ((ref, list) in byAyah) {
            var next = 1
            for (w in list) {
                assertEquals("$ref", next, w.first)
                assertTrue("$ref", w.last >= w.first)
                next = w.last + 1
            }
            assertEquals("$ref", text.getValue(ref), next - 1)
        }
        val merged = byAyah.getValue(37 to 130)[2]
        assertTrue(merged.covers(3) && merged.covers(4))
    }

    @Test fun fontListCoversEveryPage() {
        val rows = File("src/main/assets/mushaf/fonts.txt").readLines().filter { it.isNotBlank() }.map { it.split(' ') }
        assertEquals((1..MushafLayout.PAGE_COUNT).toList(), rows.map { it[0].toInt() })
        rows.forEach { r ->
            assertTrue(r[1].toLong() in 20_000L..3_000_000L)
            assertTrue(r[2].matches(Regex("[0-9a-f]{64}")))
        }
    }
}
