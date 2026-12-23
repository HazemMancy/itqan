package com.hazem.itqan

import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.AwradData
import com.hazem.itqan.data.AyahStat
import com.hazem.itqan.data.Goal
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.ReadingGoal
import com.hazem.itqan.data.ReadingUnit
import com.hazem.itqan.data.Repeat
import com.hazem.itqan.data.Revision
import com.hazem.itqan.data.RevisionGoal
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.data.WirdReminder
import com.hazem.itqan.salah.EventKind
import com.hazem.itqan.salah.Events
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The reading and revision goals, the to-do list and their reminders. */
class AwradTest {
    private val start = LocalDate.of(2026, 12, 10).toEpochDay()
    private val end = LocalDate.of(2027, 2, 7).toEpochDay()
    private val khatma = ReadingGoal(start, end)

    /** Reads each day's whole share, but for the days in [skip]. */
    private fun read(goal: ReadingGoal, days: Int, skip: Set<Int> = emptySet()): Map<Long, Set<Int>> {
        var d = AwradData(reading = goal)
        for (i in 0 until days) if (i !in skip) d = Reading.mark(d, Reading.left(goal, d.pages, start + i), start + i)
        return d.pages
    }

    @Test fun khatmaEndsOnItsDay() {
        assertEquals(10, Reading.today(khatma, emptyMap(), start).target)
        val log = read(khatma, 60)
        assertEquals((1..Mushaf.PAGES).toSet(), log.values.flatten().toSet())
        assertTrue(log.values.all { it.size in 9..11 })
        assertTrue(Reading.today(khatma, log, end).let { it.finished && it.done })
        assertTrue(Reading.today(khatma, log, end + 1).let { it.finished && it.done && it.target == 0 })
    }

    @Test fun missedDaysAreSharedOutNotPiledUp() {
        // One day missed: the next day's share stays about the same, and the khatma still ends on its day.
        val one = read(khatma, 13, setOf(12))
        assertEquals(10, Reading.today(khatma, one, start + 13).target)
        assertNull(Reading.today(khatma, one, start + 13).expectedEnd)
        assertEquals(Mushaf.PAGES, read(khatma, 60, setOf(12)).values.flatten().toSet().size)
        // Forty days missed: never more than twice the pace, and the last day moves on instead.
        val t = Reading.today(khatma, read(khatma, 10), start + 50)
        assertEquals(22, t.target)
        assertTrue(t.expectedEnd!! > end)
        // Past its day, the khatma goes on at its own pace.
        assertEquals(11, Reading.today(khatma, read(khatma, 10), end + 5).target)
    }

    @Test fun onlyTodayCountsForToday() {
        val d = Reading.mark(AwradData(reading = khatma), listOf(1, 2, 3), start)
        val t = Reading.today(khatma, d.pages, start)
        assertEquals(listOf(3, 4, 10, 3), listOf(t.read, t.next, t.last, t.totalRead))
        assertFalse(t.done)
        assertEquals((4..10).toList(), Reading.left(khatma, d.pages, start))
        assertEquals(setOf(1, 3), Reading.mark(d, listOf(2), start, on = false).pages[start])
        // With no reading goal nothing about the reader's pages is kept.
        assertTrue(Reading.mark(AwradData(), listOf(1), start).pages.isEmpty())
    }

    @Test fun dailyAmountGoesOnFromWhereItStopped() {
        val g = ReadingGoal(start, null, startPage = 600, unit = ReadingUnit.PAGE, amount = 4)
        assertEquals(listOf(600, 601, 602, 603), Reading.left(g, emptyMap(), start))
        // Two of four read, then two days missed: today is still four pages, from the page the reader stopped at.
        val log = mapOf(start to setOf(600, 601))
        assertEquals(listOf(602, 603, 604, 1), Reading.left(g, log, start + 3))
        assertEquals(4, Reading.today(g, log, start + 3).target)
        // Pages read ahead of their turn are not asked for again.
        assertEquals(listOf(605 - 1, 1, 2, 3), Reading.left(g, mapOf(start to setOf(602, 603), start + 1 to setOf(600, 601)), start + 2))
    }

