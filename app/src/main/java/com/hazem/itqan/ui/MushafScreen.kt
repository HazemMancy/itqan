package com.hazem.itqan.ui

import com.hazem.itqan.data.AyahText
import androidx.activity.compose.BackHandler
import com.hazem.itqan.tafsir.TafsirData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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
import com.hazem.itqan.mushaf.MushafFonts
import com.hazem.itqan.mushaf.MushafLayout
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.LocalNightPage
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The Mushaf, page by page as the King Fahd Complex prints its Hafs Mushaf (604 pages of 15 lines): every line holds
 * the words of the Complex's own file for that line, in its Hafs font. In landscape or on a tablet it can open on two
 * facing pages, the odd page on the right as in a printed Mushaf.
 */
@Composable
fun MushafScreen(quran: Quran, store: Store, onBack: () -> Unit, onRecite: (Passage) -> Unit, search: String? = null, onPickRiwaya: (() -> Unit)? = {}, notice: String? = null) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val data by store.data.collectAsStateWithLifecycle()
    val wide = wideScreen(config)
    // The tafsir beside the pages: one page at a time, so each swipe turns one Mushaf page.
    var tafsirMode by rememberSaveable { mutableStateOf(false) }
    val twoPages = data.settings.mushafTwoPages && wide && !tafsirMode
    // In landscape the pages fill their width and scroll, instead of shrinking to the screen's low height.
    val fit = wide && data.settings.mushafFitWidth
    var page by rememberSaveable { mutableIntStateOf(store.current.settings.lastMushafPage.coerceIn(1, Mushaf.PAGES)) }
    var tapped by remember { mutableStateOf<AyahRef?>(null) }
    var held by remember { mutableStateOf<AyahRef?>(null) }
    var goTo by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(search != null) }
    var searchQuery by rememberSaveable { mutableStateOf(search.orEmpty()) }
    // The ayah a search opened, marked on its page for a few seconds.
    var found by remember { mutableStateOf<AyahRef?>(null) }
    LaunchedEffect(found) { if (found != null) { delay(6000); found = null } }
    val playing = playingAyah()
    val marked = playing ?: found
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { AyahPlayer.stop() } }
    val tafsirBook = TafsirData.book(data.settings.tafsirBook).id
    LaunchedEffect(tafsirMode) { if (tafsirMode) withContext(Dispatchers.IO) { TafsirData.refresh(context) } }
    // Back from the tafsir view goes to the Mushaf page it was on, not out of the Mushaf.
    BackHandler(enabled = tafsirMode && !searching && held == null) { tafsirMode = false }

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

    // The ayahs in view: the page, or both facing pages in two-page mode (right page first).
    val pageAyahs = remember(page, twoPages) {
        if (twoPages) {
            val right = (page - 1) / 2 * 2 + 1
            Mushaf.ayahsOn(quran, right) + if (right < Mushaf.PAGES) Mushaf.ayahsOn(quran, right + 1) else emptyList()
        } else Mushaf.ayahsOn(quran, page)
    }
    val first = pageAyahs.first()
    // With a reading goal, a page read counts by itself; not while the search, a tafsir or a dialog is in front.
    val inView = remember(page, twoPages) { if (twoPages) ((page - 1) / 2 * 2 + 1).let { listOf(it, it + 1) } else listOf(page) }
    ReadingTimer(quran, store, inView, active = !searching && !tafsirMode && held == null && !goTo && tapped == null)

    var listenSettings by remember { mutableStateOf(false) }
    fun listenPage() {
        playAyahs(context, quran, store, pageAyahs.map { AyahRef(it.surah, it.number) })
    }
    fun recitePage() {
        AyahPlayer.stop()
        onRecite(segment(pageAyahs, first))
    }
    val place = stringResource(R.string.mushaf_juz, num(quran.juzOf(first.surah, first.number))) + " · " +
        stringResource(R.string.mushaf_hizb, num((Mushaf.quarterOf(first.surah, first.number) + 3) / 4))

    val night = data.settings.mushafNight
    // At night with the app in dark mode, the whole screen goes black around the page.
    // While searching, the search takes the whole screen; the pages come back where they were.
    if (!searching) CompositionLocalProvider(LocalNightPage provides night) {
    Column(Modifier.fillMaxSize().background(if (night && Palette.dark) Color.Black else Palette.Cream)) {
        if (wide) {
            // Landscape: one low row with the page's place and its actions as icons, so the page gets the height.
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
                Text(
                    stringResource(R.string.surah_name, surahLabel(quran.surah(first.surah))) + " · " + place,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = ::listenPage) { Icon(ItqanIcons.Headphones, contentDescription = stringResource(R.string.mushaf_listen_page), tint = Palette.GreenText) }
                IconButton(onClick = { listenSettings = true }) { Icon(ItqanIcons.Tune, contentDescription = stringResource(R.string.listen_settings), tint = Palette.GreenText) }
                IconButton(onClick = ::recitePage) { Icon(ItqanIcons.Mic, contentDescription = stringResource(R.string.mushaf_recite_page), tint = Palette.GreenText) }
                if (!tafsirMode) FitToggle(fit) { on -> store.updateSettings { it.copy(mushafFitWidth = on) } }
                onPickRiwaya?.let { RiwayaButton(null, it) }
                SearchButton { searching = true }
                TafsirToggle(tafsirMode) { tafsirMode = it }
                NightToggle(night) { on -> store.updateSettings { it.copy(mushafNight = on) } }
                TextButton(onClick = { goTo = true }) { Text(stringResource(R.string.mushaf_goto), color = Palette.GreenText) }
            }
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            // The surah's name opens Go to, so the row keeps room for the whole name on a phone.
            GoToTitle(stringResource(R.string.surah_name, surahLabel(quran.surah(first.surah))), place, Modifier.weight(1f)) { goTo = true }
            onPickRiwaya?.let { RiwayaButton(null, it) }
            SearchButton(BarIcon) { searching = true }
            TafsirToggle(tafsirMode, BarIcon) { tafsirMode = it }
            NightToggle(night, BarIcon) { on -> store.updateSettings { it.copy(mushafNight = on) } }
        }
        if (notice != null) Text(
            notice,
            style = MaterialTheme.typography.bodySmall, color = Palette.GoldText,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).background(Palette.NextBg, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
        if (tafsirMode) {
            TafsirBookChips(tafsirBook, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) { id ->
                store.updateSettings { it.copy(tafsirBook = id) }
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalAyahHold provides { held = it }) {
            HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { i ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (tafsirMode) {
                        TafsirPage(quran, i + 1, tafsirBook, Modifier.fillMaxSize())
                    } else if (twoPages && fit) {
                        // Both pages as wide as the screen allows, scrolled together from top to bottom.
                        Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
                            MushafPage(quran, 2 * i + 2, marked, Modifier.weight(1f), fitWidth = true) { tapped = it }
                            Spacer(Modifier.width(6.dp))
                            MushafPage(quran, 2 * i + 1, marked, Modifier.weight(1f), fitWidth = true) { tapped = it }
                        }
                    } else if (fit) {
                        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                            MushafPage(quran, i + 1, marked, Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), fitWidth = true) { tapped = it }
                        }
                    } else if (twoPages) {
                        // Right page first: it is the odd one, as in a printed Mushaf.
                        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
                            MushafPage(quran, 2 * i + 2, marked, Modifier.weight(1f)) { tapped = it }
                            Spacer(Modifier.width(2.dp).fillMaxHeight().background(Palette.Line))
                            MushafPage(quran, 2 * i + 1, marked, Modifier.weight(1f)) { tapped = it }
                        }
                    } else {
                        MushafPage(quran, i + 1, marked, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) { tapped = it }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (wide) 2.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ListenBar(quran, store, showSurah = true, onSettings = { listenSettings = true })
            if (!tafsirMode && config.screenHeightDp >= 500) WirdStrip(store, inView)
            // In landscape these are icons in the top row.
            if (!wide && !tafsirMode) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(ItqanIcons.Headphones, stringResource(R.string.mushaf_listen_page), Modifier.weight(1f), ::listenPage)
                ActionChip(ItqanIcons.Mic, stringResource(R.string.mushaf_recite_page), Modifier.weight(1f), ::recitePage)
                ListenSettingsButton { listenSettings = true }
            }
        }
    }
    }

    if (listenSettings) ListenPanel(quran, store, reciters = null, range = pageAyahs.map { AyahRef(it.surah, it.number) }) { listenSettings = false }
    tapped?.let { ref ->
        AlertDialog(
            onDismissRequest = { tapped = null },
            title = { Text(stringResource(R.string.mushaf_ayah_title, surahLabel(quran.surah(ref.surah)), num(ref.ayah))) },
            text = { Text(stringResource(R.string.mushaf_tap_hint), style = MaterialTheme.typography.bodySmall, color = Palette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    tapped = null
                    AyahPlayer.stop()
                    val p = Mushaf.pageOf(ref.surah, ref.ayah)
                    val on = if (twoPages) {
                        val right = (p - 1) / 2 * 2 + 1
                        Mushaf.ayahsOn(quran, right) + if (right < Mushaf.PAGES) Mushaf.ayahsOn(quran, right + 1) else emptyList()
                    } else Mushaf.ayahsOn(quran, p)
                    onRecite(segment(on, quran.ayah(ref.surah, ref.ayah)))
                }) { Text(stringResource(R.string.mushaf_recite_here), color = Palette.GreenText) }
            },
            dismissButton = {
                TextButton(onClick = {
                    tapped = null
                    // From the ayah to the end of its page, then on through the next pages' ayahs of the same session.
                    val on = Mushaf.ayahsOn(quran, Mushaf.pageOf(ref.surah, ref.ayah))
                    val from = on.indexOfFirst { it.surah == ref.surah && it.number == ref.ayah }.coerceAtLeast(0)
                    playAyahs(context, quran, store, on.drop(from).map { AyahRef(it.surah, it.number) })
                }) { Text(stringResource(R.string.mushaf_listen_here), color = Palette.GreenText) }
            },
        )
    }
    held?.let { ref -> AyahTafsirScreen(quran, store, ref, onRef = { held = it }, onClose = { held = null }) }
    if (searching) {
        QuranSearchContent(quran, searchQuery, { searchQuery = it }, onBack = { searching = false }) { ref ->
            searching = false
            jump(Mushaf.pageOf(ref.surah, ref.ayah))
            found = ref
        }
    }
    if (goTo) {
        GoToDialog(quran, onDismiss = { goTo = false }) { p ->
            goTo = false
            jump(p)
        }
    }
}

