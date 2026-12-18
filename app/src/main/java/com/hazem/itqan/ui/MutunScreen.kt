package com.hazem.itqan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.mutun.Mutun
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The three qira'at poems: ash-Shatibiyya (with the print's red rumuz and blue Quranic words), al-Durra and Tayyibat
 * al-Nashr (with the print's footnotes under their bayt). Holding a bayt copies it. Where the proofreader of the
 * Shatibiyya transcription left a spot unsettled, the bayt says so.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MutunScreen(onBack: () -> Unit, startBayt: Int = 0, startBook: Mutun.Book = Mutun.Book.SHATIBIYYA) {
    val context = LocalContext.current
    var bookName by rememberSaveable { mutableStateOf(startBook.name) }
    // Opened from a coloured word of a riwaya Mushaf: the Shatibiyya at that bayt, which stays marked.
    var marked by rememberSaveable { mutableIntStateOf(startBayt) }
    // The book of the marked bayt: the Shatibiyya when opened from a riwaya Mushaf, or the book of a search result.
    var markedBook by rememberSaveable { mutableStateOf(Mutun.Book.SHATIBIYYA.name) }
    // A search result to scroll to once its book is loaded.
    var pending by remember { mutableIntStateOf(if (startBayt > 0) startBayt else 0) }
    var searching by remember { mutableStateOf(false) }
    val book = Mutun.Book.valueOf(bookName)
    val items by produceState<List<Mutun.Item>?>(null, book) {
        value = withContext(Dispatchers.IO) { Mutun.load(context, book) }
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var goTo by remember { mutableStateOf(false) }
    var chapters by remember { mutableStateOf(false) }
    val title = stringResource(bookTitle(book))
    val copied = stringResource(R.string.mutun_copied)
    LaunchedEffect(items, pending) {
        val all = items ?: return@LaunchedEffect
        if (pending > 0 && book.name == markedBook) {
            val i = all.indexOfFirst { it is Mutun.Item.Bayt && it.n == pending }
            if (i >= 0) list.scrollToItem(maxOf(0, i - 1))
            pending = 0
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.mutun_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
            if (book == Mutun.Book.SHATIBIYYA && items != null) {
                TextButton(onClick = { chapters = true }) { Text(stringResource(R.string.mutun_chapters), color = Palette.GreenText) }
            }
            TextButton(onClick = { searching = true }) { Text(stringResource(R.string.mutun_search), color = Palette.GreenText) }
            if (items != null) TextButton(onClick = { goTo = true }) { Text(stringResource(R.string.mutun_goto), color = Palette.GreenText) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mutun.Book.values().forEach { b ->
                FilterChip(
                    selected = b == book,
                    onClick = { if (b != book) { bookName = b.name; marked = 0; scope.launch { list.scrollToItem(0) } } },
                    label = { Text(stringResource(bookShortTitle(b))) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
                )
            }
        }
        Text(title, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
        if (book == Mutun.Book.SHATIBIYYA) Legend()
        val all = items
        if (all == null) {
            Box(Modifier.weight(1f).fillMaxWidth())
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                itemsIndexed(all, key = { i, it -> if (it is Mutun.Item.Bayt) "b${it.n}" else "h$i" }) { _, item ->
                    when (item) {
                        is Mutun.Item.Heading -> Text(
                            colored(item.text),
                            style = QuranStyle.copy(fontSize = 22.sp, lineHeight = 44.sp, color = Palette.GoldText),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp, start = 16.dp, end = 16.dp),
                        )
                        is Mutun.Item.Bayt -> {
                            val plain = Mutun.plain(item.sadr) + " ... " + Mutun.plain(item.ajuz)
                            val ref = stringResource(R.string.mutun_ref, title, num(item.n))
                            val hit = book.name == markedBook && item.n == marked
                            BaytRow(
                                item,
                                Modifier.then(if (hit) Modifier.background(Palette.GreenTint) else Modifier)
                                    .combinedClickable(onClick = {}, onLongClick = { copyAyah(context, "$plain\n[$ref]", copied) }),
                            )
                        }
                    }
                }
            }
        }
    }

    val all = items
    if (goTo && all != null) {
        val max = all.count { it is Mutun.Item.Bayt }
        var text by remember { mutableStateOf("") }
        val n = parseNumber(text)
        AlertDialog(
            onDismissRequest = { goTo = false },
            title = { Text(stringResource(R.string.mutun_goto_title)) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(5) }, singleLine = true,
                    label = { Text(stringResource(R.string.mutun_goto_range, num(1), num(max))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(enabled = n != null && n in 1..max, onClick = {
                    goTo = false
                    val i = all.indexOfFirst { it is Mutun.Item.Bayt && it.n == n }
                    if (i >= 0) scope.launch { list.scrollToItem(i) }
                }) { Text(stringResource(R.string.mutun_go), color = Palette.GreenText) }
            },
            dismissButton = { TextButton(onClick = { goTo = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
    if (searching) {
        MutunSearch(
            onPick = { b, n ->
                searching = false
                marked = n
                markedBook = b.name
                pending = n
                if (b != book) bookName = b.name
            },
            onDismiss = { searching = false },
        )
    }
    if (chapters && all != null) {
        val heads = remember(all) { all.withIndex().filter { it.value is Mutun.Item.Heading } }
        AlertDialog(
            onDismissRequest = { chapters = false },
            title = { Text(stringResource(R.string.mutun_chapters)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    itemsIndexed(heads) { _, h ->
                        val first = all.drop(h.index).firstOrNull { it is Mutun.Item.Bayt } as Mutun.Item.Bayt?
                        Column(Modifier.fillMaxWidth().clickable {
                            chapters = false
                            scope.launch { list.scrollToItem(h.index) }
                        }) {
                            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Mutun.plain((h.value as Mutun.Item.Heading).text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                if (first != null) Text(num(first.n), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            HorizontalDivider(color = Palette.Line)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chapters = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
}

/**
 * Search by words in the three poems at once: each result shows its poem, its bayt number and its text, and a tap opens
 * the poem at that bayt, marked.
 */
@Composable
private fun MutunSearch(onPick: (Mutun.Book, Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val results by produceState<List<Pair<Mutun.Book, Mutun.Item.Bayt>>?>(emptyList(), query) {
        val q = query
        value = if (Mutun.searchForm(q).length < 2) emptyList() else withContext(Dispatchers.Default) {
            Mutun.Book.values().flatMap { b -> Mutun.search(Mutun.load(context, b), q).map { b to it } }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mutun_search_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(60) }, singleLine = true,
                    label = { Text(stringResource(R.string.mutun_search_hint)) }, modifier = Modifier.fillMaxWidth(),
                )
                val r = results
                if (r != null && Mutun.searchForm(query).length >= 2) {
                    Text(
                        if (r.isEmpty()) stringResource(R.string.mutun_search_none) else stringResource(R.string.mutun_search_count, num(r.size)),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(top = 6.dp),
                    )
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        itemsIndexed(r.take(MAX_RESULTS), key = { _, it -> it.first.name + it.second.n }) { _, (b, bayt) ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(b, bayt.n) }.padding(vertical = 8.dp)) {
                                Text(
                                    stringResource(R.string.mutun_ref, stringResource(bookShortTitle(b)), num(bayt.n)),
                                    style = MaterialTheme.typography.labelMedium, color = Palette.GoldText,
                                )
                                Text(
                                    Mutun.plain(bayt.sadr) + " ... " + Mutun.plain(bayt.ajuz),
                                    style = QuranStyle.copy(fontSize = 17.sp, lineHeight = 32.sp),
                                )
                            }
                            HorizontalDivider(color = Palette.Line)
                        }
                    }
                    if (r.size > MAX_RESULTS) {
                        Text(stringResource(R.string.mutun_search_more, num(MAX_RESULTS)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Palette.Muted) } },
    )
}

private const val MAX_RESULTS = 200

/** One bayt: its number, the sadr (from the right) and the ajuz (to the left), then any note under it. */
@Composable
private fun BaytRow(b: Mutun.Item.Bayt, modifier: Modifier) {
    val style = QuranStyle.copy(fontSize = 21.sp, lineHeight = 42.sp)
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(num(b.n), style = MaterialTheme.typography.labelMedium, color = Palette.GoldText, modifier = Modifier.width(36.dp).padding(top = 10.dp))
            Column(Modifier.weight(1f)) {
                Text(colored(b.sadr), style = style, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                Text(colored(b.ajuz), style = style, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        }
        if (b.open) {
            Text(stringResource(R.string.mutun_open), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText, modifier = Modifier.padding(start = 36.dp))
        }
        if (b.note.isNotEmpty()) {
            Text(stringResource(R.string.mutun_note, b.note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(start = 36.dp))
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = Palette.Line)
    }
}

/** What the Shatibiyya's two colours mean. */
@Composable
private fun Legend() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(Palette.MatnRed, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.mutun_red), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(10.dp).background(Palette.MatnBlue, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.mutun_blue), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
    }
}

@Composable
private fun colored(s: String): AnnotatedString {
    val red = Palette.MatnRed
    val blue = Palette.MatnBlue
    return remember(s, red, blue) {
        buildAnnotatedString {
            for ((kind, text) in Mutun.runs(s)) {
                when (kind) {
                    'r' -> { pushStyle(SpanStyle(color = red)); append(text); pop() }
                    'q' -> { pushStyle(SpanStyle(color = blue)); append(text); pop() }
                    else -> append(text)
                }
            }
        }
    }
}

internal fun bookTitle(b: Mutun.Book) = when (b) {
    Mutun.Book.SHATIBIYYA -> R.string.mutun_shatibiyya_full
    Mutun.Book.DURRA -> R.string.mutun_durra_full
    Mutun.Book.TAIBA -> R.string.mutun_taiba_full
}

internal fun bookShortTitle(b: Mutun.Book) = when (b) {
    Mutun.Book.SHATIBIYYA -> R.string.mutun_shatibiyya
    Mutun.Book.DURRA -> R.string.mutun_durra
    Mutun.Book.TAIBA -> R.string.mutun_taiba
}

/** A bayt number typed with Western or Arabic-Indic digits. */
private fun parseNumber(s: String): Int? {
    val d = s.trim().map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else if (c in '۰'..'۹') '0' + (c - '۰') else c }.joinToString("")
    return d.toIntOrNull()
}
