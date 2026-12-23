package com.hazem.itqan.ui

import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithBook
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.HadithGrades
import com.hazem.itqan.hadith.HadithPrefs
import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.ChainName
import com.hazem.itqan.hadith.IsnadData
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.hadith.SharhBook
import com.hazem.itqan.hadith.SharhData
import com.hazem.itqan.hadith.SharhFound
import com.hazem.itqan.hadith.SharhIndex
import com.hazem.itqan.hadith.SharhKind
import com.hazem.itqan.hadith.SharhLink
import com.hazem.itqan.hadith.SimilarHadith
import com.hazem.itqan.hadith.Takhrij
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * One hadith on its own page ("hadith:<id>" in the hadith tab): the text with the narrators' names coloured, then tabs
 * for the sharh, the takhrij (texts in other books with the same wording, split by companion), the ruling, the
 * narrators of the chain and the reader's own notes.
 */

/**
 * The hadith's text with the names of its chain coloured (two colours, one after the other) and tappable. Only names
 * whose narrator al-Mizzi's Tahdhib al-Kamal settles are coloured ([IsnadData]); a tap opens his entry. Every other name
 * stays plain. The highlighted search words stay highlighted.
 */
@Composable
internal fun rememberHadithText(h: Hadith, @Suppress("UNUSED_PARAMETER") bookKey: String, highlight: String?, nav: HadithNav?): AnnotatedString {
    val context = LocalContext.current
    val isnad by IsnadData.PACK.state.collectAsState()
    val rijal by RijalData.PACK.state.collectAsState()
    val ready = isnad == SinglePack.State.Ready
    val rijalReady = rijal == SinglePack.State.Ready
    val links by produceState<List<Pair<IntRange, ChainName>>>(emptyList(), h.id, ready, nav != null) {
        if (nav == null || !ready) { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.IO) { IsnadData.spans(h.text, IsnadData.chain(context, h.id)) }
    }
    val first = Palette.GreenText
    val second = Palette.GoldText
    val mark = Palette.Gold.copy(alpha = 0.38f)
    return remember(h.id, highlight, links, first, second, rijalReady) {
        val ranges = highlight?.takeIf { it.isNotBlank() }?.let { HadithText.highlights(h.text, it) }.orEmpty()
        buildAnnotatedString {
            append(h.text)
            ranges.forEach { addStyle(SpanStyle(background = mark), it.first, it.last + 1) }
            if (nav != null) links.forEachIndexed { i, (r, link) ->
                val style = TextLinkStyles(SpanStyle(color = if (i % 2 == 0) first else second, fontWeight = FontWeight.Bold))
                addLink(
                    LinkAnnotation.Clickable("narrator$i", style) { nav.open(link, rijalReady) },
                    r.first, r.last + 1,
                )
            }
        }
    }
}

/** Opens a settled name: his Taqrib entry (with al-Mizzi's beside it) when the two books are matched, else al-Mizzi's. */
internal fun HadithNav.open(link: ChainName, rijalReady: Boolean) {
    val n = link.narrator
    if (n != null && rijalReady) narrator(n) else kamal(link.kamal)
}

private enum class DetailTab(val label: Int) {
    SHARH(R.string.tab_sharh), TAKHRIJ(R.string.tab_takhrij), RULING(R.string.tab_ruling), NARRATORS(R.string.tab_narrators), NOTES(R.string.tab_notes)
}

/** Pill tabs in one scrolling row. */
@Composable
internal fun PillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label -> FilterChip(label, i == selected) { onSelect(i) } }
    }
}

private class DetailData(val h: Hadith, val book: HadithBook, val info: CardInfo)

