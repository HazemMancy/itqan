package com.hazem.itqan

import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.DhikrStats
import com.hazem.itqan.adhkar.DhikrStats.Count
import com.hazem.itqan.adhkar.DhikrStats.Period
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DhikrTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun oneDhikrHowEverItIsWritten() {
        // Hisn al-Muslim's writing and the tasbih's count as one dhikr.
        assertEquals(DhikrStats.key("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"), DhikrStats.key("سُبْحانَ اللهِ وَبِحَمْدِهِ."))
        assertEquals(DhikrStats.key("أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ"), DhikrStats.key("أسْتَغْفِرُ اللهَ وَأتُوبُ إلَيْهِ"))
        assertEquals("لا اله الا الله", DhikrStats.key("لَا إِلَهَ إِلَّا اللَّهُ"))
        assertEquals("سبحان الله", DhikrStats.key("  سُبْحَـــانَ   اللَّهِ ،"))
        assertEquals("allahu akbar", DhikrStats.key("Allahu  Akbar!"))
        // Different words stay different adhkar.
        assertNotEquals(DhikrStats.key("سُبْحَانَ اللَّهِ"), DhikrStats.key("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"))
        assertEquals("", DhikrStats.key(" ،. "))
    }

    @Test fun tasbihListHasEachDhikrOnce() {
        val keys = DhikrStats.CHOICES.map { DhikrStats.key(it) }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(Adhkar.REMINDERS.all { it in DhikrStats.CHOICES })
        assertTrue(keys.none { it.isEmpty() })
    }

    @Test fun ownDhikrIsCleaned() {
        assertEquals("يا حي يا قيوم", DhikrStats.cleanOwn("  يا حي\n\n يا   قيوم  "))
        assertNull(DhikrStats.cleanOwn("   "))
        assertNull(DhikrStats.cleanOwn("..."))
        assertEquals(DhikrStats.MAX_OWN, DhikrStats.cleanOwn("ا".repeat(500))!!.length)
    }

    @Test fun periods() {
        val today = d("2026-12-18") // a Friday
        assertEquals(d("2026-12-18")..d("2026-12-18"), DhikrStats.range(Period.DAY, today, 0, DayOfWeek.SATURDAY))
        assertEquals(d("2026-12-17")..d("2026-12-17"), DhikrStats.range(Period.DAY, today, 1, DayOfWeek.SATURDAY))
        assertEquals(d("2026-12-12")..d("2026-12-18"), DhikrStats.range(Period.WEEK, today, 0, DayOfWeek.SATURDAY))
        assertEquals(d("2026-12-05")..d("2026-12-11"), DhikrStats.range(Period.WEEK, today, 1, DayOfWeek.SATURDAY))
        assertEquals(d("2026-12-13")..d("2026-12-19"), DhikrStats.range(Period.WEEK, today, 0, DayOfWeek.SUNDAY))
        assertEquals(d("2026-11-01")..d("2026-11-30"), DhikrStats.range(Period.MONTH, today, 1, DayOfWeek.SATURDAY))
        assertEquals(d("2026-02-01")..d("2026-02-28"), DhikrStats.range(Period.MONTH, today, 10, DayOfWeek.SATURDAY))
        assertEquals(d("2025-01-01")..d("2025-12-31"), DhikrStats.range(Period.YEAR, today, 1, DayOfWeek.SATURDAY))
    }

    private val counts = listOf(
        Count(d("2026-12-12"), "a", 33),
        Count(d("2026-12-12"), "b", 100),
        Count(d("2026-12-18"), "a", 10),
        Count(d("2026-12-01"), "c", 7),
        Count(d("2026-11-30"), "a", 5),
        Count(d("2025-12-31"), "b", 9),
    )

    @Test fun weekTotals() {
        val r = DhikrStats.range(Period.WEEK, d("2026-12-18"), 0, DayOfWeek.SATURDAY)
        val s = DhikrStats.summarize(counts, Period.WEEK, r)
        assertEquals(143L, s.total)
        assertEquals(2, s.days)
        assertEquals(listOf(133L, 0L, 0L, 0L, 0L, 0L, 10L), s.bars)
        assertEquals(listOf("b" to 100L, "a" to 43L), s.top)
    }

    @Test fun monthAndYearTotals() {
        val m = DhikrStats.summarize(counts, Period.MONTH, DhikrStats.range(Period.MONTH, d("2026-12-18"), 0, DayOfWeek.SATURDAY))
        assertEquals(31, m.bars.size)
        assertEquals(150L, m.total)
        assertEquals(7L, m.bars[0])
        assertEquals(133L, m.bars[11])
        val y = DhikrStats.summarize(counts, Period.YEAR, DhikrStats.range(Period.YEAR, d("2026-12-18"), 0, DayOfWeek.SATURDAY))
        assertEquals(12, y.bars.size)
        assertEquals(155L, y.total)
        assertEquals(5L, y.bars[10])
        assertEquals(150L, y.bars[11])
        val day = DhikrStats.summarize(counts, Period.DAY, DhikrStats.range(Period.DAY, d("2026-12-18"), 0, DayOfWeek.SATURDAY))
        assertEquals(10L, day.total)
        assertTrue(day.bars.isEmpty())
    }

    private val snapshot = DhikrStats.Snapshot(
        counts = counts,
        texts = mapOf("a" to "سُبْحَانَ اللَّهِ", "b" to "أَسْتَغْفِرُ اللَّهَ"),
        own = listOf("يا حي يا قيوم برحمتك أستغيث"),
        running = mapOf("a" to 43, "يا حي يا قيوم برحمتك استغيث" to 12),
        selected = "يا حي يا قيوم برحمتك أستغيث",
    )

    @Test fun dhikrPartRoundTrip() {
        assertEquals(snapshot, DhikrStats.fromJson(DhikrStats.toJson(snapshot)))
        assertEquals(DhikrStats.Snapshot(), DhikrStats.fromJson(DhikrStats.toJson(DhikrStats.Snapshot())))
        assertNull(DhikrStats.fromJson(null))
    }

    @Test fun backupFileRoundTrip() {
        // Save a backup file with everything in it, then read it back: the settings and the adhkar come back the same.
        val data = AppData(Settings(fontScale = 1.1f, reminderOn = true))
        val text = Store.backup(data, "1.9.8", null, DhikrStats.toJson(snapshot))
        val back = Store.restore(text, data)
        assertEquals(data, back)
        assertEquals(snapshot, DhikrStats.fromJson(Store.dhikrPart(text)))
        // A file from before 1.9.8 has no dhikr part, and the counts on the phone stay.
        assertNull(Store.dhikrPart(Store.backup(data, "1.9.7")))
    }

    /** A dhikr whose words were put right (1.18.1) keeps every count, and the statistics show its new words. */
    @Test fun countsStayWithACorrectedDhikr() {
        val items = Adhkar.parse(java.io.File("src/main/assets/adhkar/adhkar.json").readText()).flatMap { it.chapters }.associateBy { it.id }
        val now = items.values.flatMap { it.items }.map { it.text }.distinct().groupBy { DhikrStats.key(it) }
        val kursi = items.getValue(Adhkar.MORNING).items[0].text
        val sleep = items.getValue(Adhkar.SLEEP).items[0].text
        val prayer = items.getValue(Adhkar.AFTER_PRAYER).items[4].text
        // As 1.18.0 wrote them.
        val oldKursi = kursi.replace("شَاءَ", "شَاء").also { assertNotEquals(kursi, it) }
        val oldSleep = sleep.replace("وَالنّ", "وَ النّ").also { assertNotEquals(sleep, it) }
        val oldPrayer = prayer.replace("وَالنّ", "وَ النّ").also { assertNotEquals(prayer, it) }
        assertEquals(DhikrStats.key(kursi), DhikrStats.key(oldKursi))
        for ((new, old) in listOf(sleep to oldSleep, prayer to oldPrayer)) {
            assertNotEquals(DhikrStats.key(new), DhikrStats.key(old))
            assertEquals(DhikrStats.key(new), DhikrStats.currentKey(DhikrStats.key(old)))
        }
        fun item(chapter: String, i: Int) = items.getValue(chapter).items[i].text
        for ((new, right, was) in listOf(
            Triple(item(Adhkar.MORNING, 4), "أَعوذُ بِكَ مِنَ الْكَسَلِ", "أَعوذُبِكَ مِنَ الْكَسَلِ"), Triple(item(Adhkar.EVENING, 5), "أَعوذُ بِكَ مِنَ الْكَسَلِ", "أَعوذُبِكَ مِنَ الْكَسَلِ"),
            Triple(item(Adhkar.MORNING, 5), "أَعوذُ بِكَ مِنْ", "أَعوذُبِكَ مِنْ"), Triple(item(Adhkar.EVENING, 6), "أَعوذُ بِكَ مِنْ", "أَعوذُبِكَ مِنْ"),
            Triple(item("c61", 2), "وَأَحْيِ ", "وَأَحْيِي "),
        )) {
            val old = new.replace(right, was)
            assertNotEquals(DhikrStats.key(new), DhikrStats.key(old))
            assertEquals(DhikrStats.key(new), DhikrStats.currentKey(DhikrStats.key(old)))
        }
        val (a, b) = d("2027-01-01") to d("2027-01-02")
        val s = DhikrStats.renewed(
            DhikrStats.Snapshot(
                counts = listOf(
                    Count(a, DhikrStats.key(oldSleep), 3), Count(b, DhikrStats.key(oldSleep), 2), Count(b, DhikrStats.key(sleep), 1),
                    Count(b, DhikrStats.key(oldKursi), 4), Count(b, "يا حي", 7),
                ),
                texts = mapOf(DhikrStats.key(oldSleep) to oldSleep, DhikrStats.key(oldKursi) to oldKursi, "يا حي" to "يا حي"),
                own = listOf("يا حي"), running = mapOf("يا حي" to 7), selected = "يا حي",
            ),
            now,
        )
        assertEquals(17, s.counts.sumOf { it.n })
        assertEquals(mapOf(a to 3, b to 3), s.counts.filter { it.key == DhikrStats.key(sleep) }.associate { it.day to it.n })
        assertEquals(mapOf(DhikrStats.key(sleep) to sleep, DhikrStats.key(kursi) to kursi, "يا حي" to "يا حي"), s.texts)
        assertEquals(listOf("يا حي"), s.own)
        assertEquals(mapOf("يا حي" to 7), s.running)
        assertEquals("يا حي", s.selected)
        // Nothing of the reader's own, and no other dhikr, changes its key.
        for (t in now.keys + DhikrStats.CHOICES.map { DhikrStats.key(it) } + "من الجنة و الناس" + "اعوذبك من الكسل") assertEquals(t, DhikrStats.currentKey(t))
    }
}
