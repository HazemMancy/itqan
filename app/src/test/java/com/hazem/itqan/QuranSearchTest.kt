package com.hazem.itqan

import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.QuranSearch
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranSearchTest {
    private val quran: Quran by lazy {
        val f = listOf("src/main/assets/quran/quran-uthmani.txt", "app/src/main/assets/quran/quran-uthmani.txt").map(::File).first { it.exists() }
        val by = f.readLines().mapNotNull { l ->
            val p = l.split('|', limit = 3)
            if (p.size < 3) null else Ayah(p[0].toInt(), p[1].toInt(), p[2].split(' '))
        }.groupBy { it.surah }
        Quran((1..114).map { by.getValue(it) })
    }

    private fun refs(q: String) = QuranSearch.search(quran, q, limit = 10_000).hits.map { "${it.surah}:${it.ayah}" }

    @Test
    fun everydaySpellingFindsTheMushafSpelling() {
        assertEquals(89, QuranSearch.search(quran, "يا أيها الذين آمنوا").total)
        assertEquals(listOf("2:255", "3:2"), refs("الله لا إله إلا هو الحي القيوم"))
        assertEquals(listOf("2:2"), refs("ذلك الكتاب لا ريب فيه"))
        assertEquals(listOf("1:4"), refs("مالك يوم الدين"))
        assertEquals(listOf("112:1"), refs("قل هو الله أحد"))
        assertEquals(listOf("17:1"), refs("سبحان الذي أسرى بعبده"))
        assertTrue("2:43" in refs("الصلاة") && "2:43" in refs("الزكاة"))
        assertTrue("2:124" in refs("إبراهيم"))
        assertEquals(listOf("1:4"), refs("مَالِكِ يَوْمِ الدِّينِ"))
    }

    @Test
    fun hamzaKeptWhenTypedLeftOutOtherwise() {
        val shay = refs("شيء")
        assertTrue(shay.isNotEmpty() && shay.none { it == "2:36" }) // 2:36 has الشيطان, not شيء
        assertTrue("2:9" in refs("امنوا")) // ءَامَنُوا۟
        assertTrue("2:189" in refs("يسألونك")) // يَسْـَٔلُونَكَ
    }

    @Test
    fun highlightsTheWholeWordsFound() {
        val h = QuranSearch.search(quran, "يا أيها الذين آمنوا").hits.first()
        assertEquals("2:104", "${h.surah}:${h.ayah}")
        val r = h.ranges.first()
        assertEquals(h.text.split(' ').take(3).joinToString(" "), h.text.substring(r.first, r.last + 1))
        // Part of a word: the marks after the last letter found are kept, the next letter is not.
        val p = QuranSearch.search(quran, "الكتا").hits.first { it.surah == 2 && it.ayah == 2 }
        val word = p.text.split(' ')[1]
        val got = p.text.substring(p.ranges[0].first, p.ranges[0].last + 1)
        assertTrue(word.startsWith(got) && got.endsWith("ٰ") && !got.contains('ب'))
    }

    @Test
    fun aMatchStartsAWord() {
        assertTrue(refs("كتب").none { it == "2:2" }) // ٱلْكِتَٰبُ: كتب is not at its start
        assertEquals(0, QuranSearch.search(quran, "  ").total)
    }

    /** The Mushaf's pause marks show in the results, after their words, and don't break a search across them. */
    @Test
    fun resultsShowTheSaktaAndSajdaSigns() {
        val f = listOf("src/main/assets/quran/waqf.txt", "app/src/main/assets/quran/waqf.txt").map(::File).first { it.exists() }
        val marks = HashMap<Long, HashMap<Int, String>>()
        f.readLines().forEach { l ->
            val p = l.split('|')
            if (p.size == 4) marks.getOrPut(p[0].toLong() * 1000 + p[1].toInt()) { HashMap() }.merge(p[2].toInt(), p[3]) { a, b -> "$a $b" }
        }
        val sakta = QuranSearch.search(quran, "من مرقدنا", marks).hits.first { it.surah == 36 && it.ayah == 52 }
        // after its sixth word, مرقدنا: the sakta and a pause mark on the same word
        assertEquals(listOf("ۜ", "ۗ"), sakta.text.split(' ').subList(6, 8))
        val across = QuranSearch.search(quran, "وقيل من راق", marks).hits.first { it.surah == 75 && it.ayah == 27 }
        assertEquals("ۜ", across.text.split(' ')[2])  // after من
        assertTrue(QuranSearch.search(quran, "واسجد واقترب", marks).hits.first { it.surah == 96 && it.ayah == 19 }.text.endsWith("۩"))
    }
}
