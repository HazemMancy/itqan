package com.hazem.itqan.ui

import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.ChainName
import com.hazem.itqan.hadith.IsnadData
import com.hazem.itqan.hadith.KamalEntry
import com.hazem.itqan.hadith.Narrator
import com.hazem.itqan.hadith.NarratorProfile
import com.hazem.itqan.hadith.HijriYears
import com.hazem.itqan.hadith.RijalSymbols
import com.hazem.itqan.hadith.TaqribYears
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.hadith.RijalEntry
import com.hazem.itqan.hadith.RijalMore
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Narrator biographies (Ibn Hajar's Taqrib al-Tahdhib) and the second hadith pack, shown inside the hadith tab:
 * the search page "narrators", one entry "narrator:<id>", and a hadith's chain "isnad:<hadith id>".
 */

private val ORDINALS = listOf(
    "الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة",
    "السابعة", "الثامنة", "التاسعة", "العاشرة", "الحادية عشرة", "الثانية عشرة",
)

/** The colour of a verdict, by the build's coarse grouping (for the eye only; Ibn Hajar's words are what count). */
private fun levelColors(level: Int): Pair<Color, Color> = when (level) {
    1 -> Palette.GoldText to Palette.NextBg
    2 -> Color.White to Palette.Green
    3 -> Palette.GreenText to Palette.GreenTint
    4 -> Palette.Muted to Palette.Cream
    5, 6 -> Palette.Red to Palette.Red.copy(alpha = 0.12f)
    else -> Palette.Muted to Palette.Cream
}

@Composable
private fun tabaqaLabel(t: Int, arabic: Boolean): String? =
    if (t !in 1..12) null else if (arabic) stringResource(R.string.rijal_tabaqa, ORDINALS[t - 1]) else stringResource(R.string.rijal_tabaqa, t.toString())

/** A download card for one optional pack: what it holds, its size, and the button or the progress. */
@Composable
internal fun PackCard(pack: SinglePack, title: String, intro: String, button: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { pack.refresh(context) } }
    val state by pack.state.collectAsState()
    ItqanCard(padding = 16.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
        Spacer(Modifier.height(6.dp))
        Text(intro, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.hadith_size, num(pack.downloadMb), num(pack.diskMb)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Spacer(Modifier.height(12.dp))
        when (val s = state) {
            is SinglePack.State.Downloading -> {
                Text(
                    if (s.unpacking) stringResource(R.string.hadith_unpacking) else stringResource(R.string.hadith_downloading, num((s.fraction * 100).toInt())),
                    style = MaterialTheme.typography.labelLarge, color = Palette.GreenText,
                )
                Spacer(Modifier.height(8.dp))
                if (s.unpacking) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
                else LinearProgressIndicator({ s.fraction }, Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
            }
            is SinglePack.State.Failed -> {
                Text(stringResource(R.string.hadith_failed), style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                Spacer(Modifier.height(10.dp))
                PillButton(stringResource(R.string.hadith_retry), ItqanIcons.Download) { pack.ensure(context) }
            }
            else -> PillButton(button, ItqanIcons.Download) { pack.ensure(context) }
        }
    }
}

@Composable
internal fun MorePackCard() {
    PackCard(
        HadithData.MORE, stringResource(R.string.hadith_more_title), stringResource(R.string.hadith_more_intro),
        stringResource(R.string.hadith_more_download),
    )
}

@Composable
internal fun RijalPackCard() {
    PackCard(
        RijalData.PACK, stringResource(R.string.rijal_title), stringResource(R.string.rijal_intro),
        stringResource(R.string.rijal_download),
    )
}

/** A narrator in a list: name, Ibn Hajar's verdict, generation and books. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NarratorRow(n: Narrator, onOpen: (Int) -> Unit, background: Color = Palette.Card) {
    val arabic = isArabic()
    Column(
        Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(16.dp))
            .clickable { onOpen(n.id) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(n.name.ifBlank { n.text }, style = MaterialTheme.typography.titleSmall, color = Palette.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (n.xref) Chip(stringResource(R.string.rijal_xref), Palette.Muted, Palette.Cream)
            if (n.rank.isNotBlank()) {
                val (fg, bg) = levelColors(n.level)
                Chip(shortRank(n.rank), fg, bg)
            }
            tabaqaLabel(n.tabaqa, arabic)?.let { Chip(it, Palette.Muted, Palette.Cream) }
            if (n.books.isNotEmpty()) Chip(n.books.joinToString(" "), Palette.GoldText, Palette.NextBg)
        }
    }
}

@Composable
internal fun NarratorSearchPage(query: String, onQuery: (String) -> Unit, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val context = LocalContext.current
    val state by RijalData.PACK.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RijalData.PACK.refresh(context) } }
    val ready = state == SinglePack.State.Ready
    val focus = remember { FocusRequester() }
    val result by produceState<Pair<List<Narrator>, Int>?>(null, query, ready) {
        value = null
        if (query.isBlank() || !ready) return@produceState
        delay(200)
        value = withContext(Dispatchers.IO) { RijalData.search(context, query) }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rijal_title), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink)
                Text(stringResource(R.string.rijal_subtitle), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!ready) {
                item { RijalPackCard() }
                return@LazyColumn
            }
            item { SearchField(query, onQuery, onSubmit = null, focus = focus, hint = R.string.rijal_search_hint) }
            val r = result
            when {
                query.isBlank() -> {
                    item { Note(stringResource(R.string.rijal_search_help)) }
                    item { Text(stringResource(R.string.rijal_levels_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
                }
                r == null -> item { Loading() }
                r.second == 0 -> item { Note(stringResource(R.string.rijal_no_results)) }
                else -> {
                    item {
                        Text(
                            stringResource(R.string.rijal_results, num(r.second)),
                            style = MaterialTheme.typography.labelLarge, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    items(r.first, key = { it.id }) { n -> NarratorRow(n, onOpen) }
                }
            }
        }
    }
}

private enum class NarratorTab(val label: Int) {
    CARD(R.string.ntab_card), SAYINGS(R.string.ntab_sayings), SOURCES(R.string.ntab_sources), NOTES(R.string.tab_notes)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NarratorPage(id: Int, onBack: () -> Unit, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val n by produceState<Narrator?>(null, id) { value = withContext(Dispatchers.IO) { RijalData.narrator(context, id) } }
    val moreState by RijalMore.PACK.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RijalMore.PACK.refresh(context) } }
    val moreReady = moreState == SinglePack.State.Ready
    val more by produceState<List<RijalEntry>>(emptyList(), id, moreReady) {
        value = if (moreReady) withContext(Dispatchers.IO) { RijalMore.entries(context, id) } else emptyList()
    }
    val isnadState by IsnadData.PACK.state.collectAsState()
    val kamal by produceState<KamalEntry?>(null, id, isnadState) {
        value = if (isnadState == SinglePack.State.Ready) withContext(Dispatchers.IO) { IsnadData.forNarrator(context, id) } else null
    }
    var tab by rememberSaveable(id) { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rijal_title), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink)
                Text(stringResource(R.string.rijal_subtitle), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        }
        val e = n
        if (e == null) {
            Loading()
            return@Column
        }
        val parts = remember(e.id) { NarratorProfile.parts(e.name) }
        val diedYears by produceState(emptyList<HijriYears.Phrase>(), e.id) {
            value = withContext(Dispatchers.IO) { TaqribYears.of(context, e.id, e.died) }
        }
        val yearLabel = yearLabel(arabic)
        val quiet = Palette.Muted
        val tahdhib = more.firstOrNull { it.book == "tahdhib" }
        val kashif = more.firstOrNull { it.book == "kashif" }
        SelectionContainer { LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "head") {
                ItqanCard(padding = 16.dp) {
                    Text(NarratorProfile.words(e.name).joinToString(" ").ifBlank { e.text }, style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (e.rank.isNotBlank()) {
                            val (fg, bg) = levelColors(e.level)
                            Chip(e.rank, fg, bg)
                        }
                        tabaqaLabel(e.tabaqa, arabic)?.let { Chip(it, Palette.Muted, Palette.Cream) }
                        if (e.xref) Chip(stringResource(R.string.rijal_xref), Palette.Muted, Palette.Cream)
                    }
                    if (e.xref) {
                        val target = e.text.substringAfter(" هو ", "").trim().split(' ').take(4).joinToString(" ")
                        if (target.isNotBlank()) {
                            TextButton(onClick = { onSearch(target) }) {
                                Text(stringResource(R.string.rijal_see, target), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            item(key = "tabs") { DisableSelection { PillTabs(NarratorTab.entries.map { stringResource(it.label) }, tab) { tab = it } } }
            when (NarratorTab.entries[tab]) {
                NarratorTab.CARD -> item(key = "card") {
                    ItqanCard(padding = 16.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (parts.nasab.isNotBlank()) Fact(stringResource(R.string.ncard_nasab)) { Value(parts.nasab) }
                            if (parts.kunya.isNotBlank()) Fact(stringResource(R.string.ncard_kunya)) { Value(parts.kunya) }
                            if (parts.nisbas.isNotEmpty()) Fact(stringResource(R.string.ncard_nisba)) { Value(parts.nisbas.joinToString("، ")) }
                            tabaqaLabel(e.tabaqa, arabic)?.let { t -> Fact(stringResource(R.string.ncard_tabaqa)) { Value(t) } }
                            if (e.rank.isNotBlank()) Fact(stringResource(R.string.rijal_verdict)) {
                                val (fg, bg) = levelColors(e.level)
                                Box(Modifier.background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    Text(e.rank, style = MaterialTheme.typography.titleSmall, color = fg)
                                }
                            }
                            if (e.died.isNotBlank()) Fact(stringResource(R.string.rijal_died)) {
                                val shown = remember(e.died, diedYears, yearLabel, quiet) { withYears(e.died, diedYears, yearLabel, quiet).text }
                                Value(shown)
                            }
                            if (e.books.isNotEmpty()) Fact(stringResource(R.string.rijal_books)) { SymbolKey(e.books, RijalSymbols.Book.TAQRIB, arabic) }
                            Text(stringResource(R.string.ncard_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    }
                }
                NarratorTab.SAYINGS -> {
                    if (e.rank.isNotBlank()) item(key = "taqrib") {
                        SourceCard(stringResource(R.string.ns_taqrib), stringResource(R.string.rijal_taqrib_name), null) {
                            val (fg, bg) = levelColors(e.level)
                            Box(Modifier.background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(e.rank, style = MaterialTheme.typography.titleSmall, color = fg)
                            }
                        }
                    }
                    if (!moreReady) item(key = "morepack") { RijalMorePackCard() }
                    else if (tahdhib == null && kashif == null) item(key = "nomore") { Note(stringResource(R.string.ns_none)) }
                    if (kashif != null) item(key = "kashif") {
                        SourceCard(stringResource(R.string.ns_kashif), stringResource(R.string.rijal_kashif_name), kashif.text + "\n[" + "الكاشف للذهبي" + "]") {
                            Emphasised(kashif.text, e.name)
                            SymbolKeyToggle(RijalSymbols.kashifTail(kashif.text), RijalSymbols.Book.KASHIF, arabic)
                        }
                    }
                    if (tahdhib != null) item(key = "tahdhib") {
                        val t = remember(tahdhib.text) { NarratorProfile.tahdhib(tahdhib.text) }
                        SourceCard(stringResource(R.string.ns_tahdhib), stringResource(R.string.rijal_tahdhib_name), tahdhib.text + "\n[" + "تهذيب التهذيب لابن حجر" + "]") {
                            Emphasised(t.sayings.ifBlank { tahdhib.text }, e.name, years = true)
                            if (t.teachers.isNotBlank()) Expandable(stringResource(R.string.ns_teachers), t.teachers)
                            if (t.students.isNotBlank()) Expandable(stringResource(R.string.ns_students), t.students)
                        }
                    }
                }
                NarratorTab.SOURCES -> {
                    item(key = "s-taqrib") {
                        val text = e.text + "\n[" + "تقريب التهذيب" + (if (e.num.isNotBlank()) "، رقم " + localDigits(e.num, true) else "") + "]"
                        SourceCard(
                            stringResource(R.string.rijal_taqrib_name),
                            listOfNotNull(e.num.takeIf { it.isNotBlank() }?.let { stringResource(R.string.rijal_num, localDigits(it, arabic)) }, e.section.takeIf { it.isNotBlank() }).joinToString(" · "),
                            text,
                        ) {
                            val shown = remember(e.text, e.died, diedYears, yearLabel, quiet) {
                                val at = if (e.died.isBlank()) -1 else e.text.indexOf(e.died)
                                val inText = if (at < 0) emptyList() else diedYears.map { it.copy(start = it.start + at, end = it.end + at) }
                                withYears(e.text, inText, yearLabel, quiet).text
                            }
                            Text(shown, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = Palette.Ink))
                            SymbolKeyToggle(e.books, RijalSymbols.Book.TAQRIB, arabic)
                        }
                    }
                    if (!moreReady) item(key = "morepack2") { RijalMorePackCard() }
                    if (tahdhib != null) item(key = "s-tahdhib") {
                        val where = listOfNotNull(
                            tahdhib.num.takeIf { it.isNotBlank() }?.let { stringResource(R.string.ns_num, localDigits(it, arabic)) },
                            com.hazem.itqan.hadith.SharhData.pages(tahdhib.firstPage, tahdhib.lastPage, arabic).takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        val cite = "تهذيب التهذيب لابن حجر" + (if (tahdhib.num.isNotBlank()) "، رقم " + localDigits(tahdhib.num, true) else "") +
                            com.hazem.itqan.hadith.SharhData.pages(tahdhib.firstPage, tahdhib.lastPage, true).let { if (it.isBlank()) "" else "، $it" }
                        SourceCard(stringResource(R.string.rijal_tahdhib_name), where, tahdhib.text + "\n[" + cite + "]") { Expandable(null, tahdhib.text, 400, years = true) }
                    }
                    kamal?.let { k -> item(key = "s-kamal") { KamalCard(k, arabic) } }
                    if (kashif != null) item(key = "s-kashif") {
                        SourceCard(
                            stringResource(R.string.rijal_kashif_name),
                            kashif.num.takeIf { it.isNotBlank() }?.let { stringResource(R.string.ns_num, localDigits(it, arabic)) } ?: "",
                            kashif.text + "\n[" + "الكاشف للذهبي" + (if (kashif.num.isNotBlank()) "، رقم " + localDigits(kashif.num, true) else "") + "]",
                        ) {
                            Text(kashif.text, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = Palette.Ink))
                            SymbolKeyToggle(RijalSymbols.kashifTail(kashif.text), RijalSymbols.Book.KASHIF, arabic)
                        }
                    }
                }
                NarratorTab.NOTES -> item(key = "notes") { DisableSelection { NoteEditor("n${e.id}", R.string.notes_narrator_hint) } }
            }
            item(key = "levels") { Text(stringResource(R.string.rijal_levels_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
        } }
    }
}

@Composable
private fun Value(text: String) = Value(AnnotatedString(text))

@Composable
private fun Value(text: AnnotatedString) {
    Text(text, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 32.sp, color = Palette.Ink))
}

/** "%s هـ" or "%s AH", with the year in the app's digits. */
@Composable
private fun yearLabel(arabic: Boolean): (Int) -> String {
    val format = stringResource(R.string.year_ah)
    return remember(format, arabic) { { y: Int -> format.format(localDigits(y.toString(), arabic)) } }
}

/** [text] as shown, and where a place in [text] lands in it. */
private class WithYears(val text: AnnotatedString, private val ends: IntArray, private val adds: IntArray) {
    fun at(i: Int): Int {
        var shift = 0
        for (k in ends.indices) if (ends[k] <= i) shift += adds[k]
        return i + shift
    }
}

/** [text] with "(١٠١ هـ)" after each of [years], in a quieter colour; the book's words themselves are unchanged. */
private fun withYears(text: String, years: List<HijriYears.Phrase>, label: (Int) -> String, color: Color): WithYears {
    val sorted = years.filter { it.end in 1..text.length }.distinctBy { it.end }.sortedBy { it.end }
    val ends = IntArray(sorted.size)
    val adds = IntArray(sorted.size)
    val shown = buildAnnotatedString {
        var at = 0
        sorted.forEachIndexed { i, y ->
            append(text, at, y.end)
            val add = " (" + label(y.value) + ")"
            withStyle(SpanStyle(color = color)) { append(add) }
            ends[i] = y.end
            adds[i] = add.length
            at = y.end
        }
        append(text, at, text.length)
    }
    return WithYears(shown, ends, adds)
}

/** Each symbol with what it stands for, by the introduction of [book] (or the one named beside it). */
@Composable
private fun SymbolKey(symbols: List<String>, book: RijalSymbols.Book, arabic: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        symbols.forEach { s ->
            val m = RijalSymbols.meaning(book, s)
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip(s, Palette.GoldText, Palette.NextBg)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    if (m != null) {
                        Text(if (arabic) m.ar else m.en, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                        when (m.from) {
                            RijalSymbols.From.OWN -> Unit
                            RijalSymbols.From.TAHDHIB_TAHDHIB -> Text(stringResource(R.string.sym_from_tahdhib), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            RijalSymbols.From.KASHIF_EDITORS -> Text(stringResource(R.string.sym_from_kashif_editors), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    } else {
                        Text(stringResource(R.string.sym_unexplained), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }
        }
        Text(
            stringResource(
                when (book) {
                    RijalSymbols.Book.TAQRIB -> R.string.sym_from_taqrib
                    RijalSymbols.Book.KAMAL -> R.string.sym_from_kamal
                    RijalSymbols.Book.KASHIF -> R.string.sym_from_kashif
                },
            ),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
        )
    }
}

/** A button under a source's text that opens the key to the symbols its entry ends with. */
@Composable
private fun SymbolKeyToggle(symbols: List<String>, book: RijalSymbols.Book, arabic: Boolean) {
    if (symbols.isEmpty()) return
    var open by rememberSaveable(symbols.joinToString(" "), book) { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) {
        Text(stringResource(R.string.sym_key), color = Palette.GoldText, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(4.dp))
        Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
    }
    if (open) SymbolKey(symbols, book, arabic)
}

@Composable
internal fun RijalMorePackCard() {
    PackCard(
        RijalMore.PACK, stringResource(R.string.rijal_more_title), stringResource(R.string.rijal_more_intro),
        stringResource(R.string.rijal_more_download),
    )
}

/** One source on a narrator: its name, where in it, a copy button when there's text to copy, and what it says. */
@Composable
private fun SourceCard(title: String, where: String?, copy: String?, content: @Composable ColumnScope.() -> Unit) {
    val context = LocalContext.current
    ItqanCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                if (!where.isNullOrBlank()) Text(where, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            if (copy != null) {
                IconButton(onClick = { copyText(context, copy, R.string.rijal_copied) }) { Icon(ItqanIcons.Copy, contentDescription = stringResource(R.string.ayah_copy), tint = Palette.GreenText) }
                IconButton(onClick = { shareText(context, copy) }) { Icon(ItqanIcons.Share, contentDescription = stringResource(R.string.ayah_share), tint = Palette.GreenText) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** A text with the critics' names in bold gold, so their sayings are easy to find. */
@Composable
private fun Emphasised(text: String, own: String = "", years: Boolean = false) {
    val gold = Palette.GoldText
    val quiet = Palette.Muted
    val label = yearLabel(isArabic())
    val shown = remember(text, own, gold, years, label, quiet) {
        val w = withYears(text, if (years) HijriYears.explicit(text) else emptyList(), label, quiet)
        buildAnnotatedString {
            append(w.text)
            NarratorProfile.critics(text, own).forEach {
                addStyle(SpanStyle(color = gold, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), w.at(it.first), w.at(it.last) + 1)
            }
        }
    }
    Text(shown, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = Palette.Ink))
}

/** A long text that opens on its first lines ([title] as a button when given). */
@Composable
private fun Expandable(title: String?, text: String, keep: Int = 0, years: Boolean = false) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    val quiet = Palette.Muted
    val label = yearLabel(isArabic())
    val shown = remember(text, years, label, quiet) { withYears(text, if (years) HijriYears.explicit(text) else emptyList(), label, quiet).text }
    if (title != null) {
        TextButton(onClick = { open = !open }) {
            Text(title, color = Palette.GoldText, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(4.dp))
            Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
        }
        if (open) Text(text, style = TextStyle(fontFamily = Mushaf, fontSize = 18.sp, lineHeight = 34.sp, color = Palette.Ink))
        return
    }
    val long = shown.length > keep + 100
    Text(
        if (open || !long) shown else shown.subSequence(0, shown.text.take(keep).lastIndexOf(' ').let { if (it <= 0) keep else it }) + AnnotatedString(" …"),
        style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = Palette.Ink),
    )
    if (long) TextButton(onClick = { open = !open }) {
        Text(stringResource(if (open) R.string.sharh_less else R.string.sharh_more), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Fact(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

/** A hadith's chain: the names whose narrator al-Mizzi's Tahdhib al-Kamal settles, in order. No guesses. */
@Composable
internal fun IsnadPage(hadithId: Int, onBack: () -> Unit, onOpen: (ChainName) -> Unit) {
    val context = LocalContext.current
    val state by IsnadData.PACK.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { IsnadData.PACK.refresh(context) } }
    val ready = state == SinglePack.State.Ready
    val data by produceState<Triple<Hadith?, List<ChainName>, Int>?>(null, hadithId, ready) {
        value = withContext(Dispatchers.IO) {
            val h = HadithData.hadith(context, hadithId)
            if (ready) Triple(h, IsnadData.chain(context, hadithId), IsnadData.names(context, hadithId)) else Triple(h, emptyList(), 0)
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.isnad_title), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink, modifier = Modifier.weight(1f))
        }
        SelectionContainer { LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val d = data
            if (d == null) {
                item { Loading() }
                return@LazyColumn
            }
            d.first?.let { h ->
                item {
                    var open by remember { mutableStateOf(false) }
                    ItqanCard(padding = 14.dp, modifier = Modifier.clickable { open = !open }) {
                        Text(
                            h.text, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 36.sp, color = Palette.Ink),
                            maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (!ready) {
                item { IsnadPackCard() }
                return@LazyColumn
            }
            if (d.second.isEmpty()) item { Note(stringResource(R.string.isnad_none)) }
            d.second.forEachIndexed { i, link ->
                item(key = "link$i") { ChainNameRow(i, link) { onOpen(link) } }
            }
            if (d.second.isNotEmpty() && d.second.size < d.third) item { Note(stringResource(R.string.isnad_some)) }
        } }
    }
}

/** One settled name of a chain: its place and al-Mizzi's heading for him; a tap opens his entry. */
@Composable
internal fun ChainNameRow(i: Int, link: ChainName, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(16.dp)).clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Text(num(i + 1), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            link.name, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, lineHeight = 32.sp, color = Palette.Ink),
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted)
    }
}

@Composable
internal fun IsnadPackCard() {
    PackCard(
        IsnadData.PACK, stringResource(R.string.isnad_pack_title), stringResource(R.string.isnad_pack_intro),
        stringResource(R.string.isnad_pack_download),
    )
}

/** A narrator's entry in al-Mizzi's Tahdhib al-Kamal ("kamal:<id>"), with a way to Ibn Hajar's entries on him. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KamalPage(id: Int, onBack: () -> Unit, onNarrator: (Int) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val rijal by RijalData.PACK.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RijalData.PACK.refresh(context) } }
    val e by produceState<KamalEntry?>(null, id) { value = withContext(Dispatchers.IO) { IsnadData.entry(context, id) } }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.rijal_title), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink, modifier = Modifier.weight(1f))
        }
        val k = e
        if (k == null) {
            Loading()
            return@Column
        }
        SelectionContainer { LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "head") {
                ItqanCard(padding = 16.dp) {
                    Text(k.name, style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                    if (k.syms.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Fact(stringResource(R.string.rijal_books)) { SymbolKey(k.syms, RijalSymbols.Book.KAMAL, arabic) }
                    }
                }
            }
            item(key = "kamal") { KamalCard(k, arabic) }
            val n = k.narrator
            if (n != null) item(key = "taqrib") {
                if (rijal == SinglePack.State.Ready) {
                    PillButton(stringResource(R.string.kamal_open_taqrib), ItqanIcons.People) { onNarrator(n) }
                } else {
                    RijalPackCard()
                }
            }
        } }
    }
}

/** al-Mizzi's entry, with copy and share and its number in the edition. */
@Composable
internal fun KamalCard(k: KamalEntry, arabic: Boolean) {
    val cite = "تهذيب الكمال للمزي" + (if (k.num > 0) "، رقم " + localDigits(k.num.toString(), true) else "")
    SourceCard(
        stringResource(R.string.kamal_name),
        if (k.num > 0) stringResource(R.string.ns_num, localDigits(k.num.toString(), arabic)) else null,
        k.text + "\n[" + cite + "]",
    ) {
        Expandable(null, k.text, 600, years = true)
        SymbolKeyToggle(k.syms, RijalSymbols.Book.KAMAL, arabic)
    }
}

/** In the settings: the second hadith pack and the narrator pack, each on the phone or not, and deleting it. */
@Composable
internal fun ExtraPacksCard() {
    val arabic = isArabic()
    PackSettingsRow(HadithData.MORE, stringResource(R.string.hadith_more_title))
    PackSettingsRow(RijalData.PACK, stringResource(R.string.rijal_title))
    PackSettingsRow(RijalMore.PACK, stringResource(R.string.rijal_more_title))
    PackSettingsRow(IsnadData.PACK, stringResource(R.string.isnad_pack_title))
    com.hazem.itqan.hadith.SharhData.DOWNLOADS.forEach { b -> PackSettingsRow(b.pack, if (arabic) b.nameAr else b.nameEn) }
}

@Composable
private fun PackSettingsRow(pack: SinglePack, title: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { pack.refresh(context) } }
    val state by pack.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    ItqanCard(padding = 16.dp) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            if (state == SinglePack.State.Ready) stringResource(R.string.hadith_settings_ready, num(pack.diskMb))
            else stringResource(R.string.hadith_settings_missing),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
        )
        if (state == SinglePack.State.Ready) {
            TextButton(onClick = { asking = true }) { Text(stringResource(R.string.pack_delete, title), color = Palette.Muted) }
        }
    }
    if (asking) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.pack_delete, title)) },
            text = { Text(stringResource(R.string.pack_delete_confirm), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { pack.delete(context); asking = false }) { Text(stringResource(R.string.hadith_delete_yes), color = Palette.Red) } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.hadith_delete_no), color = Palette.GreenText) } },
        )
    }
}

/** A ruling cut to fit a list row: whole words only, with "…" when something was left out (the page shows it all). */
internal fun shortRank(rank: String, max: Int = 40): String {
    if (rank.length <= max) return rank
    val cut = rank.lastIndexOf(' ', max).takeIf { it > 0 } ?: max
    return rank.substring(0, cut).trimEnd(' ', '،', ',') + "…"
}
