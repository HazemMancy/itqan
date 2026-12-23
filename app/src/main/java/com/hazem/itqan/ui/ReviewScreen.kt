package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hazem.itqan.R
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Rating
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Store
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
fun ReviewScreen(quran: Quran, store: Store, progress: Progress, onRecite: (Passage) -> Unit, onGoal: () -> Unit) {
    val today = Store.today()
    // Portions rated on this screen stay visible, showing when they come back.
    val rated = remember { mutableStateMapOf<String, Passage>() }
    val due = progress.due(today)
    val ratedStates = rated.values.map(progress::state).filter { s -> due.none { it.passage == s.passage } }
    val total = due.size + ratedStates.size

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(stringResource(R.string.review_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.review_subtitle), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        LinkCard(ItqanIcons.Flag, stringResource(R.string.revision_goal), stringResource(R.string.revision_goal_sub), onClick = onGoal)
        WeekStrip(progress, today, due.size)

        if (total == 0) {
            ItqanCard {
                Text(stringResource(R.string.review_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_due), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (ratedStates.isEmpty()) portionsOf(0, total) else stringResource(R.string.review_done_count, num(ratedStates.size), num(total)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else ratedStates.size.toFloat() / total },
                modifier = Modifier.fillMaxWidth(),
                color = Palette.GreenText,
                trackColor = Palette.Line,
            )
            due.forEach { s ->
                DueCard(quran, s, onRecite = { onRecite(s.passage) }) { rating ->
                    store.savePortion(Srs.rate(s, rating, today), today)
                    rated[s.passage.id] = s.passage
                }
            }
            ratedStates.forEach { s -> RatedCard(quran, s, today) }
        }

        val upcoming = progress.upcoming(today).filter { u -> ratedStates.none { it.passage == u.passage } }
        if (upcoming.isNotEmpty()) {
            Text(stringResource(R.string.review_upcoming), style = MaterialTheme.typography.titleMedium)
            upcoming.forEach { s -> ReviewRow(quran, s, onClick = { onRecite(s.passage) }) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WeekStrip(progress: Progress, today: Long, dueToday: Int) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0 until 7).forEach { i ->
            val day = today + i
            val count = if (i == 0) dueToday else progress.dueOn(day)
            val isToday = i == 0
            Column(
                Modifier
                    .weight(1f)
                    .background(if (isToday) Palette.Green else Palette.Card, RoundedCornerShape(14.dp))
                    .border(1.dp, if (isToday) Palette.Green else Palette.Line, RoundedCornerShape(14.dp))
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) Color.White else Palette.Muted,
                    maxLines = 1,
                )
                Text(
                    stringResource(R.string.review_count_day, num(count)),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isToday) Color.White else if (count > 0) Palette.GoldText else Palette.Muted,
                )
            }
        }
    }
}

@Composable
private fun DueCard(quran: Quran, s: PortionState, onRecite: () -> Unit, onRate: (Rating) -> Unit) {
    ItqanCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(passageTitle(quran, s.passage), style = MaterialTheme.typography.titleSmall)
                Text(passageRange(s.passage), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            StrengthChip(s)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onRecite, modifier = Modifier.fillMaxWidth()) {
            Icon(ItqanIcons.Mic, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.review_recite), color = Palette.GreenText)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RateButton(stringResource(R.string.rate_easy), Palette.Green, Palette.GreenTint, Modifier.weight(1f)) { onRate(Rating.EASY) }
            RateButton(stringResource(R.string.rate_okay), Palette.GoldText, Palette.NextBg, Modifier.weight(1f)) { onRate(Rating.OKAY) }
            RateButton(stringResource(R.string.rate_hard), Palette.Ink, Palette.Line, Modifier.weight(1f)) { onRate(Rating.HARD) }
        }
    }
}

@Composable
private fun RateButton(label: String, fg: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.background(bg, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RatedCard(quran: Quran, s: PortionState, today: Long) {
    ItqanCard(padding = 14.dp, background = Palette.GreenTint) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(passageTitle(quran, s.passage) + " · " + passageRange(s.passage), style = MaterialTheme.typography.titleSmall)
                val days = (s.dueDay - today).toInt()
                Text(
                    if (days <= 1) stringResource(R.string.next_tomorrow) else stringResource(R.string.next_in_days, num(days)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.GreenText,
                )
            }
        }
    }
}

@Composable
fun ProgressScreen(quran: Quran, progress: Progress, recitedDays: Int, onOpen: (Passage) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(stringResource(R.string.progress_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.progress_journey), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(num(progress.memorizedSurahs), stringResource(R.string.stat_surahs), Modifier.weight(1f))
            StatTile(num(progress.solidAyahs.size), stringResource(R.string.stat_ayahs), Modifier.weight(1f))
            StatTile(num(recitedDays), stringResource(R.string.stat_days), Modifier.weight(1f))
        }
        ItqanCard(background = Palette.NextBg, padding = 14.dp) {
            Text(stringResource(R.string.progress_note), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
        }

        Text(stringResource(R.string.progress_juz), style = MaterialTheme.typography.titleMedium)
        val percents = progress.juzPercent
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until 30).chunked(5).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i -> JuzCell(i + 1, percents[i], Modifier.weight(1f)) }
                }
            }
        }

        if (progress.recent.isNotEmpty()) {
            Text(stringResource(R.string.progress_recent), style = MaterialTheme.typography.titleMedium)
            progress.recent.take(6).forEach { s -> ReviewRow(quran, s, onClick = { onOpen(s.passage) }) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .background(Palette.Card, RoundedCornerShape(18.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(18.dp))
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = Palette.GreenText)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun JuzCell(juz: Int, percent: Int, modifier: Modifier) {
    val bg = when {
        percent >= 100 -> Palette.Green
        percent > 0 -> Palette.SoftGold
        else -> Palette.Card
    }
    val fg = if (percent >= 100) Color.White else Palette.Ink
    Column(
        modifier
            .background(bg, RoundedCornerShape(12.dp))
            .border(1.dp, if (percent > 0) Color.Transparent else Palette.Line, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(num(juz), style = MaterialTheme.typography.titleSmall, color = fg)
        Text(stringResource(R.string.percent, num(percent)), style = MaterialTheme.typography.labelSmall, color = if (percent >= 100) Color.White else Palette.Muted)
    }
}