/** The Mushaf bars' icon buttons, a little narrower than the default so the surah's name keeps its room on a phone. */
internal val BarIcon = Modifier.size(40.dp)

/** The page's surah and place at the top of a Mushaf; a tap opens Go to (its arrow carries the "Go to" label). */
@Composable
internal fun GoToTitle(title: String, sub: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.mushaf_goto)
    Column(modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(ItqanIcons.Expand, contentDescription = label, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
        }
        sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun SearchButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) { Icon(ItqanIcons.Search, contentDescription = stringResource(R.string.quran_search), tint = Palette.GreenText) }
}

/** Switches landscape pages between filling the width (and scrolling) and showing the whole page at once. */
@Composable
internal fun FitToggle(fit: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!fit) }, modifier = modifier) {
        Icon(
            if (fit) ItqanIcons.ZoomOut else ItqanIcons.ZoomIn,
            contentDescription = stringResource(if (fit) R.string.mushaf_fit_page else R.string.mushaf_fit_width),
            tint = Palette.GreenText,
        )
    }
}

/** Shows the chosen book of tafsir or i'rab in place of the pages, page by page, or the Mushaf pages again. */
@Composable
private fun TafsirToggle(on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!on) }, modifier = modifier) {
        Icon(
            ItqanIcons.Tafsir,
            contentDescription = stringResource(if (on) R.string.tafsir_hide else R.string.tafsir_show),
            tint = if (on) Palette.GoldText else Palette.GreenText,
        )
    }
}

