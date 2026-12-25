package com.hazem.itqan

import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.ADHAN_ON_199
import com.hazem.itqan.data.ADHAN_ON_1120
import com.hazem.itqan.data.ADHAN_SOUNDS
import com.hazem.itqan.data.FAJR_V1_1150
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
import com.hazem.itqan.salah.Adhans
import com.hazem.itqan.salah.Cities
import com.hazem.itqan.salah.EventKind
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.PrayerMethod
import com.hazem.itqan.salah.Salah
import java.io.File
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SalahTest {
    private val cairoZone = ZoneId.of("Africa/Cairo")

    private fun hm(i: java.time.Instant, zone: ZoneId): LocalTime = i.atZone(zone).toLocalTime().withSecond(0).withNano(0)

    private fun near(expected: String, actual: LocalTime, minutes: Int = 1) {
        val e = LocalTime.parse(expected)
        val gap = abs(Duration.between(e, actual).toMinutes())
        assertTrue("expected $expected, got $actual", gap <= minutes || gap >= 24 * 60 - minutes)
    }

    @Test fun prayerTimesAreTheSameInstantEachTime() {
        // 1.12.1: Adhan kept the milliseconds of "now" in each time, so two workings-out never compared equal.
        val d = LocalDate.of(2026, 12, 24)
        val a = Salah.times(30.0444, 31.2357, d, PrayerMethod.EGYPTIAN, false)
        Thread.sleep(7)
        val b = Salah.times(30.0444, 31.2357, d, PrayerMethod.EGYPTIAN, false)
        for (i in 0 until 6) {
            assertEquals(a[i], b[i])
            assertEquals(0, a[i].nano)
            assertEquals(0L, a[i].epochSecond % 60)
        }
    }

    @Test fun qiblaBearings() {
        // Published great-circle qibla bearings: Cairo about 136.1°, London 119.0°, Jakarta 295.1°, New York 58.5°.
        assertEquals(136.1, Salah.qibla(30.0444, 31.2357), 0.3)
        assertEquals(119.0, Salah.qibla(51.5072, -0.1276), 0.3)
        assertEquals(295.1, Salah.qibla(-6.2088, 106.8456), 0.3)
        assertEquals(58.5, Salah.qibla(40.7128, -74.0060), 0.3)
        assertEquals(1290.0, Salah.distanceKm(30.0444, 31.2357), 20.0)
    }

    @Test fun methodFollowsCountry() {
        assertEquals(PrayerMethod.EGYPTIAN, PrayerMethod.forCountry("EG"))
        assertEquals(PrayerMethod.UMM_AL_QURA, PrayerMethod.forCountry("sa"))
        assertEquals(PrayerMethod.TURKEY, PrayerMethod.forCountry("TR"))
        assertEquals(PrayerMethod.MUSLIM_WORLD_LEAGUE, PrayerMethod.forCountry("GB"))
        assertEquals(PrayerMethod.MUSLIM_WORLD_LEAGUE, PrayerMethod.forCountry(""))
        assertEquals(PrayerMethod.UMM_AL_QURA, Salah.method(SalahSettings(country = "EG", method = "UMM_AL_QURA")))
        PrayerMethod.entries.forEach { it.parameters() } // every method builds
    }

    @Test fun cairoTimesMatchAlAdhan() {
        // AlAdhan, Egyptian General Authority of Survey, Cairo, 14 Dec 2026 (prayer-check.yml).
        val t = Salah.times(30.0444, 31.2357, LocalDate.of(2026, 12, 14), PrayerMethod.EGYPTIAN, false)
        listOf("05:10", "06:43", "11:50", "14:38", "16:57", "18:20").forEachIndexed { i, e -> near(e, hm(t[i], cairoZone)) }
    }

    @Test fun egyptDhuhrAsTheSurveyAuthority() {
        // The Egyptian General Survey Authority's own timetable (esa.gov.eg/praytimes.aspx), 23 Dec 2026: Cairo
        // 5:15 6:48 11:54 2:42 5:00 6:23, Aswan 5:00 6:28 11:47 2:47 5:07 6:26. Dhuhr has no extra minute.
        val c = Salah.times(30.0444, 31.2357, LocalDate.of(2026, 12, 23), PrayerMethod.EGYPTIAN, false)
        assertEquals(LocalTime.of(11, 54), hm(c[Salah.DHUHR], cairoZone))
        listOf("05:15", "06:48", "11:54", "14:42", "17:00", "18:23").forEachIndexed { i, e -> near(e, hm(c[i], cairoZone)) }
        val a = Salah.times(24.0889, 32.8998, LocalDate.of(2026, 12, 23), PrayerMethod.EGYPTIAN, false)
        assertEquals(LocalTime.of(11, 47), hm(a[Salah.DHUHR], cairoZone))
        listOf("05:00", "06:28", "11:47", "14:47", "17:07", "18:26").forEachIndexed { i, e -> near(e, hm(a[i], cairoZone)) }
    }

    @Test fun istanbulMatchesDiyanet() {
        val t = Salah.times(41.0082, 28.9784, LocalDate.of(2026, 12, 14), PrayerMethod.TURKEY, false)
        listOf("06:42", "08:14", "13:04", "15:23", "17:43", "19:10").forEachIndexed { i, e -> near(e, hm(t[i], ZoneId.of("Europe/Istanbul"))) }
    }

    @Test fun londonSummerUsesTwilightAngle() {
        // In June the sun never goes 18° down in London: AlAdhan gives Fajr 02:31 and Isha 23:27 by the angle rule.
        val t = Salah.times(51.5072, -0.1276, LocalDate.of(2027, 6, 21), PrayerMethod.MUSLIM_WORLD_LEAGUE, false)
        val z = ZoneId.of("Europe/London")
        near("02:31", hm(t[Salah.FAJR], z), 2)
        near("23:27", hm(t[Salah.ISHA], z), 2)
    }

    @Test fun ummAlQuraRamadanIsha() {
        val d = LocalDate.of(2027, 2, 20)
        val normal = Salah.times(21.4225, 39.8262, d, PrayerMethod.UMM_AL_QURA, false)
        val ramadan = Salah.times(21.4225, 39.8262, d, PrayerMethod.UMM_AL_QURA, false, ramadan = true)
        assertEquals(90, Duration.between(normal[Salah.MAGHRIB], normal[Salah.ISHA]).toMinutes())
        assertEquals(120, Duration.between(ramadan[Salah.MAGHRIB], ramadan[Salah.ISHA]).toMinutes())
    }

    @Test fun adjustAndHanafi() {
        val d = LocalDate.of(2026, 12, 14)
        val base = Salah.times(30.0444, 31.2357, d, PrayerMethod.EGYPTIAN, false)
        val moved = Salah.times(30.0444, 31.2357, d, PrayerMethod.EGYPTIAN, false, listOf(0, 0, 0, 0, 3, -2))
        assertEquals(3, Duration.between(base[Salah.MAGHRIB], moved[Salah.MAGHRIB]).toMinutes())
        assertEquals(-2, Duration.between(base[Salah.ISHA], moved[Salah.ISHA]).toMinutes())
        val hanafi = Salah.times(30.0444, 31.2357, d, PrayerMethod.EGYPTIAN, true)
        assertTrue(hanafi[Salah.ASR].isAfter(base[Salah.ASR].plusSeconds(20 * 60)))
    }

    // Every reminder off, so each test turns on only what it checks (from 1.9.8 three are on by default).
    private val cairo = SalahSettings(
        lat = 30.0444, lon = 31.2357, place = "القاهرة", country = "EG", cityTz = "Africa/Cairo",
        prayerAlerts = false, countdown = false, dhikr = false,
    )
    private val noon = ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, ZoneId.of("Africa/Cairo")).toInstant()

    @Test fun nothingOnMeansNoAlarm() {
        assertTrue(Events.upcoming(cairo, noon, widget = false, localZone = cairoZone).isEmpty())
        assertTrue(Events.upcoming(SalahSettings(dhikr = false), noon, widget = false, localZone = cairoZone).isEmpty())
    }

    @Test fun remindersPerDay() {
        val day = { s: SalahSettings, widget: Boolean ->
            Events.upcoming(s, noon, widget, cairoZone).count { it.at.isBefore(noon.plus(Duration.ofDays(1))) }
        }
        assertEquals(5, day(cairo.copy(prayerAlerts = true), false))
        assertEquals(3, day(cairo.copy(prayerAlerts = true, alertPrayers = setOf(0, 2, 4)), false))
        val all = cairo.copy(prayerAlerts = true, afterPrayer = true, morningEvening = true, sleep = true, dhikr = true, dhikrMinutes = 180, wird = true)
        // 5 prayers, 5 after-prayer, morning, evening, sleep, wird, and a dhikr every 3 hours from 8:00 to 22:00 (8, 11, 14, 17, 20).
        assertEquals(19, day(all, false))
        // The widget alone: its refresh at each of the six times and at midnight.
        assertEquals(7, day(cairo, true))
        // Sorted, and all in the future.
        val list = Events.upcoming(all, noon, false, cairoZone)
        assertTrue(list.zipWithNext().all { (a, b) -> !a.at.isAfter(b.at) })
        assertTrue(list.all { it.at.isAfter(noon) })
        // The first is Dhuhr's after-prayer reminder (Dhuhr 11:51 + 15) or Asr at 14:38: after-prayer 12:06 comes first.
        assertEquals(EventKind.AFTER_PRAYER, list.first().kind)
    }

    @Test fun nextPrayer() {
        val (p, at) = Events.nextPrayer(cairo, noon)!!
        assertEquals(2, p) // Asr, the third of the five
        near("14:38", hm(at, cairoZone))
        val night = ZonedDateTime.of(2026, 12, 14, 23, 0, 0, 0, cairoZone).toInstant()
        assertEquals(0, Events.nextPrayer(cairo, night)!!.first) // tomorrow's Fajr
    }

    @Test fun settingsRoundTrip() {
        val s = cairo.copy(method = "UMM_AL_QURA", hanafi = true, adjust = listOf(1, 0, 2, 0, 3, 0), prayerAlerts = true,
            alertPrayers = setOf(0, 4), sleep = true, sleepHour = 23, sleepMinute = 15, wird = true, wirdMinutes = 30)
        val back = Store.decode(Store.encode(AppData(settings = Settings(salah = s)))).settings.salah
        assertEquals(s, back)
        assertEquals(SalahSettings(), Store.decode(Store.encode(AppData())).settings.salah)
        val sounds = cairo.copy(
            sounds = listOf("vibrate", "ringtone:content://media/internal/audio/media/12", "file:content://x/y%20z.mp3", "silent", "default"),
            adhanWhenSilent = true, countdown = true, countdownPrayers = setOf(1, 3), countdownBefore = 45, countdownAfter = 10,
        )
        assertEquals(sounds, Store.decode(Store.encode(AppData(settings = Settings(salah = sounds)))).settings.salah)
        // 1.9.9: settings saved before it get Itqan's two adhans once, whatever sound was chosen; after that the choice stays.
        val old = Store.encodeSalah(sounds).apply { remove(ADHAN_ON_199) }
        assertEquals(ADHAN_SOUNDS, Store.decodeSalah(old).sounds)
        assertEquals(listOf("adhan:fajr-v1", "adhan:salawat-v2", "adhan:salawat-v2", "adhan:salawat-v2", "adhan:salawat-v2"), ADHAN_SOUNDS)
        assertEquals(ADHAN_SOUNDS, SalahSettings().sounds)
    }

    @Test fun newAdhansOnceIn1120() {
        val v1 = List(5) { if (it == 0) "adhan:fajr-v1" else "adhan:salawat-v1" }
        val mine = "file:file:///data/user/0/com.hazem.itqan/files/adhan/mine/my.mp3"
        // Settings as 1.11.0 saved them (no 1.12.0 mark).
        fun saved1110(s: SalahSettings) = Store.encodeSalah(s).apply { remove(ADHAN_ON_1120); remove("soundsBefore") }
        // Itqan's earlier adhans: the new ones take their place; nothing to restore (the earlier ones stay in the list).
        Store.decodeSalah(saved1110(cairo.copy(sounds = v1))).let { assertEquals(ADHAN_SOUNDS, it.sounds); assertEquals(null, it.soundsBefore) }
        // The reader's own adhan: replaced once, and kept to restore.
        val own = listOf(mine, "adhan:salawat-v1", "vibrate", "default", "ringtone:content://media/internal/audio/media/12")
        val switched = Store.decodeSalah(saved1110(cairo.copy(sounds = own, alertPrayers = setOf(0, 1, 3), prayerAlerts = false)))
        assertEquals(listOf("adhan:fajr-v1", "adhan:salawat-v2", "vibrate", "default", "ringtone:content://media/internal/audio/media/12"), switched.sounds)
        assertEquals(own, switched.soundsBefore)
        // Alerts that were off, or prayers left out, stay as they were; only the sound changes.
        assertEquals(false, switched.prayerAlerts)
        assertEquals(setOf(0, 1, 3), switched.alertPrayers)
        // Saved again (the next launch, the next update): no second switch, and the reader's later choice stands.
        assertEquals(switched, Store.decodeSalah(Store.encodeSalah(switched)))
        val later = switched.copy(sounds = listOf(mine, mine, "adhan:salawat-v1", "silent", "default"), soundsBefore = null)
        assertEquals(later, Store.decodeSalah(Store.encodeSalah(later)))
        // A backup from before 1.12.0 restores with the adhans it was saved with.
        val backup = Store.backup(AppData(settings = Settings(salah = cairo.copy(sounds = own))), "1.11.0")
        val b = JSONObject(backup).apply { getJSONObject("data").getJSONObject("settings").getJSONObject("salah").remove(ADHAN_ON_1120) }
        assertEquals(own, Store.restore(b.toString(), AppData())!!.settings.salah.sounds)
        // A new install starts on the new adhans.
        assertEquals(ADHAN_SOUNDS, AppData().settings.salah.sounds)
        // "All prayers" with an adhan: the other kind of prayer gets its default.
        assertEquals("adhan:salawat-v2", Adhans.fitFor("adhan:fajr-v1", fajr = false))
        assertEquals("adhan:fajr-v1", Adhans.fitFor("adhan:salawat-v2", fajr = true))
    }

    @Test fun fajrV1BackOnceIn1150() {
        // Settings as 1.12.0 to 1.14 saved them (no 1.15.0 mark): Fajr on fajr-v2 moves to fajr-v1, the default again.
        fun saved114(s: SalahSettings) = Store.encodeSalah(s).apply { remove(FAJR_V1_1150) }
        val v2 = List(5) { if (it == 0) "adhan:fajr-v2" else "adhan:salawat-v2" }
        val moved = Store.decodeSalah(saved114(cairo.copy(sounds = v2, alertPrayers = setOf(1, 2), prayerAlerts = false)))
        assertEquals(ADHAN_SOUNDS, moved.sounds)
        assertEquals("adhan:fajr-v1", moved.sounds[0])
        // Alerts that were off stay off.
        assertEquals(false, moved.prayerAlerts)
        assertEquals(setOf(1, 2), moved.alertPrayers)
        // Any other sound for Fajr is kept: the reader's own adhan, the phone's sound, a ringtone, vibration, silence.
        for (other in listOf("file:file:///data/user/0/com.hazem.itqan/files/adhan/mine/my.mp3", "default", "ringtone:content://media/internal/audio/media/12", "vibrate", "silent", "adhan:fajr-v1")) {
            val kept = Store.decodeSalah(saved114(cairo.copy(sounds = listOf(other) + v2.drop(1))))
            assertEquals(other, kept.sounds[0])
        }
        // Once only: fajr-v2 chosen from 1.15.0 on stays.
        assertEquals(v2, Store.decodeSalah(Store.encodeSalah(cairo.copy(sounds = v2))).sounds)
        assertEquals(moved, Store.decodeSalah(Store.encodeSalah(moved)))
        // A restored backup never moves.
        val backup = Store.backup(AppData(settings = Settings(salah = cairo.copy(sounds = v2))), "1.14.1")
        val b = JSONObject(backup).apply { getJSONObject("data").getJSONObject("settings").getJSONObject("salah").remove(FAJR_V1_1150) }
        assertEquals(v2, Store.restore(b.toString(), AppData())!!.settings.salah.sounds)
        // A new install starts on fajr-v1 and salawat-v2.
        assertEquals(ADHAN_SOUNDS, AppData().settings.salah.sounds)
        // "All prayers" with any built-in adhan gives Fajr fajr-v1 and the others salawat-v2 by default.
        assertEquals(ADHAN_SOUNDS, List(5) { q -> Adhans.fitFor("adhan:fajr-v1", q == 0) })
        assertEquals(ADHAN_SOUNDS, List(5) { q -> Adhans.fitFor("adhan:salawat-v2", q == 0) })
        assertEquals("adhan:fajr-v2", Adhans.fitFor("adhan:fajr-v2", fajr = true))
        assertEquals("adhan:salawat-v1", Adhans.fitFor("adhan:salawat-v1", fajr = false))
    }

    @Test fun placeNameFollowsLanguage() {
        // A place set from English kept "Cairo" in the Arabic screens before 1.9.6.
        val both = cairo.copy(place = "Cairo", placeAr = "القاهرة", placeEn = "Cairo")
        assertEquals("القاهرة", both.placeName(true))
        assertEquals("Cairo", both.placeName(false))
        assertEquals(both, Store.decode(Store.encode(AppData(settings = Settings(salah = both)))).settings.salah)
        // A place saved before 1.9.6 shows as it was saved until the prayer screen fills in both names.
        assertEquals("القاهرة", cairo.placeName(false))
    }

    @Test fun prayerCounter() {
        val at = { h: Int, m: Int -> ZonedDateTime.of(2026, 12, 14, h, m, 0, 0, cairoZone).toInstant() }
        assertEquals(null, Events.counterNow(cairo, noon)) // off
        val on = cairo.copy(countdown = true)
        // Dhuhr 11:51, Asr 14:38: at noon Dhuhr counts up, at 14:20 Asr counts down, at 13:00 nothing shows.
        Events.counterNow(on, noon)!!.let { (p, t, up) -> assertEquals(1, p); near("11:51", hm(t, cairoZone)); assertTrue(up) }
        Events.counterNow(on, at(14, 20))!!.let { (p, t, up) -> assertEquals(2, p); near("14:38", hm(t, cairoZone)); assertTrue(!up) }
        assertEquals(null, Events.counterNow(on, at(13, 0)))
        assertEquals(null, Events.counterNow(on.copy(countdownPrayers = setOf(0, 3, 4)), at(14, 20)))
        // Before dawn: nothing at 04:30, and Fajr (05:10) counting down from 04:40.
        assertEquals(null, Events.counterNow(on, at(4, 30)))
        Events.counterNow(on, at(4, 50))!!.let { (p, _, up) -> assertEquals(0, p); assertTrue(!up) }
        // The alarm wakes at the start, at the adhan and at the end of each counter.
        val counters = Events.upcoming(on, noon, false, cairoZone).filter { it.kind == EventKind.COUNTER && it.at.isBefore(at(23, 59)) }
        assertEquals(1 + 3 * 3, counters.size) // Dhuhr's end at 12:21, then Asr, Maghrib and Isha
    }

    @Test fun sunriseCounter() {
        val at = { h: Int, m: Int -> ZonedDateTime.of(2026, 12, 14, h, m, 0, 0, cairoZone).toInstant() }
        val on = cairo.copy(countdown = true)
        // Sunrise (06:43) is off unless chosen: nothing shows between Fajr's end (05:40) and Dhuhr's start.
        assertEquals(null, Events.counterNow(on, at(6, 30)))
        assertTrue(Events.upcoming(on, at(5, 0), false, cairoZone).none { it.kind == EventKind.SUNRISE || it.prayer == Salah.SUNRISE_CHOICE })
        val sun = on.copy(countdownPrayers = setOf(0, 1, 2, 3, 4, Salah.SUNRISE_CHOICE))
        Events.counterNow(sun, at(6, 30))!!.let { (p, t, up) -> assertEquals(Salah.SUNRISE_CHOICE, p); near("06:43", hm(t, cairoZone)); assertTrue(!up) }
        Events.counterNow(sun, at(7, 0))!!.let { (p, _, up) -> assertEquals(Salah.SUNRISE_CHOICE, p); assertTrue(up) }
        assertEquals(null, Events.counterNow(sun, at(7, 20)))
        // The alarm wakes at the counter's start, at sunrise (with the sunrise alert) and at its end.
        val morning = Events.upcoming(sun, at(5, 50), false, cairoZone).filter { it.at.isBefore(at(7, 30)) }
        assertEquals(3, morning.count { it.kind == EventKind.COUNTER && it.prayer == Salah.SUNRISE_CHOICE })
        assertEquals(1, morning.count { it.kind == EventKind.SUNRISE })
        near("06:43", hm(morning.first { it.kind == EventKind.SUNRISE }.at, cairoZone))
        assertEquals(R.string.sunrise, Salah.nameOf(Salah.SUNRISE_CHOICE))
        assertEquals(R.string.dhuhr, Salah.nameOf(1))
        // Sunrise and its alert sound are kept in the settings file.
        val soft = sun.copy(sunriseSound = "soft")
        assertEquals(soft, Store.decode(Store.encode(AppData(settings = Settings(salah = soft)))).settings.salah)
        assertEquals("vibrate", SalahSettings().sunriseSound)
    }

    @Test fun tashkeelSettingsKept() {
        // The model choice and the notice, once read, survive a restart (they weren't saved in the first 1.9.8 build).
        val s = Settings(harakatModel = "hisn", harakatNoticeSeen = true)
        val back = Store.decode(Store.encode(AppData(settings = s))).settings
        assertEquals("hisn", back.harakatModel)
        assertTrue(back.harakatNoticeSeen)
        val fresh = Store.decode(Store.encode(AppData())).settings
        assertEquals("aio", fresh.harakatModel)
        assertTrue(!fresh.harakatNoticeSeen)
        // From 1.15.0 the new model is the default: "itqan" saved by an earlier version (the old default) moves to it once,
        // "itqan" chosen from 1.15.0 on stays, and "hisn" always stays.
        val older = Store.encode(AppData(settings = Settings(harakatModel = "itqan")))
        older.getJSONObject("settings").remove("harakatAio115")
        assertEquals("aio", Store.decode(older).settings.harakatModel)
        assertEquals("itqan", Store.decode(Store.encode(AppData(settings = Settings(harakatModel = "itqan")))).settings.harakatModel)
        val olderHisn = Store.encode(AppData(settings = Settings(harakatModel = "hisn")))
        olderHisn.getJSONObject("settings").remove("harakatAio115")
        assertEquals("hisn", Store.decode(olderHisn).settings.harakatModel)
    }

    @Test fun adhansPerPrayer() {
        assertEquals(listOf("fajr-v1", "fajr-v2"), Adhans.forPrayer(true).map { it.id })
        assertEquals(listOf("salawat-v2", "salawat-v1"), Adhans.forPrayer(false).map { it.id })
        assertEquals("adhan:salawat-v2", Adhans.fitFor("adhan:fajr-v1", fajr = false))
        assertEquals("adhan:fajr-v1", Adhans.fitFor("adhan:salawat-v1", fajr = true))
        assertEquals("adhan:fajr-v1", Adhans.fitFor("adhan:fajr-v1", fajr = true))
        assertEquals("vibrate", Adhans.fitFor("vibrate", fajr = false))
        assertTrue(Adhans.ALL.all { a -> a.url.startsWith("https://raw.githubusercontent.com/HazemMancy/itqan/resources/adhan/" + a.id.substringAfterLast('-') + "/") && a.sha256.length == 64 && a.bytes > 0 })
    }

    @Test fun adhkarAsset() {
        val groups = Adhkar.parse(File("src/main/assets/adhkar/adhkar.json").readText())
        val chapters = groups.flatMap { it.chapters }
        assertEquals(133, chapters.size)
        assertEquals(301, chapters.sumOf { it.items.size })
        assertTrue(chapters.all { c -> c.items.all { it.ref.isNotBlank() && it.text.isNotBlank() } })
        assertEquals(chapters.size, chapters.map { it.id }.toSet().size)
        listOf(Adhkar.MORNING, Adhkar.EVENING, Adhkar.SLEEP, Adhkar.WAKING, Adhkar.AFTER_PRAYER).forEach { id ->
            assertNotNull(id, chapters.firstOrNull { it.id == id })
        }
        // The dhikr reminder: the seven adhkar chosen for 1.9.8, word for word once the tashkeel is taken off.
        val plain = Adhkar.REMINDERS.map { it.replace(Regex("[\u064B-\u0652\u0670]"), "") }
        assertEquals(
            listOf(
                "الله أكبر", "لا إله إلا الله", "الحمد لله", "سبحان الله", "سبحان الله وبحمده، سبحان الله العظيم",
                "لا حول ولا قوة إلا بالله", "اللهم صل وسلم وبارك على نبينا محمد",
            ),
            plain,
        )
    }

    @Test fun citiesAsset() {
        val all = File("src/main/assets/salah/cities.tsv").readLines().mapNotNull(Cities::parse)
        assertTrue(all.size > 13000)
        assertEquals("Cairo", Cities.nearest(all, 30.05, 31.24)?.name) // Bulaq, a district, is a little nearer
        assertEquals("Cairo", Cities.nearest(all, 30.0444, 31.2357)?.name) // Tahrir Square
        assertEquals("Giza", Cities.nearest(all, 30.0094, 31.2086)?.name)
        assertEquals("Alexandria", Cities.nearest(all, 31.20, 29.92)?.name)
        assertEquals(null, Cities.nearest(all, 0.0, -30.0)) // mid-Atlantic
        assertEquals("Cairo", Cities.search(all, "القاهره").first().name)
        assertEquals("Cairo", Cities.search(all, "cairo").first().name)
        assertEquals("Alexandria", Cities.search(all, "اسكندريه").first().name)
        assertEquals("Makkah", Cities.search(all, "مكه").first().name)
        // 1.12.0: every governorate's seat, found by the governorate's name too, and spellings with or without hamza or space.
        assertEquals("Alexandria", Cities.search(all, "الاسكندرية", "EG").first().name)
        assertEquals("Al Mansurah", Cities.search(all, "المنصورة", "EG").first().name)
        assertEquals("Al Khārjah", Cities.search(all, "الوادي الجديد", "EG").first().name)
        assertEquals("Marsá Maţrūḩ", Cities.search(all, "مطروح", "EG").first().name)
        assertEquals("As Sallūm", Cities.search(all, "السلوم", "EG").first().name)
        assertEquals("Sharm el-Sheikh", Cities.search(all, "شرم الشيخ").first().name)
        assertEquals("Buraydah", Cities.search(all, "القصيم", "SA").first().name)
        assertEquals("Abu Dhabi", Cities.search(all, "ابو ظبي").first().name)
        assertEquals("Dubai", Cities.search(all, "دبي").first().name)
        assertEquals("Basrah", Cities.search(all, "البصرة").first().name)
        assertEquals("Cairo", Cities.search(all, "مصر", countryNames = { cc -> if (cc == "EG") listOf("مصر", "Egypt") else emptyList() }).first().name)
        // With nothing typed: the reader's country first, its capital first, then every governorate seat; then the
        // Arab countries.
        val groups = Cities.byCountry(all, "EG")
        assertEquals("EG", groups[0].first)
        assertEquals("Cairo", groups[0].second.first().name)
        assertEquals(27, groups[0].second.count { it.seat })
        assertTrue(groups[0].second.take(27).all { it.seat })
        assertTrue(groups.take(22).all { it.first in Cities.ARAB })
        // The Arabic names the old list had wrong.
        val ar = all.associateBy({ it.name to it.country }, { it.arabic })
        assertEquals("الجزائر", ar["Algiers" to "DZ"])
        assertEquals("الخرطوم", ar["Khartoum" to "SD"])
        assertEquals("دمشق", ar["Damascus" to "SY"])
        assertEquals("عمّان", ar["Amman" to "JO"])
        assertEquals("طرابلس", ar["Tripoli" to "LY"])
    }

    @Test fun notificationsOnFrom198() {
        // A new install: the prayer alert, the counter and the dhikr reminder are on; the others are off.
        val fresh = SalahSettings()
        assertTrue(fresh.prayerAlerts && fresh.countdown && fresh.dhikr)
        assertTrue(!fresh.afterPrayer && !fresh.morningEvening && !fresh.sleep && !fresh.wird)
        assertEquals(60, fresh.dhikrMinutes)
        // Settings saved by 1.9.7 with all three off, no prayer chosen for the alert, and a 3-hour dhikr: all three
        // come on once, with the five prayers; the other choices stay as they were.
        val old = org.json.JSONObject(
            """{"lat":30.0444,"lon":31.2357,"prayerAlerts":false,"alertPrayers":[],"countdown":false,"countdownPrayers":[5],""" +
                """"dhikr":false,"dhikrHours":3,"sleep":true,"countdownBefore":20}""",
        )
        val up = Store.decodeSalah(old)
        assertTrue(up.prayerAlerts && up.countdown && up.dhikr && up.sleep)
        assertEquals(setOf(0, 1, 2, 3, 4), up.alertPrayers)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), up.countdownPrayers)
        assertEquals(20, up.countdownBefore)
        assertEquals(60, up.dhikrMinutes) // the reminder was off, so the new default
        // A reader who had the dhikr on every 3 hours keeps that.
        assertEquals(180, Store.decodeSalah(org.json.JSONObject("""{"dhikr":true,"dhikrHours":3}""")).dhikrMinutes)
        // Once saved by 1.9.8, a reminder the reader turns off stays off.
        val off = up.copy(prayerAlerts = false, countdown = false, dhikr = false, dhikrMinutes = 30)
        assertEquals(off, Store.decodeSalah(Store.encodeSalah(off)))
        // Only the offered gaps are kept.
        assertEquals(30, Store.decodeSalah(org.json.JSONObject("""{"notifOn198":true,"dhikrMinutes":5}""")).dhikrMinutes)
    }

    @Test fun dhikrEveryHalfHour() {
        val s = cairo.copy(dhikr = true, dhikrMinutes = 30)
        val morning = ZonedDateTime.of(2026, 12, 14, 7, 0, 0, 0, cairoZone).toInstant()
        val today = Events.upcoming(s, morning, false, cairoZone).filter { it.at.isBefore(morning.plus(Duration.ofHours(17))) }
        // 8:00, 8:30 ... 22:00: 29 a day, none after 22:00.
        assertEquals(29, today.count { it.kind == EventKind.DHIKR })
        assertEquals(LocalTime.of(22, 0), today.last { it.kind == EventKind.DHIKR }.at.atZone(cairoZone).toLocalTime())
    }
}
