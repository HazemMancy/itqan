package com.hazem.itqan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.DhikrLog
import com.hazem.itqan.adhkar.DhikrStats
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/** A dhikr a notification asked the tasbih to open on (one of [Adhkar.REMINDERS]); the tasbih takes it and clears it. */
object TasbihOpen {
    val dhikr = MutableStateFlow<String?>(null)

    // Where the tasbih stood, kept while Itqan is open, so a visit to the statistics comes back to the same count.
    internal val afterPrayer = mutableStateOf(true)
    internal val step = mutableIntStateOf(0)
    internal val count = mutableIntStateOf(0)
    internal val total = mutableIntStateOf(0)
}

private const val TAHLIL = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ"

/**
 * The tasbih: a big button to count on. After the prayer it runs 33 + 33 + 34, as in the hadith (Muslim 1/418). Free
 * counting is on one dhikr the reader picks, from the list or typed in themselves; each dhikr keeps its own count until
 * Restart. Every tap is kept, by day, for the statistics.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TasbihScreen(onBack: () -> Unit, onStats: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val steps = listOf(
        "سُبْحَانَ اللَّهِ" to 33,
        "الْحَمْدُ لِلَّهِ" to 33,
        "اللَّهُ أَكْبَرُ" to 34,
    )
    var afterPrayer by TasbihOpen.afterPrayer
    var step by TasbihOpen.step
    var count by TasbihOpen.count
    var total by TasbihOpen.total
    val finished = afterPrayer && step >= steps.size

    // Free counting: the dhikr picked, each dhikr's own count, today's count of each, and the reader's own adhkar.
    var loaded by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val running = remember { mutableStateMapOf<String, Int>() }
    val today = remember { mutableStateMapOf<String, Int>() }
    val own = remember { mutableStateListOf<String>() }
    var picking by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val s = DhikrLog.snapshot(context)
        running.putAll(s.running)
        val now = LocalDate.now()
        s.counts.filter { it.day == now }.forEach { today[it.key] = (today[it.key] ?: 0) + it.n }
        own.addAll(s.own)
        if (selected == null) selected = s.selected?.takeIf { DhikrStats.key(it).isNotEmpty() } ?: DhikrStats.CHOICES.first()
        loaded = true
    }
    val opened by TasbihOpen.dhikr.collectAsState()
    LaunchedEffect(opened, loaded) {
        val d = opened ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        TasbihOpen.dhikr.value = null
        afterPrayer = false
        picking = false
        selected = d
        DhikrLog.select(context, d)
    }
    BackHandler(enabled = picking) { picking = false }

    fun pick(text: String) {
        selected = text
        DhikrLog.select(context, text)
        picking = false
    }

    if (picking) {
        DhikrPicker(
            own = own, running = running, today = today, selected = selected,
            onPick = ::pick, onAdd = { adding = true }, onRemove = { removing = it }, onBack = { picking = false },
        )
    } else Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.tasbih), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onStats) { Icon(ItqanIcons.Chart, contentDescription = stringResource(R.string.dhikr_stats), tint = Palette.GreenText) }
            TextButton(onClick = {
                if (afterPrayer) { step = 0; count = 0; total = 0 } else selected?.let { s ->
                    running.remove(DhikrStats.key(s))
                    DhikrLog.setRunning(context, s, 0)
                }
            }) { Text(stringResource(R.string.adhkar_restart), color = Palette.GreenText) }
        }
        // After the prayer (33/33/34) or free counting.
        Row(Modifier.padding(horizontal = 20.dp).background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
            listOf(true to R.string.tasbih_after_prayer, false to R.string.tasbih_free).forEach { (mode, label) ->
                val on = afterPrayer == mode
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                        .clickable { if (!on) { afterPrayer = mode; step = 0; count = 0; total = 0 } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink) }
            }
        }
        val freeKey = selected?.let { DhikrStats.key(it) }
        val shown = if (afterPrayer) count else freeKey?.let { running[it] } ?: 0
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (afterPrayer) {
                Text(
                    if (finished) TAHLIL else steps[step].first,
                    style = TextStyle(fontFamily = Mushaf, fontSize = if (finished) 22.sp else 34.sp, lineHeight = if (finished) 44.sp else 60.sp, textAlign = TextAlign.Center),
                    color = Palette.Ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (finished) stringResource(R.string.tasbih_done) else stringResource(R.string.tasbih_step, num(step + 1), num(steps.size), num(steps[step].second)),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center,
                )
            } else {
                // The dhikr being counted; a tap opens the list to pick another or type one in.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Palette.Card, RoundedCornerShape(20.dp))
                        .border(1.dp, Palette.Line, RoundedCornerShape(20.dp))
                        .clickable(enabled = loaded) { picking = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        selected ?: "",
                        style = TextStyle(fontFamily = Mushaf, fontSize = dhikrSize(selected ?: ""), lineHeight = dhikrSize(selected ?: "") * 1.8f, textAlign = TextAlign.Center),
                        color = Palette.Ink, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.tasbih_change), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText)
                        Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier
                    .size(220.dp)
                    .background(if (finished) Palette.GreenTint else Palette.Green, CircleShape)
                    .border(6.dp, Palette.Gold, CircleShape)
                    .clickable(enabled = !finished && (afterPrayer || (loaded && freeKey != null))) {
                        if (afterPrayer) {
                            DhikrLog.add(context, steps[step].first)
                            count += 1
                            total += 1
                            if (count >= steps[step].second) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                step += 1
                                count = 0
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        } else {
                            val s = selected ?: return@clickable
                            val k = freeKey ?: return@clickable
                            val n = (running[k] ?: 0) + 1
                            running[k] = n
                            today[k] = (today[k] ?: 0) + 1
                            DhikrLog.add(context, s)
                            DhikrLog.setRunning(context, s, n)
                            // A longer buzz at each 33 and each 100, to count by touch.
                            haptic.performHapticFeedback(if (n % 33 == 0 || n % 100 == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (finished) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(72.dp))
                else Text(num(shown), style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (shown >= 10000) 48.sp else 64.sp), color = Color.White)
            }
            Spacer(Modifier.height(18.dp))
            if (afterPrayer) {
                Text(stringResource(R.string.tasbih_total, num(total)), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.tasbih_source), style = MaterialTheme.typography.labelSmall, color = Palette.GoldText, textAlign = TextAlign.Center)
            } else {
                Text(stringResource(R.string.tasbih_today, num(freeKey?.let { today[it] } ?: 0)), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        }
    }

    if (adding) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = Palette.Card,
            title = { Text(stringResource(R.string.tasbih_add_title)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= DhikrStats.MAX_OWN) text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    textStyle = TextStyle(fontFamily = Mushaf, fontSize = 20.sp, lineHeight = 36.sp, color = Palette.Ink),
                    placeholder = { Text(stringResource(R.string.tasbih_add_hint)) },
                    shape = RoundedCornerShape(16.dp),
                )
            },
            confirmButton = {
                TextButton(enabled = DhikrStats.cleanOwn(text) != null, onClick = {
                    DhikrLog.addOwn(context, text)?.let { t ->
                        own.removeAll { DhikrStats.key(it) == DhikrStats.key(t) }
                        own.add(t)
                        pick(t)
                    }
                    adding = false
                }) { Text(stringResource(R.string.tasbih_add_save), color = Palette.GreenText) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
    removing?.let { t ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = Palette.Card,
            title = { Text(stringResource(R.string.tasbih_remove_title)) },
            text = { Text(stringResource(R.string.tasbih_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    DhikrLog.removeOwn(context, t)
                    own.removeAll { DhikrStats.key(it) == DhikrStats.key(t) }
                    if (selected?.let { DhikrStats.key(it) } == DhikrStats.key(t)) pick(DhikrStats.CHOICES.first())
                    removing = null
                }) { Text(stringResource(R.string.tasbih_remove), color = Palette.GreenText) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
}

/** A short dhikr large, a long one smaller, so the counter stays on the screen. */
private fun dhikrSize(text: String) = when {
    text.length <= 30 -> 30.sp
    text.length <= 70 -> 24.sp
    else -> 20.sp
}

