package com.hazem.itqan

import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithBook
import com.hazem.itqan.hadith.HadithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HadithTest {
    /** The same strings as normalize() in .github/scripts/hadith.py gives, which built the search index. */
    @Test
    fun normalizeMatchesTheIndex() {
        assertEquals(
            "حدثنا الحميدي عبد الله بن الزبير قال انما الاعمال بالنيات",
            HadithText.normalize("حَدَّثَنَا الْحُمَيْدِيُّ عَبْدُ اللَّهِ بْنُ الزُّبَيْرِ ، قَالَ : إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"),
        )
        assertEquals("مساله في رءوس الجنه 123 امن", HadithText.normalize("مسألةٌ، فِى رُءُوسِ «الْجَنَّةِ» 123 آمَنَ"))
        assertEquals("سيل رسول الله صلي الله عليه وسلم", HadithText.normalize("سُئِلَ رَسُولُ اللَّهِ ـ صلى الله عليه وسلم ـ"))
    }

    private val text = "حَدَّثَنَا الْحُمَيْدِيُّ، قَالَ سَمِعْتُ رَسُولَ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ يَقُولُ \" إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ \""

    @Test
    fun tashkeelSearch() {
        assertTrue(HadithText.hasTashkeel("الأَعْمَالُ"))
        assertFalse(HadithText.hasTashkeel("الاعمال"))
        // Typed tashkeel must be on the text; letters typed bare match any.
        assertTrue(HadithText.matchesWithTashkeel(text, "الأَعْمَالُ"))
        assertTrue(HadithText.matchesWithTashkeel(text, "الأعمالُ بالنيات"))
        assertFalse(HadithText.matchesWithTashkeel(text, "الأَعْمَالَ"))
        assertFalse(HadithText.matchesWithTashkeel(text, "سَمَعْتُ"))
        // A word must start where a word starts.
        assertFalse(HadithText.matchesWithTashkeel(text, "عمال"))
    }

    @Test
    fun highlightsCoverTheWordWithItsTashkeel() {
        val r = HadithText.highlights(text, "الاعمال")
        assertEquals(1, r.size)
        assertEquals("الأَعْمَالُ", text.substring(r[0].first, r[0].last + 1))
        val prefix = HadithText.highlights(text, "بالني")
        assertEquals("بِالنِّيَّ", text.substring(prefix[0].first, prefix[0].last + 1))
    }

    @Test
    fun citedNumberAndShareText() {
        val muslim = HadithBook(2, "muslim", "صحيح مسلم", "Sahih Muslim", 1)
        val h = Hadith(9000, 2, 33, "4927", "1907.01", "إِنَّمَا الأَعْمَالُ بِالنِّيَّةِ", emptyList())
        assertEquals("1907", HadithText.citedNumber(h, "muslim"))
        assertEquals("إِنَّمَا الأَعْمَالُ بِالنِّيَّةِ\n[صحيح مسلم، كتاب الإمارة، رقم ١٩٠٧]", HadithText.shareText(h, muslim, "كتاب الإمارة"))
        val b = Hadith(1, 1, 67, "5051.2", "5051.2", "نص", emptyList())
        assertEquals("5051", HadithText.citedNumber(b, "bukhari"))
    }
}