/** Switches the Mushaf pages between the day colours and night reading (a black page with white text). */
@Composable
internal fun NightToggle(night: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!night) }, modifier = modifier) {
        Icon(
            ItqanIcons.Moon,
            contentDescription = stringResource(if (night) R.string.mushaf_night_off else R.string.mushaf_night_on),
            tint = if (night) Palette.GoldText else Palette.Muted,
        )
    }
}

/** Landscape or a tablet: room for two facing pages. */
internal fun wideScreen(config: Configuration) =
    config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.smallestScreenWidthDp >= 600

/** The ayahs on a page from [start] to the end of that surah's part of the page, as a passage. */
internal fun segment(page: List<Ayah>, start: Ayah): Passage {
    val last = page.last { it.surah == start.surah }
    return Passage(start.surah, start.number, last.number)
}

/** The listening settings, beside the Listen and Recite buttons under the page. */
@Composable
internal fun ListenSettingsButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.background(Palette.Card, RoundedCornerShape(14.dp)).border(1.dp, Palette.Line, RoundedCornerShape(14.dp)),
    ) { Icon(ItqanIcons.Tune, contentDescription = stringResource(R.string.listen_settings), tint = Palette.GreenText) }
}

@Composable
internal fun ActionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .background(Palette.Card, RoundedCornerShape(14.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        // On a narrow phone the English label was cut ("Listen to the"): it may take a second line instead.
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = Palette.GreenText,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

private const val AYAH_TAG = "ayah"

/**
 * One Mushaf page as printed: the 15 lines of the King Fahd Complex's Hafs Mushaf in its own Hafs font, scaled to the
 * space, with the page number below. Both the pages and the font are inside the app.
 */
@Composable
private fun MushafPage(quran: Quran, page: Int, playing: AyahRef?, modifier: Modifier, fitWidth: Boolean = false, onTap: (AyahRef) -> Unit) {
    val night = LocalNightPage.current
    val context = LocalContext.current
    val layout by produceState(MushafLayout.loaded()) { value = runCatching { MushafLayout.pages(context) }.getOrNull() }
    val face = remember { MushafFonts.hafs(context) }
    Column(
        modifier.background(Palette.page(night) { Palette.Card }, RoundedCornerShape(16.dp))
            .border(1.dp, if (night) NightBorder else Palette.Line, RoundedCornerShape(16.dp)).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Filling the width, the page is as tall as its text; until its layout is read it keeps a page's proportions.
        val pageLayout = layout?.getOrNull(page - 1)
        val area = when {
            !fitWidth -> Modifier.weight(1f).fillMaxWidth()
            pageLayout != null -> Modifier.fillMaxWidth()
            else -> Modifier.fillMaxWidth().aspectRatio(PAGE_ASPECT)
        }
        Box(area) {
            if (pageLayout != null) ExactPage(pageLayout, face, playing, fitWidth, onTap)
            else if (layout == null) Box(Modifier.fillMaxSize())
            else ReflowText(quran, page, playing, onTap)
        }
        Text(num(page), style = MaterialTheme.typography.labelMedium, color = Palette.page(night) { Palette.PageLabel })
    }
}

/** The thin edge of a night page, just visible against a dark screen. */
internal val NightBorder = Color(0xFF2B2B2B)

/** A word of the page placed on its line: [left] and [width] in pixels. */
internal class Placed(val word: MushafLayout.Word, val left: Float, val width: Float)

/** A line of the page: its band [top]..[top]+[height], where its text sits, and its words. */
internal class PlacedRow(val line: MushafLayout.Line, val top: Float, val height: Float, val baseline: Float, val words: List<Placed>)

internal class PageGeometry(val rows: List<PlacedRow>, val textSize: Float, val left: Float, val width: Float, val height: Float) {
    /** Where to scroll to show line [row] with a line above it and a few after it, so the reader sees what comes next. */
    fun focusRect(row: Int, w: Float): androidx.compose.ui.geometry.Rect {
        val r = rows[row]
        return androidx.compose.ui.geometry.Rect(0f, (r.top - r.height).coerceAtLeast(0f), w, (r.top + r.height * 4).coerceAtMost(height))
    }
}

/** A line's height for the text size, as in the printed page. */
private const val LINE_RATIO = 1.6f

/** Width over height of a page in the space it takes when it fills its width; for pages still loading. */
internal const val PAGE_ASPECT = 0.62f

/** Space between words, in em, on centered lines and as the least space on justified ones. */
private const val WORD_GAP = 0.2f

/**
 * Lays the page out the way it is printed: 15 equal bands, the text as large as the widest justified line and the band
 * height allow, every justified line spread to the same width with the words right to left, centered lines in the
 * middle. A page that doesn't fill its 15 lines (the first two) sits in the middle of the space, as in print.
 *
 * With [fitWidth] the text is as large as the width allows, whatever [h] is, and the page is as tall as that makes it
 * ([PageGeometry.height]): the screen scrolls down the page. That is how a page reads in landscape, where fitting the
 * whole page in the screen's low height leaves the text tiny.
 */
internal fun layoutPage(page: MushafLayout.Page, face: Typeface, w: Float, h: Float, fitWidth: Boolean = false): PageGeometry {
    val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 100f }
    val natural = page.lines.map { line ->
        if (line is MushafLayout.Line.Text) line.words.sumOf { measure.measureText(it.glyph).toDouble() }.toFloat() + WORD_GAP * 100f * (line.words.size - 1) else 0f
    }
    val justified = page.lines.indices.filter { (page.lines[it] as? MushafLayout.Line.Text)?.centered == false }.maxOfOrNull { natural[it] }
    val widest = justified ?: (natural.maxOrNull()?.takeIf { it > 0f }?.div(0.8f) ?: 100f)
    val size: Float
    val rowH: Float
    if (fitWidth) {
        size = w * 0.96f * 100f / widest
        rowH = size * LINE_RATIO
    } else {
        rowH = h / MushafLayout.LINES
        size = minOf(w * 100f / widest, rowH / LINE_RATIO)
    }
    val blockW = widest * size / 100f
    val left = (w - blockW) / 2f
    measure.textSize = size
    val fm = measure.fontMetrics
    val used = page.lines.indexOfLast { it !is MushafLayout.Line.Empty } + 1
    val top0 = (MushafLayout.LINES - used) * rowH / 2f
    val rows = page.lines.mapIndexed { i, line ->
        val top = top0 + i * rowH
        val baseline = top + (rowH - (fm.descent - fm.ascent)) / 2f - fm.ascent
        val words = if (line is MushafLayout.Line.Text && line.words.isNotEmpty()) {
            val widths = line.words.map { measure.measureText(it.glyph) }
            val gap: Float
            var x: Float
            if (!line.centered && line.words.size > 1) {
                gap = ((blockW - widths.sum()) / (line.words.size - 1)).coerceAtLeast(0f)
                x = left + blockW
            } else {
                gap = WORD_GAP * size
                x = w / 2f + (widths.sum() + gap * (line.words.size - 1)) / 2f
            }
            line.words.mapIndexed { j, word ->
                x -= widths[j]
                Placed(word, x, widths[j]).also { x -= gap }
            }
        } else emptyList()
        PlacedRow(line, top, rowH, baseline, words)
    }
    return PageGeometry(rows, size, left, blockW, if (fitWidth) rowH * MushafLayout.LINES else h)
}

/** The ayah under a tap: the nearest word on the tapped line. */
internal fun PageGeometry.ayahAt(x: Float, y: Float): AyahRef? {
    val row = rows.firstOrNull { y >= it.top && y < it.top + it.height && it.words.isNotEmpty() } ?: return null
    val word = row.words.minByOrNull { p ->
        when {
            x < p.left -> p.left - x
            x > p.left + p.width -> x - p.left - p.width
            else -> 0f
        }
    } ?: return null
    return AyahRef(word.word.surah, word.word.ayah)
}

/** What holding down an ayah on a page does (in the reading Mushaf: copy or share it); nothing where not provided. */
private val LocalAyahHold = staticCompositionLocalOf<((AyahRef) -> Unit)?> { null }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExactPage(page: MushafLayout.Page, face: Typeface, playing: AyahRef?, fitWidth: Boolean, onTap: (AyahRef) -> Unit) {
    val context = LocalContext.current
    val night = LocalNightPage.current
    val density = LocalDensity.current
    val titles = remember { MushafFonts.titles(context) }
    val hold by rememberUpdatedState(LocalAyahHold.current)
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(if (fitWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = if (fitWidth) 0f else constraints.maxHeight.toFloat()
        val geo = remember(page, face, w, h, fitWidth) { layoutPage(page, face, w, h, fitWidth) }
        val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; color = Palette.Ink.toArgb() } }
        val title = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = titles } }
        // A tall page scrolls by itself to the ayah being played.
        val requester = remember { BringIntoViewRequester() }
        val playRow = playing?.let { p -> geo.rows.indexOfFirst { r -> r.words.any { it.word.surah == p.surah && it.word.ayah == p.ayah } } }?.takeIf { it >= 0 }
        if (fitWidth) LaunchedEffect(playRow, geo) { playRow?.let { requester.bringIntoView(geo.focusRect(it, w)) } }
        Canvas(
            (if (fitWidth) Modifier.fillMaxWidth().height(with(density) { geo.height.toDp() }) else Modifier.fillMaxSize())
                .bringIntoViewRequester(requester)
                .pointerInput(geo) {
                detectTapGestures(
                    onLongPress = { pos ->
                        val h = hold ?: return@detectTapGestures
                        geo.ayahAt(pos.x, pos.y)?.let { haptic.performHapticFeedback(HapticFeedbackType.LongPress); h(it) }
                    },
                    onTap = { pos -> geo.ayahAt(pos.x, pos.y)?.let(onTap) },
                )
            },
        ) {
            Palette.page(night) {
            ink.typeface = face
            ink.textSize = geo.textSize
            ink.color = Palette.Ink.toArgb()
            // The ayah being played, shaded behind its words line by line.
            if (playing != null) {
                for (row in geo.rows) {
                    val mine = row.words.filter { it.word.surah == playing.surah && it.word.ayah == playing.ayah }
                    if (mine.isEmpty()) continue
                    val l = mine.minOf { it.left } - geo.textSize * 0.08f
                    val r = mine.maxOf { it.left + it.width } + geo.textSize * 0.08f
                    drawRoundRect(Palette.GreenTint, Offset(l, row.top + row.height * 0.06f), Size(r - l, row.height * 0.88f), CornerRadius(geo.textSize * 0.2f))
                }
            }
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                for (row in geo.rows) {
                    when (val line = row.line) {
                        is MushafLayout.Line.Text -> for (p in row.words) {
                            ink.color = (if (p.word.marker) Palette.Marker else Palette.Ink).toArgb()
                            canvas.drawText(p.word.glyph, p.left, row.baseline, ink)
                        }
                        is MushafLayout.Line.SurahTitle -> drawTitle(canvas, title, line.surah, geo, row)
                        MushafLayout.Line.Basmala -> drawBasmala(canvas, title, geo, row)
                        MushafLayout.Line.Empty -> Unit
                        is MushafLayout.Line.RiwayaBasmala -> Unit
                    }
                }
            }
            }
        }
    }
}

