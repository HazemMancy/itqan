package com.hazem.itqan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How a daily reading amount is counted. */
enum class ReadingUnit(val quarters: Int) { PAGE(0), QUARTER(1), HIZB(4), JUZ(8) }

/**
 * The reading goal: a khatma from [startPage] to the Mushaf's last page by [endDay], or, with no [endDay], [amount] of
 * [unit] every day, going round the Mushaf. Days are epoch days.
 */
data class ReadingGoal(
    val startDay: Long,
    val endDay: Long? = null,
    val startPage: Int = 1,
    val unit: ReadingUnit = ReadingUnit.PAGE,
    val amount: Int = 4,
)

/** The revision goal: everything memorized once every [cycleDays], or (when 0) [pages] pages a day. */
data class RevisionGoal(val cycleDays: Int = 21, val pages: Int = 0)

enum class WirdKind { READING, REVISION, HIFZ }

/**
 * When a wird's reminder comes: [minutes] after prayer [prayer] (0 Fajr .. 4 Isha), or, when [prayer] is -1, at
 * [hour]:[minute]; on the [days] chosen (1 Monday .. 7 Sunday). It never comes once that wird is done.
 */
data class WirdReminder(
    val on: Boolean = false,
    val prayer: Int = -1,
    val minutes: Int = 20,
    val hour: Int = 21,
    val minute: Int = 0,
    val days: Set<Int> = ALL_DAYS,
) {
    companion object {
        val ALL_DAYS: Set<Int> = (1..7).toSet()
    }
}

enum class Repeat { ONCE, DAILY, DAYS }

/**
 * One line of the reader's to-do list. Ids that start with "app:" are Itqan's own (a wird, the adhkar, the hadith of the
 * day), whose name and place in the app Itqan knows; the others are the reader's. [prayer] is -1 with no time, 0..4 after
 * that prayer, or [AT_CLOCK] at [hour]:[minute]. [link] is a place in the app the task opens, or "".
 */
data class Task(
    val id: String,
    val title: String = "",
    val icon: String = "check",
    val color: Int = 0,
    val repeat: Repeat = Repeat.DAILY,
    val days: Set<Int> = emptySet(),
    val prayer: Int = -1,
    val hour: Int = 17,
    val minute: Int = 0,
    val remind: Boolean = false,
    val link: String = "",
    val note: String = "",
    val added: Long = 0,
) {
    val own: Boolean get() = !id.startsWith("app:")

    companion object {
        const val AT_CLOCK = 5
        const val READING = "app:reading"
        const val REVISION = "app:revision"
        const val HIFZ = "app:hifz"
        const val MORNING = "app:morning"
        const val EVENING = "app:evening"
        const val SLEEP = "app:sleep"
        const val HADITH = "app:hadith"
        /** One sitting with the ayahs whose mistakes keep coming back. */
        const val WEAK = "app:weak"
        /** A task's reminder comes this long after its prayer. */
        const val AFTER_PRAYER_MINUTES = 15

        /** Itqan's own task [id], at the time of day it belongs to. */
        fun app(id: String): Task = when (id) {
            MORNING -> Task(id, prayer = 0)
            EVENING -> Task(id, prayer = 2)
            SLEEP, HADITH -> Task(id, prayer = 4)
            HIFZ -> Task(id, prayer = 0)
            READING -> Task(id, prayer = 2)
            REVISION -> Task(id, prayer = 4)
            WEAK -> Task(id, repeat = Repeat.ONCE)
            else -> Task(id)
        }
    }
}

/** The reader's goals for reading and revision, their reminders, and the to-do list. Kept with the rest of [AppData]. */
data class AwradData(
    val reading: ReadingGoal? = null,
    val revision: RevisionGoal? = null,
    /** The Mushaf pages read on each day, kept while there is a reading goal. */
    val pages: Map<Long, Set<Int>> = emptyMap(),
    /** The portions to revise on [revisionDay], chosen once that day so the list stays put. */
    val revisionDay: Long = 0,
    val revisionToday: List<String> = emptyList(),
    val reminders: Map<WirdKind, WirdReminder> = emptyMap(),
    /** The to-do list, in the reader's order. */
    val tasks: List<Task> = emptyList(),
    /** The days each task was done. */
    val done: Map<String, Set<Long>> = emptyMap(),
    /** Tasks hidden for one day only: the task and that day. */
    val hidden: Map<String, Long> = emptyMap(),
    /** Suggestions the reader closed, and whether any are shown. */
    val dismissed: Set<String> = emptySet(),
    val suggest: Boolean = true,
) {
    fun reminder(kind: WirdKind): WirdReminder = reminders[kind] ?: WirdReminder()
}

