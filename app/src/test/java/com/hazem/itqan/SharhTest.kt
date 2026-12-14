package com.hazem.itqan

import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.NarratorProfile
import com.hazem.itqan.hadith.SharhData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharhTest {
    @Test
    fun wordsKeepTheirPlaceInTheTextWithTashkeel() {
        val w = HadithText.words("حَدَّثَنَا عُبَيْدُ اللَّهِ")
        assertEquals(listOf("حدثنا", "عبيد", "الله"), w.map { it.norm })
        assertEquals("عُبَيْدُ", "حَدَّثَنَا عُبَيْدُ اللَّهِ".substring(w[1].start, w[1].end))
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