@Composable
internal fun HadithDetailPage(id: Int, onBack: () -> Unit, onOpenInBook: (Hadith) -> Unit, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val nav = LocalHadithNav.current
    val data by produceState<DetailData?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val h = HadithData.hadith(context, id) ?: return@withContext null
            val book = HadithData.book(context, h.book) ?: return@withContext null
            DetailData(h, book, cardInfo(context, listOf(h)))
        }
    }
    var tab by rememberSaveable(id) { mutableStateOf(0) }
    val d = data
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Box(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
            HadithTitle(
                d?.let { (if (arabic) it.book.nameAr else it.book.nameEn) + " · " + localDigits(HadithText.citedNumber(it.h, it.book.key), arabic) } ?: "",
                d?.info?.sections?.get(d.h.book to d.h.section)?.let { if (arabic) it.nameAr else it.nameEn },
                onBack,
            )
        }
        if (d == null) {
            Loading()
            return@Column
        }
        SelectionContainer { LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "card") {
                DisableSelection { HadithCard(d.h, d.info, showBook = false, highlight = null, onSimilar = null, onOpen = onOpenInBook, onIsnad = nav?.isnad, inDetails = true) }
            }
            item(key = "tabs") {
                DisableSelection { PillTabs(DetailTab.entries.map { stringResource(it.label) }, tab) { tab = it } }
            }
            when (DetailTab.entries[tab]) {
                DetailTab.SHARH -> sharhItems(d.h, d.book)
                DetailTab.TAKHRIJ -> takhrijItems(d.h)
                DetailTab.RULING -> item(key = "ruling") { RulingTab(d.h, d.book) }
                DetailTab.NARRATORS -> item(key = "narrators") { NarratorsTab(d.h) }
                DetailTab.NOTES -> item(key = "notes") { DisableSelection { NoteEditor("h${d.h.id}", R.string.notes_hadith_hint) } }
            }
        } }
    }
}

/** A note with an icon, on a gold background: what the tab shows and how it was made. */
@Composable
internal fun InfoNote(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector = ItqanIcons.Bulb) {
    Row(Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Ink)
    }
}

/**
 * The sharh: the commentator's own words on this hadith, paragraph by paragraph. Where the commentary on the hadith's book
 * has no entry of its own on it, the commentaries that [SharhIndex] names, each saying how it goes with this hadith.
 */
private fun LazyListScope.sharhItems(h: Hadith, book: HadithBook) {
    item(key = "sharh") { SharhTab(h, book) }
}

/** What the tab shows: a commentary and, from the index, which entry of it and why. */
private class SharhSource(val sharh: SharhBook, val link: SharhLink?, val note: String?, val tab: String)

@Composable
private fun SharhTab(h: Hadith, book: HadithBook) {
    val context = LocalContext.current
    val arabic = isArabic()
    val sources by produceState<List<SharhSource>?>(null, h.id, arabic) {
        value = withContext(Dispatchers.IO) { sharhSources(context, h, book, arabic) }
    }
    var at by rememberSaveable(h.id) { mutableStateOf(0) }
    val list = sources
    if (list == null) {
        Loading()
        return
    }
    if (list.isEmpty()) {
        Note(stringResource(R.string.sharh_none_for_hadith))
        return
    }
    val source = list[at.coerceIn(list.indices)]
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.size > 1) DisableSelection {
            PillTabs(list.map { it.tab }, list.indexOf(source)) { at = it }
        }
        SharhEntryView(h, source)
    }
}