    @Test fun juzAndQuarters() {
        val juz = ReadingGoal(start, null, unit = ReadingUnit.JUZ, amount = 1)
        assertEquals((1..21).toList(), Reading.left(juz, emptyMap(), start))
        // Thirty days of a juz go round the whole Mushaf.
        var d = AwradData(reading = juz)
        for (i in 0 until 30) d = Reading.mark(d, Reading.left(juz, d.pages, start + i), start + i)
        assertEquals(Mushaf.PAGES, d.pages.values.flatten().toSet().size)
        assertEquals(1, Reading.today(juz, d.pages, start + 30).next)
        for (p in 1..Mushaf.PAGES) for (u in listOf(ReadingUnit.QUARTER, ReadingUnit.HIZB)) {
            val t = Reading.today(ReadingGoal(start, null, p, u, 1), emptyMap(), start)
            assertTrue("$u from $p", t.target in 1..14 && t.last >= p)
        }
    }

    private fun portion(s: Int, from: Int, to: Int, last: Long, due: Long, stage: Stage = Stage.REVIEW) =
        PortionState(Passage(s, from, to), stage, (from..to).toSet(), 3, 2.3, 1, due, last)

    @Test fun revisionPutsWeakThenLateThenDue() {
        val t = 1000L
        val all = listOf(
            portion(78, 1, 10, t - 5, t + 4), portion(78, 11, 20, t - 25, t + 9), portion(79, 1, 10, t - 2, t),
            portion(80, 1, 10, t - 9, t + 3), portion(81, 1, 10, t, t + 1), portion(82, 1, 10, t - 3, t + 5),
        )
        val list = Revision.choose(all, RevisionGoal(cycleDays = 0, pages = 1), t, { it.surah == 80 }) { 32 }
        assertEquals(listOf(80, 79, 78, 78), list.map { it.surah })
        val cycle = Revision.choose(all, RevisionGoal(cycleDays = 2), t, { it.surah == 80 }) { 32 }
        assertEquals(listOf("80:1-10", "78:11-20", "78:1-10"), cycle.map { it.id }.take(3))
        // What was revised (or memorized) today isn't asked for again.
        assertTrue(cycle.none { it.surah == 81 })
        assertTrue(Revision.choose(all.map { it.copy(lastDay = t) }, RevisionGoal(), t, { true }) { 32 }.isEmpty())
        assertEquals(1, Revision.choose(all, RevisionGoal(cycleDays = 365), t, { false }) { 32 }.size)
    }

    @Test fun theWholeMemorizedComesRoundInTheCycle() {
        val goal = RevisionGoal(cycleDays = 21)
        val portions = (1..100).map { Passage(2, it, it) }
        var state = Revision.addMemorized(portions, { PortionState(it) }, start, 21).associateBy { it.passage.id }
        assertTrue(state.values.all { it.stage == Stage.REVIEW && it.lastDay < start && it.dueDay in start + 1..start + 21 })
        val seen = HashSet<Passage>()
        for (day in start + 1..start + 22) {
            val list = Revision.choose(state.values.toList(), goal, day, { false }) { 30 }
            assertTrue("day ${day - start}: ${list.size}", list.size in 1..6)
            seen += list
            state = state + list.map { it.id to state.getValue(it.id).copy(lastDay = day, dueDay = day + 60) }
        }
        assertEquals(100, seen.size)
        // Added again, nothing already in review changes.
        assertTrue(Revision.addMemorized(portions, { state.getValue(it.id) }, start, 21).isEmpty())
    }

    @Test fun tasksShowOnTheirDays() {
        val wed = LocalDate.of(2026, 12, 23).toEpochDay()
        val weekly = Task("t1", "x", repeat = Repeat.DAYS, days = setOf(3))
        val once = Task("t2", "y", repeat = Repeat.ONCE)
        var d = AwradData(tasks = listOf(weekly, once))
        assertTrue(Awrad.shows(weekly, d, wed) && !Awrad.shows(weekly, d, wed + 1) && Awrad.shows(weekly, d, wed + 7))
        d = Awrad.setDone(d, "t2", wed, true)
        assertTrue(Awrad.shows(once, d, wed) && !Awrad.shows(once, d, wed + 1))
        assertTrue(Awrad.taskDone("t2", AppData(awrad = d), wed))
        d = Awrad.setDone(d, "t2", wed, false)
        assertTrue(Awrad.shows(once, d, wed + 30))
        assertFalse(Awrad.shows(weekly, d.copy(hidden = mapOf("t1" to wed)), wed))
        // A new order moves only the tasks it names; the others keep their places.
        val many = AwradData(tasks = listOf("a", "b", "c", "d").map { Task(it, it) })
        assertEquals(listOf("c", "b", "a", "d"), Awrad.reorder(many, listOf("c", "a")).tasks.map { it.id })
        // A one-off task leaves the saved list two days after it was done, not before.
        val doneOnce = Awrad.setDone(d, "t2", wed, true)
        assertTrue(Awrad.tidy(doneOnce, wed + 1).tasks.any { it.id == "t2" })
        assertTrue(Awrad.tidy(doneOnce, wed + 2).tasks.none { it.id == "t2" })
        assertEquals(1, Awrad.withApp(Awrad.withApp(AwradData(), Task.HADITH), Task.HADITH).tasks.size)
    }

