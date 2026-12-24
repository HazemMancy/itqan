package com.hazem.itqan.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.mushaf.MushafFonts
import com.hazem.itqan.mushaf.MushafLayout
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.recite.WordPos
import com.hazem.itqan.ui.theme.LocalNightPage
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Everything the recitation shows on the Mushaf page, word by word. Word positions are the app's text words
 * ([WordPos.word]); a Mushaf word that stands for two text words (37:130) takes the marks of both.
 */
class PageMarks(
    val passage: Passage,
    val hide: Boolean,
    val listening: Boolean,
    val current: WordPos?,
    val recited: Set<WordPos>,
    val mistakes: Set<WordPos>,
    /** Ayahs of the passage recited without a mistake. */
    val clean: Set<Int>,
    /** Hide mode: ayahs of the passage uncovered (recited from memory). */
    val shown: Set<Int>,
    /** Hide mode: the next ayah due, drawn as the dashed box to fill. */
    val next: Int?,
    /** Hide mode: how many words of the next ayah a hint shows, or null without a hint. */
    val hintUpTo: Int?,
    val playing: AyahRef?,
    /** The newest mistake's word and how strongly it flashes (1 to 0). */
    val flashAt: WordPos?,
    val flash: Float,
    /** Words whose only mistake is a haraka: violet instead of red. */
    val haraka: Set<WordPos> = emptySet(),
    /** Words the fast tashkeel check flagged, still waiting for the accurate check: a light dashed violet line. */
    val suspects: Set<WordPos> = emptySet(),
    /** Tapping a marked mistake (not a covered one) opens its explanation. */
    val onMistakeTap: ((WordPos) -> Unit)? = null,
    /**
     * Free recitation: every ayah on the page belongs to the take, covered as in Hide mode until it is recited; a word
     * shows once it is heard (or marked as a mistake), and [freeClean] holds the ayahs recited without a mistake.
     */
    val free: Boolean = false,
    val freeClean: Set<AyahRef> = emptySet(),
)

/** The pages (or two-page spreads) a passage spans, in order: each entry is a list of page numbers, right page first. */
fun passageUnits(passage: Passage, twoPages: Boolean): List<List<Int>> {
    val first = Mushaf.pageOf(passage.surah, passage.fromAyah)
    val last = Mushaf.pageOf(passage.surah, passage.toAyah)
    return if (twoPages) {
        ((first - 1) / 2..(last - 1) / 2).map { i -> listOf(2 * i + 1, 2 * i + 2).filter { it <= Mushaf.PAGES } }
    } else (first..last).map { listOf(it) }
}

/** The page chips of a surah: one per page, or one per two-page spread, with the surah's ayahs on it as the passage. */
fun surahUnits(quran: Quran, surah: Int, twoPages: Boolean): List<Pair<List<Int>, Passage>> {
    val ayahs = quran.ayahsOf(surah)
    val all = passageUnits(Passage(surah, 1, ayahs.size), twoPages)
    return all.mapNotNull { pages ->
        val on = ayahs.filter { Mushaf.pageOf(surah, it.number) in pages }
        if (on.isEmpty()) null else pages to Passage(surah, on.first().number, on.last().number)
    }
}

/** Every page of the Mushaf in order, or every two-page spread: the pages the recitation can be turned to. */
fun allUnits(twoPages: Boolean): List<List<Int>> =
    if (twoPages) (0 until (Mushaf.PAGES + 1) / 2).map { i -> listOf(2 * i + 1, 2 * i + 2).filter { it <= Mushaf.PAGES } }
    else (1..Mushaf.PAGES).map { listOf(it) }

/** The index in [allUnits] of the page or spread that holds [page]. */
fun unitOf(page: Int, twoPages: Boolean): Int = if (twoPages) (page - 1) / 2 else page - 1

