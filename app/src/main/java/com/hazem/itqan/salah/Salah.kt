package com.hazem.itqan.salah

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerAdjustments
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.hazem.itqan.R
import com.hazem.itqan.data.SalahSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The calculation methods offered, each the one an official body uses. Times come from the open-source Adhan library
 * (Batoul Apps, MIT), checked against AlAdhan's service for cities in each method's country (prayer-check.yml).
 * Turkey's Diyanet and Singapore's MUIS aren't in Adhan 1.2.1, so they're built from their published angles; Diyanet
 * also moves sunrise, Dhuhr, Asr and Maghrib by a few minutes of caution (temkin), as its calendar and AlAdhan do.
 */
enum class PrayerMethod(val label: Int) {
    EGYPTIAN(R.string.method_egyptian),
    UMM_AL_QURA(R.string.method_umm_al_qura),
    MUSLIM_WORLD_LEAGUE(R.string.method_mwl),
    KARACHI(R.string.method_karachi),
    NORTH_AMERICA(R.string.method_isna),
    DUBAI(R.string.method_dubai),
    KUWAIT(R.string.method_kuwait),
    QATAR(R.string.method_qatar),
    SINGAPORE(R.string.method_singapore),
    TURKEY(R.string.method_turkey),
    MOON_SIGHTING_COMMITTEE(R.string.method_moonsighting);

    fun parameters(): CalculationParameters = when (this) {
        TURKEY -> CalculationParameters(18.0, 17.0).withMethodAdjustments(PrayerAdjustments(0, -7, 5, 4, 7, 0))
        SINGAPORE -> CalculationParameters(20.0, 18.0)
        else -> CalculationMethod.valueOf(name).parameters
    }

    companion object {
        /** The method used where [country] (ISO code) is; the Muslim World League's elsewhere. */
        fun forCountry(country: String): PrayerMethod = when (country.uppercase()) {
            "EG", "SD", "LY", "SY", "LB", "IQ" -> EGYPTIAN
            "SA", "YE" -> UMM_AL_QURA
            "AE" -> DUBAI
            "KW" -> KUWAIT
            "QA", "BH", "OM" -> QATAR
            "TR" -> TURKEY
            "PK", "IN", "BD", "AF" -> KARACHI
            "US", "CA" -> NORTH_AMERICA
            "SG", "MY", "ID", "BN" -> SINGAPORE
            else -> MUSLIM_WORLD_LEAGUE
        }

        fun of(name: String?): PrayerMethod? = entries.firstOrNull { it.name == name }
    }
}

/** One day's six times, in order Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha. */
data class DayTimes(val date: LocalDate, val times: List<Instant>) {
    operator fun get(i: Int): Instant = times[i]
}

object Salah {
    const val FAJR = 0
    const val SUNRISE = 1
    const val DHUHR = 2
    const val ASR = 3
    const val MAGHRIB = 4
    const val ISHA = 5

    /** The five prayers' index in [DayTimes] (sunrise isn't one). */
    val PRAYERS = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)

    val NAMES = listOf(R.string.fajr, R.string.sunrise, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha)

    /**
     * Sunrise among the counter's choices ([com.hazem.itqan.data.SalahSettings.countdownPrayers]): the five prayers are
     * 0..4 (their place in [PRAYERS]) and sunrise is 5.
     */
    const val SUNRISE_CHOICE = 5

    /** The counter's choices in the order of the day: Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha. */
    val COUNTER_CHOICES = listOf(0, SUNRISE_CHOICE, 1, 2, 3, 4)

    /** A choice's place in [DayTimes]: one of the five prayers, or sunrise. */
    fun timeIndex(p: Int): Int = if (p == SUNRISE_CHOICE) SUNRISE else PRAYERS[p]

    /** A choice's name: one of the five prayers, or sunrise. */
    fun nameOf(p: Int): Int = NAMES[timeIndex(p)]

    /**
     * The name of prayer [index] (its place in [DayTimes]) on [date], the day the prayer itself is on: Friday's Dhuhr is
     * Jumu'ah (Hazem, Jan 1). [short]: after a word that already says "prayer", or where the five names share a row. Only
     * the name changes; the time, the sound and the settings are Dhuhr's.
     */
    fun nameOn(index: Int, date: LocalDate, short: Boolean = false): Int =
        if (index == DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) { if (short) R.string.jumuah_short else R.string.jumuah } else NAMES[index]

    /** The Kaaba, for the qibla. */
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206

    fun method(s: SalahSettings): PrayerMethod = PrayerMethod.of(s.method) ?: PrayerMethod.forCountry(s.country)

    fun zone(s: SalahSettings): ZoneId =
        s.cityTz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    /**
     * The times for [date] at [lat],[lon]. [ramadan]: in Ramadan, Umm al-Qura puts Isha two hours after Maghrib
     * (instead of one and a half), as the Saudi calendar does.
     */
    fun times(lat: Double, lon: Double, date: LocalDate, method: PrayerMethod, hanafi: Boolean, adjust: List<Int> = List(6) { 0 }, ramadan: Boolean = false): DayTimes {
        val p = method.parameters()
        // Adhan adds a minute to Dhuhr for the Egyptian method; the Egyptian General Survey Authority's own timetable
        // (esa.gov.eg/praytimes.aspx) has no such minute: checked for 23 cities on 23 Dec 2026, Dhuhr matched in 21 of
        // 23 without it and in 1 of 23 with it.
        if (method == PrayerMethod.EGYPTIAN) p.methodAdjustments = PrayerAdjustments()
        p.madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI
        // Far north in summer the sun doesn't go 18° down, so Fajr and Isha come from a share of the night set by
        // their angles (as AlAdhan does). It changes nothing where the night is long enough.
        p.highLatitudeRule = HighLatitudeRule.TWILIGHT_ANGLE
        if (method == PrayerMethod.UMM_AL_QURA && ramadan) p.ishaInterval = 120
        val t = PrayerTimes(Coordinates(lat, lon), DateComponents(date.year, date.monthValue, date.dayOfMonth), p)
        // Adhan rounds each time to its minute but keeps the milliseconds of the moment it was worked out (its calendar
        // starts from "now" and never clears them), so two workings-out of the same prayer differed by a few milliseconds
        // and never compared equal. That kept the adhan from being set as an alarm clock while the counter showed (the
        // check that the alarm was the counter turning round failed), so a battery saver could delay it. Cut to the
        // second, every working-out of a prayer's time is the same instant (1.12.1).
        val list = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).mapIndexed { i, d ->
            d.toInstant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusSeconds(60L * (adjust.getOrNull(i) ?: 0))
        }
        return DayTimes(date, list)
    }

    /** The great-circle bearing from [lat],[lon] to the Kaaba, in degrees clockwise from true north (0..360). */
    fun qibla(lat: Double, lon: Double): Double {
        val phi = Math.toRadians(lat)
        val phiK = Math.toRadians(KAABA_LAT)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLon)
        val x = cos(phi) * Math.tan(phiK) - sin(phi) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** The great-circle distance to the Kaaba in km. */
    fun distanceKm(lat: Double, lon: Double): Double = Cities.distanceKm(lat, lon, KAABA_LAT, KAABA_LON)
}
