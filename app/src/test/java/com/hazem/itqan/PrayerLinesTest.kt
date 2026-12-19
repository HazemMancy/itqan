package com.hazem.itqan

import com.hazem.itqan.salah.PrayerLines
import com.hazem.itqan.salah.Salah
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PrayerLinesTest {
    @Test
    fun everyPrayerHasLinesAndSunriseNone() {
        val day = LocalDate.of(2026, 12, 19)
        for (p in Salah.PRAYERS) assertNotNull(PrayerLines.of(p, day))
        assertNull(PrayerLines.of(1, day))
    }

    @Test
    fun theLineChangesDayByDayAndComesBack() {
        val day = LocalDate.of(2026, 12, 19)
        val size = PrayerLines.BY_PRAYER[0].size
        assertTrue(PrayerLines.of(0, day) != PrayerLines.of(0, day.plusDays(1)))
        assertEquals(PrayerLines.of(0, day), PrayerLines.of(0, day.plusDays(size.toLong())))
    }

    @Test
    fun everyLineIsShortAndHasItsSource() {
        for (list in PrayerLines.BY_PRAYER) for (l in list) {
            assertTrue(l.text, l.text.length <= 90)
            assertTrue(l.sourceAr.isNotBlank() && l.sourceEn.isNotBlank())
        }
    }
}