/** The reading wird for one day. */
data class ReadingToday(
    /** How many pages today's share is, and how many of them are read. */
    val target: Int,
    val read: Int,
    /** The page to go on from, and the last page of today's share. */
    val next: Int,
    val last: Int,
    /** For a khatma: the pages read since it began, and all its pages. */
    val totalRead: Int,
    val total: Int,
    /** For a khatma that will end later than its date at a pace that stays bearable: the day it will end. */
    val expectedEnd: Long? = null,
) {
    val done: Boolean get() = read >= target
    val finished: Boolean get() = total > 0 && totalRead >= total
}

object Reading {
    /**
     * Today's share of the goal. A missed day is never added to the next one's: a khatma's pages left are shared out over
     * the days left, never more than twice the pace it began with (then its last day moves instead); a daily amount goes
     * on from the page the reader stopped at.
     */
    fun today(goal: ReadingGoal, log: Map<Long, Set<Int>>, today: Long): ReadingToday {
        val now = log[today].orEmpty()
        val end = goal.endDay
        if (end != null) {
            val all = (goal.startPage..Mushaf.PAGES).toList()
            val before = HashSet<Int>()
            for ((d, p) in log) if (d in goal.startDay until today) before += p
            val left = all.filter { it !in before }
            val readNow = left.filter { it in now }
            val totalDays = max(1L, end - goal.startDay + 1).toInt()
            val pace = (all.size + totalDays - 1) / totalDays
            val daysLeft = (end - today + 1).toInt()
            val share = when {
                left.isEmpty() -> 0
                daysLeft < 1 -> pace
                daysLeft == 1 -> min(left.size, pace * 2)
                else -> (left.size.toDouble() / daysLeft).roundToInt().coerceIn(1, pace * 2)
            }
            val target = min(share, left.size)
            val unread = left.filter { it !in now }
            // Rounding evens itself out along the way; only what a doubled pace can't fit moves the last day.
            val over = daysLeft < 1 || left.size > pace * 2 * daysLeft
            val late = if (target == 0 || !over) null else (today + (left.size + target - 1) / target - 1).takeIf { it > end }
            return ReadingToday(
                target, min(readNow.size, target), unread.firstOrNull() ?: Mushaf.PAGES,
                left.getOrElse(target - 1) { Mushaf.PAGES }, all.size - unread.size, all.size, late,
            )
        }
        // A daily amount: the place reached by the end of yesterday, then today's pages from it.
        val pending = HashSet<Int>()
        var pos = goal.startPage
        for (d in log.keys.filter { it in goal.startDay until today }.sorted()) {
            pending += log.getValue(d)
            while (pending.remove(pos)) pos = pos % Mushaf.PAGES + 1
        }
        val pages = if (goal.unit == ReadingUnit.PAGE) List(goal.amount.coerceIn(1, Mushaf.PAGES)) { (pos - 1 + it) % Mushaf.PAGES + 1 }
        else (pos..quartersEnd(pos, goal.amount * goal.unit.quarters)).toList()
        val unread = pages.filter { it !in now }
        return ReadingToday(pages.size, pages.size - unread.size, unread.firstOrNull() ?: (pages.last() % Mushaf.PAGES + 1), pages.last(), 0, 0)
    }

    /** The last page of [n] quarters of a hizb from the start of [page]. */
    private fun quartersEnd(page: Int, n: Int): Int {
        val (s, a) = Mushaf.PAGE_STARTS[page - 1]
        val next = Mushaf.quarterOf(s, a) + n
        if (next > Mushaf.QUARTER_STARTS.size) return Mushaf.PAGES
        val start = Mushaf.QUARTER_STARTS[next - 1]
        val p = Mushaf.pageOf(start.first, start.second)
        return max(page, if (Mushaf.PAGE_STARTS[p - 1] == start) p - 1 else p)
    }

