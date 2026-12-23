package com.hazem.itqan.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Rating
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.ReadingGoal
import com.hazem.itqan.data.ReadingUnit
import com.hazem.itqan.data.Revision
import com.hazem.itqan.data.RevisionGoal
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.data.WirdReminder
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt

/** A date in the app's language: "7 فبراير". */
@Composable
internal fun dayText(day: Long, weekday: Boolean = false): String =
    localDigits(LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(if (weekday) "EEEE d MMMM" else "d MMMM", LocalConfiguration.current.locales[0])), isArabic())

/** A page's surah, for "Al-An'am, page 138". */
@Composable
internal fun pageLabel(quran: Quran, page: Int): String =
    stringResource(R.string.wird_from_page, surahLabel(quran.surah(Mushaf.PAGE_STARTS[page - 1].first)), num(page))

/** The three awrad, each with its goal, today's share, the week behind and the way on. */
@Composable
fun AwradScreen(
    quran: Quran, store: Store, hifz: PortionState?,
    onBack: () -> Unit, onRead: () -> Unit, onReadingGoal: () -> Unit, onRevision: () -> Unit, onHifz: () -> Unit, onHifzGoal: () -> Unit, onReminders: () -> Unit,
) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val today = rememberToday().toEpochDay()
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(R.string.awrad_mine), localDigits(HijriDate.of(LocalDate.ofEpochDay(today)).format(isArabic()), isArabic()), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val goal = data.awrad.reading
            val reading = wirdView(WirdKind.READING, quran, data, today, hifz)
            if (goal == null) SetGoal(reading, stringResource(R.string.reading_goal_sub), onReadingGoal)
            else {
                val t = Reading.today(goal, data.awrad.pages, today)
                WirdCard(
                    reading, data, today,
                    sub = goal.endDay?.let { stringResource(R.string.khatma_until, dayText(max(it, t.expectedEnd ?: it))) }
                        ?: stringResource(R.string.reading_every_day, amountText(goal.unit, goal.amount)),
                    line = when {
                        t.finished -> stringResource(R.string.khatma_done)
                        t.done -> stringResource(R.string.wird_done_today)
                        else -> pageLabel(quran, t.next)
                    },
                    onEdit = onReadingGoal,
                    button = if (t.finished) stringResource(R.string.khatma_new) else stringResource(if (t.done) R.string.wird_read_more else R.string.wird_go_on),
                    main = !t.done, onGo = if (t.finished) onReadingGoal else onRead,
                    extra = if (t.done) null else stringResource(R.string.wird_read_elsewhere) to {
                        changeAwrad(context, store) { d -> d.reading?.let { Reading.mark(d, Reading.left(it, d.pages, today), today) } ?: d }
                    },
                    foot = if (goal.endDay == null || t.finished) null else if (t.totalRead == 0) stringResource(R.string.khatma_total, pluralStringResource(R.plurals.pages, t.total, num(t.total)))
                    else stringResource(R.string.khatma_progress, num(t.totalRead), num(t.total)),
                )
            }
            val rev = wirdView(WirdKind.REVISION, quran, data, today, hifz)
            val rg = data.awrad.revision
            if (rg == null) SetGoal(rev, stringResource(R.string.revision_goal_sub), onRevision)
            else {
                val next = data.awrad.revisionToday.mapNotNull(Passage::parse).firstOrNull { (data.portions[it.id]?.lastDay ?: 0) < today }
                WirdCard(
                    rev, data, today, sub = revisionText(rg),
                    line = if (rev.done || next == null) stringResource(if (rev.done) R.string.wird_done_today else R.string.revision_none_today) else passageTitle(quran, next) + " · " + passageRange(next),
                    onEdit = onRevision, button = stringResource(R.string.wird_revise), main = false, onGo = onRevision,
                )
            }
            val h = wirdView(WirdKind.HIFZ, quran, data, today, hifz)
            WirdCard(
                h, data, today,
                sub = data.settings.goal?.let { if (it.juz == 0) stringResource(R.string.goal_title_all) else stringResource(R.string.goal_title_juz, num(it.juz)) } ?: stringResource(R.string.goal_set),
                line = if (h.done) stringResource(R.string.wird_done_today) else hifz?.let { passageTitle(quran, it.passage) + " · " + passageRange(it.passage) } ?: "",
                onEdit = onHifzGoal, button = stringResource(if (h.done) R.string.wird_one_more else R.string.wird_recite), main = false, onGo = onHifz,
            )
            LinkCard(ItqanIcons.Bell, stringResource(R.string.reminders_title), remindersLine(data), onClick = onReminders)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun remindersLine(data: AppData): String {
    val on = WirdKind.entries.filter { data.awrad.reminder(it).on }
    return if (on.isEmpty()) stringResource(R.string.reminders_none) else on.map { reminderText(data.awrad.reminder(it)) }.joinToString(" · ")
}