/** Draws [text] centered on (cx, cy) by its ink bounds. */
internal fun drawCentered(canvas: android.graphics.Canvas, paint: Paint, text: String, cx: Float, cy: Float) {
    val b = Rect()
    paint.getTextBounds(text, 0, text.length, b)
    canvas.drawText(text, cx - b.exactCenterX(), cy - b.exactCenterY(), paint)
}

/** The surah title: the ornamented frame across the line, the surah's name inside it, as printed. */
internal fun drawTitle(canvas: android.graphics.Canvas, paint: Paint, surah: Int, geo: PageGeometry, row: PlacedRow) {
    val frame = MushafLayout.TITLE_FRAME.toString()
    paint.textSize = 100f
    val b = Rect()
    paint.getTextBounds(frame, 0, frame.length, b)
    if (b.width() == 0 || b.height() == 0) return
    val size = minOf(geo.width * 0.98f / b.width(), row.height * 0.92f / b.height()) * 100f
    val cx = geo.left + geo.width / 2f
    val cy = row.top + row.height / 2f
    paint.textSize = size
    paint.color = Palette.Frame.toArgb()
    drawCentered(canvas, paint, frame, cx, cy)
    paint.textSize = size * 0.67f
    paint.color = Palette.Ink.toArgb()
    drawCentered(canvas, paint, MushafLayout.surahNameGlyph(surah).toString(), cx, cy)
}