    /** The pages still to read today, in order: what "I read it" marks as read. */
    fun left(goal: ReadingGoal, log: Map<Long, Set<Int>>, today: Long): List<Int> {
        val t = today(goal, log, today)
        val n = t.target - t.read
        val now = log[today].orEmpty()
        val before = if (goal.endDay == null) emptySet() else log.filterKeys { it in goal.startDay until today }.values.flatten().toSet()
        val out = ArrayList<Int>()
        var p = t.next
        var steps = 0
        while (out.size < n && steps++ < Mushaf.PAGES) {
            if (p !in now && p !in before) out += p
            p = p % Mushaf.PAGES + 1
        }
        return out
    }

    /** The least time a page of [words] words must stay open to count as read, in seconds: a fast reading of it. */
    fun seconds(words: Int): Int = (words * 0.27).roundToInt().coerceIn(5, 60)

    /** Keeps the log to what the goal still needs (a khatma's whole run; for a daily amount, its place is kept by it). */
    fun mark(d: AwradData, pages: Collection<Int>, today: Long, on: Boolean = true): AwradData {
        if (d.reading == null || pages.isEmpty()) return d
        val now = d.pages[today].orEmpty()
        val next = if (on) now + pages else now - pages.toSet()
        return if (next == now) d else d.copy(pages = if (next.isEmpty()) d.pages - today else d.pages + (today to next))
    }
}

object Revision {
    /** The average words on a page of the Mushaf, to turn pages into words. */
    const val PAGE_WORDS = 128

    /** What a day's share comes to, in words, for [total] words memorized. */
    fun dailyWords(goal: RevisionGoal, total: Int): Int =
        if (goal.cycleDays > 0) (total + goal.cycleDays - 1) / goal.cycleDays else goal.pages * PAGE_WORDS

    /**
     * Today's portions to revise, from everything memorized: first the ones with mistakes that keep coming back (up to
     * half of the day's share), then what the cycle has reached, what the spaced review asks for today, and the ones left
     * longest. Never empty while something memorized wasn't revised today.
     */
    fun choose(memorized: List<PortionState>, goal: RevisionGoal, today: Long, weak: (Passage) -> Boolean, words: (Passage) -> Int): List<Passage> {
        val share = dailyWords(goal, memorized.sumOf { words(it.passage) })
        val open = memorized.filter { it.lastDay < today }.sortedWith(compareBy({ it.lastDay }, { it.passage.surah }, { it.passage.fromAyah }))
        val out = LinkedHashSet<Passage>()
        var sum = 0
        fun take(from: List<PortionState>, limit: Int) {
            for (p in from) {
                if (sum >= limit && out.isNotEmpty()) return
                if (out.add(p.passage)) sum += words(p.passage)
            }
        }
        val weakOnes = open.filter { weak(it.passage) }
        if (weakOnes.isNotEmpty()) take(weakOnes, share / 2)
        if (goal.cycleDays > 0) take(open.filter { it.lastDay <= today - goal.cycleDays }, share)
        if (sum < share) take(open.filter { it.dueDay <= today }.sortedBy { it.dueDay }, share)
        if (sum < share || out.isEmpty()) take(open, share)
        return out.toList()
    }

    /**
     * What the reader had memorized before Itqan, put into review with its days spread over [cycle] days, so it doesn't
     * all come due at once. Portions already in review stay as they are.
     */
    fun addMemorized(portions: List<Passage>, state: (Passage) -> PortionState, today: Long, cycle: Int): List<PortionState> {
        val add = portions.map(state).filter { it.stage != Stage.REVIEW }
        val c = max(1, cycle)
        return add.mapIndexed { i, p ->
            val due = today + 1 + i.toLong() * c / add.size
            p.copy(
                stage = Stage.REVIEW, solid = (p.passage.fromAyah..p.passage.toAyah).toSet(),
                intervalDays = c, dueDay = due, lastDay = min(today - 1, due - c),
            )
        }
    }
}