/** What to recite on [pages] (a page or a spread): the ayahs there of the first surah on them. */
fun portionOn(quran: Quran, pages: List<Int>): Passage? {
    val ayahs = pages.sorted().flatMap { Mushaf.ayahsOn(quran, it) }
    val first = ayahs.firstOrNull() ?: return null
    val same = ayahs.takeWhile { it.surah == first.surah }
    return Passage(first.surah, first.number, same.last().number)
}

/**
 * Where a take goes on to once [p] is recited: the rest of the page (or spread) the next ayah is on, within its surah,
 * so a surah that ends mid-page goes on with the next surah on the same page. Null after the Quran's last ayah.
 */
fun nextPortion(quran: Quran, p: Passage, twoPages: Boolean): Passage? {
    val (s, a) = when {
        p.toAyah < quran.surah(p.surah).ayahCount -> p.surah to p.toAyah + 1
        p.surah < 114 -> p.surah + 1 to 1
        else -> return null
    }
    val unit = allUnits(twoPages)[unitOf(Mushaf.pageOf(s, a), twoPages)]
    val last = quran.ayahsOf(s).last { Mushaf.pageOf(s, it.number) in unit }.number
    return Passage(s, a, last)
}

/**
 * Gets the passage's pages ready to show on the Mushaf: the layout of the pages (the font is inside the app). False only
 * when the layout can't be read, so the recitation shows the plain text.
 */
suspend fun preparePages(context: Context, @Suppress("UNUSED_PARAMETER") passage: Passage, @Suppress("UNUSED_PARAMETER") twoPages: Boolean): Boolean =
    withContext(Dispatchers.IO) { runCatching { MushafLayout.pages(context) }.isSuccess }

/**
 * The recitation on the Mushaf itself: the passage's page in portrait, or two facing pages in landscape and on a
 * tablet, exactly as printed, with the words lit up as they are recited. It turns to the page of [focusAyah] by
 * itself. Words outside the passage are dimmed. With [fitWidth] (landscape) the pages fill their width and scroll
 * down by themselves to follow the reciter.
 */