    @Test fun aReminderAtThePrayersMinuteTakesNothingFromIt() {
        val s = cairo.copy(prayerAlerts = true)
        val noon = LocalDate.of(2026, 12, 23).atTime(12, 30).atZone(cairoZone).toInstant()
        val (_, maghrib) = Events.nextPrayer(s, LocalDate.of(2026, 12, 23).atTime(16, 0).atZone(cairoZone).toInstant())!!
        val at = maghrib.atZone(cairoZone)
        val d = AwradData(reading = khatma, reminders = mapOf(WirdKind.READING to WirdReminder(true, hour = at.hour, minute = at.minute)))
        val both = Events.upcoming(s, noon, false, cairoZone, awrad = d).filter { it.at == maghrib }.map { it.kind }
        assertEquals(setOf(EventKind.PRAYER, EventKind.READING), both.toSet())
        // The prayers' own moments are the same with the awrad and without them.
        fun prayers(a: AwradData?) = Events.upcoming(s, noon, false, cairoZone, awrad = a).filter { it.kind == EventKind.PRAYER }
        assertEquals(prayers(null), prayers(d))
    }

    @Test fun partsOfTheDay() {
        assertEquals(listOf(0, 1, 2, 3, 3), (0..4).map { Awrad.slot(Task("x", prayer = it)) })
        assertEquals(Awrad.ANY_TIME, Awrad.slot(Task("x")))
        assertEquals(3, Awrad.slot(Task("x", prayer = Task.AT_CLOCK, hour = 17), listOf(715, 885, 1000)))
        // A wird is listed at its reminder's time.
        val d = AwradData(reminders = mapOf(WirdKind.READING to WirdReminder(true, hour = 8)))
        assertEquals(0, Awrad.slot(Awrad.timed(Task.app(Task.READING), d)))
        assertEquals(2, Awrad.slot(Awrad.timed(Task.app(Task.READING), AwradData())))
    }

    @Test fun suggestionsStopWhenAsked() {
        val today = 20000L
        assertEquals(listOf(Task.WEAK, Task.READING, Task.EVENING), Awrad.suggestions(AppData(), true, 2, today))
        // What is on the list, or was closed, isn't suggested; what was turned off stays off.
        val d = Awrad.withApp(AwradData(dismissed = setOf(Task.READING)), Task.WEAK)
        assertEquals(listOf(Task.MORNING, Task.EVENING, Task.SLEEP), Awrad.suggestions(AppData(awrad = d), true, 0, today))
        assertTrue(Awrad.suggestions(AppData(awrad = AwradData(suggest = false)), true, 2, today).isEmpty())
        // The one-off can be suggested again once it was done on an earlier day.
        val done = Awrad.setDone(d, Task.WEAK, today - 1, true)
        assertEquals(Task.WEAK, Awrad.suggestions(AppData(awrad = done), true, 0, today).first())
        assertTrue(Awrad.shows(Awrad.withApp(done, Task.WEAK).tasks.single(), Awrad.withApp(done, Task.WEAK), today))
    }

    private val cairoZone = ZoneId.of("Africa/Cairo")
    private val cairo = SalahSettings(lat = 30.0444, lon = 31.2357, country = "EG", cityTz = "Africa/Cairo", prayerAlerts = false, countdown = false, dhikr = false)

