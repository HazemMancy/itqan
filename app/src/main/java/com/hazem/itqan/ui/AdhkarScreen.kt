package com.hazem.itqan.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.Dhikr
import com.hazem.itqan.adhkar.DhikrChapter
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One chapter of the adhkar: each dhikr with its count. A tap on the card counts one; when its count is reached the card
 * folds away to a tick. The virtue and the book's reference are under each. A long press copies or shares it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdhkarScreen(chapterId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var chapter by remember { mutableStateOf<DhikrChapter?>(null) }
    LaunchedEffect(chapterId) { chapter = withContext(Dispatchers.IO) { Adhkar.chapter(context, chapterId) } }
    val c = chapter
    val haptic = LocalHapticFeedback.current
    // How many times each dhikr has been said in this sitting.
    val said: SnapshotStateList<Int> = rememberSaveable(
        chapterId,
        saver = listSaver<SnapshotStateList<Int>, Int>(save = { it.toList() }, restore = { mutableStateListOf<Int>().apply { addAll(it) } }),
    ) { mutableStateListOf() }
    LaunchedEffect(c) {
        if (c != null && said.size != c.items.size) {
            said.clear()
            said.addAll(List(c.items.size) { 0 })
        }
    }
    var menuFor by remember { mutableStateOf<Dhikr?>(null) }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(c?.title ?: "", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 2)
            if (c != null && said.any { it > 0 }) {
                TextButton(onClick = { for (i in said.indices) said[i] = 0 }) { Text(stringResource(R.string.adhkar_restart), color = Palette.GreenText) }
            }
        }
        if (c == null) return@Column
        val done = c.items.indices.count { said.getOrElse(it) { 0 } >= c.items[it].count }
        LinearProgressIndicator(
            progress = { if (c.items.isEmpty()) 0f else done.toFloat() / c.items.size },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(4.dp),
            color = Palette.Green, trackColor = Palette.Line,
        )
        Text(
            stringResource(R.string.adhkar_done_of, num(done), num(c.items.size)),
            style = MaterialTheme.typography.labelSmall, color = Palette.Muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(c.items) { i, d ->
                val n = said.getOrElse(i) { 0 }
                val finished = n >= d.count
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(if (finished) Palette.GreenTint else Palette.Card, RoundedCornerShape(20.dp))
                        .border(1.dp, Palette.Line, RoundedCornerShape(20.dp))
                        .combinedClickable(
                            onClick = {
                                if (!finished && i < said.size) {
                                    said[i] = n + 1
                                    haptic.performHapticFeedback(if (n + 1 >= d.count) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onLongClick = { menuFor = d },
                        )
                        .padding(16.dp),
                ) {
                    Text(
                        d.text,
                        style = TextStyle(fontFamily = Mushaf, fontSize = if (finished) 18.sp else 22.sp, lineHeight = if (finished) 36.sp else 44.sp, textAlign = TextAlign.Start),
                        color = if (finished) Palette.Muted else Palette.Ink,
                        maxLines = if (finished) 2 else Int.MAX_VALUE,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (!finished && d.virtue.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(d.virtue, style = MaterialTheme.typography.bodySmall, color = Palette.GreenText)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            d.ref,
                            style = MaterialTheme.typography.labelSmall, color = Palette.GoldText,
                            modifier = Modifier.weight(1f),
                            maxLines = if (finished) 1 else 4,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.size(44.dp).background(if (finished) Palette.Green else Palette.GreenTint, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (finished) Icon(ItqanIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            else Text(num(d.count - n), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText)
                        }
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.adhkar_tap_hint),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
    }

    menuFor?.let { d ->
        CopyShareDialog(c?.title ?: "", dhikrShareText(d, c?.title), R.string.dhikr_copied) { menuFor = null }
    }
}

/** What holding a whole text opens, as holding an ayah does in the Mushaf: the text with its source, to copy or share. */
@Composable
fun CopyShareDialog(title: String, text: String, copied: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                text, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = { shareText(context, text); onDismiss() }) { Text(stringResource(R.string.ayah_share), color = Palette.GreenText) }
        },
        dismissButton = {
            TextButton(onClick = { copyText(context, text, copied); onDismiss() }) { Text(stringResource(R.string.ayah_copy), color = Palette.GreenText) }
        },
    )
}

fun dhikrShareText(d: Dhikr, chapter: String?): String = buildString {
    append(d.text)
    if (d.count > 1) append(" (").append(localDigits(d.count.toString(), true)).append(")")
    append("\n[").append(d.ref).append("]")
    if (!chapter.isNullOrBlank()) append("\n— ").append(chapter).append("، حصن المسلم")
}

fun copyText(context: Context, text: String, copied: Int = R.string.dhikr_copied) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("itqan", text))
    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** The tasbih: a big button to count on. After the prayer it runs 33 + 33 + 34, as in the hadith (Muslim 1/418). */
@Composable
fun TasbihScreen(onBack: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val steps = listOf(
        "سُبْحَانَ اللَّهِ" to 33,
        "الْحَمْدُ لِلَّهِ" to 33,
        "اللَّهُ أَكْبَرُ" to 34,
    )
    var afterPrayer by rememberSaveable { mutableStateOf(true) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var count by rememberSaveable { mutableIntStateOf(0) }
    var total by rememberSaveable { mutableIntStateOf(0) }
    val finished = afterPrayer && step >= steps.size

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.tasbih), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { step = 0; count = 0; total = 0 }) { Text(stringResource(R.string.adhkar_restart), color = Palette.GreenText) }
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
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (afterPrayer) {
                Text(
                    if (finished) "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ" else steps[step].first,
                    style = TextStyle(fontFamily = Mushaf, fontSize = if (finished) 22.sp else 34.sp, lineHeight = if (finished) 44.sp else 60.sp, textAlign = TextAlign.Center),
                    color = Palette.Ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (finished) stringResource(R.string.tasbih_done) else stringResource(R.string.tasbih_step, num(step + 1), num(steps.size), num(steps[step].second)),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(28.dp))
            Box(
                Modifier
                    .size(220.dp)
                    .background(if (finished) Palette.GreenTint else Palette.Green, CircleShape)
                    .border(6.dp, Palette.Gold, CircleShape)
                    .clickable(enabled = !finished) {
                        count += 1
                        total += 1
                        if (afterPrayer && count >= steps[step].second) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            step += 1
                            count = 0
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (finished) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(72.dp))
                else Text(num(count), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 64.sp), color = Color.White)
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.tasbih_total, num(total)), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            if (afterPrayer) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.tasbih_source), style = MaterialTheme.typography.labelSmall, color = Palette.GoldText, textAlign = TextAlign.Center)
            }
        }
    }
}
