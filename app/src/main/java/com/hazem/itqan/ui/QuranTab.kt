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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.data.Store
import com.hazem.itqan.mushaf.RiwayatData
import com.hazem.itqan.mutun.Mutun
import com.hazem.itqan.ui.theme.Palette

/** The parts of the Quran tab, in the order of its switch. */
enum class QuranPane(val label: Int) {
    MUSHAF(R.string.quran_pane_mushaf),
    MEMORIZE(R.string.quran_pane_memorize),
    REVIEW(R.string.tab_review),
    PROGRESS(R.string.tab_progress),
}

/**
 * The Quran tab: one switch over its four parts. The Mushaf part opens the Mushaf in any riwaya (Hafs or one of the
 * seven King Fahd Complex Mushafs) and each of the three qira'at poems; memorizing (today's wird, the goal and the
 * reviews due), reviewing and progress are the other three.
 */
@Composable
fun QuranTab(
    quran: Quran,
    store: Store,
    progress: Progress,
    pane: QuranPane,
    onPane: (QuranPane) -> Unit,
    onOpenMushaf: () -> Unit,
    onRecite: (Passage) -> Unit,
    onReviewRecite: (Passage) -> Unit,
    onMistakes: () -> Unit,
    onMutun: (Mutun.Book) -> Unit,
    onSettings: () -> Unit,
    onReminders: () -> Unit,
    onAwrad: () -> Unit,
) {
    val data by store.data.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.quran_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            SettingsGear(onSettings)
        }
        PaneSwitch(QuranPane.entries, pane, onPane) { stringResource(it.label) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (pane) {
                QuranPane.MUSHAF -> MushafPane(store, data.settings.mushafRiwaya, onOpenMushaf, onRecite = { onRecite(progress.currentWird?.passage ?: Passage(1, 1, 7)) }, onMistakes, onMutun)
                QuranPane.MEMORIZE -> TodayScreen(
                    quran, store, progress,
                    onRecite = onRecite,
                    onReviewRecite = onReviewRecite,
                    onAllReviews = { onPane(QuranPane.REVIEW) },
                    onSettings = onSettings,
                    onMushaf = onOpenMushaf,
                    onMistakes = onMistakes,
                    showHeader = false,
                    onReminders = onReminders,
                )
                QuranPane.REVIEW -> ReviewScreen(quran, store, progress, onRecite = onReviewRecite, onGoal = onAwrad)
                QuranPane.PROGRESS -> ProgressScreen(quran, progress, data.recitedDays.size, onOpen = onRecite)
            }
        }
    }
}

/** A row of equal segments, the chosen one filled: the switch at the top of a tab with parts. */
@Composable
internal fun <T> PaneSwitch(items: List<T>, chosen: T, onChoose: (T) -> Unit, label: @Composable (T) -> String) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .background(Palette.Card, RoundedCornerShape(50))
            .border(1.dp, Palette.Line, RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        items.forEach { item ->
            val on = item == chosen
            Box(
                Modifier
                    .weight(1f)
                    .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                    .clickable { onChoose(item) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(item),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else Palette.Ink,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun MushafPane(
    store: Store,
    current: String,
    onOpenMushaf: () -> Unit,
    onRecite: () -> Unit,
    onMistakes: () -> Unit,
    onMutun: (Mutun.Book) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RiwayatData.shown.forEach { it.pack.refresh(context) } }
    val arabic = isArabic()
    val riwaya = RiwayatData.of(current)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // The Mushaf as chosen, one tap away.
        ItqanCard(Modifier.clickable(onClick = onOpenMushaf), background = Palette.Green, padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(ItqanIcons.Quran, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.quran_open_mushaf), style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        riwaya?.let { if (arabic) it.nameAr else it.nameEn } ?: stringResource(R.string.riwaya_hafs),
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
                    )
                }
                Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Color.White)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HubTile(stringResource(R.string.tab_recite), ItqanIcons.Mic, Modifier.weight(1f), onRecite)
            HubTile(stringResource(R.string.mistakes_title), ItqanIcons.History, Modifier.weight(1f), onMistakes)
        }

        // Every Mushaf: Hafs, on the phone, and the riwayat, each a small download the first time. While the riwayat are out of
        // the app ([RiwayatData.IN_APP]) Hafs is the only Mushaf, so there is nothing to choose.
        if (RiwayatData.shown.isNotEmpty()) {
            SectionTitle(stringResource(R.string.quran_choose_mushaf), stringResource(if (RiwayatData.allHeld) R.string.quran_choose_mushaf_sub_held else R.string.quran_choose_mushaf_sub))
            ItqanCard(padding = 0.dp) {
                ChoiceRow(stringResource(R.string.riwaya_hafs), stringResource(R.string.riwaya_default), riwaya == null) {
                    store.updateSettings { it.copy(mushafRiwaya = RiwayatData.HAFS) }
                    onOpenMushaf()
                }
                RiwayatData.shown.forEach { r ->
                    HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(horizontal = 16.dp))
                    val state by r.pack.state.collectAsStateWithLifecycle()
                    val note = if (r.onHold) stringResource(R.string.riwaya_under_review) else when (val s = state) {
                        SinglePack.State.Ready -> stringResource(R.string.riwaya_ready)
                        is SinglePack.State.Downloading -> stringResource(R.string.dl_state_running, num((s.fraction * 100).toInt().coerceIn(0, 100)))
                        else -> stringResource(R.string.riwaya_download_size, num(r.pack.downloadMb))
                    }
                    ChoiceRow(if (arabic) r.nameAr else r.nameEn, note, current == r.id && !r.onHold, enabled = !r.onHold) {
                        r.pack.ensure(context)
                        store.updateSettings { it.copy(mushafRiwaya = r.id) }
                        onOpenMushaf()
                    }
                }
            }
        }

        // The qira'at poems, each opened directly.
        SectionTitle(stringResource(R.string.mutun_title), stringResource(R.string.mutun_row_note))
        ItqanCard(padding = 0.dp) {
            Mutun.Book.entries.forEachIndexed { i, b ->
                if (i > 0) HorizontalDivider(color = Palette.Line, modifier = Modifier.padding(horizontal = 16.dp))
                ChoiceRow(stringResource(bookShortTitle(b)), stringResource(bookTitle(b)), false) { onMutun(b) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun SectionTitle(title: String, sub: String? = null) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

@Composable
private fun ChoiceRow(title: String, note: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (on) Palette.GreenText else if (enabled) Palette.Ink else Palette.Muted, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            Text(note, style = MaterialTheme.typography.bodySmall, color = if (enabled) Palette.Muted else Palette.GoldText)
        }
        if (on) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText) else if (enabled) Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted)
    }
}

/** A square-ish tile with an icon over its label, for the hubs (Home and the Quran tab). */
@Composable
internal fun HubTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .background(Palette.Card, RoundedCornerShape(18.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(40.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.Ink, maxLines = 1, textAlign = TextAlign.Center)
    }
}