/** The basmala in the King Fahd Complex calligraphy, its four words right to left in the middle of the line. */
internal fun drawBasmala(canvas: android.graphics.Canvas, paint: Paint, geo: PageGeometry, row: PlacedRow) {
    val words = MushafLayout.BASMALA.map { it.toString() }
    paint.textSize = 100f
    paint.color = Palette.Ink.toArgb()
    val gap = 15f
    val total = words.sumOf { paint.measureText(it).toDouble() }.toFloat() + gap * (words.size - 1)
    var top = 0
    var bottom = 0
    val b = Rect()
    for (word in words) {
        paint.getTextBounds(word, 0, word.length, b)
        top = minOf(top, b.top)
        bottom = maxOf(bottom, b.bottom)
    }
    val inkH = (bottom - top).coerceAtLeast(1)
    val scale = minOf(geo.width * 0.62f / total, row.height * 0.85f / inkH, geo.textSize * 1.25f / 100f)
    paint.textSize = 100f * scale
    val baseline = row.top + row.height / 2f - (top + bottom) / 2f * scale
    var x = geo.left + geo.width / 2f + total * scale / 2f
    for (word in words) {
        val wd = paint.measureText(word)
        x -= wd
        canvas.drawText(word, x, baseline, paint)
        x -= gap * scale
    }
}

