package com.hazem.itqan

import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.NarratorProfile
import com.hazem.itqan.hadith.SharhData
import com.hazem.itqan.hadith.SharhIndex
import com.hazem.itqan.hadith.SharhKind
import java.io.File
import java.nio.ByteBuffer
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
        // "أبي" after "بن" goes with the next word, and the father's kunya is not his own.
        val s = NarratorProfile.parts("شعيب بن أبي حمزة الأموي مولاهم واسم أبيه دينار أبو بشر الحمصي")
        assertEquals("شعيب بن أبي حمزة", s.nasab)
        assertEquals("أبو بشر", s.kunya)
        val y = NarratorProfile.parts("يحيى بن أبي كثير الطائي مولاهم أبو نصر اليمامي")
        assertEquals("يحيى بن أبي كثير", y.nasab)
        assertEquals("أبو نصر", y.kunya)
        assertEquals("", NarratorProfile.parts("محمد بن أبي عمر العدني").kunya)
        // Ubayy is a name, and "عبيد" alone is a name too.
        assertEquals("محمد بن أبي بن كعب", NarratorProfile.parts("محمد بن أبي بن كعب الأنصاري أبو معاذ المدني").nasab)
        assertEquals("سعد بن عبيد", NarratorProfile.parts("سعد بن عبيد الأنصاري").nasab)
        assertEquals("أبو عبيد", NarratorProfile.parts("أبو عبيد القاسم بن سلام").kunya)
        assertEquals("عبيد الله بن عبد الله بن عتبة", NarratorProfile.parts("عبيد الله بن عبد الله بن عتبة").nasab)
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

    @Test
    fun noPageIsShownWhereTheSourceHasNone() {
        assertEquals("", SharhData.pages("0/0", "0/0", true))
        assertEquals("ج ١ ص ٢٠", SharhData.pages("1/20", "1/20", true))
    }

    /** The app's own index (the unit tests run in the module's directory). */
    private fun index() = SharhIndex(ByteBuffer.wrap(File("src/main/assets/hadith/sharh-index.bin").readBytes()))

    @Test
    fun everyCommentaryOfTheIndexIsInTheApp() {
        assertEquals(19, SharhData.ALL.size)
        // The order is sharh6.py's PACKS: the index names a commentary by its place.
        val order = Regex("^PACKS = \\[(.*?)]", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.MULTILINE))
            .find(File("../.github/scripts/sharh6.py").readText())!!.groupValues[1]
        assertEquals(Regex("\"(\\w+)\"").findAll(order).map { it.groupValues[1] }.toList(), SharhData.ALL.map { it.key })
        // No two commentaries of one download share an entry number.
        SharhData.MORE.groupBy { it.pack }.values.forEach { g -> assertEquals(g.size, g.map { it.offset }.toSet().size) }
        assertEquals(SharhData.ALL.map { it.pack }.toSet(), SharhData.DOWNLOADS.map { it.pack }.toSet())
    }

    @Test
    fun hadithsWithoutTheirOwnEntryAreLedToAnotherCommentary() {
        val index = index()
        // Hadith 1 of al-Bukhari has its own entry in Fath al-Bari, so the index leaves it to that.
        assertNull(index.links(1))
        // Every row reads back, and a link never comes without an entry.
        var linked = 0
        var none = 0
        for (id in 1..140_000) {
            val links = index.links(id) ?: continue
            if (links.isEmpty()) none++ else linked++
            links.forEach { l ->
                assertTrue("$id", l.entry > 0 && l.kind != SharhKind.NONE)
                if (l.kind == SharhKind.CHAPTER) assertEquals("nawawi6", l.book.key)
            }
        }
        assertEquals(LINKED, linked)
        assertEquals(NONE, none)
    }

    private companion object {
        const val LINKED = 35_089
        const val NONE = 10_698
    }
}
