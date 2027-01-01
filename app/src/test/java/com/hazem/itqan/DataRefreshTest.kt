package com.hazem.itqan

import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.DataCatalog
import com.hazem.itqan.data.DataFiles
import com.hazem.itqan.data.DataItem
import com.hazem.itqan.data.DataRefresh
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Settings
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.update.AutoUpdate
import com.hazem.itqan.update.Releases
import java.io.File
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/** The catalogue of newer data, what may go in together, and when the app may update itself. */
class DataRefreshTest {
    private val sha = "a".repeat(64)
    private val place = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/x/"

    private fun json(url: String = place + "x-v3.db.gz", extra: String = "") =
        JSONObject("""{"version":3,"name":"x-v3.db","urls":["$url"],"gzBytes":10,"gzSha256":"$sha","bytes":20,"sha256":"$sha"$extra}""")

    private fun item(key: String, version: Int, with: Map<String, Int> = emptyMap()) =
        DataItem(key, 1, version, "$key-v$version.db", listOf(place), 0, "", 20, sha, with)

    /** The catalogue that goes out with this version: readable, every item for a part the app has and newer than its own. */
    @Test fun ourCatalogue() {
        val text = File("../data/catalog.json").readText()
        val c = DataCatalog.parse(text)
        assertEquals("an item was refused", JSONObject(text).getJSONObject("items").length(), c.items.size)
        assertTrue(DataRefresh.keys.containsAll(c.items.keys))
        for (i in c.items.values) assertTrue("${i.key}: unknown in 'with'", DataRefresh.keys.containsAll(i.with.keys))
        assertTrue(BuildConfig.VERSION_NAME.removeSuffix("-debug") !in c.stop)
        assertEquals("no test address in this build", "", BuildConfig.TEST_FEED)
    }

    @Test fun onlyFromOurRepository() {
        assertEquals(3, DataItem.parse("x", json(), DataCatalog.ALLOWED).version)
        for (bad in listOf(
            "https://example.com/x-v3.db.gz", "http://raw.githubusercontent.com/HazemMancy/itqan/x", "https://raw.githubusercontent.com/someone/itqan/x",
            "https://raw.githubusercontent.com/HazemMancy/itqan/../other/x",
        )) assertThrows(IllegalArgumentException::class.java) { DataItem.parse("x", json(bad), DataCatalog.ALLOWED) }
        assertThrows(IllegalArgumentException::class.java) { DataItem.parse("x", json().put("name", "../x.db"), DataCatalog.ALLOWED) }
        assertThrows(IllegalArgumentException::class.java) { DataItem.parse("x", json().put("sha256", "12"), DataCatalog.ALLOWED) }
    }

    /** One bad item doesn't take the others, or the stop list, with it. */
    @Test fun aBadItemAlone() {
        val c = DataCatalog.parse("""{"format":1,"app":{"waitHours":0,"stop":["v1.18.1"]},"items":{"a":${json()},"b":{"version":1}}}""")
        assertEquals(setOf("a"), c.items.keys)
        assertEquals(setOf("1.18.1"), c.stop)
        assertEquals(0, c.waitHours)
        assertThrows(IllegalArgumentException::class.java) { DataCatalog.parse("""{"format":2}""") }
        val back = DataItem.parse("a", c.items.getValue("a").toJson(), listOf(""))
        assertEquals(c.items.getValue("a"), back)
    }

    @Test fun schemaAndAppVersion() {
        assertTrue(DataCatalog.fits(item("a", 2), 1))
        assertFalse(DataCatalog.fits(item("a", 2), 2))
        assertFalse(DataCatalog.fits(item("a", 2).copy(minApp = "99.0.0"), 1))
        assertTrue(DataCatalog.fits(item("a", 2).copy(minApp = "1.18.0"), 1))
    }

