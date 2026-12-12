package com.hazem.itqan.ui

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The Mushaf, page by page as in the Madani Mushaf (604 pages; each page holds the same ayahs as the printed one).
 * The text is set in the app's font and fitted to the screen, so its lines don't match the print line for line. In
 * landscape or on a tablet it can open on two facing pages, the odd page on the right as in a printed Mushaf.
 */
@Composable
fun MushafScreen(quran: Quran, store: Store, onBack: () -> Unit, onRecite: (Passage) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val data by store.data.collectAsStateWithLifecycle()
    val twoPages = data.settings.mushafTwoPages &&
        (config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.smallestScreenWidthDp >= 600)
    var page by rememberSaveable { mutableIntStateOf(store.current.settings.lastMushafPage.coerceIn(1, Mushaf.PAGES)) }
    var tapped by remember { mutableStateOf<AyahRef?>(null) }
    var goTo by remember { mutableStateOf(false) }
    val playing = playingAyah()
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { AyahPlayer.stop() } }

    val pager = key(twoPages) {
        rememberPagerState(initialPage = if (twoPages) (page - 1) / 2 else page - 1) { if (twoPages) Mushaf.PAGES / 2 else Mushaf.PAGES }
    }
    LaunchedEffect(pager, twoPages) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { i ->
            val p = if (twoPages) {
                // Keep the reader's page when it is on the spread already; otherwise the spread's right page.
                if ((page - 1) / 2 == i) page else 2 * i + 1
            } else i + 1
            page = p
            if (store.current.settings.lastMushafPage != p) store.updateSettings { it.copy(lastMushafPage = p) }
        }
    }
    // Follow the recitation onto the next page.
    LaunchedEffect(playing) {
        val ref = playing ?: return@LaunchedEffect
        val p = Mushaf.pageOf(ref.surah, ref.ayah)
        val target = if (twoPages) (p - 1) / 2 else p - 1
        if (target != pager.currentPage) pager.animateScrollToPage(target)
        page = p
    }
    fun jump(p: Int) {
        page = p
        scope.launch { pager.scrollToPage(if (twoPages) (p - 1) / 2 else p - 1) }
    }

    val pageAyahs = remember(page) { Mushaf.ayahsOn(quran, page) }
    val first = pageAyahs.first()

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.surah_name, surahLabel(quran.surah(first.surah))), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.mushaf_juz, num(quran.juzOf(first.surah, first.number))) + " · " +
                        stringResource(R.string.mushaf_hizb, num((Mushaf.quarterOf(first.surah, first.number) + 3) / 4)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
            TextButton(onClick = { goTo = true }) { Text(stringResource(R.string.mushaf_goto), color = Palette.Green) }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { i ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (twoPages) {
                        // Right page first: it is the odd one, as in a printed Mushaf.
                        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
                            MushafPage(quran, 2 * i + 2, playing, Modifier.weight(1f)) { tapped = it }
                            Spacer(Modifier.width(2.dp).fillMaxHeight().background(Palette.Line))
                            MushafPage(quran, 2 * i + 1, playing, Modifier.weight(1f)) { tapped = it }
                        }
                    } else {
                        MushafPage(quran, i + 1, playing, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) { tapped = it }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ListenBar(quran, showSurah = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(ItqanIcons.Headphones, stringResource(R.string.mushaf_listen_page), Modifier.weight(1f)) {
                    playAyahs(context, quran, store, pageAyahs.map { AyahRef(it.surah, it.number) })
                }
                ActionChip(ItqanIcons.Mic, stringResource(R.string.mushaf_recite_page), Modifier.weight(1f)) {
                    AyahPlayer.stop()
                    onRecite(segment(pageAyahs, first))
                }
            }
        }
    }

    tapped?.let { ref ->
        AlertDialog(
            onDismissRequest = { tapped = null },
            title = { Text(stringResource(R.string.mushaf_ayah_title, surahLabel(quran.surah(ref.surah)), num(ref.ayah))) },
            text = { Text(stringResource(R.string.mushaf_tap_hint), style = MaterialTheme.typography.bodySmall, color = Palette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    tapped = null
                    AyahPlayer.stop()
                    val on = Mushaf.ayahsOn(quran, Mushaf.pageOf(ref.surah, ref.ayah))
                    onRecite(segment(on, quran.ayah(ref.surah, ref.ayah)))
                }) { Text(stringResource(R.string.mushaf_recite_here), color = Palette.Green) }
            },
            dismissButton = {
                TextButton(onClick = {
                    tapped = null
                    // From the ayah to the end of its page, then on through the next pages' ayahs of the same session.
                    val on = Mushaf.ayahsOn(quran, Mushaf.pageOf(ref.surah, ref.ayah))
                    val from = on.indexOfFirst { it.surah == ref.surah && it.number == ref.ayah }.coerceAtLeast(0)
                    playAyahs(context, quran, store, on.drop(from).map { AyahRef(it.surah, it.number) })
                }) { Text(stringResource(R.string.mushaf_listen_here), color = Palette.Green) }
            },
        )
    }
    if (goTo) {
        GoToDialog(quran, onDismiss = { goTo = false }) { p ->
            goTo = false
            jump(p)
        }
    }
}

/** The ayahs on a page from [start] to the end of that surah's part of the page, as a passage. */
private fun segment(page: List<Ayah>, start: Ayah): Passage {
    val last = page.last { it.surah == start.surah }
    return Passage(start.surah, start.number, last.number)
}

@Composable
private fun ActionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .background(Palette.Card, RoundedCornerShape(14.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Palette.Green, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.Green, maxLines = 1)
    }
}

private const val AYAH_TAG = "ayah"

