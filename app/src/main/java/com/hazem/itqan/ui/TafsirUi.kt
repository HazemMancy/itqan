package com.hazem.itqan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.tafsir.TafsirBook
import com.hazem.itqan.tafsir.TafsirData
import com.hazem.itqan.tafsir.TafsirEntry
import com.hazem.itqan.tafsir.TafsirText
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A book's entry read for showing, off the main thread. */
internal class ShownEntry(val entry: TafsirEntry, val paragraphs: List<List<TafsirText.Span>>)

/**
 * Reads an entry's paragraphs. A paragraph that is only the whole ayah quoted with its number (al-Sa'di and the i'rab
 * open with one) is left out, because the ayah is shown above the entry already.
 */
internal fun prepare(e: TafsirEntry): ShownEntry {
    val paragraphs = TafsirText.paragraphs(e.text).filterNot { spans ->
        val quran = spans.filter { it.kind == TafsirText.Kind.Quran }
        val rest = spans.filter { it.kind != TafsirText.Kind.Quran }
        quran.size == 1 && WHOLE_AYAH.containsMatchIn(quran[0].text) &&
            rest.all { it.kind == TafsirText.Kind.Plain && it.text.isBlank() || it.text.trim() in setOf(".", ":", "،") }
    }
    return ShownEntry(e, paragraphs)
}

private val WHOLE_AYAH = Regex("\\(\\s*[0-9٠-٩]+\\s*\\)\\s*$")

private val TafsirStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 17.sp,
        lineHeight = 32.sp,
        textDirection = TextDirection.Rtl,
        color = Palette.Ink,
    )

