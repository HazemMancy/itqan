package com.hazem.itqan

import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.Daily
import com.hazem.itqan.data.Quran
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ayah, hadith and du'a of the day only ever show texts that the app ships and checked. */
class DailyTest {
    private val quran: Quran by lazy { File("src/main/assets/${Quran.ASSET}").bufferedReader().useLines { Quran.parse(it) } }

    @Test fun quranDuasAreDuasFromTheirFirstWord() {
        val ayahs = Daily.DUAS.filterIsInstance<Daily.Dua.Quran>()
        assertEquals(14, ayahs.size)
        for (d in ayahs) {
            val first = Daily.plain(quran.ayah(d.surah, d.ayah).words.first { it != "۞" })
            assertTrue("${d.surah}:${d.ayah} starts with $first", first == "رب" || first == "ربنا")
        }
    }

    @Test fun sunnahDuasAreTheBooksTextAndCiteBukhariOrMuslim() {
        val chapters = Adhkar.parse(File("src/main/assets/adhkar/adhkar.json").readText()).flatMap { it.chapters }.associateBy { it.id }
        val hisn = Daily.DUAS.filterIsInstance<Daily.Dua.Hisn>()
        assertEquals(10, hisn.size)
        assertEquals("each du'a once", hisn.size, hisn.map { it.chapter to it.item }.toSet().size)
        for (d in hisn) {
            val item = chapters[d.chapter]?.items?.getOrNull(d.item)
            assertTrue("${d.chapter}#${d.item} is missing", item != null)
            assertTrue("${d.chapter}#${d.item} is another text", Daily.plain(item!!.text).trimStart('«', ' ').startsWith(d.starts))
            assertTrue("${d.chapter}#${d.item} cites ${item.ref}", item.ref.contains("البخاري") || item.ref.contains("مسلم"))
        }
    }

    @Test fun hadithOfTheDayIsNeverAnUnsettledText() {
        fun ids(path: String) = File(path).readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t').toInt() }
        val daily = ids("src/main/assets/hadith/daily.tsv")
        val unsettled = ids("src/main/assets/hadith/unsettled.tsv").toSet()
        assertTrue(daily.size > 1000)
        assertEquals(daily.size, daily.toSet().size)
        assertTrue(daily.none { it in unsettled })
        // Only Sahih al-Bukhari (book 1) and Sahih Muslim (book 2).
        val books = File("src/main/assets/hadith/daily.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t')[1] }.toSet()
        assertEquals(setOf("1", "2"), books)
    }

    @Test fun picksStayInRangeAndChangeFromDayToDay() {
        val days = 20_000L..20_030L
        val picks = days.map { Daily.pick(it, Daily.DUAS.size, 3) }
        assertTrue(picks.all { it in Daily.DUAS.indices })
        assertTrue(picks.zipWithNext().count { (a, b) -> a == b } < 3)
        val ayah = Daily.ayah(quran, 20_000L)
        assertTrue(ayah.words.size >= Daily.MIN_AYAH_WORDS)
    }
}
