package com.hazem.itqan

import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithBook
import com.hazem.itqan.hadith.HadithGrades
import com.hazem.itqan.hadith.HadithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HadithGradesTest {
    @Test
    fun translatesTheCommonRulings() {
        assertEquals("صحيح", HadithGrades.arabic("Sahih"))
        assertEquals("حسن صحيح", HadithGrades.arabic("Hasan Sahih"))
        assertEquals("إسناده حسن", HadithGrades.arabic("Isnaad Hasan"))
        assertEquals("ضعيف جدًا", HadithGrades.arabic("Very Daif"))
        assertEquals("صحيح موقوف", HadithGrades.arabic("Sahih Muquf"))
        assertEquals("صحيح، متفق عليه", HadithGrades.arabic("Sahih - Agreed Upon"))
        assertEquals("صحيح، رواه البخاري (٢٧١٨) ومسلم (٧١٥)", HadithGrades.arabic("Sahih Bukhari (2718) Sahih Muslim (715)"))
        assertEquals("إسناده صحيح، رواه مسلم (٣٧٩ مختصرًا)", HadithGrades.arabic("Isnaad Sahih Sahih Muslim (379 Mukhtasar)"))
        assertNull(HadithGrades.arabic("Something new"))
    }

    @Test
    fun showsOnlyTheScholarsBehindTheirRulingsInOrder() {
        val g = HadithGrades.of(listOf(
            "Zubair Ali Zai" to "Daif", "Muhammad Muhyi Al-Din Abdul Hamid" to "Sahih",
            "Al-Albani" to "Sahih", "Shuaib Al Arnaut" to "Sahih Lighairihi", "Ahmad Muhammad Shakir" to "-",
        ))
        assertEquals(listOf("الألباني", "شعيب الأرناؤوط", "زبير علي زئي"), g.map { it.scholar.ar })
        assertEquals(listOf("صحيح", "صحيح لغيره", "ضعيف"), g.map { it.text(true) })
        assertEquals(listOf(HadithGrades.Kind.SOUND, HadithGrades.Kind.SOUND, HadithGrades.Kind.WEAK), g.map { it.kind })
        assertEquals("Something new", HadithGrades.of(listOf("Al-Albani" to "Something new"))[0].text(true))
        assertEquals(HadithGrades.Kind.WEAK, HadithGrades.kind("Mauquf Daif"))
        assertEquals(HadithGrades.Kind.OTHER, HadithGrades.kind("Mursal"))
    }

    @Test
    fun shareTextCarriesTheRulings() {
        val book = HadithBook(4, "tirmidhi", "جامع الترمذي", "Jami at-Tirmidhi", 1)
        val h = Hadith(1, 4, 1, "1", "1", "نص", listOf("Al-Albani" to "Sahih", "Ahmad Muhammad Shakir" to "Sahih"))
        assertEquals("نص\n[جامع الترمذي، رقم ١]\nحكم الألباني: صحيح", HadithText.shareText(h, book, null))
    }
}