private fun sharhSources(context: android.content.Context, h: Hadith, book: HadithBook, arabic: Boolean): List<SharhSource> {
    val links = SharhIndex.get(context).links(h.id)
        ?: return listOfNotNull(SharhData.forBook(book.key)?.let { SharhSource(it, null, null, if (arabic) it.nameAr else it.nameEn) })
    return links.mapIndexed { i, l ->
        // Muslim repeats some hadiths in a second chapter, and al-Nawawi explains them in both.
        val again = l.kind == SharhKind.CHAPTER && links.take(i).any { it.kind == SharhKind.CHAPTER }
        // The hadith of ours that the commentary was written on: its book and number, when its book is on the phone.
        val via = l.via.takeIf { it != 0 && it != h.id }?.let { HadithData.hadith(context, it) }
        val viaBook = via?.let { HadithData.book(context, it.book) }
        val place = if (via != null && viaBook != null) context.getString(
            R.string.sharh_place, if (arabic) viaBook.nameAr else viaBook.nameEn,
            localDigits(HadithText.citedNumber(via, viaBook.key), arabic),
        ) else null
        val how = when (l.kind) {
            SharhKind.NONE, SharhKind.OWN -> null
            SharhKind.PART -> context.getString(R.string.sharh_kind_part)
            SharhKind.CHAPTER -> context.getString(if (again) R.string.sharh_kind_chapter_other else R.string.sharh_kind_chapter)
            SharhKind.SAME -> if (place != null) context.getString(R.string.sharh_kind_same, place) else context.getString(R.string.sharh_kind_same_book)
            SharhKind.REFERENCE -> if (place != null) context.getString(R.string.sharh_kind_reference, place) else context.getString(R.string.sharh_kind_reference_plain)
            SharhKind.TEXT -> if (place != null) context.getString(R.string.sharh_kind_text, place) else context.getString(R.string.sharh_kind_text_book)
        }
        // Al-Nawawi's chapters and al-Shawkani's groups: the comment covers the hadiths beside it too.
        val wide = (l.book.key == "nawawi6" && l.kind != SharhKind.CHAPTER) || l.book.key == "nayl"
        val name = if (arabic) l.book.nameAr else l.book.nameEn
        SharhSource(
            l.book, l,
            listOfNotNull(how, if (wide) context.getString(R.string.sharh_kind_together) else null).joinToString(" ").ifEmpty { null },
            if (again) context.getString(R.string.sharh_tab_other, name) else name,
        )
    }
}

