package com.hazem.itqan

import com.hazem.itqan.hadith.ChainName
import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.IsnadData
import com.hazem.itqan.hadith.NarratorText
import com.hazem.itqan.hadith.Takhrij
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NarratorTest {
    /** The same strings as norm_name() in .github/scripts/rijal.py gives, which built the narrator index. */
    @Test
    fun normalizeMatchesTheIndex() {
        assertEquals("سفيان بن عيينه", NarratorText.normalize("سُفْيَانُ ابْنُ عُيَيْنَةَ"))
        assertEquals("ابن عباس الحبر", NarratorText.normalize("ابن عباس الحبر"))
        assertEquals("عبد الله بن الزبير بن عيسي القرشي الاسدي الحميدي", NarratorText.normalize("عبد الله بن الزبير بن عيسى القرشي الأسدي الحميدي"))
    }

    @Test
    fun matchTakesEachWordWithOrWithoutAl() {
        assertEquals("(حجاج OR الحجاج) (منهال* OR المنهال*)", NarratorText.match(listOf("حجاج", "بن", "منهال")))
        assertEquals("(شعبه* OR الشعبه*)", NarratorText.match(listOf("شعبه")))
        assertEquals(null, NarratorText.match(listOf("بن")))
    }

    @Test
    fun startsWithIgnoresAlAndTakesThePrefixOfTheLastWord() {
        assertTrue(NarratorText.startsWith("حجاج بن المنهال الأنماطي أبو محمد", listOf("حجاج", "بن", "منهال")))
        assertTrue(NarratorText.startsWith("سفيان بن عيينة بن أبي عمران", listOf("سفيان", "بن", "عيي")))
        assertFalse(NarratorText.startsWith("إبراهيم بن محمد بن طلحة التيمي", listOf("محمد", "بن", "ابراهيم")))
    }

    private val bukhari1 = "حَدَّثَنَا الْحُمَيْدِيُّ عَبْدُ اللَّهِ بْنُ الزُّبَيْرِ، قَالَ: حَدَّثَنَا سُفْيَانُ، قَالَ: حَدَّثَنَا يَحْيَى بْنُ سَعِيدٍ الأَنْصَارِيُّ، " +
        "قَالَ: أَخْبَرَنِي مُحَمَّدُ بْنُ إِبْرَاهِيمَ التَّيْمِيُّ، أَنَّهُ سَمِعَ عَلْقَمَةَ بْنَ وَقَّاصٍ اللَّيْثِيَّ، يَقُولُ: سَمِعْتُ عُمَرَ بْنَ الْخَطَّابِ " +
        "رَضِيَ اللَّهُ عَنْهُ عَلَى الْمِنْبَرِ، قَالَ: سَمِعْتُ رَسُولَ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ يَقُولُ"

    private fun name(pos: Int, at: Int, len: Int, lead: Boolean = false) = ChainName(pos, at, len, lead, pos, "", null)

    /** The words of Bukhari 1's chain as the narrator-links pack stores them (isnad-v4: at, len of each settled name). */
    @Test
    fun placesTheSettledNamesInTheText() {
        val links = listOf(name(0, 1, 5), name(1, 8, 1), name(2, 11, 4), name(3, 17, 4), name(4, 23, 4), name(5, 29, 3))
        val spans = IsnadData.spans(bukhari1, links)
        assertEquals(6, spans.size)
        val words = spans.map { (r, _) -> HadithText.normalize(bukhari1.substring(r.first, r.last + 1)) }
        assertEquals(
            listOf("الحميدي عبد الله بن الزبير", "سفيان", "يحيي بن سعيد الانصاري", "محمد بن ابراهيم التيمي", "علقمه بن وقاص الليثي", "عمر بن الخطاب"),
            words,
        )
    }

    @Test
    fun leavesOutTheAndOfALeadingWord() {
        val text = "قَالَ أَخْبَرَنَا يُونُسُ، وَمَعْمَرٌ، عَنِ الزُّهْرِيِّ"
        val (r, _) = IsnadData.spans(text, listOf(name(0, 3, 1, lead = true))).single()
        assertEquals("مَعْمَرٌ", text.substring(r.first, r.last + 1))
    }

    @Test
    fun skipsANameOutsideTheText() {
        assertTrue(IsnadData.spans("حدثنا مالك", listOf(name(0, 5, 2))).isEmpty())
    }

    private fun at(pos: Int, kamal: Int) = ChainName(pos, 0, 1, false, kamal, "", null)

    @Test
    fun chainsMeetAtTheFirstSettledNarratorBothShare() {
        // mine: sheikh 10, then 20 (al-Zuhri), 30, companion 40; theirs: another sheikh 11, then 20, 31, 40.
        val mine = listOf(at(0, 10), at(1, 20), at(2, 30), at(3, 40))
        val theirs = listOf(at(0, 11), at(1, 20), at(2, 31), at(3, 40))
        assertEquals(20, Takhrij.meet(mine, theirs)?.kamal)
        assertEquals(40, Takhrij.meet(mine, listOf(at(0, 12), at(3, 40)))?.kamal)
        assertEquals(null, Takhrij.meet(mine, listOf(at(0, 99))))
        assertEquals(null, Takhrij.meet(emptyList(), theirs))
    }
}