/** The page's ayahs in the app's font, fitted to the space: shown while the page's Mushaf font isn't on the phone. */
@Composable
private fun ReflowText(quran: Quran, page: Int, playing: AyahRef?, onTap: (AyahRef) -> Unit) {
    val ayahs = remember(page) { Mushaf.ayahsOn(quran, page) }
    val measurer = rememberTextMeasurer()
    val hold by rememberUpdatedState(LocalAyahHold.current)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    // The Mushaf's pause marks (waqf signs, the sakta and the sajda sign); the page waits for them so it is fitted once.
    val context = LocalContext.current
    val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
    val loaded = marks ?: return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val night = LocalNightPage.current
        val layout = remember(page, w, h, night, loaded) { fitPage(quran, ayahs, loaded, measurer, density, w, h, night) }
        val playRange = playing?.let { ref -> layout.layoutInput.text.getStringAnnotations(AYAH_TAG, 0, layout.layoutInput.text.length).firstOrNull { it.item == "${ref.surah}:${ref.ayah}" } }
        val highlight = remember(layout, playRange) { playRange?.let { layout.getPathForRange(it.start, it.end) } }
        val top = ((h - layout.size.height) / 2f).coerceAtLeast(0f)
        Canvas(
            Modifier.fillMaxSize().pointerInput(layout) {
                fun ayahAt(pos: Offset): AyahRef? {
                    val offset = layout.getOffsetForPosition(Offset(pos.x, pos.y - top))
                    return layout.layoutInput.text.getStringAnnotations(AYAH_TAG, offset, offset).firstOrNull()?.let { a ->
                        val (s, n) = a.item.split(':').map { it.toInt() }
                        AyahRef(s, n)
                    }
                }
                detectTapGestures(
                    onLongPress = { pos ->
                        val h = hold ?: return@detectTapGestures
                        ayahAt(pos)?.let { haptic.performHapticFeedback(HapticFeedbackType.LongPress); h(it) }
                    },
                    onTap = { pos -> ayahAt(pos)?.let(onTap) },
                )
            },
        ) {
            translate(0f, top) {
                highlight?.let { drawPath(it, Palette.GreenTint) }
                drawText(layout)
            }
        }
    }
}

/** Lays the page out at the largest font size that fits [w] × [h] pixels. */
private fun fitPage(
    quran: Quran,
    ayahs: List<Ayah>,
    marks: Map<Long, Map<Int, String>>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    density: androidx.compose.ui.unit.Density,
    w: Int,
    h: Int,
    night: Boolean,
): TextLayoutResult {
    val style = QuranStyle.copy(textDirection = TextDirection.Rtl, textAlign = TextAlign.Justify, color = Palette.page(night) { Palette.Ink })
    fun measure(size: Float): TextLayoutResult =
        measurer.measure(pageText(quran, ayahs, marks, size), style.copy(fontSize = size.sp, lineHeight = (size * 1.9f).sp), constraints = Constraints(maxWidth = w.coerceAtLeast(1)), density = density)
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
private fun pageText(quran: Quran, ayahs: List<Ayah>, marks: Map<Long, Map<Int, String>>, size: Float): AnnotatedString = buildAnnotatedString {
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
        append(AyahText.text(a, marks))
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
