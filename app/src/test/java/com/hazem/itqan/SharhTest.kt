package com.hazem.itqan

import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.NarratorProfile
import com.hazem.itqan.hadith.NarratorSpans
import com.hazem.itqan.hadith.NarratorText
import com.hazem.itqan.hadith.SharhData
import com.hazem.itqan.hadith.SimilarHadith
import com.hazem.itqan.hadith.Takhrij
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharhTest {
    private val bukhari8 = "حَدَّثَنَا عُبَيْدُ اللَّهِ بْنُ مُوسَى، قَالَ أَخْبَرَنَا حَنْظَلَةُ بْنُ أَبِي سُفْيَانَ، عَنْ عِكْرِمَةَ بْنِ خَالِدٍ، " +
        "عَنِ ابْنِ عُمَرَ ـ رضى الله عنهما ـ قَالَ قَالَ رَسُولُ اللَّهِ صلى الله عليه وسلم \" بُنِيَ الإِسْلاَمُ عَلَى خَمْسٍ"

    private fun h(id: Int, text: String) = Hadith(id, 1, 1, id.toString(), "", text, emptyList())

    @Test
    fun wordsKeepTheirPlaceInTheTextWithTashkeel() {
        val w = HadithText.words("حَدَّثَنَا عُبَيْدُ اللَّهِ")
        assertEquals(listOf("حدثنا", "عبيد", "الله"), w.map { it.norm })
        assertEquals("عُبَيْدُ", "حَدَّثَنَا عُبَيْدُ اللَّهِ".substring(w[1].start, w[1].end))
    }

    @Test
    fun eachNameOfTheChainIsFoundInTheText() {
        val names = NarratorText.isnad(bukhari8).map { it.joinToString(" ") }
        assertEquals(listOf("عبيد الله بن موسي", "حنظله بن ابي سفيان", "عكرمه بن خالد", "ابن عمر"), names)
        val spans = NarratorSpans.find(bukhari8, names)
        assertEquals(listOf("عُبَيْدُ اللَّهِ بْنُ مُوسَى", "حَنْظَلَةُ بْنُ أَبِي سُفْيَانَ", "عِكْرِمَةَ بْنِ خَالِدٍ", "ابْنِ عُمَرَ"),
            spans.map { r -> bukhari8.substring(r!!.first, r.last + 1) })
        assertNull(NarratorSpans.find(bukhari8, listOf("سفيان بن عيينه"))[0])
    }

    @Test
    fun takhrijSplitsBySameOrOtherCompanion() {
        val other = h(2, "حدثنا قتيبة حدثنا الليث عن نافع عن ابن عمر قال قال رسول الله صلى الله عليه وسلم بني الإسلام")
        val third = h(3, "حدثنا مسدد حدثنا يحيى عن أبي هريرة قال قال رسول الله صلى الله عليه وسلم بني الإسلام")
        assertEquals("عمر", Takhrij.companion(bukhari8))
        val s = Takhrij.split(h(1, bukhari8), listOf(SimilarHadith(other, 80), SimilarHadith(third, 60)))
        assertEquals(listOf(2), s.same.map { it.hadith.id })
        assertEquals(listOf(3), s.other.map { it.hadith.id })
        assertEquals("ابو هريره", Takhrij.companion("عن أبي هريرة قال قال رسول الله"))
    }

    @Test
    fun nameParts() {
        val p = NarratorProfile.parts("أحمد بن جناب بفتح الجيم وتخفيف النون بن المغيرة المصيصي أبو الوليد")
        assertEquals("أبو الوليد", p.kunya)
        assertEquals("أحمد بن جناب بن المغيرة", p.nasab)
        assertEquals(listOf("المصيصي"), p.nisbas)
        val q = NarratorProfile.parts("محمد بن عمر بن عبد الله بن فيروز الباهلي مولاهم بن الرومي البصري")
        assertEquals("محمد بن عمر بن عبد الله بن فيروز", q.nasab)
        assertEquals(listOf("الباهلي", "مولاهم", "البصري"), q.nisbas)
    }

    @Test
    fun tahdhibSplitsTeachersStudentsAndSayings() {
        val t = NarratorProfile.tahdhib(
            "سالم بن عبد الواحد المرادي الأنعمي أبو العلاء الكوفي روى عن الحسن وربعي بن حراش وعطية العوفي. وعنه مروان بن معاوية ووكيع وغيرهم. " +
                "قال الدوري عن ابن معين ضعيف الحديث وقال أبو حاتم يكتب حديثه",
        )
        assertEquals("الحسن وربعي بن حراش وعطية العوفي", t.teachers)
        assertEquals("مروان بن معاوية ووكيع وغيرهم", t.students)
        assertTrue(t.sayings.startsWith("قال الدوري عن ابن معين"))
        val c = NarratorProfile.critics(t.sayings).map { t.sayings.substring(it.first, it.last + 1) }
        assertEquals(listOf("الدوري", "ابن معين", "أبو حاتم"), c)
    }

    @Test
    fun criticsSkipNamesInsideOtherNamesAndTheNarratorHimself() {
        val k = "عبد الله بن الزبير أبو بكر الحميدي سمع مسلما الزنجي وإبراهيم بن سعد وعنه البخاري وقال بن سعد ثقة"
        val own = "عبد الله بن الزبير بن عيسى القرشي الأسدي الحميدي المكي أبو بكر"
        val c = NarratorProfile.critics(k, own).map { k.substring(it.first, it.last + 1) }
        assertEquals(listOf("البخاري", "بن سعد"), c)
        assertTrue(NarratorProfile.critics(k, own).last().first > k.indexOf("وقال"))
    }

    @Test
    fun citationPages() {
        assertEquals("ج ١ ص ٢٠-٢١", SharhData.pages("1/20", "1/21", true))
        assertEquals("vol. 3 p. 439", SharhData.pages("3/439", "3/439", false))
        assertEquals("ج ١ ص ٥٠٠ - ج ٢ ص ٣", SharhData.pages("1/500", "2/3", true))
        assertEquals("", SharhData.pages("", "", true))
        assertEquals("bukhari", SharhData.forBook("bukhari")!!.bookKey)
        assertNull(SharhData.forBook("ahmad"))
    }
}
