package com.hazem.itqan

import com.hazem.itqan.hadith.NarratorText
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

    @Test
    fun followsTakesTheWordsInOrderWithOthersBetween() {
        assertTrue(NarratorText.follows("يحيى بن سعيد بن قيس الأنصاري المدني", listOf("يحيي", "بن", "سعيد", "الانصاري")))
        assertTrue(NarratorText.follows("سفيان بن عيينة", listOf("سفي")))
        assertFalse(NarratorText.follows("يحيى بن سعيد العطار الشامي", listOf("يحيي", "بن", "سعيد", "الانصاري")))
        assertFalse(NarratorText.follows("عبد الله بن الزبير بن عيسى الحميدي", listOf("الحميدي", "عبد", "الله")))
        assertFalse(NarratorText.follows("محمد بن إبراهيم التيمي", listOf("التيمي", "محمد")))
    }

    @Test
    fun readsTheNamesOfAChain() {
        val text = "حَدَّثَنَا الْحُمَيْدِيُّ عَبْدُ اللَّهِ بْنُ الزُّبَيْرِ، قَالَ: حَدَّثَنَا سُفْيَانُ، قَالَ: حَدَّثَنَا يَحْيَى بْنُ سَعِيدٍ الأَنْصَارِيُّ، " +
            "قَالَ: أَخْبَرَنِي مُحَمَّدُ بْنُ إِبْرَاهِيمَ التَّيْمِيُّ، أَنَّهُ سَمِعَ عَلْقَمَةَ بْنَ وَقَّاصٍ اللَّيْثِيَّ، يَقُولُ: سَمِعْتُ عُمَرَ بْنَ الْخَطَّابِ " +
            "رَضِيَ اللَّهُ عَنْهُ عَلَى الْمِنْبَرِ، قَالَ: سَمِعْتُ رَسُولَ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ يَقُولُ"
        assertEquals(
            listOf(
                "الحميدي عبد الله بن الزبير", "سفيان", "يحيي بن سعيد الانصاري", "محمد بن ابراهيم التيمي",
                "علقمه بن وقاص الليثي", "عمر بن الخطاب",
            ),
            NarratorText.isnad(text).map { it.joinToString(" ") },
        )
    }

    @Test
    fun booksBySymbol() {
        assertTrue(NarratorText.narratesIn(listOf("ع"), "خ"))
        assertTrue(NarratorText.narratesIn(listOf("4"), "ت"))
        assertFalse(NarratorText.narratesIn(listOf("4"), "خ"))
        assertTrue(NarratorText.narratesIn(listOf("خ", "م"), "م"))
    }
}
