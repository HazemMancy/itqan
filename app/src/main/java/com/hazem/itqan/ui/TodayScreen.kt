package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.Goal
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.GoalPlan
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Streaks
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazem.itqan.R
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(
    quran: Quran,
    store: Store,
    progress: Progress,
    onRecite: (Passage) -> Unit,
    onReviewRecite: (Passage) -> Unit,
    onAllReviews: () -> Unit,
    onSettings: () -> Unit,
    onMushaf: () -> Unit,
    onMistakes: () -> Unit,
    showHeader: Boolean = true,
    onReminders: () -> Unit = onSettings,
) {
    // Today follows the clock while the screen is open: at midnight the Hijri and Gregorian dates (and today's plan) move on.
    val day = rememberToday()
    val today = day.toEpochDay()
    val data by store.data.collectAsStateWithLifecycle()
    val goal = data.settings.goal
    var editGoal by remember { mutableStateOf(false) }

    val goalToday = remember(data.goalToday) { data.goalToday.mapNotNull(Passage::parse) }
    val locale = LocalConfiguration.current.locales[0]
    val arabic = isArabic()
    // The Hijri date (Umm al-Qura) first, with the weekday; the Gregorian date under it.
    val hijri = localDigits(day.format(DateTimeFormatter.ofPattern("EEEE", locale)) + " " + HijriDate.of(day).format(arabic), arabic)
    val gregorian = localDigits(day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)) + if (arabic) " م" else "", arabic)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (showHeader) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.greeting), style = MaterialTheme.typography.headlineSmall)
                Text(hijri, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                Text(gregorian, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            IconButton(onClick = onSettings, modifier = Modifier.background(Palette.Card, CircleShape)) {
                Icon(ItqanIcons.Settings, contentDescription = stringResource(R.string.settings), tint = Palette.Ink)
            }
        }

        StreakCard(progress.streak(today), Streaks.longest(data.recitedDays), today in data.recitedDays, data.settings.reminderOn || data.awrad.reminder(WirdKind.HIFZ).on, onReminders)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickButton(ItqanIcons.Book, stringResource(R.string.mushaf), Modifier.weight(1f), onMushaf)
            val weak = progress.weakAyahs.size
            QuickButton(
                ItqanIcons.History,
                stringResource(R.string.mistakes_title) + if (weak > 0) " (" + num(weak) + ")" else "",
                Modifier.weight(1f),
                onMistakes,
            )
        }

        if (goal == null) {
            ItqanCard(Modifier.clickable { editGoal = true }, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ItqanIcons.Flag, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.goal_set), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.goal_set_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }
        } else {
            GoalCard(quran, progress, goal, goalToday, today, onRecite = onRecite, onEdit = { editGoal = true })
        }

        // With a goal, today's new portion is the first of the goal's portions for today not memorized yet.
        val wird = goalToday.map { progress.state(it) }.firstOrNull { it.stage != Stage.REVIEW } ?: progress.currentWird
        if (wird == null) {
            ItqanCard { Text(stringResource(R.string.plan_done), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText) }
        } else {
            WirdCard(quran, wird, onRecite = { onRecite(wird.passage) }, onKnown = { store.savePortion(Srs.graduate(wird, today), today) })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.today_reviews), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAllReviews) { Text(stringResource(R.string.see_all), color = Palette.GreenText) }
        }
        val due = progress.due(today)
        if (due.isEmpty()) {
            Text(stringResource(R.string.no_reviews_today), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        } else {
            due.take(4).forEach { p -> ReviewRow(quran, p, onClick = { onReviewRecite(p.passage) }) }
        }
    }

    if (editGoal) {
        GoalDialog(goal, onDismiss = { editGoal = false }) { g ->
            editGoal = false
            saveHifzGoal(store, g)
        }
    }
}

@Composable
private fun QuickButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .background(Palette.Card, RoundedCornerShape(16.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.Ink, maxLines = 1)
    }
}

@Composable
private fun StreakCard(streak: Int, longest: Int, recitedToday: Boolean, reminderOn: Boolean, onReminders: () -> Unit) {
    ItqanCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ItqanIcons.Flame, contentDescription = null, tint = if (streak > 0) Palette.Gold else Palette.Muted, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(10.dp))
            Text(num(streak), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink)
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.streak_label), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(
                        when {
                            recitedToday -> R.string.streak_today
                            streak > 0 -> R.string.streak_keep
                            else -> R.string.streak_start
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
            if (longest > 0) Text(stringResource(R.string.streak_best, num(longest)), style = MaterialTheme.typography.labelMedium, color = Palette.GoldText)
        }
        if (!reminderOn) {
            TextButton(onClick = onReminders) {
                Icon(ItqanIcons.Bell, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.reminder_prompt), color = Palette.GreenText)
            }
        }
    }
}