    /** Parts that go with each other go in together or not at all; a part the reader doesn't have holds nothing back. */
    @Test fun together() {
        val hadith = item("hadith", 4, mapOf("isnad" to 10))
        val isnad = item("isnad", 10, mapOf("hadith" to 4))
        val phone = mapOf("hadith" to 3, "isnad" to 9)
        assertEquals(emptySet<String>(), DataRefresh.together(mapOf("hadith" to hadith), phone::get))
        assertEquals(setOf("hadith", "isnad"), DataRefresh.together(mapOf("hadith" to hadith, "isnad" to isnad), phone::get))
        assertEquals(setOf("hadith"), DataRefresh.together(mapOf("hadith" to hadith), mapOf("hadith" to 3)::get))
        // A third that waits for something else doesn't hold them, and what waits for it waits too.
        val c = item("c", 2, mapOf("d" to 5))
        val e = item("e", 2, mapOf("c" to 2))
        assertEquals(setOf("hadith", "isnad"), DataRefresh.together(
            mapOf("hadith" to hadith, "isnad" to isnad, "c" to c, "e" to e), (phone + mapOf("c" to 1, "d" to 4, "e" to 1))::get))
    }

    /** A file in the app that changed without its version going up would be hidden by a newer copy from the repository. */
    @Test fun filesKeepTheirVersions() {
        for (f in DataFiles.ALL) {
            val got = MessageDigest.getInstance("SHA-256").digest(File("src/main/assets/${f.path}").readBytes()).joinToString("") { "%02x".format(it) }
            assertEquals("${f.path} changed: raise its version in DataFiles and put its new SHA-256 there", f.sha256, got)
        }
    }

    private val cairo = SalahSettings(lat = 30.0444, lon = 31.2357, country = "EG", cityTz = "Africa/Cairo")
    private val zone = ZoneId.of("Africa/Cairo")

    /** Never from a quarter of an hour before an adhan, counter or reminder to ten minutes after it. */
    @Test fun neverNearAnAdhan() {
        val day = LocalDate.of(2027, 1, 2)
        val data = AppData(settings = Settings(salah = cairo.copy(prayerAlerts = true, alertPrayers = (0..4).toSet(), countdown = false, dhikr = true, afterPrayer = false, morningEvening = false, sleep = false, wird = false)))
        val t = Salah.times(30.0444, 31.2357, day, Salah.method(cairo), false)
        for (i in Salah.PRAYERS) {
            for (m in listOf(-14L, -1L, 0L, 5L, 9L)) assertTrue("$i $m", AutoUpdate.nearAlarm(data, t[i].plus(Duration.ofMinutes(m)), zone) { false })
            for (m in listOf(-16L, 11L, 30L)) assertFalse("$i $m", AutoUpdate.nearAlarm(data, t[i].plus(Duration.ofMinutes(m)), zone) { false })
        }
    }

    /** Friday's Dhuhr is Jumu'ah, by the day the prayer is on. */
    @Test fun fridaysDhuhr() {
        val friday = LocalDate.of(2027, 1, 1)
        assertEquals(R.string.jumuah, Salah.nameOn(Salah.DHUHR, friday))
        assertEquals(R.string.jumuah_short, Salah.nameOn(Salah.DHUHR, friday, short = true))
        for (d in 1L..6L) assertEquals(R.string.dhuhr, Salah.nameOn(Salah.DHUHR, friday.plusDays(d)))
        assertEquals(R.string.jumuah, Salah.nameOn(Salah.DHUHR, friday.plusDays(7)))
        for (i in listOf(Salah.FAJR, Salah.SUNRISE, Salah.ASR, Salah.MAGHRIB, Salah.ISHA)) assertEquals(Salah.NAMES[i], Salah.nameOn(i, friday))
        // The next prayer from Thursday night on is Friday's: its own date names it, whatever today is where the phone is.
        val night = friday.minusDays(1).atTime(23, 30).atZone(zone).toInstant()
        val (fajr, at) = Events.nextPrayer(cairo, night)!!
        assertEquals(0, fajr)
        val (p, noon) = Events.nextPrayer(cairo, at)!!
        assertEquals(R.string.jumuah, Salah.nameOn(Salah.PRAYERS[p], noon.atZone(zone).toLocalDate()))
    }

    @Test fun whenItWasPublished() {
        val r = Releases.parse(JSONObject("""{"tag_name":"v1.18.1","published_at":"2027-01-02T10:00:00Z","assets":[{"name":"a.apk","browser_download_url":"u"}]}"""))!!
        assertEquals(java.time.Instant.parse("2027-01-02T10:00:00Z").toEpochMilli(), r.publishedAt)
    }
}
