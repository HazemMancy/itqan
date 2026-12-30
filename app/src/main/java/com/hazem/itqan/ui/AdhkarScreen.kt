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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.Dhikr
import com.hazem.itqan.adhkar.DhikrLog
import com.hazem.itqan.adhkar.DhikrChapter
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One chapter of the adhkar: each dhikr with its count. A tap on the card counts one, down to its number in gold; when it
 * is reached the card turns green with a tick and stays open, whole (Hazem, Dec 30: the card folded and couldn't go on).
 * Taps after that go on counting up, in green, and a small button says the dhikr again from its number, alone («من
 * البداية» starts the whole page again). The virtue and the book's reference are under each. A long press copies or
 * shares it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdhkarScreen(chapterId: String, onBack: () -> Unit, onAllSaid: () -> Unit = {}) {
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
    // Each dhikr whose number was reached in this sitting: it stays counted for the page when the reader goes past it or says
    // it again, so the page's completion is told once.
    val reached: SnapshotStateList<Boolean> = rememberSaveable(
        chapterId,
        saver = listSaver<SnapshotStateList<Boolean>, Boolean>(save = { it.toList() }, restore = { mutableStateListOf<Boolean>().apply { addAll(it) } }),
    ) { mutableStateListOf() }
    LaunchedEffect(c) {
        if (c != null && said.size != c.items.size) {
            said.clear()
            said.addAll(List(c.items.size) { 0 })
        }
        if (c != null && reached.size != c.items.size) {
            reached.clear()
            reached.addAll(List(c.items.size) { said.getOrElse(it) { 0 } >= c.items[it].count })
        }
    }
    var menuFor by remember { mutableStateOf<Dhikr?>(null) }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(c?.title ?: "", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 2)
            if (c != null && (said.any { it > 0 } || reached.any { it })) {
                TextButton(onClick = { for (i in said.indices) said[i] = 0; for (i in reached.indices) reached[i] = false }) { Text(stringResource(R.string.adhkar_restart), color = Palette.GreenText) }
            }
        }
        if (c == null) return@Column
        val done = c.items.indices.count { reached.getOrElse(it) { false } || said.getOrElse(it) { 0 } >= c.items[it].count }
        LaunchedEffect(done, c) { if (c.items.isNotEmpty() && done == c.items.size) onAllSaid() }
        LinearProgressIndicator(
            progress = { if (c.items.isEmpty()) 0f else done.toFloat() / c.items.size },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(4.dp),
            color = Palette.Green, trackColor = Palette.Line,
        )
        Text(
            if (done == 0) pluralStringResource(R.plurals.adhkar_in, c.items.size, num(c.items.size)) else stringResource(R.string.adhkar_done_of, num(done), num(c.items.size)),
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
                                if (i < said.size) {
                                    said[i] = n + 1
                                    if (n + 1 >= d.count && i < reached.size) reached[i] = true
                                    DhikrLog.add(context, d.text)
                                    // The firm buzz when its number is reached; a light tap for every other count, past it too.
                                    haptic.performHapticFeedback(if (n + 1 == d.count) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onLongClick = { menuFor = d },
                        )
                        .padding(16.dp),
                ) {
                    Text(
                        d.text,
                        style = TextStyle(fontFamily = Mushaf, fontSize = 22.sp, lineHeight = 44.sp, textAlign = TextAlign.Start),
                        color = Palette.Ink,
                    )
                    if (d.virtue.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(d.virtue, style = MaterialTheme.typography.bodySmall, color = Palette.GreenText)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            d.ref,
                            style = MaterialTheme.typography.labelSmall, color = Palette.GoldText,
                            modifier = Modifier.weight(1f),
                            maxLines = 4,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (finished) {
                            // Say this dhikr again from its number, alone.
                            IconButton(onClick = { if (i < said.size) said[i] = 0 }, modifier = Modifier.size(40.dp)) {
                                Icon(ItqanIcons.Review, contentDescription = stringResource(R.string.adhkar_again), tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        // Gold while it counts down to its number, green from the tick on (Hazem, Dec 30: «دهبي ثم أخضر»).
                        Box(
                            Modifier.size(44.dp).background(if (finished) Palette.Green else Palette.NextBg, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                !finished -> Text(num(d.count - n), style = MaterialTheme.typography.titleMedium, color = Palette.GoldText)
                                n == d.count -> Icon(ItqanIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                // Past its number: how many times it was said, counting up, under a small tick.
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(ItqanIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    Text(num(n), style = MaterialTheme.typography.labelLarge.copy(lineHeight = 14.sp), color = Color.White)
                                }
                            }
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