@Composable
private fun GoalCard(quran: Quran, progress: Progress, goal: Goal, todays: List<Passage>, today: Long, onRecite: (Passage) -> Unit, onEdit: () -> Unit) {
    val total = progress.goalPortions(goal).size
    val left = progress.goalLeft(goal)
    val leftWords = left.sumOf { progress.words(it) }
    ItqanCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ItqanIcons.Flag, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                if (goal.juz == 0) stringResource(R.string.goal_title_all) else stringResource(R.string.goal_title_juz, num(goal.juz)),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onEdit) { Text(stringResource(R.string.goal_edit), color = Palette.GreenText) }
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 1f else (total - left.size).toFloat() / total },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Palette.GreenText,
            trackColor = Palette.Line,
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        Spacer(Modifier.height(6.dp))
        Text(if (left.size == total) pluralStringResource(R.plurals.goal_portions, total, num(total)) else stringResource(R.string.goal_progress, num(total - left.size), num(total)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Text(
            when {
                left.isEmpty() -> stringResource(R.string.goal_done)
                today > goal.endDay -> stringResource(R.string.goal_late, num(left.size))
                else -> stringResource(R.string.goal_status, num(goal.endDay - today + 1), num(GoalPlan.dailyWords(leftWords, today, goal.endDay)))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (left.isEmpty()) Palette.Green else Palette.Ink,
        )
        if (left.isNotEmpty() && todays.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.goal_today), style = MaterialTheme.typography.labelLarge, color = Palette.GoldText)
            todays.forEach { p ->
                val done = progress.state(p).stage == Stage.REVIEW
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !done) { onRecite(p) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(passageTitle(quran, p) + " · " + passageRange(p), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (done) Chip(stringResource(R.string.goal_portion_done), Palette.Green, Palette.GreenTint)
                    else Icon(ItqanIcons.Mic, contentDescription = stringResource(R.string.recite_now), tint = Palette.GreenText, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** The memorizing goal, set or taken away, with its line on the to-do list. */
internal fun saveHifzGoal(store: Store, g: Goal?) = store.update {
    it.copy(
        settings = it.settings.copy(goal = g), goalDay = 0, goalToday = emptyList(),
        // A goal only changed leaves the list alone: the reader may have taken its line off.
        awrad = if (g != null) (if (it.settings.goal == null) Awrad.withApp(it.awrad, Task.HIFZ) else it.awrad) else Awrad.without(it.awrad, Task.HIFZ),
    )
}

private val DURATIONS = listOf(30 to R.string.goal_1m, 61 to R.string.goal_2m, 91 to R.string.goal_3m, 182 to R.string.goal_6m, 365 to R.string.goal_1y, 730 to R.string.goal_2y)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GoalDialog(goal: Goal?, onDismiss: () -> Unit, onSave: (Goal?) -> Unit) {
    var juz by remember { mutableIntStateOf(goal?.juz ?: 30) }
    var days by remember { mutableIntStateOf(91) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goal_set)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.goal_what), style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pick(stringResource(R.string.goal_whole), juz == 0) { juz = 0 }
                    (30 downTo 1).forEach { j -> Pick(num(j), juz == j) { juz = j } }
                }
                Text(stringResource(R.string.goal_duration), style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DURATIONS.forEach { (d, label) -> Pick(stringResource(label), days == d) { days = d } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val today = Store.today()
                onSave(Goal(juz, today, today + days - 1))
            }) { Text(stringResource(R.string.goal_save), color = Palette.GreenText) }
        },
        dismissButton = {
            if (goal != null) TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.goal_remove), color = Palette.Muted) }
            else TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) }
        },
    )
}

@Composable
private fun Pick(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (on) Palette.Green else Palette.Card, RoundedCornerShape(50))
            .border(1.dp, if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink) }
}

@Composable
private fun WirdCard(quran: Quran, wird: PortionState, onRecite: () -> Unit, onKnown: () -> Unit) {
    val p = wird.passage
    ItqanCard(background = Palette.Green) {
        Text(stringResource(R.string.today_wird), style = MaterialTheme.typography.labelMedium, color = Palette.SoftGold)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.surah_name, passageTitle(quran, p)), style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(passageRange(p), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { wird.solid.size.toFloat() / p.size },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Palette.Gold,
            trackColor = Color.White.copy(alpha = 0.2f),
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        Spacer(Modifier.height(6.dp))
        Text(if (wird.solid.isEmpty()) pluralStringResource(R.plurals.ayahs_in, p.size, num(p.size)) else stringResource(R.string.solid_of, num(wird.solid.size), num(p.size)), style = MaterialTheme.typography.bodySmall, color = Palette.SoftGold)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onRecite,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Gold, contentColor = Palette.Ink),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(ItqanIcons.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.recite_now))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onKnown) { Text(stringResource(R.string.already_know), color = Color.White.copy(alpha = 0.85f)) }
        }
    }
}

@Composable
fun ReviewRow(quran: Quran, p: PortionState, onClick: () -> Unit) {
    ItqanCard(Modifier.clickable(onClick = onClick), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(passageTitle(quran, p.passage), style = MaterialTheme.typography.titleSmall)
                Text(passageRange(p.passage), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            StrengthChip(p)
        }
    }
}

@Composable
fun StrengthChip(p: PortionState) {
    when {
        p.intervalDays >= 7 -> Chip(stringResource(R.string.strength_strong), Palette.Green, Palette.GreenTint)
        p.reps == 0 -> Chip(stringResource(R.string.strength_fresh), Palette.GoldText, Palette.NextBg)
        else -> Chip(stringResource(R.string.strength_weak), Palette.GoldText, Palette.NextBg)
    }
}

/**
 * Today's date, kept current while the screen is shown: it changes at midnight, and is read again whenever the app comes
 * back to the screen (and at least once a minute, in case the clock or the time zone was changed).
 */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    // Android announces a new day, a changed clock and a changed time zone: the date follows at once.
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                today = LocalDate.now()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                today = LocalDate.now()
                val now = ZonedDateTime.now()
                val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay(Duration.between(now, midnight).toMillis().coerceIn(0, 60_000) + 200)
            }
        }
    }
    return today
}
