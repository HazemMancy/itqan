package com.hazem.itqan.salah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.AwradData
import com.hazem.itqan.data.AyahStat
import com.hazem.itqan.data.Goal
import com.hazem.itqan.data.GoalPlan
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.ReadingGoal
import com.hazem.itqan.data.Repeat
import com.hazem.itqan.data.Revision
import com.hazem.itqan.data.RevisionGoal
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.data.WirdReminder
import kotlinx.coroutines.runBlocking
import java.time.Instant

/**
 * Debug builds only, for pictures of the awrad pages: fills the debug app with a made-up reader's goals, progress and
 * tasks ("fill"), or shows the reminders at once ("remind"). Never part of a release.
 */
class AwradDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        Thread {
            try {
                when (intent.getStringExtra("do")) {
                    "remind" -> remind(app)
                    // The same reader at the start of a day: nothing read, revised or ticked yet.
                    "start" -> Store.get(app).let { store ->
                        val today = Store.today()
                        store.update { d ->
                            d.copy(
                                portions = d.portions.mapValues { (_, p) -> if (p.lastDay == today) p.copy(lastDay = today - 7) else p },
                                awrad = d.awrad.copy(pages = d.awrad.pages - today, done = d.awrad.done.mapValues { (_, days) -> days - today }),
                            )
                        }
                    }
                    "clash" -> clash(app)
                    else -> fill(app)
                }
            } finally {
                done.finish()
            }
        }.start()
    }

    private fun fill(context: Context) {
        val quran = runBlocking { Quran.load(context) }
        val plan = Plan.build(quran)
        val today = Store.today()
        val store = Store.get(context)
        val old = store.current
        val settings = old.settings.copy(
            goal = Goal(29, today - 30, today + 60), lastMushafPage = 138,
            salah = old.settings.salah.copy(
                lat = 30.0444, lon = 31.2357, place = "Cairo", placeAr = "القاهرة", placeEn = "Cairo", country = "EG", cityTz = "Africa/Cairo", fromGps = false,
            ),
        )
        // Juz 30 and a part of juz 29 memorized, some of it revised today.
        val known = plan.filter { quran.juzOf(it.surah, it.fromAyah) == 30 || it.surah in 67..70 }
        val memorized = Revision.addMemorized(known, { PortionState(it) }, today, 14).associateBy { it.passage.id }.toMutableMap()
        val stats = mapOf("68:10" to AyahStat(3, today - 2, 0), "68:43" to AyahStat(2, today - 4, 1))
        var data = AppData(settings, memorized, ((today - 6)..today).toSet(), ayahStats = stats)
        val p = Progress(quran, plan, data)
        val left = p.goalLeft(settings.goal!!)
        val goalToday = GoalPlan.today(left, GoalPlan.dailyWords(left.sumOf { p.words(it) }, today, settings.goal!!.endDay)) { p.words(it) }
        val weak = p.weakAyahs.map { it.first }
        val revise = Revision.choose(memorized.values.toList(), RevisionGoal(14), today, { x -> weak.any { (s, a) -> x.contains(s, a) } }, { p.words(it) })
        // Today's memorizing is done, and half of the revision.
        goalToday.forEach { memorized[it.id] = Srs.graduate(PortionState(it), today) }
        revise.takeLast(revise.size / 2).forEach { memorized[it.id] = memorized.getValue(it.id).copy(lastDay = today) }

        val khatma = ReadingGoal(today - 14, today + 46)
        val pages = (0 until 14L).associate { d -> (today - 14 + d) to ((d.toInt() * 10 + 1)..(d.toInt() * 10 + 10)).toSet() }
        val target = Reading.today(khatma, pages, today)
        val read = (target.next until target.next + 6).toSet()
        fun days(vararg back: Int) = back.map { today - it }.toSet()
        val awrad = AwradData(
            reading = khatma, revision = RevisionGoal(14), pages = pages + (today to read), revisionDay = today, revisionToday = revise.map { it.id },
            reminders = mapOf(
                WirdKind.READING to WirdReminder(true, prayer = 2, minutes = 20),
                WirdKind.REVISION to WirdReminder(true, hour = 21),
                WirdKind.HIFZ to WirdReminder(true, prayer = 0, minutes = 45),
            ),
            tasks = listOf(
                Task.app(Task.MORNING), Task.app(Task.HIFZ),
                Task("t1", "اتصل بوالدتي", "phone", 1, Repeat.DAILY, prayer = 0),
                Task.app(Task.READING), Task.app(Task.REVISION), Task.app(Task.EVENING),
                Task("t2", "درس التجويد مع الشيخ", "people", 2, Repeat.DAYS, setOf(java.time.LocalDate.now().dayOfWeek.value), prayer = 3, remind = true, link = "mutun"),
                Task.app(Task.HADITH),
            ),
            done = mapOf(
                Task.MORNING to days(0, 1, 2), "t1" to days(0), Task.HIFZ to days(0, 1, 3, 4, 5), Task.READING to days(1, 2, 3, 5, 6), Task.REVISION to days(1, 2, 4, 5),
            ),
        )
        data = data.copy(portions = memorized, goalDay = today, goalToday = goalToday.map { it.id }, awrad = awrad)
        store.replaceAll(data)
        SalahAlarms.schedule(context)
    }

    /** Puts the reading reminder at the very minute of the next prayer, with that prayer's alert on, for the reminders check. */
    private fun clash(context: Context) {
        val store = Store.get(context)
        store.updateSettings { it.copy(salah = it.salah.copy(prayerAlerts = true)) }
        val (_, at) = Events.nextPrayer(store.current.settings.salah, Instant.now()) ?: return
        val t = at.atZone(java.time.ZoneId.systemDefault())
        store.updateAwrad { it.copy(reminders = it.reminders + (WirdKind.READING to WirdReminder(true, hour = t.hour, minute = t.minute))) }
        SalahAlarms.schedule(context)
        android.util.Log.i("ItqanClash", "at ${at.epochSecond}")
    }

    private fun remind(context: Context) {
        SalahAlarms.createChannels(context)
        context.getSharedPreferences("salah_alarm", Context.MODE_PRIVATE).edit().remove("wirdJoined").commit()
        val now = Instant.now()
        val t = Store.get(context).current.awrad.tasks.firstOrNull { it.id == "t2" }
        WirdAlarms.fire(
            context, listOfNotNull(SalahEvent(now, EventKind.READING), SalahEvent(now, EventKind.REVISION), t?.let { SalahEvent(now, EventKind.TASK, task = it.id) }), now, now,
        )
    }
}
