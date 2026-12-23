package com.hazem.itqan.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.AwradData
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Repeat
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.salah.WirdAlarms
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle

/** The minutes of the day Dhuhr, Asr and Maghrib begin at, for the parts of the day; fixed hours with no place set. */
private fun starts(s: SalahSettings, today: Long): List<Int> {
    val lat = s.lat ?: return Awrad.STARTS
    val lon = s.lon ?: return Awrad.STARTS
    val day = LocalDate.ofEpochDay(today)
    val t = Salah.times(lat, lon, day, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(day))
    return (1..3).map { p -> t[Salah.PRAYERS[p]].atZone(ZoneId.systemDefault()).toLocalTime().let { it.hour * 60 + it.minute } }
}

@Composable
private fun rememberStarts(data: AppData, today: Long): List<Int> = remember(data.settings.salah, today) { starts(data.settings.salah, today) }

/** The part of the day it is now, kept current while the screen is open. */
@Composable
private fun rememberSlot(starts: List<Int>): Int {
    val slot by produceState(Awrad.slotAt(LocalTime.now().let { it.hour * 60 + it.minute }, starts), starts) {
        while (true) {
            value = Awrad.slotAt(LocalTime.now().let { it.hour * 60 + it.minute }, starts)
            delay(30_000)
        }
    }
    return slot
}

internal val TASK_ICONS: List<Pair<String, ImageVector>> = listOf(
    "star" to ItqanIcons.Star, "book" to ItqanIcons.Book, "people" to ItqanIcons.People, "mosque" to ItqanIcons.Mosque,
    "headphones" to ItqanIcons.Headphones, "article" to ItqanIcons.Article, "phone" to ItqanIcons.Phone, "sun" to ItqanIcons.Sun,
)

private fun taskIcon(t: Task): ImageVector = when (t.id) {
    Task.READING -> ItqanIcons.Book
    Task.REVISION -> ItqanIcons.Review
    Task.HIFZ -> ItqanIcons.Mic
    Task.MORNING -> ItqanIcons.Sun
    Task.EVENING, Task.SLEEP -> ItqanIcons.Moon
    Task.HADITH -> ItqanIcons.Quote
    Task.WEAK -> ItqanIcons.History
    else -> TASK_ICONS.firstOrNull { it.first == t.icon }?.second ?: ItqanIcons.Star
}

/** The six colours a task can take: readable as an icon on a card, light and dark. */
private fun taskColor(i: Int): Color = when (i) {
    1 -> Palette.GoldText
    2 -> if (Palette.dark) Color(0xFF7FB0E6) else Color(0xFF3B6EA5)
    3 -> if (Palette.dark) Color(0xFFD29AC6) else Color(0xFF8A4F7D)
    4 -> if (Palette.dark) Color(0xFFE89B78) else Color(0xFFA9532E)
    5 -> Palette.Muted
    else -> Palette.GreenText
}

@Composable
private fun taskTitle(t: Task): String = WirdAlarms.appTitle(t.id)?.let { stringResource(it) } ?: t.title

@Composable
private fun taskTime(t: Task): String? = when (t.prayer) {
    -1 -> null
    Task.AT_CLOCK -> clockText(t.hour, t.minute)
    else -> stringResource(R.string.reminder_after, stringResource(Salah.nameOf(t.prayer)))
}

/** The days of a task that isn't for every day: "Wednesday", "Sat, Tue". */
@Composable
private fun taskDays(t: Task): String? {
    val locale = LocalConfiguration.current.locales[0]
    return when (t.repeat) {
        Repeat.DAILY -> null
        Repeat.ONCE -> stringResource(R.string.repeat_once)
        Repeat.DAYS -> listOf(6, 7, 1, 2, 3, 4, 5).filter { it in t.days }.joinToString(if (isArabic()) "، " else ", ") {
            DayOfWeek.of(it).getDisplayName(if (t.days.size == 1) TextStyle.FULL else TextStyle.SHORT, locale)
        }
    }
}

@Composable
private fun wirdText(id: String, quran: Quran, data: AppData, today: Long, hifz: PortionState?): String? = when (id) {
    Task.READING -> wirdView(WirdKind.READING, quran, data, today, hifz).text
    Task.REVISION -> wirdView(WirdKind.REVISION, quran, data, today, hifz).text
    Task.HIFZ -> wirdView(WirdKind.HIFZ, quran, data, today, hifz).text
    else -> null
}