object Awrad {
    /** Whether [t] is on the list for [day]. A one-off task stays until it is done. */
    fun shows(t: Task, d: AwradData, day: Long): Boolean {
        if (d.hidden[t.id] == day) return false
        return when (t.repeat) {
            Repeat.DAILY -> true
            Repeat.DAYS -> LocalDate.ofEpochDay(day).dayOfWeek.value in t.days
            Repeat.ONCE -> d.done[t.id].orEmpty().none { it < day }
        }
    }

    /** Today's portions of the revision goal and how many are done; null when the day's list isn't chosen yet. */
    fun revisionToday(a: AppData, today: Long): Pair<Int, Int>? {
        val d = a.awrad
        if (d.revision == null || d.revisionDay != today) return null
        return d.revisionToday.count { (a.portions[it]?.lastDay ?: 0) >= today } to d.revisionToday.size
    }

    /** The memorizing wird is done today: every portion of the goal's day is memorized, or, with no goal, one was today. */
    fun hifzDone(a: AppData, today: Long): Boolean =
        if (a.settings.goal != null && a.goalDay == today && a.goalToday.isNotEmpty()) a.goalToday.all { a.portions[it]?.stage == Stage.REVIEW }
        else a.portions.values.any { it.stage == Stage.REVIEW && it.reps == 0 && it.intervalDays == 1 && it.dueDay == today + 1 }

    fun wirdDone(kind: WirdKind, a: AppData, today: Long): Boolean = when (kind) {
        WirdKind.READING -> a.awrad.reading?.let { Reading.today(it, a.awrad.pages, today).done } ?: false
        WirdKind.REVISION -> revisionToday(a, today)?.let { (n, all) -> n >= all } ?: false
        WirdKind.HIFZ -> hifzDone(a, today)
    }

    /** Whether the reader has this wird at all: a reading or revision goal, or (always) memorizing. */
    fun has(kind: WirdKind, a: AppData): Boolean = when (kind) {
        WirdKind.READING -> a.awrad.reading != null
        WirdKind.REVISION -> a.awrad.revision != null
        WirdKind.HIFZ -> true
    }

    fun taskDone(id: String, a: AppData, today: Long): Boolean = when (id) {
        Task.READING -> wirdDone(WirdKind.READING, a, today)
        Task.REVISION -> wirdDone(WirdKind.REVISION, a, today)
        Task.HIFZ -> wirdDone(WirdKind.HIFZ, a, today)
        else -> today in a.awrad.done[id].orEmpty()
    }

    /** The to-do line of a wird, under which the days it was done are kept too. */
    fun taskOf(kind: WirdKind): String = when (kind) {
        WirdKind.READING -> Task.READING
        WirdKind.REVISION -> Task.REVISION
        WirdKind.HIFZ -> Task.HIFZ
    }

    fun isWird(id: String) = id == Task.READING || id == Task.REVISION || id == Task.HIFZ

    /** Marks [id] done (or not) on [day]; what is older than two months is dropped, except a one-off task's own day. */
    fun setDone(d: AwradData, id: String, day: Long, on: Boolean): AwradData {
        val days = d.done[id].orEmpty().filter { it > day - 60 }.toSet()
        return d.copy(done = d.done + (id to if (on) days + day else days - day))
    }

    /** [d] with Itqan's own task [id] on the list, at the end, unless it is there. */
    fun withApp(d: AwradData, id: String): AwradData = when {
        OFF + id in d.dismissed -> withApp(d.copy(dismissed = d.dismissed - id - (OFF + id)), id)
        d.tasks.none { it.id == id } -> d.copy(tasks = d.tasks + Task.app(id))
        // A one-off done before starts again.
        Task.app(id).repeat == Repeat.ONCE -> without(d, id).let { it.copy(tasks = it.tasks + Task.app(id)) }
        else -> d
    }

    fun without(d: AwradData, id: String): AwradData =
        d.copy(tasks = d.tasks.filter { it.id != id }, done = d.done - id, hidden = d.hidden - id)

    /** A task the reader took off the list, with all that is needed to put it back where it was. */
    class Removed(val task: Task, val at: Int, val done: Set<Long>?, val hidden: Long?, val dismissed: Set<String>)

