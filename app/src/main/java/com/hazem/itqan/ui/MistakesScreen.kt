package com.hazem.itqan.ui

import androidx.compose.runtime.getValue
import com.hazem.itqan.data.AyahText
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.data.AyahStat
import com.hazem.itqan.data.MistakeReview
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle

/** The ayahs missed most, with a one-tap review of them in Hide mode. */
@Composable
fun MistakesScreen(quran: Quran, store: Store, progress: Progress, onBack: () -> Unit, onReview: (List<Passage>) -> Unit) {
    val weak = progress.weakAyahs
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.mistakes_title), style = MaterialTheme.typography.headlineSmall)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (weak.isEmpty()) {
                item { Text(stringResource(R.string.mistakes_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted) }
            } else {
                item {
                    Text(stringResource(R.string.mistakes_intro), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    Spacer(Modifier.size(10.dp))
                    val queue = MistakeReview.passages(weak.associate { it.first to it.second.mistakes })
                    Button(
                        onClick = { onReview(queue) },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Green),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(ItqanIcons.Review, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.mistakes_review, num(queue.size)))
                    }
                }
                items(weak, key = { "${it.first.first}:${it.first.second}" }) { (ref, stat) ->
                    WeakRow(quran, ref.first, ref.second, stat,
                        onRecite = { onReview(listOf(Passage(ref.first, ref.second, ref.second))) },
                        onKnown = { store.forgetAyah(ref.first, ref.second) })
                }
            }
        }
    }
}

@Composable
private fun WeakRow(quran: Quran, surah: Int, ayah: Int, stat: AyahStat, onRecite: () -> Unit, onKnown: () -> Unit) {
    val context = LocalContext.current
    val marks by produceState(emptyMap<Long, Map<Int, String>>()) { value = AyahText.load(context) }
    ItqanCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mushaf_ayah_title, surahLabel(quran.surah(surah)), num(ayah)), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.mistakes_count, num(stat.mistakes)) + " · " +
                        stringResource(R.string.mistakes_clean, num(stat.cleanRun), num(AyahStat.STRONG_AFTER)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
            Chip(num(stat.mistakes), Palette.GoldText, Palette.NextBg)
        }
        Text(
            AyahText.text(quran.ayah(surah, ayah), marks),
            style = QuranStyle.copy(fontSize = 19.sp, lineHeight = 38.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Start),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRecite) {
                Icon(ItqanIcons.Mic, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.mistakes_recite), color = Palette.GreenText)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onKnown) { Text(stringResource(R.string.mistakes_known), color = Palette.Muted) }
        }
    }
}