private fun toggle(context: android.content.Context, store: Store, id: String, today: Long, on: Boolean) {
    changeAwrad(context, store) { Awrad.setDone(it, id, today, on) }
    if (on) WirdAlarms.clearTask(context, id)
}

/** One line of the list: its circle, its name and what it is about, and its icon. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRow(t: Task, sub: String?, done: Boolean, onToggle: () -> Unit, onOpen: () -> Unit, onLong: (() -> Unit)?, onRemove: (() -> Unit)? = null, handle: (@Composable () -> Unit)? = null) {
    val title = taskTitle(t)
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLong).padding(end = if (onRemove == null) 12.dp else 0.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(6.dp))
        TickCircle(done, title, onToggle)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 7.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (done) Palette.Muted else Palette.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        handle?.invoke()
        Icon(taskIcon(t), contentDescription = null, tint = if (t.own) taskColor(t.color) else Palette.GreenText, modifier = Modifier.size(22.dp))
        if (onRemove != null) IconButton(onClick = onRemove) {
            Icon(ItqanIcons.Trash, contentDescription = stringResource(if (t.own) R.string.task_delete_it else R.string.task_remove_it, title), tint = Palette.Muted, modifier = Modifier.size(20.dp))
        }
    }
}

/** What was just taken off the list, with the way back; it goes away by itself after a few seconds. */
@Composable
private fun UndoBar(r: Awrad.Removed, onUndo: () -> Unit) {
    val title = taskTitle(r.task)
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp).background(Palette.GreenTint, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (r.task.own) R.string.task_deleted else R.string.task_removed, title),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        TextButton(onClick = onUndo) { Text(stringResource(R.string.undo), color = Palette.GreenText) }
    }
}