    @Test fun remindersComeAtTheChosenTimes() {
        val midnight = LocalDate.of(2026, 12, 23).atStartOfDay(cairoZone).toInstant() // a Wednesday
        val awrad = AwradData(
            reading = khatma,
            reminders = mapOf(
                WirdKind.READING to WirdReminder(true, prayer = 2, minutes = 20),
                WirdKind.REVISION to WirdReminder(true),
                WirdKind.HIFZ to WirdReminder(true, hour = 6, days = setOf(4)),
            ),
            tasks = listOf(Task("t1", "x", repeat = Repeat.DAYS, days = setOf(3), prayer = Task.AT_CLOCK, hour = 18, remind = true), Task.app(Task.HADITH)),
        )
        val list = Events.upcoming(cairo, midnight, false, cairoZone, awrad = awrad)
        val day = list.filter { it.at.atZone(cairoZone).toLocalDate() == LocalDate.of(2026, 12, 23) }
        // No revision goal, so its reminder doesn't come; memorizing is for Thursdays only; the hadith has no reminder.
        assertEquals(listOf(EventKind.READING, EventKind.TASK), day.map { it.kind })
        val asr = Events.nextPrayer(cairo, midnight.plusSeconds(13 * 3600))!!.second
        assertEquals((asr.epochSecond + 20 * 60).toDouble(), day[0].at.epochSecond.toDouble(), 1.0)
        assertEquals("t1", day[1].task)
        assertEquals(1, list.count { it.kind == EventKind.HIFZ })
        // With no place set, a time tied to a prayer can't be worked out: only the clock ones come.
        assertTrue(Events.upcoming(SalahSettings(dhikr = false), midnight, false, cairoZone, awrad = awrad).none { it.kind == EventKind.READING })
        // A task done today doesn't remind today.
        val done = Awrad.setDone(awrad, "t1", LocalDate.of(2026, 12, 23).toEpochDay(), true)
        assertTrue(Events.upcoming(cairo, midnight, false, cairoZone, awrad = done).none { it.kind == EventKind.TASK })
    }

    @Test fun hifzDone() {
        val t = 1000L
        val p = portion(66, 1, 4, t, t + 1).copy(intervalDays = 1, reps = 0)
        val goal = AppData(settings = Settings(goal = Goal(28, t, t + 90)), goalDay = t, goalToday = listOf("66:1-4"))
        assertFalse(Awrad.hifzDone(goal, t))
        assertTrue(Awrad.hifzDone(goal.copy(portions = mapOf(p.passage.id to p)), t))
        assertTrue(Awrad.hifzDone(AppData(portions = mapOf(p.passage.id to p)), t))
        assertFalse(Awrad.hifzDone(AppData(portions = mapOf(p.passage.id to p)), t + 1))
    }

    @Test fun aTaskTakenOffTheListComesBackAsItWas() {
        val own = Task(id = "t1", title = "x", repeat = Repeat.DAILY, prayer = 2, remind = true)
        val d = AwradData(
            reading = ReadingGoal(startDay = 20_000, endDay = null), reminders = mapOf(WirdKind.READING to WirdReminder(true)),
            tasks = listOf(Task.app(Task.READING), own, Task.app(Task.MORNING)), done = mapOf("t1" to setOf(20_000L, 20_001L)),
        )
        for (t in d.tasks) {
            val (off, r) = Awrad.remove(d, t.id)!!
            assertTrue(off.tasks.none { it.id == t.id })
            assertEquals(d, Awrad.putBack(off, r))
            assertEquals(d, Awrad.putBack(Awrad.decode(Awrad.encode(off)), r))
        }
        assertEquals(null, Awrad.remove(d, "none"))
        // The reader's own is gone with its days; a goal's line leaves the goal and its reminder.
        assertTrue("t1" !in Awrad.remove(d, "t1")!!.first.done)
        val noWird = Awrad.remove(d, Task.READING)!!.first
        assertEquals(d.reading to d.reminders, noWird.reading to noWird.reminders)
        // Both of Itqan's own can be put on the list again; the adhkar aren't suggested meanwhile.
        val none = Awrad.remove(noWird, Task.MORNING)!!.first
        val a = AppData(awrad = none)
        assertEquals(listOf(Task.READING, Task.MORNING), Awrad.removed(a, weak = false))
        assertFalse(Task.MORNING in Awrad.suggestions(a, weak = false, slot = 0, today = 20_001))
        val back = Awrad.withApp(Awrad.withApp(none, Task.READING), Task.MORNING)
        assertEquals(emptyList<String>(), Awrad.removed(AppData(awrad = back), weak = false))
        assertEquals(d.dismissed, back.dismissed)
    }

