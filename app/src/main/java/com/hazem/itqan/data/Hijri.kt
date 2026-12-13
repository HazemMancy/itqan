package com.hazem.itqan.data

import android.icu.util.Calendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.time.LocalDate

/**
 * A date in the Umm al-Qura calendar, Saudi Arabia's official Hijri calendar ([month] is 1 to 12). As on Saudi
 * calendars, the date changes at midnight with the civil day.
 */
data class HijriDate(val year: Int, val month: Int, val day: Int) {
    /** "4 رجب 1448 هـ" or "4 Rajab 1448 AH", with Western digits (the caller localizes them). */
    fun format(arabic: Boolean): String =
        if (arabic) "$day ${MONTHS_AR[month - 1]} $year هـ" else "$day ${MONTHS_EN[month - 1]} $year AH"

    companion object {
        val MONTHS_AR = listOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
        )
        val MONTHS_EN = listOf(
            "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
            "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah",
        )

        /** The Umm al-Qura date of the civil day [date] (Android's ICU calendar, which carries the official table). */
        fun of(date: LocalDate): HijriDate {
            val cal = IslamicCalendar(TimeZone.GMT_ZONE)
            cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            // Noon of that day, so no time zone shift can move it to the day before or after.
            cal.timeInMillis = date.toEpochDay() * 86_400_000L + 43_200_000L
            return HijriDate(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        }
    }
}
