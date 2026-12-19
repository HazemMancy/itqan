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
        // Every word is Arabic text of the Complex's Hafs font; every ayah-end marker is its number in Arabic-Indic digits.
        lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words }.forEach { w ->
            if (w.marker) assertEquals(w.ayah.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString(""), w.glyph)
            else assertTrue(w.glyph, w.glyph.isNotEmpty() && w.glyph.all { it == ' ' || it.code in 0x0600..0x06FF || it.code in 0x08D3..0x08FF })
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

    @Test fun parsesTheRubSignBeforeItsWord() {
        val p = MushafLayout.parse("P1\n" + "E\n".repeat(14) + "T 2:26:w:۞~إِنَّ 2:26:m:٢٦\n")
        val words = (p[0].lines[14] as MushafLayout.Line.Text).words
        assertEquals("۞ إِنَّ", words[0].glyph)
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
        // The three words the Complex writes as one: لَّوۡمَا, مَالِيَ, وَمَالِيَ.
        assertTrue(byAyah.getValue(15 to 7)[0].let { it.covers(1) && it.covers(2) })
        assertTrue(byAyah.getValue(27 to 20)[3].let { it.covers(4) && it.covers(5) })
        assertTrue(byAyah.getValue(36 to 22)[0].let { it.covers(1) && it.covers(2) })
        // 37:130 writes إِلۡ يَاسِينَ as two words, as the reading text does.
        assertTrue(byAyah.getValue(37 to 130)[2].let { it.covers(3) && !it.covers(4) })
    }

    @Test fun shownTextIsTheLayoutsWordsAndMapsToTheReadingText() {
        val shown = com.hazem.itqan.data.Quran.parseShown(File("src/main/assets/quran/quran-kfgqpc.txt").readLines(Charsets.UTF_8).asSequence())
        val quran = com.hazem.itqan.data.Quran.parse(File("src/main/assets/quran/quran-uthmani.txt").readLines(Charsets.UTF_8).asSequence(), shown)
        val words = pages.flatMap { p -> p.lines.filterIsInstance<MushafLayout.Line.Text>().flatMap { it.words } }.filter { !it.marker }
        val byAyah = words.groupBy { it.surah to it.ayah }
        for ((ref, list) in byAyah) {
            val a = quran.ayah(ref.first, ref.second)
            assertEquals("$ref", list.map { it.glyph }, a.shown)
            list.forEachIndexed { k, w ->
                assertEquals("$ref", w.first..w.last, a.readingOf(k + 1))
                for (n in w.first..w.last) assertEquals("$ref", k + 1, a.shownOf(n))
            }
        }
        // The Complex's text carries the Mushaf's own marks: a pause sign in 2:2, the sajda sign in 7:206.
        assertTrue(quran.ayah(2, 2).text.contains('ۛ'))
        assertTrue(quran.ayah(7, 206).text.contains('۩'))
    }
}
