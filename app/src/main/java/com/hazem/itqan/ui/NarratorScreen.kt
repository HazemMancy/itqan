package com.hazem.itqan.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.IsnadLink
import com.hazem.itqan.hadith.Narrator
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Narrator biographies (Ibn Hajar's Taqrib al-Tahdhib) and the second hadith pack, shown inside the hadith tab:
 * the search page "narrators", one entry "narrator:<id>", and a hadith's chain "isnad:<hadith id>".
 */

/** Ibn Hajar's symbols, as he explains them in the introduction of the Taqrib. */
private val SYMBOLS = mapOf(
    "خ" to ("البخاري في صحيحه" to "al-Bukhari, Sahih"),
    "خت" to ("البخاري تعليقًا" to "al-Bukhari, without a full chain"),
    "بخ" to ("البخاري في الأدب المفرد" to "al-Bukhari, al-Adab al-Mufrad"),
    "عخ" to ("البخاري في خلق أفعال العباد" to "al-Bukhari, Khalq Af'al al-'Ibad"),
    "ر" to ("البخاري في جزء القراءة" to "al-Bukhari, Juz' al-Qira'a"),
    "ي" to ("البخاري في رفع اليدين" to "al-Bukhari, Raf' al-Yadayn"),
    "م" to ("مسلم" to "Muslim"),
    "مق" to ("مسلم في مقدمة صحيحه" to "Muslim, introduction"),
    "د" to ("أبو داود" to "Abu Dawud"),
    "مد" to ("أبو داود في المراسيل" to "Abu Dawud, al-Marasil"),
    "صد" to ("أبو داود في فضائل الأنصار" to "Abu Dawud, Fada'il al-Ansar"),
    "خد" to ("أبو داود في الناسخ" to "Abu Dawud, al-Nasikh"),
    "قد" to ("أبو داود في القدر" to "Abu Dawud, al-Qadar"),
    "ف" to ("أبو داود في التفرد" to "Abu Dawud, al-Tafarrud"),
    "ل" to ("أبو داود في المسائل" to "Abu Dawud, al-Masa'il"),
    "كد" to ("أبو داود في مسند مالك" to "Abu Dawud, Musnad Malik"),
    "ت" to ("الترمذي" to "al-Tirmidhi"),
    "تم" to ("الترمذي في الشمائل" to "al-Tirmidhi, al-Shama'il"),
    "س" to ("النسائي" to "al-Nasa'i"),
    "سي" to ("النسائي في عمل اليوم والليلة" to "al-Nasa'i, 'Amal al-Yawm wa al-Layla"),
    "عس" to ("النسائي في مسند علي" to "al-Nasa'i, Musnad 'Ali"),
    "كن" to ("النسائي في مسند مالك" to "al-Nasa'i, Musnad Malik"),
    "ق" to ("ابن ماجه" to "Ibn Majah"),
    "فق" to ("ابن ماجه في التفسير" to "Ibn Majah, Tafsir"),
    "ع" to ("الستة" to "all six books"),
    "4" to ("أصحاب السنن الأربعة" to "the four Sunan"),
    "تمييز" to ("ليست له رواية في هذه الكتب، ذُكر للتمييز" to "no narration in these books, listed to tell him apart"),
)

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
internal fun PackCard(pack: SinglePack, title: String, intro: String, button: String, source: String?) {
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
        if (source != null) {
            Spacer(Modifier.height(10.dp))
            Text(source, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

@Composable
internal fun MorePackCard() {
    PackCard(
        HadithData.MORE, stringResource(R.string.hadith_more_title), stringResource(R.string.hadith_more_intro),
        stringResource(R.string.hadith_more_download), stringResource(R.string.hadith_more_source),
    )
}

@Composable
private fun RijalPackCard() {
    PackCard(
        RijalData.PACK, stringResource(R.string.rijal_title), stringResource(R.string.rijal_intro),
        stringResource(R.string.rijal_download), stringResource(R.string.rijal_source),
    )
}

/** A narrator in a list: name, Ibn Hajar's verdict, generation and books. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NarratorRow(n: Narrator, onOpen: (Int) -> Unit, background: Color = Palette.Card) {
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
                Chip(n.rank.take(40), fg, bg)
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
                    item { Text(stringResource(R.string.rijal_source), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NarratorPage(id: Int, onBack: () -> Unit, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val n by produceState<Narrator?>(null, id) { value = withContext(Dispatchers.IO) { RijalData.narrator(context, id) } }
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
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val share = remember(e.id) { e.text + "\n[" + "تقريب التهذيب" + (if (e.num.isNotBlank()) "، رقم " + localDigits(e.num, true) else "") + "]" }
                ItqanCard(padding = 16.dp) {
                    Text(e.name.ifBlank { e.text }, style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (e.num.isNotBlank()) Chip(stringResource(R.string.rijal_num, localDigits(e.num, arabic)), Palette.GreenText, Palette.GreenTint)
                        if (e.xref) Chip(stringResource(R.string.rijal_xref), Palette.Muted, Palette.Cream)
                        tabaqaLabel(e.tabaqa, arabic)?.let { Chip(it, Palette.Muted, Palette.Cream) }
                    }
                    if (e.rank.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Fact(stringResource(R.string.rijal_verdict)) {
                            val (fg, bg) = levelColors(e.level)
                            Box(Modifier.background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(e.rank, style = MaterialTheme.typography.titleSmall, color = fg)
                            }
                        }
                    }
                    if (e.died.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Fact(stringResource(R.string.rijal_died)) { Text(e.died, style = MaterialTheme.typography.bodyLarge, color = Palette.Ink) }
                    }
                    if (e.books.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Fact(stringResource(R.string.rijal_books)) {
                            e.books.forEach { s ->
                                val name = SYMBOLS[s]?.let { if (arabic) it.first else it.second }
                                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Chip(s, Palette.GoldText, Palette.NextBg)
                                    if (name != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(name, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.rijal_full_text), style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                    Spacer(Modifier.height(4.dp))
                    Text(e.text, style = TextStyle(fontFamily = Mushaf, fontSize = 20.sp, lineHeight = 38.sp, color = Palette.Ink))
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { copyText(context, share, R.string.rijal_copied) }) { Icon(ItqanIcons.Copy, contentDescription = stringResource(R.string.ayah_copy), tint = Palette.GreenText) }
                        IconButton(onClick = { shareText(context, share) }) { Icon(ItqanIcons.Share, contentDescription = stringResource(R.string.ayah_share), tint = Palette.GreenText) }
                        Spacer(Modifier.weight(1f))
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
            }
            if (e.section.isNotBlank()) {
                item { Text(e.section, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
            }
            item { Text(stringResource(R.string.rijal_levels_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
        }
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

/** A hadith's chain: each name read from it, with the Taqrib entries that may be him. A suggestion, said so on the page. */
@Composable
internal fun IsnadPage(hadithId: Int, onBack: () -> Unit, onOpen: (Int) -> Unit, onSearch: (String) -> Unit) {
    val context = LocalContext.current
    val state by RijalData.PACK.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RijalData.PACK.refresh(context) } }
    val ready = state == SinglePack.State.Ready
    val data by produceState<Pair<Hadith?, List<IsnadLink>>?>(null, hadithId, ready) {
        value = withContext(Dispatchers.IO) {
            val h = HadithData.hadith(context, hadithId)
            val key = h?.let { HadithData.book(context, it.book)?.key } ?: ""
            h to (if (ready && h != null) RijalData.chain(context, h, key) else emptyList())
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.isnad_title), style = MaterialTheme.typography.headlineSmall, color = Palette.Ink, modifier = Modifier.weight(1f))
        }
        LazyColumn(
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
                item { RijalPackCard() }
                return@LazyColumn
            }
            item {
                Row(Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(ItqanIcons.People, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.isnad_note), style = MaterialTheme.typography.bodySmall, color = Palette.Ink)
                }
            }
            if (d.second.isEmpty()) item { Note(stringResource(R.string.isnad_none)) }
            d.second.forEachIndexed { i, link ->
                item(key = "link$i") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(26.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                                Text(num(i + 1), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(link.name, style = TextStyle(fontFamily = Mushaf, fontSize = 19.sp, color = Palette.Ink), modifier = Modifier.weight(1f))
                        }
                        when {
                            link.sure -> {
                                Text(stringResource(R.string.isnad_likely), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                                NarratorRow(link.candidates[0], onOpen)
                            }
                            link.total <= 4 -> {
                                Text(stringResource(R.string.isnad_maybe), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                                link.candidates.forEach { NarratorRow(it, onOpen) }
                            }
                            else -> TextButton(onClick = { onSearch(link.name) }) {
                                Text(stringResource(R.string.isnad_many, num(link.total)), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** In the settings: the second hadith pack and the narrator pack, each on the phone or not, and deleting it. */
@Composable
internal fun ExtraPacksCard() {
    PackSettingsRow(HadithData.MORE, stringResource(R.string.hadith_more_title))
    PackSettingsRow(RijalData.PACK, stringResource(R.string.rijal_title))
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
