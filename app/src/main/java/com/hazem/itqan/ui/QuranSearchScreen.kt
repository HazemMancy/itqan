package com.hazem.itqan.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.QuranSearch
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.Mushaf as MushafFont
import androidx.compose.ui.text.font.FontFamily
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Search the Quran by words or part of an ayah ([QuranSearch]), shown over the Mushaf; tapping a result opens its
 * page with the ayah marked. [query] lives in the Mushaf screen so that coming back shows the same results.
 */
@Composable
internal fun QuranSearchContent(
    quran: Quran, query: String, onQuery: (String) -> Unit, onBack: () -> Unit,
    // A riwaya's Mushaf: its own ayahs, pages and font in place of Hafs's.
    index: QuranSearch.Index? = null, pageOf: (Int, Int) -> Int = Mushaf::pageOf, font: FontFamily = MushafFont,
    onPick: (AyahRef) -> Unit,
) {
    val arabic = isArabic()
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { focus.requestFocus() } }
    // Searches a moment after typing stops; null while it runs.
    val result by produceState<QuranSearch.Result?>(null, query) {
        value = null
        if (query.isBlank()) return@produceState
        delay(250)
        val marks = if (index == null) AyahText.load(context) else emptyMap()
        value = withContext(Dispatchers.Default) { if (index != null) QuranSearch.search(index, query) else QuranSearch.search(quran, query, marks) }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.weight(1f)) { SearchField(query, onQuery, onSubmit = null, focus = focus, hint = R.string.quran_search_hint) }
        }
        SelectionContainer { LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val r = result
            when {
                query.isBlank() -> item { Note(stringResource(R.string.quran_search_help)) }
                r == null -> item { Loading() }
                r.total == 0 -> item { Note(stringResource(R.string.quran_search_none)) }
                else -> {
                    item {
                        Text(
                            if (r.limited) stringResource(R.string.quran_search_limited, num(r.hits.size), num(r.total))
                            else stringResource(R.string.hadith_results, pluralStringResource(R.plurals.ayah_count, r.total, num(r.total))),
                            style = MaterialTheme.typography.labelLarge, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    items(r.hits, key = { it.surah * 1000 + it.ayah }) { h -> QuranHitCard(quran, h, arabic, pageOf(h.surah, h.ayah), font) { onPick(AyahRef(h.surah, h.ayah)) } }
                }
            }
        } }
    }
}

@Composable
private fun QuranHitCard(quran: Quran, h: QuranSearch.Hit, arabic: Boolean, page: Int, font: FontFamily, onClick: () -> Unit) {
    val text = remember(h) {
        buildAnnotatedString {
            append(h.text)
            h.ranges.forEach { addStyle(SpanStyle(background = Palette.Gold.copy(alpha = 0.38f)), it.first, it.last + 1) }
        }
    }
    val surah = quran.surah(h.surah)
    ItqanCard(modifier = Modifier.clickable(onClick = onClick), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(localDigits("${h.surah}:${h.ayah}", arabic), Palette.GreenText, Palette.GreenTint)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.quran_search_place, stringResource(R.string.surah_name, if (arabic) surah.nameAr else surah.nameEn), num(h.ayah), num(page)),
                style = MaterialTheme.typography.labelMedium, color = Palette.Muted,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(text, style = TextStyle(fontFamily = font, fontSize = 22.sp, lineHeight = 44.sp, color = Palette.Ink, textAlign = TextAlign.Start))
    }
}
