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
}