@Composable
fun RecitePages(
    passage: Passage,
    marks: PageMarks,
    twoPages: Boolean,
    focusAyah: Int?,
    modifier: Modifier = Modifier,
    fitWidth: Boolean = false,
    onSwipe: ((List<Int>) -> Unit)? = null,
) {
    // The whole Mushaf, so the reader can turn to any page by swiping, as in the reading view.
    val units = remember(twoPages) { allUnits(twoPages) }
    val start = unitOf(Mushaf.pageOf(passage.surah, focusAyah ?: passage.fromAyah), twoPages)
    val pager = key(twoPages) { rememberPagerState(initialPage = start) { units.size } }
    LaunchedEffect(focusAyah, passage, twoPages) {
        val i = unitOf(Mushaf.pageOf(passage.surah, focusAyah ?: passage.fromAyah), twoPages)
        if (i != pager.currentPage && !pager.isScrollInProgress) pager.animateScrollToPage(i)
    }
    // A page turned by hand becomes what is recited (only between takes: while listening the page follows the reader).
    val swipe by rememberUpdatedState(onSwipe)
    val own by rememberUpdatedState(passageUnits(passage, twoPages))
    LaunchedEffect(pager, twoPages) {
        snapshotFlow { pager.settledPage }.collect { i ->
            val pages = units.getOrNull(i) ?: return@collect
            if (pages !in own) swipe?.invoke(pages)
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        HorizontalPager(pager, modifier = modifier, beyondViewportPageCount = 1, userScrollEnabled = !marks.listening) { i ->
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val pages = units[i]
                if (fitWidth && pages.size == 2) {
                    Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalAlignment = Alignment.Top) {
                        RecitePage(pages[1], marks, Modifier.weight(1f), fitWidth = true)
                        Spacer(Modifier.width(6.dp))
                        RecitePage(pages[0], marks, Modifier.weight(1f), fitWidth = true)
                    }
                } else if (fitWidth) {
                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                        RecitePage(pages[0], marks, Modifier.widthIn(max = 640.dp).fillMaxWidth(), fitWidth = true)
                    }
                } else if (pages.size == 2) {
                    // Right page first: it is the odd one, as in a printed Mushaf.
                    Row(Modifier.fillMaxSize()) {
                        RecitePage(pages[1], marks, Modifier.weight(1f))
                        Spacer(Modifier.width(2.dp).fillMaxHeight().background(Palette.Line))
                        RecitePage(pages[0], marks, Modifier.weight(1f))
                    }
                } else {
                    RecitePage(pages[0], marks, Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun RecitePage(page: Int, marks: PageMarks, modifier: Modifier, fitWidth: Boolean = false) {
    val context = LocalContext.current
    val night = LocalNightPage.current
    val layout by produceState(MushafLayout.loaded()) { value = runCatching { MushafLayout.pages(context) }.getOrNull() }
    val face: Typeface? = remember { MushafFonts.hafs(context) }
    Column(
        modifier.background(Palette.page(night) { Palette.Card }, RoundedCornerShape(16.dp))
            .border(1.dp, if (night) NightBorder else Palette.Line, RoundedCornerShape(16.dp)).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val pageLayout = layout?.getOrNull(page - 1)
        val f = face
        val ready = pageLayout != null && f != null
        Box(
            when {
                !fitWidth -> Modifier.weight(1f).fillMaxWidth()
                ready -> Modifier.fillMaxWidth()
                else -> Modifier.fillMaxWidth().aspectRatio(PAGE_ASPECT)
            },
        ) {
            if (pageLayout != null && f != null) {
                MarkedPage(pageLayout, f, marks, fitWidth)
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Palette.GreenText, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            }
        }
        Text(num(page), style = MaterialTheme.typography.labelMedium, color = Palette.page(night) { Palette.PageLabel })
    }
}

private val MistakeRed get() = Palette.Red
private val MistakeBg get() = Palette.RedBg

/** How a visible word of the passage is marked. [harakaOnly]: its mistake is a haraka, not a word. */
private class WordLook(val current: Boolean, val mistake: Boolean, val recited: Boolean, val flash: Boolean, val harakaOnly: Boolean, val suspect: Boolean = false) {
    val mistakeColor get() = if (harakaOnly) Palette.Haraka else MistakeRed
    val mistakeBg get() = if (harakaOnly) Palette.HarakaBg else MistakeBg
}

private fun PageMarks.look(w: MushafLayout.Word): WordLook {
    val positions = (w.first..w.last).map { WordPos(w.surah, w.ayah, it) }
    val wordMistake = positions.any { it in mistakes && it !in haraka }
    return WordLook(
        current = listening && current != null && current in positions,
        harakaOnly = !wordMistake && positions.any { it in haraka },
        mistake = positions.any { it in mistakes },
        recited = positions.last() in recited,
        flash = flash > 0f && flashAt != null && flashAt in positions,
        suspect = positions.any { it in suspects },
    )
}

private fun PageMarks.inPassage(w: MushafLayout.Word) = free || (w.surah == passage.surah && w.ayah in passage.fromAyah..passage.toAyah)

/** The ayah of [w] was recited without a mistake. */
private fun PageMarks.isClean(w: MushafLayout.Word) =
    if (free) AyahRef(w.surah, w.ayah) in freeClean else w.surah == passage.surah && w.ayah in clean

/**
 * Hide mode: a word of the passage still covered (ayah-end markers always show, so the reader knows where ayahs end).
 * Free recitation: a word not heard yet.
 */
private fun PageMarks.covered(w: MushafLayout.Word): Boolean {
    if (free) return !w.marker && (w.first..w.last).none { WordPos(w.surah, w.ayah, it).let { p -> p in recited || p in mistakes } }
    if (!hide || w.marker || !inPassage(w) || w.ayah in shown) return false
    val hint = hintUpTo
    return !(w.ayah == next && hint != null && w.last <= hint)
}

/** The line to keep in view on a tall page: the word being recited, else the covered ayah due next, else the one playing. */
private fun PageMarks.focusRow(geo: PageGeometry): Int? {
    val cur = current
    val at = when {
        listening && cur != null -> geo.rows.indexOfFirst { r -> r.words.any { it.word.surah == cur.surah && it.word.ayah == cur.ayah && it.word.covers(cur.word) } }
            .takeIf { it >= 0 } ?: geo.rows.indexOfFirst { r -> r.words.any { it.word.surah == cur.surah && it.word.ayah == cur.ayah } }
        hide && next != null -> geo.rows.indexOfFirst { r -> r.words.any { it.word.surah == passage.surah && it.word.ayah == next } }
        else -> playing?.let { p -> geo.rows.indexOfFirst { r -> r.words.any { it.word.surah == p.surah && it.word.ayah == p.ayah } } } ?: -1
    }
    return at.takeIf { it >= 0 }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarkedPage(page: MushafLayout.Page, face: Typeface, marks: PageMarks, fitWidth: Boolean) {
    val context = LocalContext.current
    val night = LocalNightPage.current
    val density = LocalDensity.current
    val titles = remember { MushafFonts.titles(context) }
    BoxWithConstraints(if (fitWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = if (fitWidth) 0f else constraints.maxHeight.toFloat()
        val geo = remember(page, face, w, h, fitWidth) { layoutPage(page, face, w, h, fitWidth) }
        val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
        val title = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = titles } }
        // A tall page scrolls by itself to keep the reciter's line, and a few lines after it, in view.
        val requester = remember { BringIntoViewRequester() }
        val focus = if (fitWidth) marks.focusRow(geo) else null
        LaunchedEffect(focus, geo) { focus?.let { requester.bringIntoView(geo.focusRect(it, w)) } }
        Canvas(
            (if (fitWidth) Modifier.fillMaxWidth().height(with(density) { geo.height.toDp() }) else Modifier.fillMaxSize())
                .bringIntoViewRequester(requester)
                .pointerInput(geo, marks.onMistakeTap) {
                    val tap = marks.onMistakeTap ?: return@pointerInput
                    detectTapGestures { pos -> marks.mistakeAt(geo, pos.x, pos.y)?.let(tap) }
                },
        ) {
            Palette.page(night) {
            ink.typeface = face
            ink.textSize = geo.textSize
            val pad = geo.textSize * 0.08f
            val radius = CornerRadius(geo.textSize * 0.2f)
            // Backgrounds by ayah, line by line: the ayah being played, ayahs recited cleanly, covered ayahs.
            for (row in geo.rows) {
                for (ws in runs(row.words)) {
                    val l = ws.minOf { it.left } - pad
                    val r = ws.maxOf { it.left + it.width } + pad
                    val top = row.top + row.height * 0.06f
                    val height = row.height * 0.88f
                    val word = ws.first().word
                    val ayah = word.ayah
                    val inPassage = marks.inPassage(word)
                    val tinted = marks.playing == AyahRef(word.surah, ayah) ||
                        (inPassage && marks.isClean(word) && (marks.free || !marks.hide || ayah in marks.shown))
                    if (tinted) drawRoundRect(Palette.GreenTint, Offset(l, top), Size(r - l, height), radius)
                    // Covered words: one box per line, the next ayah due in gold with a dashed edge.
                    val hidden = ws.filter { marks.covered(it.word) }
                    if (hidden.isNotEmpty()) {
                        val hl = hidden.minOf { it.left } - pad
                        val hr = hidden.maxOf { it.left + it.width } + pad
                        val ht = row.top + row.height * 0.14f
                        val hh = row.height * 0.72f
                        if (ayah == marks.next) {
                            drawRoundRect(Palette.NextBg, Offset(hl, ht), Size(hr - hl, hh), radius)
                            drawRoundRect(
                                Palette.Gold, Offset(hl, ht), Size(hr - hl, hh), radius,
                                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                            )
                        } else {
                            drawRoundRect(Palette.Line, Offset(hl, ht), Size(hr - hl, hh), radius)
                        }
                    }
                }
            }
            // Word backgrounds: the current word in soft gold, a mistake in pale red with a brief red flash.
            for (row in geo.rows) for (p in row.words) {
                if (p.word.marker || !marks.inPassage(p.word) || marks.covered(p.word)) continue
                val look = marks.look(p.word)
                val top = row.top + row.height * 0.1f
                val height = row.height * 0.8f
                val bg = when {
                    look.current -> Palette.SoftGold
                    look.mistake -> look.mistakeBg
                    else -> null
                }
                if (bg != null) drawRoundRect(bg, Offset(p.left - pad, top), Size(p.width + 2 * pad, height), radius)
                if (look.flash) drawRoundRect(look.mistakeColor.copy(alpha = 0.55f * marks.flash), Offset(p.left - pad, top), Size(p.width + 2 * pad, height), radius)
            }
            drawIntoCanvas { c ->
                val canvas = c.nativeCanvas
                for (row in geo.rows) {
                    when (val line = row.line) {
                        is MushafLayout.Line.Text -> for (p in row.words) {
                            val word = p.word
                            if (marks.covered(word)) continue
                            ink.color = when {
                                !marks.inPassage(word) -> Palette.Ink.copy(alpha = 0.3f).toArgb()
                                word.marker -> (if (marks.isClean(word)) Palette.GreenText else Palette.Marker).toArgb()
                                marks.hide && word.ayah == marks.next && word.ayah !in marks.shown -> Palette.GoldText.toArgb()
                                else -> marks.look(word).let { look ->
                                    when {
                                        look.mistake -> look.mistakeColor
                                        look.recited -> Palette.GreenText
                                        else -> Palette.Ink
                                    }
                                }.toArgb()
                            }
                            canvas.drawText(word.glyph, p.left, row.baseline, ink)
                        }
                        is MushafLayout.Line.SurahTitle -> drawTitle(canvas, title, line.surah, geo, row)
                        MushafLayout.Line.Basmala -> drawBasmala(canvas, title, geo, row)
                        MushafLayout.Line.Empty -> Unit
                        is MushafLayout.Line.RiwayaBasmala -> Unit
                    }
                }
            }
            // Under the words: a red line under a mistake, a dashed violet line under a word waiting for the accurate check.
            for (row in geo.rows) for (p in row.words) {
                if (p.word.marker || !marks.inPassage(p.word) || marks.covered(p.word)) continue
                val look = marks.look(p.word)
                val y = row.top + row.height * 0.9f
                if (look.mistake) {
                    drawLine(look.mistakeColor, Offset(p.left, y), Offset(p.left + p.width, y), strokeWidth = 2.5.dp.toPx())
                } else if (look.suspect) {
                    drawLine(
                        Palette.Haraka.copy(alpha = 0.6f), Offset(p.left, y), Offset(p.left + p.width, y), strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    )
                }
            }
            }
        }
    }
}

/** The mistake under (x, y) on the page, if a marked, uncovered word is there (with a little slack around it). */
private fun PageMarks.mistakeAt(geo: PageGeometry, x: Float, y: Float): WordPos? {
    val slack = geo.textSize * 0.15f
    for (row in geo.rows) {
        if (y < row.top || y > row.top + row.height) continue
        for (p in row.words) {
            if (x < p.left - slack || x > p.left + p.width + slack) continue
            val w = p.word
            if (w.marker || !inPassage(w) || covered(w)) continue
            return (w.first..w.last).map { WordPos(w.surah, w.ayah, it) }.firstOrNull { it in mistakes }
        }
    }
    return null
}

/** A line's words split into runs of one ayah each, in order. */
private fun runs(words: List<Placed>): List<List<Placed>> {
    val out = ArrayList<MutableList<Placed>>()
    for (p in words) {
        val last = out.lastOrNull()?.last()?.word
        if (last != null && last.surah == p.word.surah && last.ayah == p.word.ayah) out.last().add(p) else out += mutableListOf(p)
    }
    return out
}