@Composable
private fun SharhEntryView(h: Hadith, source: SharhSource) {
    val sharh = source.sharh
    val link = source.link
    val context = LocalContext.current
    val arabic = isArabic()
    LaunchedEffect(sharh.key) { withContext(Dispatchers.IO) { sharh.pack.refresh(context) } }
    val state by sharh.pack.state.collectAsState()
    val ready = state == SinglePack.State.Ready
    val title = if (arabic) "${sharh.nameAr} (${sharh.authorAr})" else "${sharh.nameEn} (${sharh.authorEn})"
    if (!ready) {
        val name = if (arabic) sharh.nameAr else sharh.nameEn
        PackCard(
            sharh.pack, title,
            if (link == null) stringResource(R.string.sharh_intro, name)
            else listOfNotNull(source.note, stringResource(R.string.sharh_intro_more)).joinToString("\n"),
            stringResource(R.string.sharh_download),
        )
        return
    }
    val found by produceState<Pair<Boolean, SharhFound?>>(false to null, h.id, sharh.key, link) {
        value = true to withContext(Dispatchers.IO) {
            if (link == null) SharhData.find(context, sharh, h.id)
            else SharhData.entry(context, sharh, link.entry)?.let { SharhFound(sharh, it) }
        }
    }
    val (loaded, f) = found
    if (!loaded) {
        Loading()
        return
    }
    if (f == null) {
        Note(stringResource(R.string.sharh_not_found))
        return
    }
    val e = f.entry
    val paragraphs = remember(sharh.key, e.hadith) { e.body.split('\n').filter { it.isNotBlank() } }
    val lead = remember(sharh.key, e.hadith) { e.lead.split('\n').filter { it.isNotBlank() } }
    val citation = SharhData.citation(sharh, e, arabic)
    val share = remember(sharh.key, e.hadith, arabic) { e.body.replace("## ", "") + "\n[" + SharhData.citation(sharh, e, true) + "]" }
    var showLead by rememberSaveable(sharh.key, e.hadith) { mutableStateOf(false) }
    var all by rememberSaveable(sharh.key, e.hadith) { mutableStateOf(false) }
    var showKey by rememberSaveable(sharh.key) { mutableStateOf(false) }
    // Al-Sa'ati often gives a plain hadith only its takhrij: that is said, so that nobody looks for more.
    val takhrijOnly = sharh.key == "rabbani" && e.body.startsWith("## تخريجه")
    val note = listOfNotNull(
        source.note ?: if (f.variant) stringResource(R.string.sharh_variant) else null,
        if (takhrijOnly) stringResource(R.string.sharh_takhrij_only) else null,
    ).joinToString(" ").ifEmpty { null }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ItqanCard(padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ItqanIcons.Tafsir, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (arabic) sharh.nameAr else sharh.nameEn, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                    Text(citation, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                IconButton(onClick = { copyText(context, share, R.string.sharh_copied) }) { Icon(ItqanIcons.Copy, contentDescription = stringResource(R.string.ayah_copy), tint = Palette.GreenText) }
                IconButton(onClick = { shareText(context, share) }) { Icon(ItqanIcons.Share, contentDescription = stringResource(R.string.ayah_share), tint = Palette.GreenText) }
            }
            if (note != null) {
                Spacer(Modifier.height(6.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.GoldText)
            }
            if (lead.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { showLead = !showLead }) {
                    Text(stringResource(if (showLead) R.string.sharh_lead_hide else R.string.sharh_lead_show), color = Palette.GoldText, style = MaterialTheme.typography.labelLarge)
                }
                if (showLead) Paragraphs(lead, Palette.Muted)
            }
            Spacer(Modifier.height(6.dp))
            // A long commentary (Fath al-Bari can run to many pages on one hadith) opens on its first part.
            val shown = if (all || paragraphs.sumOf { it.length } <= 6000) paragraphs else cut(paragraphs, 6000)
            Paragraphs(shown, Palette.Ink)
            if (sharh.key == "rabbani") {
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { showKey = !showKey }) {
                    Text(stringResource(R.string.sharh_symbols), color = Palette.GoldText, style = MaterialTheme.typography.labelLarge)
                }
                if (showKey) Text(stringResource(R.string.sharh_symbols_rabbani), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            if (shown.size < paragraphs.size || shown.lastOrNull() != paragraphs.lastOrNull()) {
                TextButton(onClick = { all = true }) {
                    Text(stringResource(R.string.sharh_more), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** The first paragraphs up to about [chars] characters (at least one). */
private fun cut(paragraphs: List<String>, chars: Int): List<String> {
    var n = 0
    val out = ArrayList<String>()
    for (p in paragraphs) {
        if (out.isNotEmpty() && n + p.length > chars) break
        out.add(p)
        n += p.length
    }
    return out
}

/** Paragraphs one under another; a line starting "## " is a heading. */
@Composable
private fun Paragraphs(lines: List<String>, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { p ->
            if (p.startsWith("## ")) Text(
                p.removePrefix("## "), style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 34.sp, color = Palette.GreenText, fontWeight = FontWeight.Bold),
            ) else Text(p, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = color))
        }
    }
}

/** The takhrij: texts in other books with the same wording, those of the same companion first. */
private fun LazyListScope.takhrijItems(h: Hadith) {
    item(key = "takhrij") { TakhrijTab(h) }
}

@Composable
private fun TakhrijTab(h: Hadith) {
    val context = LocalContext.current
    val isnad by IsnadData.PACK.state.collectAsState()
    val data by produceState<Pair<Takhrij.Split, Map<Int, HadithBook>>?>(null, h.id, isnad) {
        value = withContext(Dispatchers.IO) {
            Takhrij.split(context, h, HadithData.similar(context, h.id)) to HadithData.books(context).associateBy { it.id }
        }
    }
    val d = data
    if (d == null) {
        Loading()
        return
    }
    val (split, books) = d
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoNote(stringResource(R.string.takhrij_note), ItqanIcons.Link)
        if (isnad != SinglePack.State.Ready) IsnadPackCard()
        if (split.same.isEmpty() && split.other.isEmpty() && split.unknown.isEmpty()) {
            Note(stringResource(R.string.takhrij_none))
            return@Column
        }
        TakhrijGroup(stringResource(R.string.takhrij_same), stringResource(R.string.takhrij_same_sub), split.same, books, h)
        TakhrijGroup(stringResource(R.string.takhrij_other), stringResource(R.string.takhrij_other_sub), split.other, books, h)
        TakhrijGroup(stringResource(R.string.takhrij_unknown), null, split.unknown, books, h)
    }
}

@Composable
private fun TakhrijGroup(title: String, sub: String?, list: List<Takhrij.Related>, books: Map<Int, HadithBook>, h: Hadith) {
    if (list.isEmpty()) return
    val arabic = isArabic()
    val nav = LocalHadithNav.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Ink)
            Spacer(Modifier.width(8.dp))
            Chip(num(list.size), Palette.GreenText, Palette.GreenTint)
        }
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        list.forEach { r ->
            val s = r.similar
            val b = books[s.hadith.book] ?: return@forEach
            val meet = r.meet?.let { m ->
                IsnadData.spans(h.text, listOf(m)).firstOrNull()?.let { (range, _) -> h.text.substring(range.first, range.last + 1) }
            }
            Column(
                Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(16.dp))
                    .clickable(enabled = nav != null) { nav?.details(s.hadith.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (if (arabic) b.nameAr else b.nameEn) + " · " + localDigits(HadithText.citedNumber(s.hadith, b.key), arabic),
                        style = MaterialTheme.typography.labelLarge, color = Palette.GreenText, modifier = Modifier.weight(1f),
                    )
                    Text(stringResource(R.string.takhrij_score, num(s.score)), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                }
                if (meet != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.takhrij_meet, meet), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Spacer(Modifier.height(4.dp))
                Text(s.hadith.text, style = TextStyle(fontFamily = Mushaf, fontSize = 18.sp, lineHeight = 34.sp, color = Palette.Ink), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RulingTab(h: Hadith, book: HadithBook) {
    val arabic = isArabic()
    val grades = remember(h.id) { HadithGrades.of(h.grades) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (grades.isNotEmpty()) HadithGradeRows(grades, arabic)
        else Note(stringResource(if (book.key == "bukhari" || book.key == "muslim") R.string.ruling_sahih_book else R.string.ruling_none))
    }
}

@Composable
private fun NarratorsTab(h: Hadith) {
    val context = LocalContext.current
    val nav = LocalHadithNav.current
    val state by IsnadData.PACK.state.collectAsState()
    val rijal by RijalData.PACK.state.collectAsState()
    if (state != SinglePack.State.Ready) {
        IsnadPackCard()
        return
    }
    val rijalReady = rijal == SinglePack.State.Ready
    val chain by produceState<Pair<List<ChainName>, Int>?>(null, h.id) {
        value = withContext(Dispatchers.IO) { IsnadData.chain(context, h.id) to IsnadData.names(context, h.id) }
    }
    val c = chain
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            c == null -> Loading()
            c.first.isEmpty() -> Note(stringResource(R.string.isnad_none))
            else -> {
                c.first.forEachIndexed { i, link -> ChainNameRow(i, link) { nav?.open(link, rijalReady) } }
                if (c.first.size < c.second) Note(stringResource(R.string.isnad_some))
            }
        }
    }
}

/** The reader's own note on a hadith or a narrator, saved as they type. */
@Composable
internal fun NoteEditor(key: String, hint: Int) {
    val context = LocalContext.current
    var text by rememberSaveable(key) { mutableStateOf(HadithPrefs.note(context, key)) }
    LaunchedEffect(text) {
        delay(400)
        HadithPrefs.setNote(context, key, text)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
            textStyle = TextStyle(fontSize = 17.sp, lineHeight = 28.sp, color = Palette.Ink),
            placeholder = { Text(stringResource(hint)) },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Palette.Green, unfocusedBorderColor = Palette.Line,
                focusedContainerColor = Palette.Card, unfocusedContainerColor = Palette.Card,
            ),
        )
        Text(stringResource(R.string.notes_saved_here), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
