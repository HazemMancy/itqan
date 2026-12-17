package com.hazem.itqan

import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.HijriMonths
import com.hazem.itqan.data.HijriMonths.Start
import com.hazem.itqan.data.SalahSettings
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriMonthsTest {
    /** A stand-in calendar for tests: 1 Muharram 1448 = 16 Jun 2026, months of 30 and 29 days in turn. */
    private fun calendar(d: LocalDate): HijriDate {
        var days = ChronoUnit.DAYS.between(LocalDate.of(2026, 6, 16), d).toInt()
        var index = 1448 * 12
        if (days < 0) {
            while (days < 0) { index--; days += if (index % 2 == 0) 30 else 29 }
        } else {
            while (days >= (if (index % 2 == 0) 30 else 29)) { days -= if (index % 2 == 0) 30 else 29; index++ }
        }
        return HijriDate(index / 12, index % 12 + 1, days + 1)
    }

    private val d = { y: Int, m: Int, day: Int -> LocalDate.of(y, m, day) }
    private val rajab = Start(1448, 7, d(2026, 12, 10), "https://example.org/rajab")

    @Test fun standInCalendar() {
        assertEquals(HijriDate(1448, 7, 1), calendar(d(2026, 12, 10)))
        assertEquals(HijriDate(1448, 7, 30), calendar(d(2027, 1, 8)))
        assertEquals(HijriDate(1448, 8, 1), calendar(d(2027, 1, 9)))
        assertEquals(HijriDate(1447, 12, 29), calendar(d(2026, 6, 15)))
    }

    @Test fun announcedMonthsWin() {
        // Announced a day after the calendar: the whole month moves.
        val late = listOf(Start(1448, 7, d(2026, 12, 11), "https://example.org/x"))
        assertEquals(HijriDate(1448, 6, 30), HijriMonths.resolve(d(2026, 12, 10), late, ::calendar)) // before it: the calendar
        assertEquals(HijriDate(1448, 7, 1), HijriMonths.resolve(d(2026, 12, 11), late, ::calendar))
        assertEquals(HijriDate(1448, 7, 7), HijriMonths.resolve(d(2026, 12, 17), late, ::calendar))
        assertEquals(HijriDate(1448, 7, 29), HijriMonths.resolve(d(2027, 1, 8), late, ::calendar))
        // The calendar's Sha'ban starts on 9 Jan, 29 days into this Rajab, so Sha'ban starts then here too...
        assertEquals(HijriDate(1448, 8, 1), HijriMonths.resolve(d(2027, 1, 9), late, ::calendar))
        // ...and Ramadan with the calendar's, 29 days later.
        assertEquals(HijriDate(1448, 8, 29), HijriMonths.resolve(d(2027, 2, 6), late, ::calendar))
        assertEquals(HijriDate(1448, 9, 1), HijriMonths.resolve(d(2027, 2, 7), late, ::calendar))
        // Announced a day before the calendar: Rajab still gets 30 days at most, then Sha'ban comes with the calendar's.
        val early = listOf(Start(1448, 7, d(2026, 12, 9), "https://example.org/x"))
        assertEquals(HijriDate(1448, 7, 30), HijriMonths.resolve(d(2027, 1, 7), early, ::calendar))
        assertEquals(HijriDate(1448, 8, 1), HijriMonths.resolve(d(2027, 1, 8), early, ::calendar))
        assertEquals(HijriDate(1448, 6, 29), HijriMonths.resolve(d(2026, 12, 8), early, ::calendar)) // the month before
        // An announced Sha'ban sets its own start.
        val both = late + Start(1448, 8, d(2027, 1, 9), "https://example.org/y")
        assertEquals(HijriDate(1448, 8, 1), HijriMonths.resolve(d(2027, 1, 9), both, ::calendar))
        assertEquals(HijriDate(1448, 7, 29), HijriMonths.resolve(d(2027, 1, 8), both, ::calendar))
    }

    @Test fun countryAndAdjust() {
        val t = HijriMonths.Table("x", mapOf("EG" to listOf(Start(1448, 7, d(2026, 12, 11), "https://example.org/e")), "SA" to listOf(rajab)))
        val day = d(2026, 12, 17)
        assertEquals(7, HijriMonths.of(day, SalahSettings(country = "EG"), t, ::calendar).day)
        assertEquals(8, HijriMonths.of(day, SalahSettings(country = "SA"), t, ::calendar).day)
        assertEquals(8, HijriMonths.of(day, SalahSettings(country = "GB"), t, ::calendar).day) // elsewhere: Saudi
        assertEquals(8, HijriMonths.of(day, SalahSettings(country = "EG", hijriSource = "SA"), t, ::calendar).day)
        assertEquals(7, HijriMonths.of(day, SalahSettings(country = "SA", hijriSource = "EG"), t, ::calendar).day)
        assertEquals(calendar(day), HijriMonths.of(day, SalahSettings(country = "EG", hijriSource = "UQ"), t, ::calendar))
        assertEquals(9, HijriMonths.of(day, SalahSettings(country = "EG", hijriAdjust = 2), t, ::calendar).day)
        assertEquals(6, HijriMonths.of(day, SalahSettings(country = "EG", hijriAdjust = -1), t, ::calendar).day)
    }

    @Test fun badTablesRefused() {
        fun refused(vararg s: Start) = runCatching { HijriMonths.check(mapOf("EG" to s.toList())) }.isFailure
        assertTrue(refused(rajab, Start(1448, 8, d(2027, 1, 10), "https://example.org/z"))) // a 31-day month
        assertTrue(refused(rajab, Start(1448, 8, d(2027, 1, 6), "https://example.org/z"))) // a 27-day month
        assertTrue(refused(Start(1448, 8, d(2027, 1, 9), "https://example.org/z"), rajab)) // out of order
        assertTrue(refused(Start(1448, 7, d(2026, 12, 10), "http://example.org/z"))) // not https
        assertTrue(!refused(rajab, Start(1448, 9, d(2027, 2, 8), "https://example.org/z"))) // two months, 60 days
    }

    @Test fun tableInTheApp() {
        val t = HijriMonths.parse(File("src/main/assets/hijri/months.json").readText())
        assertTrue(t.countries.keys.containsAll(setOf("EG", "SA")))
        // Dar al-Ifta: Rajab 1448 began on Thursday 10 December 2026.
        assertTrue(t.countries.getValue("EG").any { it.year == 1448 && it.month == 7 && it.start == d(2026, 12, 10) })
        assertTrue(t.updated.matches(Regex("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\dZ")))
    }
}