/** Home's card of the to-do list: the first three things left, or, when the list is empty, what Itqan suggests. */
@Composable
internal fun HomeTasksCard(quran: Quran, store: Store, weak: List<Pair<Int, Int>>, today: Long, onAll: () -> Unit, onOpen: (Task) -> Unit, onSetGoal: (String) -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val d = data.awrad
    val starts = rememberStarts(data, today)
    val slot = rememberSlot(starts)
    // The awrad have their own card just above, so they aren't listed here; the count is the whole list's, as on its page.
    val all = d.tasks.filter { Awrad.shows(it, d, today) }
    val allDone = all.count { Awrad.taskDone(it.id, data, today) }
    val list = all.filter { !Awrad.isWird(it.id) }
    val left = list.filter { !Awrad.taskDone(it.id, data, today) }
        // What belongs to now and later first, then what was left from earlier.
        .sortedBy { t -> Awrad.slot(t, starts).let { if (it < slot) it + 10 else it } }
    val ideas = if (list.isEmpty()) Awrad.suggestions(data, weak.isNotEmpty(), slot, today).filter { !Awrad.isWird(it) }.take(2) else emptyList()
    if (list.isEmpty() && ideas.isEmpty() && d.tasks.isEmpty() && !d.suggest) return
    ItqanCard(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tasks_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (all.isNotEmpty()) {
                Text(if (allDone == 0) pluralStringResource(R.plurals.tasks_today, all.size, num(all.size)) else stringResource(R.string.count_of, num(allDone), num(all.size)), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                Spacer(Modifier.width(10.dp))
            }
            Text(stringResource(R.string.tasks_all), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText)
        }
        if (list.isNotEmpty() && left.isEmpty()) {
            Text(stringResource(if (allDone == all.size) R.string.tasks_all_done else R.string.tasks_awrad_left), style = MaterialTheme.typography.bodyMedium, color = Palette.GreenText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        left.take(3).forEachIndexed { i, t ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Palette.Line)
            TaskRow(t, listOfNotNull(taskTime(t), taskDays(t)).joinToString(" · "), false, { toggle(context, store, t.id, today, true) }, { onOpen(t) }, null)
        }
        ideas.forEachIndexed { i, id ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Palette.Line)
            Suggestion(id, quran, weak, store, onSetGoal)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** A thing Itqan suggests: what it is, why or from where, a button to add it and one to close it for good. */
@Composable
private fun Suggestion(id: String, quran: Quran, weak: List<Pair<Int, Int>>, store: Store, onSetGoal: (String) -> Unit) {
    val context = LocalContext.current
    val task = Task.app(id)
    val (title, sub) = when (id) {
        Task.WEAK -> {
            val s = weak.firstOrNull()?.first ?: 1
            val n = weak.count { it.first == s }
            pluralStringResource(R.plurals.suggest_weak, n, num(n), surahLabel(quran.surah(s))) to stringResource(R.string.suggest_weak_sub)
        }
        Task.READING -> stringResource(R.string.suggest_reading) to stringResource(R.string.suggest_reading_sub)
        Task.REVISION -> stringResource(R.string.suggest_revision) to stringResource(R.string.suggest_revision_sub)
        Task.HADITH -> taskTitle(task) to stringResource(R.string.suggest_hadith_sub)
        else -> taskTitle(task) to stringResource(R.string.suggest_hisn_sub)
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).background(Palette.NextBg, CircleShape), contentAlignment = Alignment.Center) {
            Icon(taskIcon(task), contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(Palette.GreenTint).clickable {
                if (id == Task.READING || id == Task.REVISION) onSetGoal(id) else changeAwrad(context, store) { Awrad.withApp(it, id) }
            }.padding(horizontal = 14.dp, vertical = 7.dp),
        ) { Text(stringResource(R.string.task_add_it), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText) }
        IconButton(onClick = { changeAwrad(context, store) { it.copy(dismissed = it.dismissed + id) } }) {
            Icon(ItqanIcons.Close, contentDescription = stringResource(R.string.suggest_close), tint = Palette.Muted, modifier = Modifier.size(18.dp))
        }
    }
}

private const val UNDO_MS = 6_000L

private val SLOT_NAMES = listOf(R.string.slot_fajr, R.string.slot_dhuhr, R.string.slot_asr, R.string.slot_maghrib, R.string.slot_any)

/** The reader's to-do list for today, by the parts of the day. */
@Composable
fun TasksScreen(
    quran: Quran, store: Store, hifz: PortionState?, weak: List<Pair<Int, Int>>,
    onBack: () -> Unit, onOpen: (Task) -> Unit, onSetGoal: (String) -> Unit, onEdit: (String?) -> Unit,
) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val d = data.awrad
    val today = rememberToday().toEpochDay()
    val starts = rememberStarts(data, today)
    val slot = rememberSlot(starts)
    val list = d.tasks.filter { Awrad.shows(it, d, today) }
    val done = list.count { Awrad.taskDone(it.id, data, today) }
    var gone by remember { mutableStateOf<Awrad.Removed?>(null) }
    LaunchedEffect(gone) { if (gone != null) { delay(UNDO_MS); gone = null } }
    fun remove(id: String) {
        val r = Awrad.remove(store.current.awrad, id)?.second ?: return
        changeAwrad(context, store) { Awrad.remove(it, id)?.first ?: it }
        WirdAlarms.clearTask(context, id)
        gone = r
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Column(Modifier.weight(1f)) {
            PageBar(
                stringResource(R.string.tasks_title),
                localDigits(HijriDate.of(LocalDate.ofEpochDay(today)).format(isArabic()), isArabic()) + if (list.isEmpty()) "" else " · " + (if (done == 0) pluralStringResource(R.plurals.tasks_today, list.size, num(list.size)) else stringResource(R.string.tasks_done_of, num(done), num(list.size))),
                onBack,
            )
            if (list.isNotEmpty()) Box(Modifier.padding(horizontal = 20.dp)) { Bar(done.toFloat() / list.size) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (list.isEmpty()) Text(stringResource(R.string.tasks_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, modifier = Modifier.padding(top = 12.dp))
                val groups = list.groupBy { Awrad.slot(Awrad.timed(it, d), starts) }
                for (g in 0..Awrad.ANY_TIME) {
                    val tasks = groups[g] ?: continue
                    key(g) {
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(SLOT_NAMES[g]), style = MaterialTheme.typography.titleSmall, color = Palette.GoldText)
                            if (g == slot) Text("  " + stringResource(R.string.slot_now), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                        }
                        TaskGroup(
                            tasks, d, sub = { t ->
                                wirdText(t.id, quran, data, today, hifz)
                                    ?: listOfNotNull(if (t.prayer == Task.AT_CLOCK) taskTime(t) else null, taskDays(t), t.note.ifBlank { null }).joinToString(" · ")
                            },
                            done = { Awrad.taskDone(it.id, data, today) }, today = today, store = store, onOpen = onOpen, onEdit = onEdit, onRemove = ::remove,
                        )
                    }
                }
                val ideas = Awrad.suggestions(data, weak.isNotEmpty(), slot, today)
                if (ideas.isNotEmpty()) {
                    val line = Palette.Gold
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp).background(Palette.Card, RoundedCornerShape(20.dp)).drawBehind {
                            drawRoundRect(line, cornerRadius = CornerRadius(20.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                        }.padding(vertical = 6.dp),
                    ) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.suggest_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { changeAwrad(context, store) { it.copy(suggest = false) } }) { Text(stringResource(R.string.suggest_stop), color = Palette.Muted) }
                        }
                        ideas.forEachIndexed { i, id ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Palette.Line)
                            Suggestion(id, quran, weak, store, onSetGoal)
                        }
                    }
                } else if (!d.suggest) TextButton(
                    onClick = { changeAwrad(context, store) { it.copy(suggest = true, dismissed = emptySet()) } }, modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text(stringResource(R.string.suggest_show), color = Palette.Muted) }
                val off = Awrad.removed(data, weak.isNotEmpty())
                if (off.isNotEmpty()) Box(Modifier.padding(top = 12.dp)) {
                    PickSection(stringResource(R.string.tasks_put_back)) {
                        off.forEach { id -> PickChip("+ " + taskTitle(Task.app(id)), false) { gone = null; changeAwrad(context, store) { Awrad.withApp(it, id) } } }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        gone?.let { r -> UndoBar(r) { changeAwrad(context, store) { Awrad.putBack(it, r) }; gone = null } }
        // In a row of its own under the list, so it never covers a line of it, whatever the text size.
        ExtendedFloatingActionButton(
            onClick = { onEdit(null) }, modifier = Modifier.align(Alignment.End).padding(horizontal = 20.dp, vertical = 10.dp),
            containerColor = Palette.Green, contentColor = Color.White,
            icon = { Icon(ItqanIcons.Plus, contentDescription = stringResource(R.string.task_new)) }, text = { Text(stringResource(R.string.task_new_short)) },
        )
    }
}

/** The tasks of one part of the day. Dragging a handle, or the long press menu, puts them in the reader's order. */
@Composable
private fun TaskGroup(
    tasks: List<Task>, d: AwradData, sub: @Composable (Task) -> String?, done: (Task) -> Boolean, today: Long, store: Store,
    onOpen: (Task) -> Unit, onEdit: (String?) -> Unit, onRemove: (String) -> Unit,
) {
    val context = LocalContext.current
    val ids = tasks.map { it.id }
    var order by remember(ids) { mutableStateOf(ids) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    var menu by remember { mutableStateOf<String?>(null) }
    val heights = remember { mutableStateMapOf<String, Int>() }
    val byId = tasks.associateBy { it.id }
    fun save(next: List<String>) = store.updateAwrad { Awrad.reorder(it, next) }
    val drop by rememberUpdatedState(newValue = { dragged = null; dy = 0f; save(order) })

    ItqanCard(padding = 0.dp) {
        order.mapNotNull { byId[it] }.forEachIndexed { i, t ->
            key(t.id) {
                Box(
                    Modifier
                        .zIndex(if (dragged == t.id) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged == t.id) dy else 0f }
                        .background(if (dragged == t.id) Palette.GreenTint else Color.Transparent, RoundedCornerShape(16.dp))
                        .onSizeChanged { heights[t.id] = it.height },
                ) {
                    Column {
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Palette.Line)
                        val isDone = done(t)
                        val wird = Awrad.isWird(t.id)
                        TaskRow(
                            t, sub(t), isDone,
                            // A wird is done by reading, revising or reciting it, so its circle leads there.
                            onToggle = { if (wird) onOpen(t) else toggle(context, store, t.id, today, !isDone) },
                            onOpen = { onOpen(t) }, onLong = { menu = t.id }, onRemove = { onRemove(t.id) },
                            handle = if (order.size < 2) null else ({
                                Icon(
                                    ItqanIcons.Drag, contentDescription = null, tint = Palette.Muted,
                                    modifier = Modifier.size(40.dp).pointerInput(t.id, ids) {
                                        detectDragGestures(
                                            onDragStart = { dragged = t.id; dy = 0f },
                                            onDragEnd = { drop() },
                                            onDragCancel = { drop() },
                                        ) { change, by ->
                                            change.consume()
                                            dy += by.y
                                            val at = order.indexOf(t.id)
                                            val next = order.getOrNull(at + 1)?.let { heights[it] }
                                            val prev = order.getOrNull(at - 1)?.let { heights[it] }
                                            if (next != null && dy > next / 2) {
                                                order = order.toMutableList().apply { add(at + 1, removeAt(at)) }
                                                dy -= next
                                            } else if (prev != null && dy < -prev / 2) {
                                                order = order.toMutableList().apply { add(at - 1, removeAt(at)) }
                                                dy += prev
                                            }
                                        }
                                    }.padding(10.dp),
                                )
                            }),
                        )
                    }
                    DropdownMenu(expanded = menu == t.id, onDismissRequest = { menu = null }, containerColor = Palette.Card) {
                        @Composable
                        fun entry(label: Int, act: () -> Unit) = DropdownMenuItem(text = { Text(stringResource(label), color = Palette.Ink) }, onClick = { menu = null; act() })
                        if (t.own) entry(R.string.task_edit) { onEdit(t.id) }
                        if (i > 0) entry(R.string.task_up) { save(order.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                        if (i < order.lastIndex) entry(R.string.task_down) { save(order.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                        entry(R.string.task_hide_today) { changeAwrad(context, store) { it.copy(hidden = it.hidden.filterValues { day -> day == today } + (t.id to today)) } }
                        entry(if (t.own) R.string.task_delete else R.string.task_remove) { onRemove(t.id) }
                    }
                }
            }
        }
    }
}

/** The places in the app a task can open. */
private val LINKS: List<Pair<String, Int>> = listOf(
    "" to R.string.link_none, "mushaf" to R.string.mushaf, "wird" to R.string.wird_hifz, "revision" to R.string.wird_revision, "mistakes" to R.string.mistakes_title,
    "adhkar:morning" to R.string.task_morning, "adhkar:evening" to R.string.task_evening, "adhkar:sleep" to R.string.task_sleep,
    "tasbih" to R.string.tasbih, "hadith" to R.string.tab_hadith, "mutun" to R.string.home_mutun, "qibla" to R.string.qibla, "salah" to R.string.tab_salah,
)

/** A new task, or one of the reader's own to change. */
@Composable
fun TaskEditScreen(store: Store, id: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val old = remember(id) { store.current.awrad.tasks.firstOrNull { it.id == id } }
    val today = rememberToday()
    var title by rememberSaveable(id) { mutableStateOf(old?.title ?: "") }
    var icon by rememberSaveable(id) { mutableStateOf(old?.icon ?: "star") }
    var color by rememberSaveable(id) { mutableIntStateOf(old?.color ?: 0) }
    var repeat by rememberSaveable(id) { mutableStateOf(old?.repeat ?: Repeat.ONCE) }
    var days by rememberSaveable(id) { mutableStateOf(old?.days?.takeIf { it.isNotEmpty() }?.toList() ?: listOf(today.dayOfWeek.value)) }
    var prayer by rememberSaveable(id) { mutableIntStateOf(old?.prayer ?: -1) }
    var hour by rememberSaveable(id) { mutableIntStateOf(old?.hour ?: 17) }
    var minute by rememberSaveable(id) { mutableIntStateOf(old?.minute ?: 0) }
    var remind by rememberSaveable(id) { mutableStateOf(old?.remind ?: false) }
    var link by rememberSaveable(id) { mutableStateOf(old?.link ?: "") }
    var note by rememberSaveable(id) { mutableStateOf(old?.note ?: "") }
    var pickLink by remember { mutableStateOf(false) }
    val ask = rememberWithNotifications()
    val noPlace = data.settings.salah.lat == null
    val canRemind = prayer == Task.AT_CLOCK || (prayer >= 0 && !noPlace)

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(if (old == null) R.string.task_new else R.string.task_edit), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(20.dp)).border(1.dp, Palette.GreenText, RoundedCornerShape(20.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(TASK_ICONS.firstOrNull { it.first == icon }?.second ?: ItqanIcons.Star, contentDescription = null, tint = taskColor(color), modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Field(title, stringResource(R.string.task_name_hint), Modifier.weight(1f), MaterialTheme.typography.titleMedium) { title = it.take(80) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TASK_ICONS.forEach { (name, v) ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(if (icon == name) Palette.Green else Palette.GreenTint).clickable { icon = name },
                        contentAlignment = Alignment.Center,
                    ) { Icon(v, contentDescription = name, tint = if (icon == name) Color.White else Palette.GreenText, modifier = Modifier.size(19.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                (0..5).forEach { c ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).border(2.dp, if (c == color) Palette.Ink else Color.Transparent, CircleShape).clickable { color = c }.padding(5.dp).background(taskColor(c), CircleShape),
                    )
                }
            }
            PickSection(stringResource(R.string.task_repeat)) {
                PickChip(stringResource(R.string.repeat_once), repeat == Repeat.ONCE) { repeat = Repeat.ONCE }
                PickChip(stringResource(R.string.repeat_daily), repeat == Repeat.DAILY) { repeat = Repeat.DAILY }
                PickChip(stringResource(R.string.repeat_days), repeat == Repeat.DAYS) { repeat = Repeat.DAYS }
            }
            if (repeat == Repeat.DAYS) DayPicks(days.toSet()) { days = it.sorted() }
            PickSection(stringResource(R.string.task_time)) {
                PickChip(stringResource(R.string.time_none), prayer == -1) { prayer = -1 }
                PickChip(stringResource(R.string.time_prayer), prayer in 0..4) { if (prayer !in 0..4) prayer = 2 }
                PickChip(stringResource(R.string.time_clock), prayer == Task.AT_CLOCK) { prayer = Task.AT_CLOCK }
            }
            if (prayer in 0..4) PickSection(null) { (0..4).forEach { p -> PickChip(stringResource(Salah.nameOf(p)), prayer == p) { prayer = p } } }
            if (prayer == Task.AT_CLOCK) SideButton(clockText(hour, minute)) {
                TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, DateFormat.is24HourFormat(context)).show()
            }
            ItqanCard(padding = 14.dp) {
                if (prayer != -1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(ItqanIcons.Bell, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.weight(1f)) {
                            SwitchRow(
                                stringResource(R.string.task_remind),
                                when {
                                    !canRemind -> stringResource(R.string.reminder_needs_place)
                                    prayer == Task.AT_CLOCK -> clockText(hour, minute)
                                    else -> pluralStringResource(R.plurals.after_prayer, Task.AFTER_PRAYER_MINUTES, stringResource(Salah.nameOf(prayer)), num(Task.AFTER_PRAYER_MINUTES))
                                },
                                remind && canRemind,
                            ) { on -> if (on && canRemind) ask { remind = true } else remind = false }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Palette.Line)
                }
                Row(Modifier.fillMaxWidth().clickable { pickLink = true }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ItqanIcons.Link, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.task_link), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(LINKS.firstOrNull { it.first == link }?.second ?: R.string.link_none), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Palette.Line)
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ItqanIcons.Article, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Field(note, stringResource(R.string.task_note), Modifier.weight(1f), MaterialTheme.typography.bodyMedium) { note = it.take(200) }
                }
            }
            MainButton(stringResource(if (old == null) R.string.task_add else R.string.save), Modifier.fillMaxWidth(), enabled = title.isNotBlank()) {
                val t = Task(
                    old?.id ?: "t" + System.currentTimeMillis(), title.trim(), icon, color, repeat, if (repeat == Repeat.DAYS) days.toSet() else emptySet(),
                    prayer, hour, minute, remind && canRemind, link, note.trim(), old?.added ?: today.toEpochDay(),
                )
                changeAwrad(context, store) { d -> d.copy(tasks = if (d.tasks.any { it.id == t.id }) d.tasks.map { if (it.id == t.id) t else it } else d.tasks + t) }
                onBack()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (pickLink) AlertDialog(
        onDismissRequest = { pickLink = false },
        title = { Text(stringResource(R.string.task_link)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LINKS.forEach { (target, label) ->
                    Row(Modifier.fillMaxWidth().clickable { link = target; pickLink = false }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (link == target) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { pickLink = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

@Composable
private fun Field(value: String, hint: String, modifier: Modifier, style: androidx.compose.ui.text.TextStyle, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, modifier, textStyle = style.copy(color = Palette.Ink), cursorBrush = SolidColor(Palette.GreenText),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, style = style, color = Palette.Muted); inner() } },
    )
}