/** One Mushaf page: its ayahs with surah titles and the basmala, fitted to the space, with the page number below. */
@Composable
private fun MushafPage(quran: Quran, page: Int, playing: AyahRef?, modifier: Modifier, onTap: (AyahRef) -> Unit) {
    val ayahs = remember(page) { Mushaf.ayahsOn(quran, page) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Column(
        modifier.background(Palette.Card, RoundedCornerShape(16.dp)).border(1.dp, Palette.Line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val layout = remember(page, w, h) { fitPage(quran, ayahs, measurer, density, w, h) }
            val playRange = playing?.let { ref -> layout.layoutInput.text.getStringAnnotations(AYAH_TAG, 0, layout.layoutInput.text.length).firstOrNull { it.item == "${ref.surah}:${ref.ayah}" } }
            val highlight = remember(layout, playRange) { playRange?.let { layout.getPathForRange(it.start, it.end) } }
            val top = ((h - layout.size.height) / 2f).coerceAtLeast(0f)
            Canvas(
                Modifier.fillMaxSize().pointerInput(layout) {
                    detectTapGestures { pos ->
                        val offset = layout.getOffsetForPosition(Offset(pos.x, pos.y - top))
                        layout.layoutInput.text.getStringAnnotations(AYAH_TAG, offset, offset).firstOrNull()?.let { a ->
                            val (s, n) = a.item.split(':').map { it.toInt() }
                            onTap(AyahRef(s, n))
                        }
                    }
                },
            ) {
                translate(0f, top) {
                    highlight?.let { drawPath(it, Palette.GreenTint) }
                    drawText(layout)
                }
            }
        }
        Text(num(page), style = MaterialTheme.typography.labelMedium, color = Palette.GoldText)
    }
}

/** Lays the page out at the largest font size that fits [w] × [h] pixels. */
private fun fitPage(
    quran: Quran,
    ayahs: List<Ayah>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    density: androidx.compose.ui.unit.Density,
    w: Int,
    h: Int,
): TextLayoutResult {
    val style = QuranStyle.copy(textDirection = TextDirection.Rtl, textAlign = TextAlign.Justify)
    fun measure(size: Float): TextLayoutResult =
        measurer.measure(pageText(quran, ayahs, size), style.copy(fontSize = size.sp, lineHeight = (size * 1.9f).sp), constraints = Constraints(maxWidth = w.coerceAtLeast(1)), density = density)
    val key = Triple(ayahs.first().surah * 1000 + ayahs.first().number, w, h)
    fitted[key]?.let { return measure(it) }
    var lo = 10f
    var hi = 34f
    var best = measure(lo)
    var bestSize = lo
    repeat(9) {
        val mid = (lo + hi) / 2
        val r = measure(mid)
        if (r.size.height <= h) {
            lo = mid
            best = r
            bestSize = mid
        } else hi = mid
    }
    synchronized(fitted) { fitted[key] = bestSize }
    return best
}

/** Font sizes already fitted, by page and space, so a page measures once when the reader turns back to it. */
private val fitted = object : LinkedHashMap<Triple<Int, Int, Int>, Float>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Triple<Int, Int, Int>, Float>?) = size > 200
}

/** The page's text: a title and the basmala where a surah starts, then the ayahs with their end markers. */
private fun pageText(quran: Quran, ayahs: List<Ayah>, size: Float): AnnotatedString = buildAnnotatedString {
    val center = ParagraphStyle(textAlign = TextAlign.Center, lineHeight = (size * 2.1f).sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    val body = ParagraphStyle(textAlign = TextAlign.Justify, textDirection = TextDirection.Rtl)
    var open = false
    fun closeBody() {
        if (open) {
            pop()
            open = false
        }
    }
    for (a in ayahs) {
        if (a.number == 1) {
            closeBody()
            withStyle(center) {
                withStyle(SpanStyle(color = Palette.GoldText, fontSize = (size * 1.05f).sp)) { append("سورة " + quran.surah(a.surah).nameAr) }
            }
            if (a.surah != 1 && a.surah != 9) {
                withStyle(center) { append(quran.ayah(1, 1).text) }
            }
        }
        if (!open) {
            pushStyle(body)
            open = true
        }
        pushStringAnnotation(AYAH_TAG, "${a.surah}:${a.number}")
        append(a.text)
        append(" ")
        withStyle(SpanStyle(color = Palette.GoldText)) { append(ayahMarker(a.number)) }
        pop()
        append(" ")
    }
    closeBody()
}

/** Go to a surah or a juz. */
@Composable
private fun GoToDialog(quran: Quran, onDismiss: () -> Unit, onPage: (Int) -> Unit) {
    var juz by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to R.string.mushaf_goto_surah, true to R.string.mushaf_goto_juz).forEach { (j, label) ->
                    val on = juz == j
                    Box(
                        Modifier
                            .background(if (on) Palette.Green else Palette.Card, RoundedCornerShape(50))
                            .border(1.dp, if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                            .clickable { juz = j }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink) }
                }
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (juz) {
                    items((1..30).toList()) { j ->
                        val (s, a) = Quran.JUZ_STARTS[j - 1]
                        GoToRow(stringResource(R.string.mushaf_juz, num(j)), Mushaf.pageOf(s, a)) { onPage(Mushaf.pageOf(s, a)) }
                    }
                } else {
                    items(quran.surahs) { s ->
                        GoToRow(num(s.number) + ". " + surahLabel(s), Mushaf.pageOf(s.number, 1)) { onPage(Mushaf.pageOf(s.number, 1)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

@Composable
private fun GoToRow(label: String, page: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.mushaf_page, num(page)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        HorizontalDivider(color = Palette.Line)
    }
}
