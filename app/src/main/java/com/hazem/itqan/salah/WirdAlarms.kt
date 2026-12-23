package com.hazem.itqan.salah

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hazem.itqan.R
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.SurahNames
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.widget.SalahWidget
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The gentle reminders of the awrad and of the reader's own tasks. They ring on the same single alarm as the prayers
 * ([SalahAlarms]). A wird that is done never reminds. The awrad share one notification: it lists what is left, and a wird
 * whose own time is within half an hour joins it instead of ringing again.
 */
object WirdAlarms {
    const val CHANNEL = "awrad"
    const val ACTION_LATER = "com.hazem.itqan.WIRD_LATER"
    const val ACTION_DONE = "com.hazem.itqan.WIRD_DONE"
    /** "wird", or a task's id. */
    const val EXTRA_WHAT = "what"
    const val WIRD = "wird"
    val JOIN: Duration = Duration.ofMinutes(30)
    val LATER: Duration = Duration.ofHours(1)
    private const val ID = 124
    private const val TAG_TASK = "task"
    private const val PREFS = "salah_alarm"
    private const val LATERS = "laters"
    private const val JOINED = "wirdJoined"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_awrad), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_awrad_desc)
            },
        )
    }

    // "Later": what was put off, and until when. Of this phone only, so it stays out of the backups.

    private fun laters(context: Context): Map<String, Instant> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(LATERS, emptySet()).orEmpty()
            .mapNotNull { v -> v.substringBefore('|').toLongOrNull()?.let { v.substringAfter('|') to Instant.ofEpochMilli(it) } }.toMap()

    @Synchronized
    private fun setLater(context: Context, what: String, at: Instant?) {
        val next = laters(context).filterKeys { it != what }.let { if (at != null) it + (what to at) else it }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(LATERS, next.map { (k, v) -> "${v.toEpochMilli()}|$k" }.toSet()).apply()
    }

    /** The next thing put off that is still to come, for the alarm. */
    fun nextLater(context: Context, now: Instant): Instant? = laters(context).values.filter { it.isAfter(now) }.minOrNull()

    /** Shows what [events] and the things put off call for now; without a sound when [quiet] (the adhan is playing). */
    fun fire(context: Context, events: List<SalahEvent>, now: Instant, until: Instant, quiet: Boolean = false) {
        val a = Store.get(context).current
        val day = LocalDate.now()
        val today = day.toEpochDay()
        val back = laters(context).filterValues { !it.isAfter(until) }.keys
        back.forEach { setLater(context, it, null) }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val joined = prefs.getStringSet(JOINED, emptySet()).orEmpty().filter { it.startsWith("$today:") }.toSet()
        val rang = events.mapNotNull { kindOf(it.kind) }.filter { "$today:$it" !in joined }.toSet()
        if (rang.isNotEmpty() || WIRD in back) {
            val times = Events.wirdTimes(a.settings.salah, a.awrad, day, ZoneId.systemDefault(), SalahAlarms.isRamadan)
            val show = WirdKind.entries.filter { k -> (k in rang || times[k]?.isBefore(until.plus(JOIN)) == true) && Awrad.has(k, a) && !Awrad.wirdDone(k, a, today) }
            val ahead = show.filter { k -> times[k]?.isAfter(until) == true }
            prefs.edit().putStringSet(JOINED, joined + ahead.map { "$today:$it" }).apply()
            if (show.isNotEmpty()) wird(context, a, show, today, quiet)
        }

        val tasks = events.filter { it.kind == EventKind.TASK }.mapNotNull { it.task } + back.filter { it != WIRD }
        for (id in tasks.distinct()) {
            val t = a.awrad.tasks.firstOrNull { it.id == id } ?: continue
            if (Awrad.shows(t, a.awrad, today) && !Awrad.taskDone(id, a, today)) task(context, t, quiet)
        }
    }

    fun kindOf(k: EventKind): WirdKind? = when (k) {
        EventKind.READING -> WirdKind.READING
        EventKind.REVISION -> WirdKind.REVISION
        EventKind.HIFZ -> WirdKind.HIFZ
        else -> null
    }

    private fun digits(context: Context, s: String) =
        com.hazem.itqan.ui.localDigits(s, context.resources.configuration.locales[0].language == "ar")

    fun title(kind: WirdKind): Int = when (kind) {
        WirdKind.READING -> R.string.wird_reading
        WirdKind.REVISION -> R.string.wird_revision
        WirdKind.HIFZ -> R.string.wird_hifz
    }

    /** What is left of a wird, in a few words ("4 pages: Al-An'am, from page 138 to 141"). */
    private fun left(context: Context, a: AppData, kind: WirdKind, today: Long, short: Boolean): String = when (kind) {
        WirdKind.READING -> a.awrad.reading?.let { g ->
            val t = Reading.today(g, a.awrad.pages, today)
            val n = t.target - t.read
            val pages = context.resources.getQuantityString(R.plurals.pages_left, n, digits(context, "$n"))
            if (short) pages else {
                val (s, _) = Mushaf.PAGE_STARTS[t.next - 1]
                val name = SurahNames.list[s - 1].let { if (context.resources.configuration.locales[0].language == "ar") it.first else it.second }
                pages + "\n" + context.getString(R.string.wird_from_page, name, digits(context, "${t.next}"))
            }
        } ?: ""
        WirdKind.REVISION -> Awrad.revisionToday(a, today)?.let { (done, all) ->
            context.resources.getQuantityString(R.plurals.portions_left, all - done, digits(context, "${all - done}"))
        } ?: context.getString(R.string.wird_revision_ready)
        WirdKind.HIFZ -> SalahWidget.wird(context) ?: context.getString(R.string.notif_wird_text_plain)
    }

    private fun wird(context: Context, a: AppData, kinds: List<WirdKind>, today: Long, quiet: Boolean) {
        if (!SalahAlarms.allowedToNotify(context)) return
        val one = kinds.singleOrNull()
        val title = if (one != null) context.getString(title(one)) else context.getString(R.string.wird_left_today)
        val text = if (one != null) left(context, a, one, today, false)
        else kinds.joinToString("\n") { context.getString(R.string.wird_line, context.getString(title(it)), left(context, a, it, today, true)) }
        val open = when (one) {
            WirdKind.READING -> "mushaf"
            WirdKind.HIFZ -> "wird"
            WirdKind.REVISION -> "revision"
            null -> "awrad"
        }
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.replace("\n", " · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(SalahAlarms.openIntent(context, open, 140))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setSilent(quiet)
            .setTimeoutAfter(6 * 3_600_000L)
            .addAction(0, context.getString(R.string.wird_later), action(context, ACTION_LATER, WIRD))
        if (one == WirdKind.READING) {
            val t = Reading.today(a.awrad.reading!!, a.awrad.pages, today)
            b.setProgress(t.target, t.read, false)
            b.addAction(0, context.getString(R.string.wird_read_it), action(context, ACTION_DONE, WIRD))
        }
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(ID, b.build())
    }

    private fun task(context: Context, t: Task, quiet: Boolean) {
        if (!SalahAlarms.allowedToNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(taskTitle(context, t))
            .setContentText(t.note.ifBlank { context.getString(R.string.tasks_title) })
            .setContentIntent(SalahAlarms.openIntent(context, "task:" + t.id, 1000 + (t.id.hashCode() and 0xFFFF)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setSilent(quiet)
            .setTimeoutAfter(6 * 3_600_000L)
            .addAction(0, context.getString(R.string.task_done), action(context, ACTION_DONE, t.id))
            .addAction(0, context.getString(R.string.wird_later), action(context, ACTION_LATER, t.id))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(TAG_TASK + t.id, ID, n)
    }

    fun taskTitle(context: Context, t: Task): String = appTitle(t.id)?.let { context.getString(it) } ?: t.title

    fun appTitle(id: String): Int? = when (id) {
        Task.READING -> R.string.wird_reading
        Task.REVISION -> R.string.wird_revision
        Task.HIFZ -> R.string.wird_hifz
        Task.MORNING -> R.string.task_morning
        Task.EVENING -> R.string.task_evening
        Task.SLEEP -> R.string.task_sleep
        Task.HADITH -> R.string.home_hadith
        Task.WEAK -> R.string.task_weak
        else -> null
    }

    private fun action(context: Context, action: String, what: String): PendingIntent = PendingIntent.getBroadcast(
        context, 141,
        Intent(context, SalahAlarmReceiver::class.java).setAction(action).setData(Uri.parse("itqan:" + Uri.encode(what))).putExtra(EXTRA_WHAT, what),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** A whole minute, as every other reminder: one alarm shows what its whole next minute holds, a prayer's alert too. */
    private fun wholeMinute(t: Instant): Instant = t.plusSeconds(59).truncatedTo(java.time.temporal.ChronoUnit.MINUTES)

    /** A button of a reminder: "Later" brings it back in an hour, "Done" marks it. */
    fun onAction(context: Context, intent: Intent) {
        val what = intent.getStringExtra(EXTRA_WHAT) ?: return
        val nm = NotificationManagerCompat.from(context)
        if (what == WIRD) nm.cancel(ID) else nm.cancel(TAG_TASK + what, ID)
        if (intent.action == ACTION_LATER) setLater(context, what, wholeMinute(Instant.now().plus(LATER)))
        else {
            val today = Store.today()
            Store.get(context).updateAwrad { d ->
                if (what != WIRD) Awrad.setDone(d, what, today, true)
                else d.reading?.let { g -> Reading.mark(d, Reading.left(g, d.pages, today), today) } ?: d
            }
        }
        SalahAlarms.schedule(context)
    }

    /** Takes the awrad reminder away once nothing of it is left, and a task's once it is done. */
    fun clearDone(context: Context, a: AppData) {
        val today = Store.today()
        if (WirdKind.entries.all { !Awrad.has(it, a) || !a.awrad.reminder(it).on || Awrad.wirdDone(it, a, today) }) {
            NotificationManagerCompat.from(context).cancel(ID)
            setLater(context, WIRD, null)
        }
    }

    fun clearTask(context: Context, id: String) {
        NotificationManagerCompat.from(context).cancel(TAG_TASK + id, ID)
        setLater(context, id, null)
    }
}