    /**
     * Takes [id] off the list. One of Itqan's own isn't suggested straight back, and is kept in mind so that the page can
     * offer it again; a wird's goal and its reminder stay as they are.
     */
    fun remove(d: AwradData, id: String): Pair<AwradData, Removed>? {
        val at = d.tasks.indexOfFirst { it.id == id }
        val t = d.tasks.getOrNull(at) ?: return null
        val off = when {
            t.own || isWird(id) -> emptySet()
            else -> setOf(id, OFF + id)
        }
        return without(d, id).copy(dismissed = d.dismissed + off) to Removed(t, at, d.done[id], d.hidden[id], off - d.dismissed)
    }

    /** Undoes [remove]: the task in its place, with its days. */
    fun putBack(d: AwradData, r: Removed): AwradData {
        val id = r.task.id
        if (d.tasks.any { it.id == id }) return d
        return d.copy(
            tasks = d.tasks.toMutableList().apply { add(r.at.coerceIn(0, size), r.task) },
            done = r.done?.let { d.done + (id to it) } ?: d.done, hidden = r.hidden?.let { d.hidden + (id to it) } ?: d.hidden,
            dismissed = d.dismissed - r.dismissed,
        )
    }

    /** What the reader took off the list and can put on again: a wird that has a goal, and Itqan's own tasks. */
    fun removed(a: AppData, weak: Boolean): List<String> {
        val d = a.awrad
        fun off(id: String) = d.tasks.none { it.id == id }
        return buildList {
            if (d.reading != null && off(Task.READING)) add(Task.READING)
            if (d.revision != null && off(Task.REVISION)) add(Task.REVISION)
            if (a.settings.goal != null && off(Task.HIFZ)) add(Task.HIFZ)
            for (id in listOf(Task.MORNING, Task.EVENING, Task.SLEEP, Task.HADITH, Task.WEAK)) {
                if (OFF + id in d.dismissed && off(id) && (id != Task.WEAK || weak)) add(id)
            }
        }
    }

    private const val OFF = "off:"

    /** Puts the tasks [ids] in that order, in the places those tasks have on the list; the others stay where they are. */
    fun reorder(d: AwradData, ids: List<String>): AwradData {
        val byId = d.tasks.associateBy { it.id }
        val next = ids.distinct().mapNotNull { byId[it] }.iterator()
        val moving = ids.toSet()
        return d.copy(tasks = d.tasks.map { if (it.id in moving) next.next() else it })
    }

    /** Drops one-off tasks done before yesterday, so the list saved doesn't grow for ever. */
    fun tidy(d: AwradData, today: Long): AwradData {
        val old = d.tasks.filter { t -> t.repeat == Repeat.ONCE && d.done[t.id].orEmpty().any { it < today - 1 } }.map { it.id }.toSet()
        return if (old.isEmpty()) d else d.copy(tasks = d.tasks.filter { it.id !in old }, done = d.done - old, hidden = d.hidden - old)
    }

    /** The time of day a task belongs to: a wird's own reminder decides, else the task's time. */
    fun timed(t: Task, d: AwradData): Task {
        val kind = when (t.id) {
            Task.READING -> WirdKind.READING
            Task.REVISION -> WirdKind.REVISION
            Task.HIFZ -> WirdKind.HIFZ
            else -> return t
        }
        val r = d.reminder(kind)
        return if (!r.on) t else if (r.prayer >= 0) t.copy(prayer = r.prayer) else t.copy(prayer = Task.AT_CLOCK, hour = r.hour, minute = r.minute)
    }

    /**
     * The part of the day a task is listed under: 0 Fajr and the morning, 1 Dhuhr, 2 Asr, 3 Maghrib and Isha, 4 any
     * time. [starts]: the minutes of the day Dhuhr, Asr and Maghrib begin at.
     */
    fun slot(t: Task, starts: List<Int> = STARTS): Int = when (t.prayer) {
        -1 -> ANY_TIME
        Task.AT_CLOCK -> slotAt(t.hour * 60 + t.minute, starts)
        4 -> 3
        else -> t.prayer
    }

    fun slotAt(minute: Int, starts: List<Int> = STARTS): Int = starts.count { minute >= it }

    const val ANY_TIME = 4
    /** With no place set: noon, 3 PM and 6 PM. */
    val STARTS = listOf(12 * 60, 15 * 60, 18 * 60)

