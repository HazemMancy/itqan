package com.hazem.itqan.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazem.itqan.R
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Store
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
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
) {
    val today = Store.today()
    val locale = LocalConfiguration.current.locales[0]
    val arabic = isArabic()
    val date = localDigits(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)), arabic)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.greeting), style = MaterialTheme.typography.headlineSmall)
                Text(date, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            IconButton(onClick = onSettings, modifier = Modifier.background(Palette.Card, CircleShape)) {
                Icon(ItqanIcons.Settings, contentDescription = stringResource(R.string.settings), tint = Palette.Ink)
            }
        }

        val wird = progress.currentWird
        if (wird == null) {
            ItqanCard { Text(stringResource(R.string.plan_done), style = MaterialTheme.typography.titleMedium, color = Palette.Green) }
        } else {
            WirdCard(quran, wird, onRecite = { onRecite(wird.passage) }, onKnown = { store.savePortion(Srs.graduate(wird, today), today) })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.today_reviews), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAllReviews) { Text(stringResource(R.string.see_all), color = Palette.Green) }
        }
        val due = progress.due(today)
        if (due.isEmpty()) {
            Text(stringResource(R.string.no_reviews_today), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        } else {
            due.take(4).forEach { p -> ReviewRow(quran, p, onClick = { onReviewRecite(p.passage) }) }
        }
    }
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
        Text(stringResource(R.string.solid_of, num(wird.solid.size), num(p.size)), style = MaterialTheme.typography.bodySmall, color = Palette.SoftGold)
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