/** The books as a row of chips; a book not on the phone yet shows a small download mark. */
@Composable
internal fun TafsirBookChips(selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val arabic = isArabic()
    val states by TafsirData.states.collectAsState()
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TafsirData.BOOKS.forEach { b ->
            val on = b.id == selected
            val fg = if (on) Color.White else Palette.Ink
            Row(
                Modifier
                    .background(if (on) Palette.Green else Palette.Card, RoundedCornerShape(50))
                    .border(1.dp, if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                    .clickable { onSelect(b.id) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (states[b.id] != TafsirData.State.Ready) {
                    Icon(ItqanIcons.Download, contentDescription = null, tint = if (on) Color.White else Palette.Muted, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(if (arabic) b.shortAr else b.shortEn, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            }
        }
    }
}

/** The card for a book that isn't on the phone: what it is, its size, and the download with its progress. */
@Composable
internal fun TafsirDownloadCard(book: TafsirBook, state: TafsirData.State?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val arabic = isArabic()
    val name = if (arabic) book.titleAr else book.titleEn
    ItqanCard(modifier, padding = 16.dp) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
        Text(if (arabic) book.authorAr else book.authorEn, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Spacer(Modifier.height(10.dp))
        if (book.irab) {
            Text(stringResource(R.string.tafsir_irab_note), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
            Spacer(Modifier.height(6.dp))
        }
        Text(stringResource(R.string.tafsir_size, num(book.downloadMb), num(book.diskMb)), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        Spacer(Modifier.height(14.dp))
        when (state) {
            is TafsirData.State.Downloading -> {
                Text(
                    if (state.unpacking) stringResource(R.string.tafsir_unpacking)
                    else stringResource(R.string.tafsir_downloading, num((state.fraction * 100).toInt())),
                    style = MaterialTheme.typography.labelLarge, color = Palette.GreenText,
                )
                Spacer(Modifier.height(8.dp))
                if (state.unpacking) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
                else LinearProgressIndicator({ state.fraction }, Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
            }
            is TafsirData.State.Failed -> {
                Text(stringResource(R.string.tafsir_failed), style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                Spacer(Modifier.height(10.dp))
                PillButton(stringResource(R.string.tafsir_retry), ItqanIcons.Download) { TafsirData.ensure(context, book.id) }
            }
            else -> PillButton(stringResource(R.string.tafsir_download, if (arabic) book.shortAr else book.shortEn), ItqanIcons.Download) {
                TafsirData.ensure(context, book.id)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.tafsir_source), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

@Composable
private fun TafsirParagraph(spans: List<TafsirText.Span>) {
    val green = Palette.GreenText
    val gold = Palette.GoldText
    val text = remember(spans, green, gold) { annotate(spans, green, gold) }
    Text(text, style = TafsirStyle, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
}

private fun annotate(spans: List<TafsirText.Span>, green: Color, gold: Color): AnnotatedString = buildAnnotatedString {
    for (s in spans) when (s.kind) {
        TafsirText.Kind.Plain -> append(s.text)
        TafsirText.Kind.Quran -> withStyle(SpanStyle(color = green, fontWeight = FontWeight.Medium)) { append("﴿" + s.text + "﴾") }
        TafsirText.Kind.AyahNumber -> withStyle(SpanStyle(color = gold, fontWeight = FontWeight.Bold)) {
            append("(" + localDigits(s.text, true) + ")")
        }
        TafsirText.Kind.Emphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.text) }
        TafsirText.Kind.Note -> withStyle(SpanStyle(color = gold, fontSize = 11.sp, baselineShift = BaselineShift.Superscript)) {
            append(localDigits(s.text, true))
        }
    }
}

/** The editors' footnotes under an entry, small and muted. */
@Composable
private fun TafsirNotes(notes: List<String>) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(Palette.Line))
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.tafsir_notes), style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Rtl), color = Palette.Muted, modifier = Modifier.fillMaxWidth())
        notes.forEachIndexed { i, n ->
            Text(
                localDigits((i + 1).toString(), true) + ". " + TafsirText.plain(n),
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Rtl, lineHeight = 22.sp),
                color = Palette.Muted,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            )
        }
    }
}

/** An entry's paragraphs and its footnotes, as items of a list, so a long entry scrolls without laying it all out. */
private fun LazyListScope.entryItems(key: String, shown: ShownEntry) {
    itemsIndexed(shown.paragraphs, key = { i, _ -> "$key-p$i" }) { _, p -> TafsirParagraph(p) }
    if (shown.entry.notes.isNotEmpty()) item(key = "$key-notes") { TafsirNotes(shown.entry.notes) }
}

@Composable
private fun ayahLabel(quran: Quran, e: TafsirEntry): String {
    val surah = surahLabel(quran.surah(e.surah))
    return if (e.first == e.last) stringResource(R.string.tafsir_ayah, surah, num(e.first))
    else stringResource(R.string.tafsir_ayahs, surah, num(e.first), num(e.last))
}

/** The ayahs an entry explains, in the Mushaf's script, above the entry. */
@Composable
private fun EntryHeader(quran: Quran, e: TafsirEntry, marks: Map<Long, Map<Int, String>>) {
    val text = (e.first..e.last).joinToString(" ") { n ->
        AyahText.text(quran.ayah(e.surah, n), marks) + " " + AyahText.number(n)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(Palette.Card, RoundedCornerShape(16.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(ayahLabel(quran, e), style = MaterialTheme.typography.labelLarge, color = Palette.GoldText)
        Text(
            text,
            style = QuranStyle.copy(fontSize = 21.sp, lineHeight = 44.sp, textDirection = TextDirection.Rtl),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * One Mushaf page's tafsir in the chosen book: each ayah (or group of ayahs the book explains together) with what the
 * book says on it, scrolling down when it's long. Swiping between these turns the Mushaf pages with them.
 */
@Composable
internal fun TafsirPage(quran: Quran, page: Int, bookId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val states by TafsirData.states.collectAsState()
    val state = states[bookId]
    val ready = state == TafsirData.State.Ready
    val book = TafsirData.book(bookId)
    val marks by produceState<Map<Long, Map<Int, String>>>(emptyMap()) { value = AyahText.load(context) }
    val shown by produceState<List<ShownEntry>?>(null, page, bookId, ready) {
        value = null
        if (ready) value = withContext(Dispatchers.IO) {
            val ayahs = Mushaf.ayahsOn(quran, page).map { it.surah to it.number }
            TafsirData.entries(context, bookId, ayahs)?.map(::prepare)
        }
    }
    val list = rememberLazyListState()
    LazyColumn(
        modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!ready) {
            item(key = "download") { TafsirDownloadCard(book, state, Modifier.widthIn(max = 640.dp)) }
            return@LazyColumn
        }
        val entries = shown
        if (entries == null) {
            item(key = "loading") { TafsirLoading() }
            return@LazyColumn
        }
        entries.forEach { s ->
            val key = "${s.entry.surah}:${s.entry.first}"
            item(key = "$key-h") { Box(Modifier.widthIn(max = 720.dp)) { EntryHeader(quran, s.entry, marks) } }
            entryItems(key, s)
        }
        item(key = "source") {
            Text(
                stringResource(R.string.tafsir_source),
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun TafsirLoading() {
    Text(stringResource(R.string.tafsir_loading), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, modifier = Modifier.padding(24.dp))
}

private fun previous(quran: Quran, r: AyahRef): AyahRef? = when {
    r.ayah > 1 -> AyahRef(r.surah, r.ayah - 1)
    r.surah > 1 -> AyahRef(r.surah - 1, quran.surah(r.surah - 1).ayahCount)
    else -> null
}

private fun following(quran: Quran, r: AyahRef): AyahRef? = when {
    r.ayah < quran.surah(r.surah).ayahCount -> AyahRef(r.surah, r.ayah + 1)
    r.surah < 114 -> AyahRef(r.surah + 1, 1)
    else -> null
}

/**
 * Held down on an ayah: the ayah, buttons to copy or share it, and what the chosen book of tafsir or i'rab says on it.
 * The arrows move to the ayah before or after.
 */
@Composable
internal fun AyahTafsirScreen(quran: Quran, store: Store, ref: AyahRef, onRef: (AyahRef) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val bookId = TafsirData.book(data.settings.tafsirBook).id
    val book = TafsirData.book(bookId)
    val states by TafsirData.states.collectAsState()
    val state = states[bookId]
    val ready = state == TafsirData.State.Ready
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { TafsirData.refresh(context) } }
    val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
    val shown by produceState<ShownEntry?>(null, ref, bookId, ready) {
        value = null
        if (ready) value = withContext(Dispatchers.IO) { TafsirData.entry(context, bookId, ref.surah, ref.ayah)?.let(::prepare) }
    }
    val surah = surahLabel(quran.surah(ref.surah))
    val body = AyahText.text(quran.ayah(ref.surah, ref.ayah), marks ?: emptyMap()) + " " + AyahText.number(ref.ayah)
    val source = stringResource(R.string.ayah_share_ref, surah, num(ref.ayah))
    val full = "$body\n[$source]"
    val copied = stringResource(R.string.ayah_copied)
    val shareTitle = stringResource(R.string.ayah_share)
    val tafsirCopied = stringResource(R.string.tafsir_copied)
    val arabic = isArabic()
    val list = rememberLazyListState()
    LaunchedEffect(ref, bookId) { list.scrollToItem(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Cream)
            // Taps on empty space stay here rather than reaching the Mushaf page underneath.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(ItqanIcons.Close, contentDescription = stringResource(R.string.close), tint = Palette.Ink) }
            Text(
                stringResource(R.string.mushaf_ayah_title, surah, num(ref.ayah)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            // In reading order: the next ayah is to the left in Arabic, so the arrows follow the layout direction.
            val prev = previous(quran, ref)
            val next = following(quran, ref)
            IconButton(onClick = { prev?.let(onRef) }, enabled = prev != null) {
                Icon(ItqanIcons.ChevronStart, contentDescription = stringResource(R.string.tafsir_prev), tint = if (prev != null) Palette.GreenText else Palette.Line)
            }
            IconButton(onClick = { next?.let(onRef) }, enabled = next != null) {
                Icon(ItqanIcons.ChevronEnd, contentDescription = stringResource(R.string.tafsir_next), tint = if (next != null) Palette.GreenText else Palette.Line)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "ayah") {
                ItqanCard(Modifier.widthIn(max = 720.dp), padding = 14.dp) {
                    Text(
                        body,
                        style = QuranStyle.copy(fontSize = 22.sp, lineHeight = 46.sp, textDirection = TextDirection.Rtl),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { copyAyah(context, full, copied) }) {
                            Icon(ItqanIcons.Copy, contentDescription = null, tint = Palette.GreenText)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ayah_copy), color = Palette.GreenText)
                        }
                        TextButton(onClick = { shareAyah(context, full, shareTitle) }) {
                            Icon(ItqanIcons.Share, contentDescription = null, tint = Palette.GreenText)
                            Spacer(Modifier.width(6.dp))
                            Text(shareTitle, color = Palette.GreenText)
                        }
                    }
                }
            }
            item(key = "books") {
                TafsirBookChips(bookId, Modifier.fillMaxWidth().padding(vertical = 4.dp)) { id ->
                    store.updateSettings { it.copy(tafsirBook = id) }
                }
            }
            val s = shown
            when {
                !ready -> item(key = "download") { TafsirDownloadCard(book, state, Modifier.widthIn(max = 640.dp)) }
                s == null -> item(key = "loading") { TafsirLoading() }
                else -> {
                    item(key = "title") {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                if (arabic) book.titleAr else book.titleEn,
                                style = MaterialTheme.typography.titleSmall, color = Palette.GoldText,
                            )
                            if (s.entry.first != s.entry.last) Text(
                                stringResource(R.string.tafsir_together, num(s.entry.first), num(s.entry.last)),
                                style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                            )
                        }
                    }
                    entryItems("${ref.surah}:${s.entry.first}", s)
                    item(key = "copy") {
                        val bookTitle = book.titleAr
                        val label = if (s.entry.first == s.entry.last) "${quran.surah(ref.surah).nameAr}: ${s.entry.first}"
                        else "${quran.surah(ref.surah).nameAr}: ${s.entry.first}–${s.entry.last}"
                        TextButton(onClick = {
                            copyAyah(context, "$bookTitle ($label)\n\n" + TafsirText.plain(s.entry.text), tafsirCopied)
                        }) {
                            Icon(ItqanIcons.Copy, contentDescription = null, tint = Palette.GreenText)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.tafsir_copy), color = Palette.GreenText)
                        }
                    }
                    item(key = "source") {
                        Text(stringResource(R.string.tafsir_source), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Settings: the books on the phone, each with its size and a button to delete it. */
@Composable
internal fun TafsirSettingsCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { TafsirData.refresh(context) } }
    val states by TafsirData.states.collectAsState()
    val arabic = isArabic()
    var asking by remember { mutableStateOf<TafsirBook?>(null) }
    val here = TafsirData.BOOKS.filter { states[it.id] == TafsirData.State.Ready }
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.tafsir_settings_title), style = MaterialTheme.typography.titleSmall)
        if (here.isEmpty()) {
            Text(stringResource(R.string.tafsir_settings_none), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        here.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (arabic) b.titleAr else b.titleEn, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    Text(stringResource(R.string.tafsir_settings_ready, num(b.diskMb)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                TextButton(onClick = { asking = b }) { Text(stringResource(R.string.tafsir_delete), color = Palette.Muted) }
            }
        }
    }
    asking?.let { b ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.tafsir_delete)) },
            text = { Text(stringResource(R.string.tafsir_delete_confirm, if (arabic) b.titleAr else b.titleEn), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { TafsirData.delete(context, b.id); asking = null }) { Text(stringResource(R.string.tafsir_delete), color = Palette.Red) }
            },
            dismissButton = {
                TextButton(onClick = { asking = null }) { Text(stringResource(R.string.tafsir_delete_no), color = Palette.GreenText) }
            },
        )
    }
}
