package com.hazem.itqan

import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.HijriMonths
import com.hazem.itqan.data.HijriWatch
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app's own reading of the official month statements. The texts below are the statements' title and the
 * sentences that name the days, copied from the real pages of Dar al-Ifta (www.dar-alifta.org) and the Umm al-Qura
 * gazette (www.uqn.gov.sa) on Dec 29-30, 2026: these sentences are what [HijriWatch.firstDay] reads. The whole pages
 * could not be saved here (the two sites are out of this build machine's reach), so the parts between the sentences
 * are left out.
 */
class HijriWatchTest {
    private val eg = HijriMonths.SOURCE_EGYPT
    private val sa = HijriMonths.SOURCE_SAUDI
    private fun d(s: String) = LocalDate.parse(s)
    /** The two days a month can start on, after a month that began on [prev]. */
    private fun days(prev: String) = listOf(d(prev).plusDays(29), d(prev).plusDays(30))

    // ------------------------------------------------------------------------------------- Dar al-Ifta, Egypt

    /** Jumada al-Akhira 1448: crescent not seen, Jumada al-Ula (began Oct 12) has 30 days. */
    private val egJumada2 = """
        بيان دار الإفتاء المصرية حول رؤية هلال شهر جمادى الآخرة لعام 1448هـ
        09 نوفمبر 2026 م
        عدمُ ثبوتِ رؤية هلالِ شهر جمادى الآخرة.
        يومَ الثلاثاء الموافق العاشر من شهر نوفمبر لعام ألفين وستة وعشرين ميلاديًّا هو المتمم لشهر جمادى الأولى
        يوم الأربعاء الموافق الحادي عشر من شهر نوفمبر لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر جمادى الآخرة
    """

    /** Jumada al-Ula 1448: crescent seen, Rabi' al-Akhir (began Sep 13) has 29 days. */
    private val egJumada1 = """
        بيان دار الإفتاء المصرية حول رؤية هلال شهر جمادى الأولى لعام 1448هـ
        11 أكتوبر 2026 م
        بعد غروب شمس يوم الأحد التاسع والعشرين من شهر ربيع الآخر
        ثبوتُ رؤية هلالِ شهر جمادى الأولى لعامِ ألفٍ وأربعمائةٍ وثمانية وأربعين هجريًّا
        يومَ الإثنين الموافق الثاني عشر من شهر أكتوبر لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر جمادى الأولى
    """

    /** Rabi' al-Akhir 1448: crescent not seen, Rabi' al-Awwal (began Aug 14) has 30 days. */
    private val egRabi2 = """
        بيان دار الإفتاء المصرية حول رؤية هلال شهر ربيع الآخر لعام 1448هـ
        11 سبتمبر 2026 م
        عدمُ ثبوتِ رؤية هلالِ شهر ربيع الآخر
        يومَ السبت الموافق الثاني عشر من شهر سبتمبر لعام ألفين وستة وعشرين ميلاديًّا هو المتمم لشهر ربيع الأول
        يوم الأحد الموافق الثالث عشر من شهر سبتمبر لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر ربيع الآخر
    """

    /** Ramadan 1447: crescent not seen, Sha'ban (began Jan 20) has 30 days. */
    private val egRamadan = """
        بيان دار الإفتاء المصرية حول رؤية هلال شهر رمضان لعام 1447هـ
        17 فبراير 2026 م
        عدمُ ثبوتِ رؤية هلالِ شهر رمضان
        يومَ الأربعاء الموافق الثامن عشر من شهر فبراير لعام ألفين وستة وعشرين ميلاديًّا هو المتمم لشهر شعبان
        يوم الخميس الموافق التاسع عشر من شهر فبراير لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر رمضان
    """

    /** Muharram 1448, a new year: crescent seen, Dhu al-Hijja 1447 (began May 18) has 29 days. */
    private val egMuharram = """
        بيان دار الإفتاء المصرية حول رؤية هلال شهر المحرم لعام 1448هـ
        15 يونيو 2026 م
        بعد غروب شمس يوم الإثنين التاسع والعشرين من شهر ذي الحجة
        ثبوتُ رؤية هلالِ شهر المحرم لعامِ ألفٍ وأربعمائةٍ وثمانية وأربعين هجريًّا
        يومَ الثلاثاء الموافق السادس عشر من شهر يونيو لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر المحرم
    """

    @Test fun egyptThirtyDays() {
        assertEquals(d("2026-11-11"), HijriWatch.firstDay(eg, egJumada2, 1448, 6, days("2026-10-12")))
        assertEquals(d("2026-09-13"), HijriWatch.firstDay(eg, egRabi2, 1448, 4, days("2026-08-14")))
        assertEquals(d("2026-02-19"), HijriWatch.firstDay(eg, egRamadan, 1447, 9, days("2026-01-20")))
    }

    @Test fun egyptTwentyNineDays() {
        assertEquals(d("2026-10-12"), HijriWatch.firstDay(eg, egJumada1, 1448, 5, days("2026-09-13")))
        assertEquals(d("2026-06-16"), HijriWatch.firstDay(eg, egMuharram, 1448, 1, days("2026-05-18")))
    }

    @Test fun egyptRajabAsInTheRepository() {
        // The statement that months.json already holds (1448/7 = Dec 10), from its own words.
        val rajab = """
            بيان دار الإفتاء المصرية حول رؤية هلال شهر رجب لعام 1448هـ
            09 ديسمبر 2026 م
            بعد غروب شمس يوم الأربعاء التاسع والعشرين من شهر جمادى الآخرة
            ثبوتُ رؤية هلالِ شهر رجب
            يومَ الخميس الموافق العاشر من شهر ديسمبر لعام ألفين وستة وعشرين ميلاديًّا هو أول أيام شهر رجب
        """
        assertEquals(d("2026-12-10"), HijriWatch.firstDay(eg, rajab, 1448, 7, days("2026-11-11")))
    }

    @Test fun egyptWrongMonthYearOrDay() {
        // The page of another month, or of another year, gives nothing.
        assertNull(HijriWatch.firstDay(eg, egJumada2, 1448, 7, days("2026-11-11")))
        assertNull(HijriWatch.firstDay(eg, egRamadan, 1448, 9, days("2027-01-09")))
        // A statement whose day would make the month that ends 28 or 31 days long gives nothing.
        assertNull(HijriWatch.firstDay(eg, egJumada2, 1448, 6, days("2026-10-11")))
        assertNull(HijriWatch.firstDay(eg, egJumada2, 1448, 6, days("2026-10-14")))
        // A weekday that doesn't match the date: nothing.
        val wrongDay = egJumada2.replace("يوم الأربعاء الموافق الحادي عشر", "يوم الخميس الموافق الحادي عشر")
        assertNull(HijriWatch.firstDay(eg, wrongDay, 1448, 6, days("2026-10-12")))
    }

    @Test fun egyptPagesThatAreNotStatements() {
        val news = """
            مفتي الجمهورية: استعادة مكانة اللغة العربية تبدأ بإسهامها في إنتاج المعرفة
            23 ديسمبر 2026 م
        """
        assertNull(HijriWatch.firstDay(eg, news, 1448, 8, days("2026-12-10")))
        // A text that names the month and the year but no first day.
        val noDay = "بيان دار الإفتاء المصرية حول رؤية هلال شهر شعبان لعام 1448هـ تستطلع الدار هلال شهر شعبان بعد غروب شمس يوم الجمعة"
        assertNull(HijriWatch.firstDay(eg, noDay, 1448, 8, days("2026-12-10")))
    }

    // ------------------------------------------------------------------------------------- Umm al-Qura gazette

    /** Muharram 1448 (4001201): crescent seen, Dhu al-Hijja 1447 (began May 18) has 29 days. */
    private val saMuharram = """
        المحكمة العليا: يوم الثلاثاء هو غُرّة شهر محرم لعام 1448هـ
        1447-12-29 الموافق 15-06-2026
        صدر عن المحكمة العليا يوم الإثنين 29 ذو الحجة 1447هـ الموافق 15 يونيو 2026م، البيان التالي
        مساء يوم الإثنين التاسع والعشرين من شهر ذي الحجة لعام 1447هـ -حسب تقويم أم القرى- الموافق 15/ 6/ 2026م
        ثبوت رؤية هلال شهر محرم لعام 1448هـ
        أصدرت القرار رقم (208 /هـ) وتاريخ 29/ 12/ 1447هـ المتضمن:
        أن يوم الثلاثاء 1/ 1/ 1448هـ -حسب تقويم أم القرى- الموافق 16/ 6/ 2026م، هو غرة شهر محرم لعام 1448هـ.
    """

    /** Dhu al-Hijja 1447 (4001000): crescent seen, Dhu al-Qa'da (began Apr 18) has 30 days. */
    private val saDhulHijja = """
        المحكمة العليا: غدًا الإثنين غرة شهر ذي الحجة والوقوف بعرفة الثلاثاء 26 مايو
        1447-11-30 الموافق 17-05-2026
        أعلنت المحكمة العليا أن يوم غدٍ الإثنين 1/ 12/ 1447هـ -حسب تقويم أم القرى- الموافق 18 مايوـ أيار 2026م
        والوقوف بعرفة يوم الثلاثاء 9/ 12/ 1447هـ -حسب تقويم أم القرى- الموافق 26 مايو ـ أيار
        جاء ذلك في بيان أصدرته المحكمة العليا يوم الأحد 30 ذو القعدة 1447هـ الموافق 17 مايو 2026م
        ولأنه قد شهِدَ عدد من الشهود العدول برؤية هلال شهر ذي الحجة هذه الليلة
        وتاريخ 29/ 10/ 1447هـ أن يوم السبت 1/ 11/ 1447هـ -حسب تقويم أم القرى- الموافق 18/ 4/ 2026م
        هو غرة شهر ذي الحجة لعام 1447هـ
    """

    /** Ramadan 1447 (4000353): crescent seen, Sha'ban (began Jan 20) has 29 days. */
    private val saRamadan = """
        المحكمة العليا تعلن أن يوم الأربعاء هو أول أيام شهر رمضان
        1447-8-29 الموافق 17-02-2026
        ولأنه قد شهد عدد من الشهود العدول برؤية هلال شهر رمضان المبارك هذه الليلة
        يوم غدٍ الأربعاء 1/ 9/ 1447هـ -حسب تقويم أم القرى– الموافق 18/ 2/ 2026م، هو غرة شهر رمضان
    """

    /** Shawwal 1447 (4000604): crescent not seen, Ramadan (began Feb 18) has 30 days. */
    private val saShawwal = """
        المحكمة العليا تُقرر أن يوم غدٍ الخميس هو المكمل للثلاثين من شهر رمضان
        1447-9-29 الموافق 18-03-2026
        يوم الأربعاء 29 رمضان 1447هـ الموافق 18 مارس 2026م
        نظراً لعدم ثبوت رؤية هلال شهر شوال مساء هذا اليوم
        هو المكمل للثلاثين من شهر رمضان المبارك لعام 1447هـ
        أن يوم الجمعة 1/ 10/ 1447هـ -حسب تقويم أم القرى- الموافق 20/ 3/ 2026م، هو يوم عيد الفطر المبارك
    """

    @Test fun saudiTwentyNineDays() {
        assertEquals(d("2026-06-16"), HijriWatch.firstDay(sa, saMuharram, 1448, 1, days("2026-05-18")))
        assertEquals(d("2026-02-18"), HijriWatch.firstDay(sa, saRamadan, 1447, 9, days("2026-01-20")))
    }

    @Test fun saudiThirtyDays() {
        assertEquals(d("2026-05-18"), HijriWatch.firstDay(sa, saDhulHijja, 1447, 12, days("2026-04-18")))
        assertEquals(d("2026-03-20"), HijriWatch.firstDay(sa, saShawwal, 1447, 10, days("2026-02-18")))
    }

    @Test fun saudiOtherDatesOnThePageAreNotTaken() {
        // The Dhu al-Hijja statement also names 1 Dhu al-Qa'da (an earlier decision): it is not read as this month.
        assertNull(HijriWatch.firstDay(sa, saDhulHijja, 1447, 11, days("2026-03-20")))
        // Day 9 (Arafa) is never read as a first day, and 11/1447 is not read as 1/1447.
        assertNull(HijriWatch.firstDay(sa, saDhulHijja, 1448, 1, days("2026-05-18")))
        // The Ramadan statement read for Shawwal: nothing.
        assertNull(HijriWatch.firstDay(sa, saRamadan, 1447, 10, days("2026-02-18")))
        // A day that would make the month 28 days long: nothing.
        assertNull(HijriWatch.firstDay(sa, saMuharram, 1448, 1, days("2026-05-19")))
    }

    @Test fun saudiPagesThatAreNotStatements() {
        // The court's call to look for the crescent of Ramadan 1446 (p=27026): it names 1 Sha'ban, not 1 Ramadan.
        val call = """
            المحكمة العليا تدعو إلى تحرّي رؤية هلال شهر رمضان
            1446-8-27 الموافق 26-02-2025
            دعت المحكمة العليا، يوم الأربعاء 27 شعبان 1446هـ الموافق 26 فبراير 2025م، عموم المسلمين
            أن يوم الجمعة 1/ 8/ 1446هـ -حسب تقويم أم القرى- الموافق 31/ 1/ 2025م، هو غرّة شهر شعبان لعام 1446هـ
            مساء يوم الجمعة 29/ 8/ 1446هـ -حسب تقويم أم القرى- الموافق 28/ 2/ 2025م.
        """
        assertNull(HijriWatch.firstDay(sa, call, 1446, 9, days("2025-01-31")))
        val news = """
            المملكة تدين وتستنكر تكرار الاعتداءات الإيرانية الآثمة على دولة الكويت
            1448-7-15 الموافق 24-12-2026
        """
        assertNull(HijriWatch.firstDay(sa, news, 1448, 8, days("2026-12-10")))
    }

    // ------------------------------------------------------------------------------------- Words and pages

    @Test fun dayWords() {
        assertEquals(1, HijriWatch.dayNumber("الأول"))
        assertEquals(10, HijriWatch.dayNumber("العاشر"))
        assertEquals(11, HijriWatch.dayNumber("الحادي عشر"))
        assertEquals(12, HijriWatch.dayNumber("الثاني عشر"))
        assertEquals(19, HijriWatch.dayNumber("التاسع عشر"))
        assertEquals(20, HijriWatch.dayNumber("العشرين"))
        assertEquals(21, HijriWatch.dayNumber("الحادي والعشرين"))
        assertEquals(29, HijriWatch.dayNumber("التاسع والعشرين"))
        assertEquals(30, HijriWatch.dayNumber("الثلاثين"))
        assertEquals(31, HijriWatch.dayNumber("الحادي والثلاثين"))
        assertEquals(15, HijriWatch.dayNumber("١٥"))
        assertNull(HijriWatch.dayNumber("الثاني والثلاثين"))
        assertNull(HijriWatch.dayNumber("غدا"))
    }

    @Test fun onlyTheOfficialSites() {
        assertTrue(HijriWatch.official(eg, "https://www.dar-alifta.org/ar/articles/details/12627/x"))
        assertTrue(HijriWatch.official(sa, "https://www.uqn.gov.sa/news/official-statements/4001201"))
        assertFalse(HijriWatch.official(eg, "http://www.dar-alifta.org/ar/articles/details/12627/x"))
        assertFalse(HijriWatch.official(eg, "https://www.dar-alifta.org.example.com/ar/articles/details/1/"))
        assertFalse(HijriWatch.official(eg, "https://www.uqn.gov.sa/news/official-statements/4001201"))
        assertFalse(HijriWatch.official(sa, "https://dar-alifta.org/ar/articles/details/1/"))
    }

    /**
     * A list page in the form both sites use (built here from their link forms: Dar al-Ifta's /ar/articles/details/ID/
     * with the title as an Arabic slug, the gazette's /news/official-statements/ID): only the statement of the month
     * that is due, on the official host, is opened.
     */
    @Test fun listPages() {
        val egList = """
            <html><body><div class="item"><a href="/ar/articles/details/12663/مفتي-الجمهورية-استعادة-مكانة-اللغة-العربية">مفتي الجمهورية: استعادة مكانة اللغة العربية</a></div>
            <div class="item"><a href="https://www.dar-alifta.org/ar/articles/details/12720/%D8%A8%D9%8A%D8%A7%D9%86-%D8%AF%D8%A7%D8%B1-%D8%A7%D9%84%D8%A7%D9%81%D8%AA%D8%A7%D8%A1-%D8%A7%D9%84%D9%85%D8%B5%D8%B1%D9%8A%D8%A9-%D8%AD%D9%88%D9%84-%D8%B1%D9%88%D9%8A%D8%A9-%D9%87%D9%84%D8%A7%D9%84-%D8%B4%D9%87%D8%B1-%D8%B4%D8%B9%D8%A8%D8%A7%D9%86">بيان دار الإفتاء المصرية حول رؤية هلال شهر شعبان لعام 1448هـ</a></div>
            <div class="item"><a href="/ar/articles/details/12627/بيان-دار-الافتاء-المصرية-حول-روية-هلال-شهر-رجب-لعام-1448هـ">بيان دار الإفتاء المصرية حول رؤية هلال شهر رجب لعام 1448هـ</a></div>
            <a href="https://evil.example.com/ar/articles/details/1/روية-هلال-شهر-شعبان">رؤية هلال شهر شعبان</a>
            <a href="/ar/fatwa">الفتاوى</a></body></html>
        """
        val links = HijriWatch.links(egList, "https://www.dar-alifta.org/ar/articles")
        val found = HijriWatch.candidates(eg, links, 8)
        assertEquals(1, found.size)
        assertTrue(found[0].startsWith("https://www.dar-alifta.org/ar/articles/details/12720/"))

        val saList = """
            <a href="/news/4002706">المملكة تدين وتستنكر تكرار الاعتداءات الإيرانية الآثمة على دولة الكويت</a>
            <a href="https://www.uqn.gov.sa/news/official-statements/4001201">المحكمة العليا: يوم الثلاثاء هو غُرّة شهر محرم لعام 1448هـ</a>
            <a href="https://www.uqn.gov.sa/News/official-statements?pgno=2">2</a>
        """
        val saFound = HijriWatch.candidates(sa, HijriWatch.links(saList, "https://www.uqn.gov.sa/news/official-statements"), 1)
        assertEquals(listOf("https://www.uqn.gov.sa/news/official-statements/4001201"), saFound)
    }

    @Test fun htmlToText() {
        val html = "<h2>بيان دار الإفتاء</h2><script>var x='هو أول أيام شهر رجب';</script><p>يومَ&nbsp;الخميس&#160;الموافق</p>"
        assertEquals("بيان دار الافتاء يوم الخميس الموافق", HijriWatch.normalize(HijriWatch.htmlText(html)))
    }

    // ------------------------------------------------------------------------------------- When it looks

    private val calendar: (LocalDate) -> HijriDate = { HijriDate.ummAlQura(it) }
    private val rajab = listOf(HijriMonths.Start(1448, 7, d("2026-12-10"), "https://www.dar-alifta.org/ar/articles/details/12627/"))

    @Test fun looksOnlyAroundTheMonthsEnd() {
        // 28 Rajab (Jan 6): not yet. 29 Rajab (Jan 7): Sha'ban may start on Jan 8 or 9.
        assertNull(HijriWatch.due(d("2027-01-06"), rajab, { HijriDate(1448, 7, 27) }))
        val due = HijriWatch.due(d("2027-01-07"), rajab, { HijriDate(1448, 7, 28) })
        assertEquals(HijriWatch.Due(1448, 8, listOf(d("2027-01-08"), d("2027-01-09"))), due)
        // Mid-month: nothing to look for.
        assertNull(HijriWatch.due(d("2026-12-25"), rajab, calendar))
        // Once Sha'ban is announced, nothing more for it.
        val both = rajab + HijriMonths.Start(1448, 8, d("2027-01-08"), "https://www.dar-alifta.org/ar/articles/details/12720/")
        assertNull(HijriWatch.due(d("2027-01-08"), both, calendar))
        assertNull(HijriWatch.due(d("2027-01-09"), both, calendar))
    }

    @Test fun keepsLookingInTheNewMonthsFirstDays() {
        // The date has moved on to 1 Sha'ban by the calendar but no statement came: still looked for, same two days.
        val day1 = HijriWatch.due(d("2027-01-09"), rajab, { if (it.isBefore(d("2027-01-09"))) HijriDate(1448, 7, 30) else HijriDate(1448, 8, 1) })
        assertEquals(HijriWatch.Due(1448, 8, listOf(d("2027-01-08"), d("2027-01-09"))), day1)
    }

    @Test fun foundMonthsAreAddedOnlyWhereTheRepositoryHasNone() {
        val base = mapOf(eg to rajab)
        val shaban = HijriMonths.Start(1448, 8, d("2027-01-08"), "https://www.dar-alifta.org/ar/articles/details/12720/")
        assertEquals(rajab + shaban, HijriWatch.merge(base, mapOf(eg to listOf(shaban)))[eg])
        // A found month the repository already has: the repository's is kept.
        val other = HijriMonths.Start(1448, 7, d("2026-12-11"), "https://www.dar-alifta.org/x")
        assertEquals(rajab, HijriWatch.merge(base, mapOf(eg to listOf(other)))[eg])
        // A found month that would make Rajab 31 days long is not used.
        val late = HijriMonths.Start(1448, 8, d("2027-01-10"), "https://www.dar-alifta.org/y")
        assertEquals(rajab, HijriWatch.merge(base, mapOf(eg to listOf(late)))[eg])
        // And the date follows it: Jan 8 is 1 Sha'ban.
        val t = HijriWatch.merge(base, mapOf(eg to listOf(shaban)))[eg]!!
        assertEquals(HijriDate(1448, 8, 1), HijriMonths.resolve(d("2027-01-08"), t, calendar))
        assertEquals(HijriDate(1448, 7, 29), HijriMonths.resolve(d("2027-01-07"), t, calendar))
    }
}