/** The list to pick a dhikr from: the transmitted adhkar, then the reader's own (a long press takes one off). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DhikrPicker(
    own: List<String>,
    running: Map<String, Int>,
    today: Map<String, Int>,
    selected: String?,
    onPick: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onBack: () -> Unit,
) {
    val selectedKey = selected?.let { DhikrStats.key(it) }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.tasbih_pick), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { PickerTitle(stringResource(R.string.tasbih_transmitted)) }
            items(DhikrStats.CHOICES) { t -> PickerRow(t, running, today, DhikrStats.key(t) == selectedKey, { onPick(t) }, null) }
            item { PickerTitle(stringResource(R.string.tasbih_mine)) }
            if (own.isEmpty()) item {
                Text(stringResource(R.string.tasbih_mine_empty), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp))
            }
            items(own) { t -> PickerRow(t, running, today, DhikrStats.key(t) == selectedKey, { onPick(t) }, { onRemove(t) }) }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, Palette.GreenText, RoundedCornerShape(18.dp))
                        .clickable(onClick = onAdd)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) { Text(stringResource(R.string.tasbih_add), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PickerTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = Palette.GoldText, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickerRow(text: String, running: Map<String, Int>, today: Map<String, Int>, on: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?) {
    val k = DhikrStats.key(text)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (on) Palette.GreenTint else Palette.Card, RoundedCornerShape(18.dp))
            .border(1.dp, if (on) Palette.GreenText else Palette.Line, RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = TextStyle(fontFamily = Mushaf, fontSize = 20.sp, lineHeight = 36.sp, color = Palette.Ink), modifier = Modifier.weight(1f))
        val n = running[k] ?: 0
        val d = today[k] ?: 0
        if (n > 0 || d > 0) {
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (n > 0) Text(num(n), style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                if (d > 0) Text(stringResource(R.string.tasbih_today, num(d)), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
            }
        }
    }
}
