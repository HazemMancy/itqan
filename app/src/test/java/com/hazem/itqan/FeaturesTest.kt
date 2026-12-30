package com.hazem.itqan

import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.AyahStat
import com.hazem.itqan.data.Goal
import com.hazem.itqan.data.GoalPlan
import com.hazem.itqan.data.MistakeReview
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Streaks
import com.hazem.itqan.data.ThemeMode
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.Palette
import androidx.compose.ui.graphics.luminance
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class FeaturesTest {
    companion object {
        lateinit var quran: Quran

        @JvmStatic
        @BeforeClass
        fun load() {
            quran = File("src/main/assets/${Quran.ASSET}").bufferedReader().useLines { Quran.parse(it) }
        }
    }

    @Test fun mushafPagesCoverEveryAyahOnce() {
        assertEquals(Mushaf.PAGES, Mushaf.PAGE_STARTS.size)
        assertEquals(240, Mushaf.QUARTER_STARTS.size)
        var count = 0
        var prev: Pair<Int, Int>? = null
        for (page in 1..Mushaf.PAGES) {
            val ayahs = Mushaf.ayahsOn(quran, page)
            assertTrue("page $page is empty", ayahs.isNotEmpty())
            for (a in ayahs) {
                assertEquals(page, Mushaf.pageOf(a.surah, a.number))
                prev?.let { p ->
                    val next = if (p.second < quran.surah(p.first).ayahCount) p.first to p.second + 1 else p.first + 1 to 1
                    assertEquals(next, a.surah to a.number)
                }
                prev = a.surah to a.number
                count++
            }
        }
        assertEquals(6236, count)
    }

    @Test fun knownPages() {
        assertEquals((1..7).map { 1 to it }, Mushaf.ayahsOn(quran, 1).map { it.surah to it.number })
        assertEquals((1..5).map { 2 to it }, Mushaf.ayahsOn(quran, 2).map { it.surah to it.number })
        val last = Mushaf.ayahsOn(quran, 604)
        assertEquals(112 to 1, last.first().surah to last.first().number)
        assertEquals(114 to 6, last.last().surah to last.last().number)
        assertEquals(582, Mushaf.pageOf(78, 1)) // Juz 'Amma
        assertEquals(1, Mushaf.quarterOf(1, 1))
        assertEquals(240, Mushaf.quarterOf(114, 6))
    }

    @Test fun globalAyahNumbers() {
        assertEquals(1, AyahPlayer.globalNumber(quran, AyahRef(1, 1)))
        assertEquals(8, AyahPlayer.globalNumber(quran, AyahRef(2, 1)))
        assertEquals(262, AyahPlayer.globalNumber(quran, AyahRef(2, 255)))
        assertEquals(6236, AyahPlayer.globalNumber(quran, AyahRef(114, 6)))
    }

    @Test fun streaks() {
        val days = setOf(10L, 11L, 12L, 20L, 21L)
        assertEquals(2, Streaks.current(days, 21))
        assertEquals(2, Streaks.current(days, 22)) // today not recited yet: yesterday's run still counts
        assertEquals(0, Streaks.current(days, 23))
        assertEquals(3, Streaks.longest(days))
        assertEquals(0, Streaks.longest(emptySet()))
    }

    @Test fun goalPlan() {
        assertEquals(10, GoalPlan.dailyWords(100, 0, 9))
        assertEquals(34, GoalPlan.dailyWords(100, 7, 9))
        assertEquals(100, GoalPlan.dailyWords(100, 20, 9)) // past the end: all of it
        val ps = (1..5).map { Passage(1, it, it) }
        assertEquals(ps.take(2), GoalPlan.today(ps, 15) { 10 })
        assertEquals(ps.take(1), GoalPlan.today(ps, 1) { 10 })
        assertEquals(ps, GoalPlan.today(ps, 1000) { 10 })
    }

    @Test fun mistakeReviewGroupsNeighbours() {
        val weak = mapOf((2 to 3) to 1, (2 to 4) to 2, (2 to 5) to 1, (2 to 9) to 5, (3 to 1) to 1)
        val out = MistakeReview.passages(weak)
        assertEquals(Passage(2, 9, 9), out[0])
        assertEquals(Passage(2, 3, 5), out[1])
        assertEquals(Passage(3, 1, 1), out[2])
        val long = (1..12).associate { (2 to it) to 1 }
        assertEquals(listOf(Passage(2, 1, 5), Passage(2, 6, 10), Passage(2, 11, 12)), MistakeReview.passages(long))
    }

    @Test fun ayahStat() {
        assertTrue(AyahStat(mistakes = 1).weak)
        assertFalse(AyahStat(mistakes = 1, cleanRun = AyahStat.STRONG_AFTER).weak)
        assertFalse(AyahStat().weak)
    }

    @Test fun newFieldsSurviveSaving() {
        val d = AppData(
            settings = Settings(reciter = "ar.minshawi", ayahRepeat = 5, rangeRepeat = 2, mushafTwoPages = false, lastMushafPage = 300, goal = Goal(30, 100, 190)),
            ayahStats = mapOf("2:255" to AyahStat(3, 99, 1)),
            goalDay = 101,
            goalToday = listOf("114:1-6"),
        )
        val back = Store.decode(Store.encode(d))
        assertEquals(d.settings.reciter, back.settings.reciter)
        assertEquals(5, back.settings.ayahRepeat)
        assertEquals(2, back.settings.rangeRepeat)
        assertFalse(back.settings.mushafTwoPages)
        assertEquals(300, back.settings.lastMushafPage)
        assertEquals(Goal(30, 100, 190), back.settings.goal)
        assertEquals(d.ayahStats, back.ayahStats)
        assertEquals(101, back.goalDay)
        assertEquals(listOf("114:1-6"), back.goalToday)
        assertEquals(null, Store.decode(Store.encode(AppData())).settings.goal)
    }

    @Test fun wholeSurahRecitations() {
        val ids = com.hazem.itqan.listen.SurahAudio.RECITERS.map { it.id }
        assertEquals(14, ids.size)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(com.hazem.itqan.listen.SurahAudio.RECITERS.all { it.indexSha256.matches(Regex("[0-9a-f]{64}")) && it.sizeMb > 0 })
        assertTrue(ids.none { id -> AyahPlayer.RECITERS.any { it.id == id } })
        val text = (1..114).joinToString("\n") { "$it ${1000 + it} " + "a".repeat(64) }
        val idx = com.hazem.itqan.listen.SurahAudio.parse(text)!!
        assertEquals(1114L, idx.lengths[113])
        assertEquals(null, com.hazem.itqan.listen.SurahAudio.parse(text.lines().drop(1).joinToString("\n")))
        val d = AppData(settings = Settings(surahReciter = "mq.65", listenWhole = true, reciter = "ar.minshawi"))
        val back = Store.decode(Store.encode(d))
        assertEquals("mq.65", back.settings.surahReciter)
        assertTrue(back.settings.listenWhole)
        assertEquals("ar.minshawi", back.settings.reciter)
        assertEquals("mq.65", com.hazem.itqan.ui.chosenReciter(back.settings))
        assertEquals("ar.husary", com.hazem.itqan.ui.withReciter(back.settings, "ar.husary").let { com.hazem.itqan.ui.chosenReciter(it) })
    }

    @Test fun aioCheckHasNoSwitch() {
        // 1.17.0: the tashkeel and tajweed check is always on; settings saved with the old switches off still decode.
        val old = org.json.JSONObject("{\"settings\":{\"harakatCheck\":false,\"tajweedCheck\":false,\"aioNoticeSeen\":true}}")
        assertTrue(Store.decode(old).settings.aioNoticeSeen)
        val saved = Store.encode(AppData(settings = Settings(aioNoticeSeen = true))).toString()
        assertFalse(saved.contains("\"harakatCheck\"") || saved.contains("\"tajweedCheck\""))
    }

    @Test fun themeChoiceIsSaved() {
        assertEquals(ThemeMode.SYSTEM, Settings().theme)
        assertEquals(ThemeMode.SYSTEM, Store.decode(org.json.JSONObject("{\"settings\":{}}")).settings.theme)
        assertEquals(ThemeMode.SYSTEM, Store.decode(org.json.JSONObject("{\"settings\":{\"theme\":\"PURPLE\"}}")).settings.theme)
        for (mode in ThemeMode.entries) {
            assertEquals(mode, Store.decode(Store.encode(AppData(settings = Settings(theme = mode)))).settings.theme)
        }
    }

    @Test fun darkColoursStayReadable() {
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (lo, hi) = listOf(a.luminance(), b.luminance()).sorted()
            return (hi + 0.05f) / (lo + 0.05f)
        }
        val wasDark = Palette.dark
        try {
            for (dark in listOf(false, true)) {
                Palette.dark = dark
                // The Quran text and the surah frames on the page, and the text on every card.
                assertTrue(contrast(Palette.Ink, Palette.Card) >= 7f)
                assertTrue(contrast(Palette.Ink, Palette.SoftGold) >= 4.5f)
                assertTrue(contrast(Palette.Muted, Palette.Card) >= 4.5f)
                assertTrue(contrast(Palette.GreenText, Palette.Card) >= 4.5f)
                assertTrue(contrast(Palette.GreenText, Palette.Cream) >= 4.5f)
                assertTrue(contrast(Palette.GreenText, Palette.GreenTint) >= 4.5f)
                assertTrue(contrast(Palette.Red, Palette.RedBg) >= 4.5f)
                assertTrue(contrast(Palette.Haraka, Palette.HarakaBg) >= 4.5f)
                assertTrue(contrast(Palette.Haraka, Palette.Card) >= 4.5f)
                assertTrue(contrast(Palette.Gold, Palette.Card) >= 2f)
                assertTrue(contrast(androidx.compose.ui.graphics.Color.White, Palette.Green) >= 4f)
            }
            Palette.dark = true
            assertTrue(Palette.Card.luminance() < 0.05f)
        } finally {
            Palette.dark = wasDark
        }
    }

    @Test fun backupRestoresProgressAndKeepsPhoneOnlyFields() {
        val d = AppData(
            settings = Settings(reciter = "ar.minshawi", mushafNight = true, skippedVersion = "9.9.9", lastSeenVersion = "1.0.0"),
            ayahStats = mapOf("2:255" to AyahStat(3, 99, 1)),
            recitedDays = setOf(100L, 101L),
            goalDay = 101,
        )
        val now = AppData(settings = Settings(skippedVersion = null, lastSeenVersion = "1.2.2", lastUpdateCheck = 5))
        val back = Store.restore(Store.backup(d, "1.2.2"), now)!!
        assertEquals("ar.minshawi", back.settings.reciter)
        assertTrue(back.settings.mushafNight)
        assertEquals(d.ayahStats, back.ayahStats)
        assertEquals(d.recitedDays, back.recitedDays)
        assertEquals(101, back.goalDay)
        assertEquals(null, back.settings.skippedVersion)
        assertEquals("1.2.2", back.settings.lastSeenVersion)
        assertEquals(5L, back.settings.lastUpdateCheck)
        assertEquals(null, Store.restore("{\"app\":\"other\",\"format\":1,\"data\":{}}", now))
        assertEquals(null, Store.restore("not json", now))
        assertEquals("1.2.2", Store.decode(Store.encode(now)).settings.lastSeenVersion)
    }
}