    /** The ids Itqan suggests now, the most helpful first; never what is on the list already or was closed. */
    fun suggestions(a: AppData, weak: Boolean, slot: Int, today: Long): List<String> {
        val d = a.awrad
        if (!d.suggest) return emptyList()
        val all = buildList {
            if (weak) add(Task.WEAK)
            if (d.reading == null) add(Task.READING)
            if (d.revision == null && a.portions.values.any { it.stage == Stage.REVIEW }) add(Task.REVISION)
            addAll(if (slot < 2) listOf(Task.MORNING, Task.EVENING, Task.SLEEP) else listOf(Task.EVENING, Task.SLEEP, Task.MORNING))
            add(Task.HADITH)
        }
        return all.filter { id -> id !in d.dismissed && d.tasks.none { it.id == id && (it.repeat != Repeat.ONCE || shows(it, d, today)) } }.take(3)
    }

    // Saving. Everything is inside AppData's own JSON, so the backup file and Android's own backup carry it.

    fun encode(d: AwradData): JSONObject = JSONObject().apply {
        d.reading?.let { g ->
            put("reading", JSONObject().apply {
                put("start", g.startDay)
                g.endDay?.let { put("end", it) }
                put("page", g.startPage)
                put("unit", g.unit.name)
                put("amount", g.amount)
            })
        }
        d.revision?.let { put("revision", JSONObject().put("cycle", it.cycleDays).put("pages", it.pages)) }
        put("pages", JSONObject().apply { d.pages.forEach { (day, p) -> put(day.toString(), ranges(p)) } })
        put("revisionDay", d.revisionDay)
        put("revisionToday", JSONArray(d.revisionToday))
        put("reminders", JSONObject().apply {
            d.reminders.forEach { (k, r) ->
                put(k.name, JSONObject().apply {
                    put("on", r.on)
                    put("prayer", r.prayer)
                    put("minutes", r.minutes)
                    put("hour", r.hour)
                    put("minute", r.minute)
                    put("days", JSONArray(r.days.sorted()))
                })
            }
        })
        put("tasks", JSONArray().apply {
            d.tasks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("icon", t.icon)
                    put("color", t.color)
                    put("repeat", t.repeat.name)
                    put("days", JSONArray(t.days.sorted()))
                    put("prayer", t.prayer)
                    put("hour", t.hour)
                    put("minute", t.minute)
                    put("remind", t.remind)
                    put("link", t.link)
                    put("note", t.note)
                    put("added", t.added)
                })
            }
        })
        put("done", JSONObject().apply { d.done.forEach { (id, days) -> put(id, JSONArray(days.sorted())) } })
        put("hidden", JSONObject().apply { d.hidden.forEach { (id, day) -> put(id, day) } })
        put("dismissed", JSONArray(d.dismissed.sorted()))
        put("suggest", d.suggest)
    }

    fun decode(o: JSONObject): AwradData {
        fun ints(a: JSONArray?): List<Int> = a?.let { List(it.length()) { i -> it.optInt(i) } } ?: emptyList()
        fun strings(a: JSONArray?): List<String> = a?.let { List(it.length()) { i -> it.optString(i) } } ?: emptyList()
        fun days(a: JSONArray?) = ints(a).filter { it in 1..7 }.toSet()
        val pages = HashMap<Long, Set<Int>>()
        o.optJSONObject("pages")?.let { p -> for (k in p.keys()) k.toLongOrNull()?.let { day -> pages[day] = pagesOf(p.optString(k)) } }
        val done = HashMap<String, Set<Long>>()
        o.optJSONObject("done")?.let { p ->
            for (k in p.keys()) done[k] = p.optJSONArray(k)?.let { a -> List(a.length()) { i -> a.optLong(i) }.toSet() } ?: emptySet()
        }
        val hidden = HashMap<String, Long>()
        o.optJSONObject("hidden")?.let { p -> for (k in p.keys()) hidden[k] = p.optLong(k) }
        val reminders = HashMap<WirdKind, WirdReminder>()
        o.optJSONObject("reminders")?.let { all ->
            for (k in WirdKind.entries) all.optJSONObject(k.name)?.let { r ->
                reminders[k] = WirdReminder(
                    r.optBoolean("on"), r.optInt("prayer", -1).coerceIn(-1, 4), r.optInt("minutes", 20).coerceIn(0, 180),
                    r.optInt("hour", 21).coerceIn(0, 23), r.optInt("minute").coerceIn(0, 59), days(r.optJSONArray("days")),
                )
            }
        }
        val tasks = o.optJSONArray("tasks")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("id").isNotBlank() }.map { t ->
                Task(
                    t.optString("id"), t.optString("title"), t.optString("icon", "check"), t.optInt("color"),
                    Repeat.entries.firstOrNull { it.name == t.optString("repeat") } ?: Repeat.DAILY, days(t.optJSONArray("days")),
                    t.optInt("prayer", -1).coerceIn(-1, Task.AT_CLOCK), t.optInt("hour", 17).coerceIn(0, 23), t.optInt("minute").coerceIn(0, 59),
                    t.optBoolean("remind"), t.optString("link"), t.optString("note"), t.optLong("added"),
                )
            }.distinctBy { it.id }
        } ?: emptyList()
        return AwradData(
            reading = o.optJSONObject("reading")?.let { g ->
                ReadingGoal(
                    g.optLong("start"), if (g.has("end")) g.optLong("end") else null, g.optInt("page", 1).coerceIn(1, Mushaf.PAGES),
                    ReadingUnit.entries.firstOrNull { it.name == g.optString("unit") } ?: ReadingUnit.PAGE, g.optInt("amount", 4).coerceIn(1, 60),
                )
            },
            revision = o.optJSONObject("revision")?.let { r ->
                val cycle = r.optInt("cycle", 21).coerceIn(0, 365)
                RevisionGoal(cycle, r.optInt("pages").coerceIn(if (cycle == 0) 1 else 0, 60))
            },
            pages = pages,
            revisionDay = o.optLong("revisionDay"),
            revisionToday = strings(o.optJSONArray("revisionToday")),
            reminders = reminders,
            tasks = tasks,
            done = done,
            hidden = hidden,
            dismissed = strings(o.optJSONArray("dismissed")).toSet(),
            suggest = o.optBoolean("suggest", true),
        )
    }

    /** "3-9,12": pages in short, so a whole khatma's log stays small. */
    fun ranges(pages: Set<Int>): String {
        val out = StringBuilder()
        var from = -1
        var to = -1
        fun flush() {
            if (from < 0) return
            if (out.isNotEmpty()) out.append(',')
            out.append(from)
            if (to > from) out.append('-').append(to)
        }
        for (p in pages.sorted()) {
            if (from >= 0 && p == to + 1) to = p else {
                flush()
                from = p
                to = p
            }
        }
        flush()
        return out.toString()
    }

    fun pagesOf(s: String): Set<Int> = s.split(',').flatMap { part ->
        val a = part.substringBefore('-').trim().toIntOrNull() ?: return@flatMap emptyList<Int>()
        val b = part.substringAfter('-', "$a").trim().toIntOrNull() ?: a
        (a..b).filter { it in 1..Mushaf.PAGES }
    }.toSet()

    /**
     * Data saved before the awrad (1.12 and earlier): the memorizing goal joins the to-do list, and its two older
     * reminders become the one memorizing reminder, at the time the reader had chosen. With both on, the one after Fajr
     * moves over and the daily one stays as it was, so none is lost.
     */
    fun migrate(d: AppData): AppData {
        val s = d.settings
        val moved = when {
            s.salah.wird -> WirdReminder(true, prayer = 0, minutes = s.salah.wirdMinutes)
            s.reminderOn -> WirdReminder(true, prayer = -1, hour = s.reminderHour, minute = s.reminderMinute)
            else -> null
        }
        val awrad = AwradData(
            reminders = if (moved != null) mapOf(WirdKind.HIFZ to moved) else emptyMap(),
            tasks = if (s.goal != null) listOf(Task.app(Task.HIFZ)) else emptyList(),
        )
        return d.copy(
            awrad = awrad,
            settings = s.copy(reminderOn = s.reminderOn && s.salah.wird, salah = s.salah.copy(wird = false)),
        )
    }
}