    /** What 1.12.0 saved: the same JSON without the awrad part. */
    private fun as1120(d: AppData) = Store.encode(d).apply { remove("awrad") }

    @Test fun updateFrom1120KeepsGoalAndProgress() {
        val p = portion(78, 1, 10, 20_000, 20_010)
        val old = AppData(
            settings = Settings(
                goal = Goal(30, 20_000, 20_090), reminderOn = true, reminderHour = 20, reminderMinute = 15, lastMushafPage = 77,
                salah = cairo,
            ),
            portions = mapOf(p.passage.id to p), recitedDays = setOf(20_000L, 20_001L), recent = listOf(p.passage.id),
            ayahStats = mapOf("78:3" to AyahStat(4, 20_001, 1)), goalDay = 20_001, goalToday = listOf("79:1-10"),
        )
        val now = Store.decode(as1120(old))
        assertEquals(old.settings.goal, now.settings.goal)
        assertEquals(old.portions, now.portions)
        assertEquals(old.recitedDays, now.recitedDays)
        assertEquals(old.recent, now.recent)
        assertEquals(old.ayahStats, now.ayahStats)
        assertEquals(old.goalDay to old.goalToday, now.goalDay to now.goalToday)
        assertEquals(77, now.settings.lastMushafPage)
        // The daily reminder is now the memorizing wird's, at the same time, and the goal is on the list.
        assertEquals(WirdReminder(true, hour = 20, minute = 15), now.awrad.reminder(WirdKind.HIFZ))
        assertFalse(now.settings.reminderOn)
        assertEquals(listOf(Task.HIFZ), now.awrad.tasks.map { it.id })
        // Saved again, nothing more moves.
        assertEquals(now, Store.decode(Store.encode(now)))
    }

    @Test fun bothOldRemindersAreKept() {
        val old = AppData(settings = Settings(reminderOn = true, reminderHour = 7, salah = cairo.copy(wird = true, wirdMinutes = 60)))
        val now = Store.decode(as1120(old))
        assertEquals(WirdReminder(true, prayer = 0, minutes = 60), now.awrad.reminder(WirdKind.HIFZ))
        assertTrue(now.settings.reminderOn && now.settings.reminderHour == 7)
        assertFalse(now.settings.salah.wird)
        // With neither on, none is turned on.
        assertTrue(Store.decode(as1120(AppData())).awrad.let { it.reminders.isEmpty() && it.tasks.isEmpty() })
    }

    @Test fun backupCarriesEverything() {
        val awrad = AwradData(
            reading = khatma.copy(startPage = 42), revision = RevisionGoal(0, 3), pages = mapOf(start to setOf(42, 43, 44, 50), start + 1 to setOf(604)),
            revisionDay = start, revisionToday = listOf("78:1-10"),
            reminders = mapOf(WirdKind.REVISION to WirdReminder(true, 3, 45, 9, 5, setOf(1, 7))),
            tasks = listOf(Task.app(Task.MORNING), Task("t1", "درس \"التجويد\"", "people", 3, Repeat.DAYS, setOf(3, 5), 3, 8, 30, true, "mutun", "ملاحظة\nسطر", 99)),
            done = mapOf("t1" to setOf(start)), hidden = mapOf("t1" to start), dismissed = setOf("sleep"), suggest = false,
        )
        val d = AppData(awrad = awrad)
        assertEquals(d, Store.decode(Store.encode(d)))
        assertEquals(awrad, Store.restore(Store.backup(d, "1.14.0"), AppData())!!.awrad)
        // A daily amount has no end day, and stays so.
        assertNull(Store.decode(Store.encode(AppData(awrad = AwradData(reading = ReadingGoal(start))))).awrad.reading!!.endDay)
    }

    @Test fun pageRanges() {
        assertEquals("1,3-5,604", Awrad.ranges(setOf(5, 1, 604, 3, 4)))
        assertEquals(setOf(1, 3, 4, 5, 604), Awrad.pagesOf("1,3-5,604"))
        assertTrue(Awrad.pagesOf("").isEmpty() && Awrad.pagesOf("0,700,x").isEmpty())
    }
}
