package com.hazem.itqan

import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.QuranSearch
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranSearchTest {
    /** The app's Quran: the reading text, shown as the King Fahd Complex's text, which the search looks in. */
    private val quran: Quran by lazy {
        fun file(name: String) = listOf("src/main/assets/quran/$name", "app/src/main/assets/quran/$name").map(::File).first { it.exists() }
        Quran.parse(file("quran-uthmani.txt").readLines().asSequence(), Quran.parseShown(file("quran-kfgqpc.txt").readLines().asSequence()))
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

    /** The Mushaf's own marks show in the results, on their words as it prints them, and don't break a search across them. */
    @Test
    fun resultsShowTheSaktaAndSajdaSigns() {
        val sakta = QuranSearch.search(quran, "من مرقدنا").hits.first { it.surah == 36 && it.ayah == 52 }
        // its sixth word, مَّرۡقَدِنَاۜۗ: the sakta and a pause mark on the word
        assertTrue(sakta.text.split(' ')[5].endsWith("ۜۗ"))
        val across = QuranSearch.search(quran, "وقيل من راق").hits.first { it.surah == 75 && it.ayah == 27 }
        assertEquals("مَنۡۜ", across.text.split(' ')[1])
        assertTrue(QuranSearch.search(quran, "واسجد واقترب").hits.first { it.surah == 96 && it.ayah == 19 }.text.endsWith("۩"))
    }
}