@Composable
internal fun reminderText(r: WirdReminder): String =
    if (r.prayer < 0) clockText(r.hour, r.minute)
    else pluralStringResource(R.plurals.after_prayer, r.minutes, stringResource(Salah.nameOf(r.prayer)), num(r.minutes))

@Composable
private fun revisionText(g: RevisionGoal): String =
    if (g.cycleDays > 0) pluralStringResource(R.plurals.revision_cycle, g.cycleDays, num(g.cycleDays))
    else stringResource(R.string.reading_every_day, pluralStringResource(R.plurals.pages, g.pages, num(g.pages)))

@Composable
internal fun amountText(unit: ReadingUnit, n: Int): String = pluralStringResource(
    when (unit) {
        ReadingUnit.PAGE -> R.plurals.pages
        ReadingUnit.QUARTER -> R.plurals.quarters
        ReadingUnit.HIZB -> R.plurals.hizbs
        ReadingUnit.JUZ -> R.plurals.juzs
    }, n, num(n),
)

@Composable
private fun IconDot(icon: ImageVector) {
    Box(Modifier.size(38.dp).background(Palette.GreenTint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SetGoal(v: WirdView, sub: String, onClick: () -> Unit) {
    ItqanCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(v.icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(v.title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        MainButton(stringResource(R.string.wird_set_goal), Modifier.fillMaxWidth(), onClick = onClick)
    }
}

@Composable
private fun WirdCard(
    v: WirdView, data: AppData, today: Long, sub: String, line: String, onEdit: () -> Unit, button: String, main: Boolean, onGo: () -> Unit,
    extra: Pair<String, () -> Unit>? = null, foot: String? = null,
) {
    ItqanCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDot(v.icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(v.title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            TextButton(onClick = onEdit) { Text(stringResource(R.string.goal_edit), color = Palette.GreenText) }
        }
        Spacer(Modifier.height(8.dp))
        Bar(v.progress)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (!v.done) Text(v.text, style = MaterialTheme.typography.titleSmall)
                Text(line, style = MaterialTheme.typography.bodySmall, color = if (v.done) Palette.GreenText else Palette.Muted)
            }
            Spacer(Modifier.width(8.dp))
            if (main) MainButton(button, onClick = onGo) else SideButton(button, onClick = onGo)
        }
        if (extra != null) TextButton(onClick = extra.second) { Text(extra.first, color = Palette.GreenText) }
        Spacer(Modifier.height(8.dp))
        WeekDots(v.kind, data, today)
        if (foot != null) Text(foot, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(top = 8.dp))
    }
}

/** The last day before the next Ramadan, when it is 7 to 240 days away. */
private fun beforeRamadan(today: Long): Long? =
    (today + 7..today + 240).firstOrNull { HijriDate.of(LocalDate.ofEpochDay(it)).let { h -> h.month == 9 && h.day == 1 } }?.minus(1)

/** Setting the reading goal: a khatma by a day, or an amount every day. */
@Composable
fun ReadingGoalScreen(quran: Quran, store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val today = rememberToday().toEpochDay()
    val old = data.awrad.reading
    val running = old?.endDay != null && !Reading.today(old, data.awrad.pages, today).finished
    val ramadan = remember(today) { beforeRamadan(today) }
    var khatma by rememberSaveable { mutableStateOf(old == null || old.endDay != null) }
    var end by rememberSaveable { mutableLongStateOf(old?.endDay?.takeIf { it > today } ?: ramadan ?: (today + 29)) }
    // Where the reader is: the page the present goal goes on from, else the page last open in the Mushaf.
    val here = when {
        old == null -> data.settings.lastMushafPage.coerceIn(1, Mushaf.PAGES)
        old.endDay != null && !running -> 1
        else -> Reading.today(old, data.awrad.pages, today).next
    }
    // Where to begin: 0 goes on from [here], else the page the reader chose.
    var from by rememberSaveable { mutableIntStateOf(0) }
    var unit by rememberSaveable { mutableStateOf(old?.unit ?: ReadingUnit.PAGE) }
    var amount by rememberSaveable { mutableIntStateOf(old?.amount ?: 4) }
    var askPage by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(R.string.reading_goal), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PickSection(null) {
                PickChip(stringResource(R.string.reading_khatma), khatma) { khatma = true }
                PickChip(stringResource(R.string.reading_daily), !khatma) { khatma = false }
            }
            if (khatma) PickSection(stringResource(R.string.khatma_when)) {
                val choices = listOfNotNull(
                    ramadan?.let { it to stringResource(R.string.khatma_before_ramadan) },
                    today + 29 to stringResource(R.string.goal_1m), today + 59 to stringResource(R.string.goal_2m), today + 89 to stringResource(R.string.goal_3m),
                )
                choices.forEach { (d, label) -> PickChip(label, end == d) { end = d } }
                val other = choices.none { it.first == end }
                PickChip(if (other) dayText(end) else stringResource(R.string.khatma_pick_day), other) {
                    val at = LocalDate.ofEpochDay(end)
                    DatePickerDialog(context, { _, y, m, d -> end = max(today, LocalDate.of(y, m + 1, d).toEpochDay()) }, at.year, at.monthValue - 1, at.dayOfMonth).apply {
                        datePicker.minDate = System.currentTimeMillis()
                    }.show()
                }
            }
            else {
                PickSection(stringResource(R.string.reading_how_much)) {
                    listOf(ReadingUnit.PAGE to R.string.unit_pages, ReadingUnit.QUARTER to R.string.unit_quarters, ReadingUnit.HIZB to R.string.unit_hizbs, ReadingUnit.JUZ to R.string.unit_juzs)
                        .forEach { (u, label) -> PickChip(stringResource(label), unit == u) { if (unit != u) { unit = u; amount = if (u == ReadingUnit.PAGE) 4 else 1 } } }
                }
                ItqanCard(padding = 10.dp) { Stepper(amountText(unit, amount), amount, 1, if (unit == ReadingUnit.PAGE) 60 else 8) { amount = it } }
            }
            // The same kind of goal, begun where it is: its days and pages go on. Anything else begins afresh.
            val keep = from == 0 && old != null && (if (khatma) running else old.endDay == null)
            val start = if (from == 0) here else from
            val goal = when {
                keep && old != null -> if (khatma) old.copy(endDay = end) else old.copy(unit = unit, amount = amount)
                khatma -> ReadingGoal(today, end, start)
                else -> ReadingGoal(today, null, start, unit, amount)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (start > 1) R.string.reading_goes_on else R.string.reading_begins, pageLabel(quran, start)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { askPage = true }) { Text(stringResource(R.string.reading_elsewhere), color = Palette.GreenText) }
            }
            val t = Reading.today(goal, if (keep) data.awrad.pages else emptyMap(), today)
            ItqanCard(background = Palette.GreenTint, padding = 16.dp) {
                Text(stringResource(R.string.reading_plan), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText)
                Text(if (khatma) pluralStringResource(R.plurals.about_pages_a_day, t.target, num(t.target)) else stringResource(R.string.reading_every_day, pluralStringResource(R.plurals.pages, t.target, num(t.target))), style = MaterialTheme.typography.titleLarge)
                if (khatma) {
                    Text(stringResource(R.string.khatma_from_to, dayText(today, true), dayText(end, true)), style = MaterialTheme.typography.bodyMedium)
                    t.expectedEnd?.let { Text(stringResource(R.string.khatma_later, dayText(it)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
                } else {
                    val days = (Mushaf.PAGES.toDouble() / max(1, t.target)).roundToInt()
                    Text(pluralStringResource(R.plurals.khatma_every, days, num(days)), style = MaterialTheme.typography.bodyMedium)
                }
            }
            ReminderCard(WirdKind.READING, store)
            MainButton(stringResource(if (old == null || !keep) R.string.wird_begin else R.string.save), Modifier.fillMaxWidth()) {
                changeAwrad(context, store) { d ->
                    d.copy(reading = goal, pages = if (keep) d.pages else emptyMap()).let { if (d.reading == null) Awrad.withApp(it, Task.READING) else it }
                }
                onBack()
            }
            if (old != null) TextButton(onClick = {
                changeAwrad(context, store) { d -> Awrad.without(d.copy(reading = null, pages = emptyMap()), Task.READING) }
                onBack()
            }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.goal_remove), color = Palette.Muted) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (askPage) {
        var text by remember { mutableStateOf("") }
        val n = text.trim().toIntOrNull()
        AlertDialog(
            onDismissRequest = { askPage = false },
            title = { Text(stringResource(R.string.reading_from)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PickChip(stringResource(R.string.reading_from_start), text == "1") { text = "1" }
                    OutlinedTextField(
                        text, { text = it.take(3) }, singleLine = true, label = { Text(stringResource(R.string.reading_page_number)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = { TextButton(enabled = n in 1..Mushaf.PAGES, onClick = { askPage = false; from = n ?: 1 }) { Text(stringResource(R.string.save), color = Palette.GreenText) } },
            dismissButton = { TextButton(onClick = { askPage = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
}

/** The revision goal and today's portions, drawn from what is memorized and from the mistakes that keep coming back. */
@Composable
fun RevisionScreen(quran: Quran, store: Store, plan: List<Passage>, progress: Progress, onBack: () -> Unit, onRecite: (Passage) -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val today = rememberToday().toEpochDay()
    val goal = data.awrad.revision
    val memorized = data.portions.values.filter { it.stage == Stage.REVIEW }
    val words = remember(data.portions) { memorized.sumOf { progress.words(it.passage) } }
    val pages = (words.toDouble() / Revision.PAGE_WORDS).roundToInt()
    var adding by remember { mutableStateOf(false) }
    fun set(g: RevisionGoal) = changeAwrad(context, store) { d -> d.copy(revision = g, revisionDay = 0).let { if (d.revision == null) Awrad.withApp(it, Task.REVISION) else it } }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(R.string.revision_goal), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ItqanCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconDot(ItqanIcons.Book)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.revision_memorized), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (memorized.isEmpty()) stringResource(R.string.revision_nothing) else pluralStringResource(R.plurals.about_pages, max(1, pages), num(max(1, pages))),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        )
                    }
                    TextButton(onClick = { adding = true }) { Text(stringResource(R.string.revision_add), color = Palette.GreenText) }
                }
            }
            PickSection(stringResource(R.string.revision_every)) {
                listOf(7 to R.string.cycle_week, 14 to R.string.cycle_2weeks, 21 to R.string.cycle_3weeks, 30 to R.string.goal_1m).forEach { (d, label) ->
                    PickChip(stringResource(label), goal?.cycleDays == d) { set(RevisionGoal(d)) }
                }
                PickChip(stringResource(R.string.revision_fixed), goal?.cycleDays == 0) { if (goal?.cycleDays != 0) set(RevisionGoal(0, 2)) }
            }
            if (goal != null && goal.cycleDays == 0) ItqanCard(padding = 10.dp) {
                Stepper(pluralStringResource(R.plurals.pages, goal.pages, num(goal.pages)), goal.pages, 1, 60) { set(RevisionGoal(0, it)) }
            }
            if (goal != null && memorized.isNotEmpty()) {
                if (goal.cycleDays > 0) {
                    val perDay = max(1, (Revision.dailyWords(goal, words).toDouble() / Revision.PAGE_WORDS).roundToInt())
                    ItqanCard(background = Palette.GreenTint, padding = 14.dp) {
                        Text(pluralStringResource(R.plurals.about_pages_a_day, perDay, num(perDay)), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.revision_grows), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
                val list = data.awrad.revisionToday.takeIf { data.awrad.revisionDay == today }.orEmpty().mapNotNull(Passage::parse)
                val done = list.filter { (data.portions[it.id]?.lastDay ?: 0) >= today }
                val left = list - done.toSet()
                val weak = progress.weakAyahs.map { it.first }
                ItqanCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.revision_today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (list.isNotEmpty()) Text(portionsOf(done.size, list.size), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    if (list.isEmpty()) Text(stringResource(R.string.revision_none_today), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                    list.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = Palette.Line)
                        val isDone = p in done
                        val misses = weak.count { (s, a) -> p.contains(s, a) }
                        val state = data.portions[p.id]
                        Row(Modifier.fillMaxWidth().clickable { onRecite(p) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(24.dp).background(if (isDone) Palette.Green else Palette.Line, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(if (isDone) ItqanIcons.Check else ItqanIcons.Mic, contentDescription = null, tint = if (isDone) androidx.compose.ui.graphics.Color.White else Palette.GreenText, modifier = Modifier.size(14.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(passageTitle(quran, p), style = MaterialTheme.typography.titleSmall, color = if (isDone) Palette.Muted else Palette.Ink)
                                Text(passageRange(p), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            if (!isDone) when {
                                misses > 0 -> Chip(pluralStringResource(R.plurals.weak_ayahs, misses, num(misses)), Palette.GoldText, Palette.NextBg)
                                state != null && state.dueDay <= today -> Chip(stringResource(R.string.revision_due), Palette.GreenText, Palette.GreenTint)
                                else -> Chip(stringResource(R.string.revision_turn), Palette.GreenText, Palette.GreenTint)
                            }
                        }
                    }
                }
                if (left.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainButton(stringResource(R.string.wird_revise_now), Modifier.weight(1f)) { onRecite(left.first()) }
                    SideButton(stringResource(R.string.revision_elsewhere), Modifier.weight(1f)) {
                        store.update { d ->
                            val rated = left.mapNotNull { d.portions[it.id] }.map { Srs.rate(it, Rating.OKAY, today) }
                            d.copy(portions = d.portions + rated.associateBy { it.passage.id })
                        }
                    }
                }
            }
            ReminderCard(WirdKind.REVISION, store)
            if (goal != null) TextButton(onClick = {
                changeAwrad(context, store) { d -> Awrad.without(d.copy(revision = null, revisionDay = 0, revisionToday = emptyList()), Task.REVISION) }
                onBack()
            }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.goal_remove), color = Palette.Muted) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (adding) AddMemorized(quran, progress, onDismiss = { adding = false }) { juzs, surahs ->
        adding = false
        val chosen = plan.filter { it.surah in surahs || quran.juzOf(it.surah, it.fromAyah) in juzs }
        val cycle = store.current.awrad.revision?.cycleDays?.takeIf { it > 0 } ?: 21
        val add = Revision.addMemorized(chosen, { progress.state(it) }, today, cycle)
        store.update { d -> d.copy(portions = d.portions + add.associateBy { it.passage.id }, awrad = d.awrad.copy(revisionDay = 0)) }
        if (store.current.awrad.revision == null) set(RevisionGoal())
    }
}

/** What the reader had memorized before Itqan: whole juz, or surahs. What Itqan knows already is left out. */
@Composable
private fun AddMemorized(quran: Quran, progress: Progress, onDismiss: () -> Unit, onAdd: (Set<Int>, Set<Int>) -> Unit) {
    var bySurah by remember { mutableStateOf(false) }
    var juzs by remember { mutableStateOf(emptySet<Int>()) }
    var surahs by remember { mutableStateOf(emptySet<Int>()) }
    val solid = progress.solidAyahs
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.revision_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PickSection(null) {
                    PickChip(stringResource(R.string.unit_juzs), !bySurah) { bySurah = false }
                    PickChip(stringResource(R.string.mushaf_goto_surah), bySurah) { bySurah = true }
                }
                if (!bySurah) Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    PickSection(null) { (30 downTo 1).forEach { j -> if (progress.juzPercent[j - 1] < 100) PickChip(num(j), j in juzs) { juzs = if (j in juzs) juzs - j else juzs + j } } }
                } else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(quran.surahs.filter { s -> (1..s.ayahCount).any { (s.number to it) !in solid } }) { s ->
                        Row(Modifier.fillMaxWidth().clickable { surahs = if (s.number in surahs) surahs - s.number else surahs + s.number }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(num(s.number) + ". " + surahLabel(s), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (s.number in surahs) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = juzs.isNotEmpty() || surahs.isNotEmpty(), onClick = { onAdd(juzs, surahs) }) { Text(stringResource(R.string.task_add_it), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

/** One wird's reminder: on or off, and once on, when and on which days. */
@Composable
internal fun ReminderCard(kind: WirdKind, store: Store, title: String = stringResource(R.string.reminder_wird), icon: ImageVector = ItqanIcons.Bell) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val ask = rememberWithNotifications()
    val noPlace = data.settings.salah.lat == null
    val saved = data.awrad.reminders[kind]
    val r = saved ?: when (kind) {
        WirdKind.READING -> if (noPlace) WirdReminder(hour = 17) else WirdReminder(prayer = 2, minutes = 20)
        WirdKind.REVISION -> WirdReminder(hour = 21)
        WirdKind.HIFZ -> if (noPlace) WirdReminder(hour = 6) else WirdReminder(prayer = 0, minutes = 45)
    }
    var open by rememberSaveable(kind) { mutableStateOf(false) }
    fun set(n: WirdReminder) = changeAwrad(context, store) { it.copy(reminders = it.reminders + (kind to n)) }
    ItqanCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                SwitchRow(title, if (r.on) reminderText(r) else stringResource(R.string.reminder_off), r.on) { on ->
                    if (on) ask { set(r.copy(on = true)) } else set(r.copy(on = false))
                }
            }
        }
        if (r.on) {
            Spacer(Modifier.height(8.dp))
            DayPicks(r.days) { set(r.copy(days = it)) }
            if (!open) Text(
                stringResource(R.string.reminder_change_time), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText,
                modifier = Modifier.padding(top = 4.dp).clickable { open = true }.padding(vertical = 8.dp, horizontal = 4.dp),
            )
            else {
                Spacer(Modifier.height(10.dp))
                PickSection(stringResource(R.string.reminder_when)) {
                    if (!noPlace) (0..4).forEach { p ->
                        PickChip(stringResource(R.string.reminder_after, stringResource(Salah.nameOf(p))), r.prayer == p) { set(r.copy(prayer = p)) }
                    }
                    PickChip(stringResource(R.string.reminder_clock), r.prayer < 0) { set(r.copy(prayer = -1)) }
                }
                if (r.prayer >= 0) Stepper(stringResource(R.string.reminder_minutes), r.minutes, 5, 180, step = 5) { set(r.copy(minutes = it)) }
                else TextButton(onClick = {
                    TimePickerDialog(context, { _, h, m -> set(r.copy(hour = h, minute = m)) }, r.hour, r.minute, DateFormat.is24HourFormat(context)).show()
                }) { Text(clockText(r.hour, r.minute), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText) }
                if (noPlace) InlineNote(stringResource(R.string.reminder_needs_place))
            }
        }
    }
}

/** Every reminder of the awrad in one place. */
@Composable
fun RemindersScreen(store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val ask = rememberWithNotifications()
    val salah = data.settings.salah
    var steps by remember { mutableStateOf(false) }
    var unrestricted by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { unrestricted = SalahAlarms.unrestricted(context) }
    fun adhkar(on: Boolean) {
        store.updateSettings { it.copy(salah = it.salah.copy(morningEvening = on)) }
        changeAwrad(context, store) { it }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(R.string.reminders_title), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (data.awrad.reading != null) ReminderCard(WirdKind.READING, store, stringResource(R.string.wird_reading), ItqanIcons.Book)
            if (data.awrad.revision != null) ReminderCard(WirdKind.REVISION, store, stringResource(R.string.wird_revision), ItqanIcons.Review)
            ReminderCard(WirdKind.HIFZ, store, stringResource(R.string.wird_hifz), ItqanIcons.Mic)
            ItqanCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ItqanIcons.Sun, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        SwitchRow(stringResource(R.string.salah_morning_evening), stringResource(if (salah.lat == null) R.string.salah_needs_place else R.string.salah_morning_evening_sub), salah.morningEvening) { on ->
                            if (on) ask { adhkar(true) } else adhkar(false)
                        }
                    }
                }
            }
            InlineNote(stringResource(R.string.reminders_note))
            if (!unrestricted) LinkCard(ItqanIcons.Bell, stringResource(R.string.reminders_on_time), stringResource(R.string.reminders_on_time_sub), Palette.NextBg) { steps = true }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (steps) AdhanReliableDialog { steps = false }
}
