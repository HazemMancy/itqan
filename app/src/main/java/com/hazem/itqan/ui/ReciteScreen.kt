package com.hazem.itqan.ui

import com.hazem.itqan.data.AyahText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import android.content.res.Configuration
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import com.hazem.itqan.mushaf.MushafLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.harakat.Harakat
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.recite.HARAKA
import com.hazem.itqan.recite.TAJWEED
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.ReciteModels
import com.hazem.itqan.recite.Mistake
import com.hazem.itqan.recite.Phase
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.recite.ReciteMode
import com.hazem.itqan.recite.ReciteUi
import com.hazem.itqan.recite.ReciteViewModel
import com.hazem.itqan.recite.WordPos
import com.hazem.itqan.recite.ayahRef
import com.hazem.itqan.ui.theme.LocalNightPage
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle

private val MistakeRed get() = Palette.Red
private val MistakeBg get() = Palette.RedBg
private const val WORD_FADE_MS = 180
/** How long the red flash on a newly caught mistake takes to fade. */
private const val FLASH_MS = 900
private const val FOLLOW_MS = 450
/** How long the short mistake note stays under the page before it hides by itself. */
private const val MISTAKE_NOTE_MS = 6_000L

@Composable
fun ReciteScreen(
    quran: Quran,
    store: Store,
    vm: ReciteViewModel,
    passage: Passage,
    mode: ReciteMode,
    onMode: (ReciteMode) -> Unit,
    onPassage: (Passage) -> Unit,
    reviewLeft: Int = 0,
    onReviewNext: (() -> Unit)? = null,
    onReviewEnd: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val engine by ReciteEngine.state.collectAsStateWithLifecycle()
    val data by store.data.collectAsStateWithLifecycle()
    // 1.17.0: Tilawa and the tashkeel/tajweed model are one set, always on, downloaded together at the first recitation.
    val modelsFlow = remember { ReciteModels.state(context) }
    val models by modelsFlow.collectAsStateWithLifecycle(ReciteModels.State.Running(null))
    val noticeSeen = data.settings.aioNoticeSeen
    // The model's licence notice, before its first use; [noticeTapped]: opened by the reader's tap on Download.
    var notice by remember { mutableStateOf(false) }
    var noticeTapped by remember { mutableStateOf(false) }
    // After a failed download of the second model, the reader may recite now with Tilawa alone, said on screen.
    var withoutAio by remember { mutableStateOf(false) }
    val canRecite = engine == EngineState.Ready && ((models == ReciteModels.State.Ready && noticeSeen) || withoutAio)
    val fontScale = data.settings.fontScale
    var pickSurah by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    var listen by remember { mutableStateOf(false) }
    // The mistake whose explanation is open, by its word (tapped on the page or in the text).
    var explain by remember { mutableStateOf<WordPos?>(null) }
    // The mistake whose short note under the page was closed, by hand or after a few seconds.
    var closedNote by remember { mutableStateOf<String?>(null) }
    val playing = playingAyah()
    val free = mode == ReciteMode.FREE
    val hide = mode == ReciteMode.HIDE

    LaunchedEffect(passage, mode) { vm.setPassage(passage, mode) }
    val config0 = LocalConfiguration.current
    val twoPages0 = data.settings.mushafTwoPages && wideScreen(config0)
    // At a page's last ayah the take goes on to the next page by itself (not in a review round, which has its own order).
    SideEffect {
        vm.nextPassage = if (onReviewNext == null && data.settings.reciteContinue) { p -> nextPortion(quran, p, twoPages0) } else null
    }
    // The take moved on to the next page: the screen follows it.
    LaunchedEffect(ui.pagesDone, ui.passage) {
        val now = vm.ui.value
        val p = now.passage
        if (now.pagesDone > 0 && p != null && p != passage && !free) onPassage(p)
    }
    LaunchedEffect(Unit) {
        com.hazem.itqan.harakat.HarakatModel.refresh(context)
        if (ReciteEngine.isDownloaded(context)) ReciteEngine.load(context)
    }
    // The notice first, once; then what is missing downloads by itself on Wi-Fi, and waits for a tap on mobile data.
    LaunchedEffect(noticeSeen, models is ReciteModels.State.Missing) {
        val m = models
        if (!noticeSeen) {
            if (!withoutAio) notice = true
        } else if (m is ReciteModels.State.Missing && (m.mb == 0 || !ReciteModels.metered(context))) {
            ReciteModels.start(context)
        }
    }
    if (notice) {
        HarakatNoticeDialog(
            onOk = {
                notice = false
                store.updateSettings(now = true) { it.copy(aioNoticeSeen = true) }
                if (noticeTapped || !ReciteModels.metered(context) || ReciteModels.missingMb(context) == 0) ReciteModels.start(context)
                noticeTapped = false
            },
            onLater = { notice = false; noticeTapped = false },
        )
    }
    // Keep the screen on while listening, so a long recitation isn't cut off by the screen timeout.
    DisposableEffect(ui.listening) {
        view.keepScreenOn = ui.listening
        onDispose { view.keepScreenOn = false }
    }
    // Playback belongs to this screen: it stops when the reader leaves.
    DisposableEffect(Unit) { onDispose { AyahPlayer.stop() } }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.start() else micDenied = true
    }
    fun withMic(action: () -> Unit) {
        AyahPlayer.stop() // the microphone shouldn't hear the reciter
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) action()
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val ayahs = quran.ayahs(passage)
    val surah = quran.surah(passage.surah)
    val config = LocalConfiguration.current
    val twoPages = data.settings.mushafTwoPages && wideScreen(config)
    // The surah's pages (or two-page spreads) to recite, page by page as in the Mushaf.
    val units = remember(passage.surah, twoPages) { surahUnits(quran, passage.surah, twoPages) }
    // Recitation shows the Mushaf page itself once the pages' layout is read (at once after the app's first opening).
    val quickReady = remember(passage, twoPages) { MushafLayout.loaded() != null }
    val pagesReady by produceState(quickReady, passage, twoPages) { if (!value) value = preparePages(context, passage, twoPages) }
    val busy = ui.listening || ui.phase == Phase.FINISHING

    // The Mushaf text, one item per ayah, scrolling with the reader.
    val list = rememberLazyListState()
    val reached = vm.reachedAyahs(ui)
    val style = QuranStyle.copy(fontSize = QuranStyle.fontSize * fontScale, lineHeight = QuranStyle.lineHeight * fontScale)
    val mistakes = ui.mistakeWords
    val freeItems = remember(ui.heardAyahs) { freeEntries(ui.heardAyahs) }
    // The item the reader is on: the ayah being recited, else the next one due. Item 0 is the surah title.
    val focus: Int? = if (free) {
        freeItems.lastIndex.takeIf { it >= 0 }
    } else {
        val at = ui.current?.takeIf { passage.contains(it.surah, it.ayah) }?.ayah ?: if (ui.listening) vm.nextAyah(ui) else null
        at?.let { it - passage.fromAyah + 1 }
    }
    LaunchedEffect(focus) { if (focus != null) list.follow(focus) }
    // The newest mistake flashes red on its word for a moment.
    val lastMistake = ui.mistakes.lastOrNull()
    val flash = remember { Animatable(0f) }
    LaunchedEffect(lastMistake?.id) {
        if (lastMistake != null) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(FLASH_MS))
        }
    }

    // Free recitation shows the Mushaf page of the ayah being recited (or the last one recognised), covered as in Hide
    // mode until each word is heard; before the first ayah is recognised it shows the plain note.
    val freeAt: WordPos? = if (free) ui.current ?: ui.heardAyahs.lastOrNull()?.let { WordPos(it.surah, it.ayah, 1) } else null
    val onPages = pagesReady && (!free || freeAt != null)
    // In landscape the Mushaf takes the screen's height, with the controls in a column beside it.
    // (Free recitation takes this layout from the start, so it doesn't change when the first ayah is recognised.)
    val side = pagesReady && config.orientation == Configuration.ORIENTATION_LANDSCAPE
    // There the pages fill their width and scroll with the reciter, and the control column can fold away to a thin strip.
    val fit = side && data.settings.mushafFitWidth
    var panelHidden by rememberSaveable { mutableStateOf(false) }
    // Beside two large pages the full column leaves them little room, so it folds while the reader recites and opens
    // again when they stop, with the session's result. They can still open or fold it themselves.
    LaunchedEffect(ui.listening, fit) { if (fit) panelHidden = ui.listening }
    // On a narrow phone, or with large system text, the mode switch leaves the title too little room ("Recite" broke over
    // two lines on a 360 dp phone and with text at 130%), so it gets its own row.
    val narrow = !side && LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 400f
    val header: @Composable () -> Unit = {
        // Header: title, mode switch, surah picker and portions.
        Column(
            Modifier.padding(horizontal = if (side) 12.dp else 16.dp, vertical = if (side) 6.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (side) 8.dp else 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
                }
                Text(
                    stringResource(
                        when (mode) {
                            ReciteMode.SHOW -> R.string.recite_title
                            ReciteMode.HIDE -> R.string.hide_title
                            ReciteMode.FREE -> R.string.free_title
                        },
                    ),
                    style = if (side) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = if (side) 2 else Int.MAX_VALUE,
                )
                if (!free && !side) {
                    IconButton(onClick = { listen = true }, enabled = !busy) {
                        Icon(ItqanIcons.Headphones, contentDescription = stringResource(R.string.listen), tint = if (busy) Palette.Muted else Palette.GreenText)
                    }
                }
                if (side) {
                    IconButton(onClick = { panelHidden = true }) {
                        Icon(ItqanIcons.ChevronEnd, contentDescription = stringResource(R.string.recite_hide_panel), tint = Palette.Muted)
                    }
                } else if (!narrow) ModeSwitch(mode, enabled = !busy, onChange = onMode)
            }
            // Beside the pages the column is 280 dp: the tools get their own row, so the title keeps its width (with all
            // of them in the title row it was squeezed to one letter a line).
            if (side) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!free) {
                        IconButton(onClick = { listen = true }, enabled = !busy) {
                            Icon(ItqanIcons.Headphones, contentDescription = stringResource(R.string.listen), tint = if (busy) Palette.Muted else Palette.GreenText)
                        }
                    }
                    FitToggle(fit) { on -> store.updateSettings { it.copy(mushafFitWidth = on) } }
                    NightToggle(data.settings.mushafNight) { on -> store.updateSettings { it.copy(mushafNight = on) } }
                }
            }
            // The narrow column beside the pages has no room for the switch in the title row.
            if (side || narrow) ModeSwitch(mode, enabled = !busy, onChange = onMode)
            // While the reader recites, the surah choice, the pages and the review row can't be used, so on a phone they fold
            // away and give their room to the page; they come back when the reader stops.
            val folded = busy && !side
            if (onReviewNext != null && onReviewEnd != null && !free && !folded) {
                Row(
                    Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.review_queue, num(reviewLeft)), style = MaterialTheme.typography.bodyMedium, color = Palette.GoldText, modifier = Modifier.weight(1f))
                    if (reviewLeft > 0) TextButton(onClick = onReviewNext, enabled = !busy) { Text(stringResource(R.string.review_next), color = Palette.GreenText) }
                    TextButton(onClick = onReviewEnd, enabled = !busy) { Text(stringResource(R.string.review_end), color = Palette.Muted) }
                }
            }
            if (!free && !folded) {
                Row(
                    Modifier
                        .background(Palette.Card, RoundedCornerShape(14.dp))
                        .border(1.dp, Palette.Line, RoundedCornerShape(14.dp))
                        .clickable(enabled = !busy) { pickSurah = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.surah_name, surahLabel(surah)), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.size(6.dp))
                    Icon(ItqanIcons.Expand, contentDescription = stringResource(R.string.choose_surah), tint = Palette.Muted, modifier = Modifier.size(20.dp))
                }
                if (units.size > 1) {
                    val chipList = rememberLazyListState()
                    val selectedIndex = units.indexOfFirst { it.second == passage }
                    LaunchedEffect(selectedIndex) { if (selectedIndex >= 0) chipList.animateScrollToItem(selectedIndex) }
                    LazyRow(state = chipList, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(units) { (pages, p) ->
                            val selected = p == passage
                            Box(
                                Modifier
                                    .background(if (selected) Palette.Green else Palette.Card, RoundedCornerShape(50))
                                    .border(1.dp, if (selected) Palette.Green else Palette.Line, RoundedCornerShape(50))
                                    .clickable(enabled = !busy) { onPassage(p) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    if (pages.size == 2) stringResource(R.string.recite_spread_chip, num(pages[0]), num(pages[1]))
                                    else stringResource(R.string.recite_page_chip, num(pages[0])),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else Palette.Ink,
                                )
                            }
                        }
                    }
                }
            } else if (free && !folded) {
                Text(stringResource(R.string.free_intro), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
    val tools: @Composable () -> Unit = {
        ListenBar(quran, store, showSurah = false, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        if (!free && canRecite) HarakatStatus(ui, busy, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        if (ui.accurateOn && busy && !free) AccurateLive(ui, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
    }
    val body: @Composable (Modifier) -> Unit = { bodyModifier ->
        if (free && onPages && freeAt != null) {
            val marks = PageMarks(
                passage = Passage(freeAt.surah, freeAt.ayah, freeAt.ayah),
                hide = false,
                listening = ui.listening,
                current = ui.current,
                recited = ui.recited,
                mistakes = mistakes,
                clean = emptySet(),
                shown = emptySet(),
                next = null,
                hintUpTo = null,
                playing = playing,
                flashAt = lastMistake?.at,
                flash = flash.value,
                haraka = ui.harakaWords,
                suspects = ui.suspects,
                onMistakeTap = { explain = it },
                free = true,
                freeClean = ui.heardAyahs.filter { r ->
                    val n = runCatching { quran.ayah(r.surah, r.ayah).words.size }.getOrDefault(0)
                    n > 0 && WordPos(r.surah, r.ayah, n) in ui.recited && r !in ui.flaggedAyahs
                }.toSet(),
            )
            CompositionLocalProvider(LocalNightPage provides data.settings.mushafNight) {
                RecitePages(
                    Passage(freeAt.surah, freeAt.ayah, freeAt.ayah), marks, twoPages, freeAt.ayah,
                    bodyModifier.padding(horizontal = if (side) (if (twoPages) 8.dp else 12.dp) else 4.dp),
                    fitWidth = fit,
                    onSwipe = null,
                )
            }
        } else if (!free && pagesReady) {
            val next = vm.nextAyah(ui)?.let { n -> ayahs.firstOrNull { it.number == n } }
            val marks = PageMarks(
                passage = passage,
                hide = hide,
                listening = ui.listening,
                current = ui.current,
                recited = ui.recited,
                mistakes = mistakes,
                clean = ayahs.filter { it.number in reached && AyahRef(it.surah, it.number) !in ui.flaggedAyahs }.map { it.number }.toSet(),
                shown = if (hide) {
                    ayahs.filter { a -> a.number in reached && ui.mistakes.none { it.errorClass == HARAKA && it.at.surah == a.surah && it.at.ayah == a.number } }.map { it.number }.toSet()
                } else emptySet(),
                next = next?.number,
                hintUpTo = if (ui.hint && next != null) {
                    ui.hintAt?.takeIf { it.surah == next.surah && it.ayah == next.number }?.word?.coerceIn(1, next.words.size) ?: 1
                } else null,
                playing = playing,
                flashAt = lastMistake?.at,
                flash = flash.value,
                haraka = ui.harakaWords,
                suspects = ui.suspects,
                onMistakeTap = { explain = it },
            )
            val focusAyah = if (ui.passage != passage) null
            else ui.current?.takeIf { passage.contains(it.surah, it.ayah) }?.ayah ?: if (ui.listening) vm.nextAyah(ui) else null
            CompositionLocalProvider(LocalNightPage provides data.settings.mushafNight) {
                RecitePages(
                    passage, marks, twoPages, focusAyah,
                    bodyModifier.padding(horizontal = if (side) (if (twoPages) 8.dp else 12.dp) else 4.dp),
                    fitWidth = fit,
                    onSwipe = if (onReviewNext == null) { pages -> if (!busy) portionOn(quran, pages)?.let(onPassage) } else null,
                )
            }
        } else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            LazyColumn(
                state = list,
                modifier = bodyModifier
                    .padding(horizontal = 16.dp)
                    .background(Palette.Card, RoundedCornerShape(22.dp))
                    .border(1.dp, Palette.Line, RoundedCornerShape(22.dp)),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (free) {
                    if (freeItems.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                stringResource(R.string.free_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.Muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            )
                        }
                    }
                    items(freeItems, key = { it.key }) { entry ->
                        when (entry) {
                            is FreeEntry.Title -> Text(
                                stringResource(R.string.surah_name, quran.surah(entry.surah).nameAr),
                                style = QuranStyle.copy(fontSize = 20.sp, color = Palette.GoldText, textAlign = TextAlign.Center),
                                modifier = Modifier.fillMaxWidth().animateItem(),
                            )
                            is FreeEntry.Verse -> {
                                val ref = entry.ref
                                val ayah = runCatching { quran.ayah(ref.surah, ref.ayah) }.getOrNull()
                                if (ayah != null) {
                                    val clean = WordPos(ref.surah, ref.ayah, ayah.words.size) in ui.recited && ref !in ui.flaggedAyahs
                                    AyahWords(ayah, ui, clean, mistakes, style, Modifier.animateItem(), onTap = { explain = it }, onlyHeard = true)
                                }
                            }
                        }
                    }
                } else {
                    item(key = "title") {
                        Column {
                            Text(
                                stringResource(R.string.surah_name, surah.nameAr),
                                style = QuranStyle.copy(fontSize = 22.sp, color = Palette.GoldText, textAlign = TextAlign.Center),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            HorizontalDivider(Modifier.padding(top = 8.dp), color = Palette.Line)
                        }
                    }
                    val next = vm.nextAyah(ui)
                    items(ayahs, key = { "${it.surah}:${it.number}" }) { ayah ->
                        val clean = ayah.number in reached && AyahRef(ayah.surah, ayah.number) !in ui.flaggedAyahs
                        // Hide mode keeps an ayah covered even after a mistake: the reader is only alerted and tries again.
                        // A haraka mistake is found once the ayah is over, so it covers a reached ayah again.
                        val shown = !hide || (ayah.number in reached && ui.mistakes.none { it.errorClass == HARAKA && it.at.surah == ayah.surah && it.at.ayah == ayah.number })
                        val heard = playing == AyahRef(ayah.surah, ayah.number)
                        Crossfade(
                            shown,
                            animationSpec = tween(250),
                            label = "ayah",
                            modifier = if (heard) Modifier.background(Palette.GreenTint, RoundedCornerShape(12.dp)) else Modifier,
                        ) { visible ->
                            if (visible) AyahWords(ayah, ui, clean, mistakes, style, onTap = { explain = it })
                            else HiddenAyah(ayah, isNext = ayah.number == next, hint = ui.hint, hintAt = ui.hintAt, style = style)
                        }
                    }
                }
            }
        }
    }
    explain?.let { at ->
        val list = ui.mistakes.filter { it.at == at }
        if (list.isEmpty()) {
            explain = null
        } else {
            MistakeDialog(
                quran, at, list, ui.listening, data.settings.reciter,
                retryLabel = if (free) stringResource(R.string.retry) else stringResource(R.string.retry_from, num(at.ayah)),
                onRetry = {
                    explain = null
                    withMic { vm.retryFrom(if (free) null else at.ayah) }
                },
                onDismiss = { explain = null },
            )
        }
    }
    val feedback: @Composable () -> Unit = {
        // Feedback, status and controls.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = if (side) 20.dp else 16.dp, vertical = if (side) 12.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (side) 10.dp else 6.dp),
        ) {
            when {
                canRecite -> {
                    val off = ui.offPassage
                    val newest = ui.mistakes.lastOrNull { !hide || it.errorClass != TAJWEED }          // tajweed isn't a failed try in Hide mode
                    // Outside Hide mode the note under the page hides by itself after a few seconds: the word stays
                    // coloured on the page, and tapping it explains the mistake.
                    LaunchedEffect(newest?.id, hide) {
                        if (newest != null && !hide) {
                            delay(MISTAKE_NOTE_MS)
                            closedNote = newest.id
                        }
                    }
                    val mistake = newest?.takeIf { it.id != closedNote }
                    // In Hide mode the words of a covered ayah stay hidden, so the colours there aren't explained. The
                    // legend shows once the short note is gone, so the two never take two rows together.
                    if (ui.mistakes.isNotEmpty() && mistake == null && ui.summary == null && !hide) MistakeLegend()
                    if (!free && off != null && ui.summary == null) {
                        OffPassageCard(quran, passage, off, onRetry = { withMic { vm.retryFrom(vm.nextAyah()) } })
                    } else if (mistake != null && ui.summary == null && hide) {
                        HiddenMistakeCard(
                            mistake, tries = ui.tries[mistake.at.ayahRef] ?: 1, hint = ui.hint,
                            onRetry = { withMic { vm.retryFrom(mistake.at.ayah) } }, onClose = { closedNote = mistake.id },
                        )
                    } else if (mistake != null && ui.summary == null) {
                        MistakeCard(
                            quran, mistake, free,
                            onRetry = { withMic { vm.retryFrom(if (free) null else mistake.at.ayah) } }, onClose = { closedNote = mistake.id },
                        )
                    }
                    ReadyControls(quran, ui, vm, mode, ayahs.size, compact = !side, onStart = { withMic { vm.start() } })
                }
                else -> ModelsCard(
                    if (models == ReciteModels.State.Ready && !noticeSeen) ReciteModels.State.Missing(0) else models,
                    noticeSeen,
                    onDownload = { if (!noticeSeen) { noticeTapped = true; notice = true } else ReciteModels.start(context) },
                    onWithout = { withoutAio = true },
                )
            }
        }
    }

    if (side) {
        Row(Modifier.fillMaxSize()) {
            body(Modifier.weight(1f).fillMaxHeight().padding(vertical = if (fit) 4.dp else 8.dp))
            if (panelHidden) {
                // Folded away: a thin strip with the microphone, listening, and the way back to the full controls.
                Column(
                    Modifier.width(64.dp).fillMaxHeight().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(onClick = { panelHidden = false }) {
                        Icon(ItqanIcons.ChevronStart, contentDescription = stringResource(R.string.recite_show_panel), tint = Palette.Muted)
                    }
                    IconButton(onClick = { listen = true }, enabled = !busy) {
                        Icon(ItqanIcons.Headphones, contentDescription = stringResource(R.string.listen), tint = if (busy) Palette.Muted else Palette.GreenText)
                    }
                    if (mode == ReciteMode.HIDE) {
                        IconButton(onClick = { vm.toggleHint() }, enabled = ui.listening) {
                            Icon(
                                if (ui.hint) ItqanIcons.Eye else ItqanIcons.Bulb,
                                contentDescription = stringResource(if (ui.hint) R.string.hide_again else R.string.hint),
                                tint = if (ui.listening) Palette.GoldText else Palette.Muted,
                            )
                        }
                    }
                    if (canRecite) {
                        val label = stringResource(if (ui.listening) R.string.stop_listening else R.string.start_listening)
                        Box(
                            Modifier
                                .size(52.dp)
                                .background(if (ui.listening) Palette.Gold else Palette.Green, CircleShape)
                                .clickable(enabled = ui.phase != Phase.FINISHING, onClickLabel = label) { if (ui.listening) vm.stop() else withMic { vm.start() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (ui.listening) ItqanIcons.Stop else ItqanIcons.Mic, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            } else {
                Column(Modifier.width(280.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    header()
                    tools()
                    feedback()
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            header()
            tools()
            body(Modifier.weight(1f).fillMaxWidth())
            feedback()
        }
    }

    if (pickSurah) {
        SurahPicker(quran, onDismiss = { pickSurah = false }) { s ->
            pickSurah = false
            onPassage(surahUnits(quran, s, twoPages).first().second)
        }
    }
    if (listen) {
        ListenDialog(quran, store, passage, onDismiss = { listen = false })
    }
    if (micDenied) {
        AlertDialog(
            onDismissRequest = { micDenied = false },
            confirmButton = { TextButton(onClick = { micDenied = false }) { Text(stringResource(R.string.ok)) } },
            text = { Text(stringResource(R.string.mic_denied)) },
        )
    }
}

@Composable
private fun ModeSwitch(mode: ReciteMode, enabled: Boolean, onChange: (ReciteMode) -> Unit) {
    Row(Modifier.background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
        listOf(ReciteMode.SHOW to R.string.mode_show, ReciteMode.HIDE to R.string.mode_hide, ReciteMode.FREE to R.string.mode_free).forEach { (value, label) ->
            val on = value == mode
            Box(
                Modifier
                    .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                    .clickable(enabled = enabled) { onChange(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink)
            }
        }
    }
}

/** One word, coloured by what was heard: green once recited, red with an underline on a mistake, gold behind the current word. */
@Composable
private fun Word(
    text: String, current: Boolean, recited: Boolean, mistake: Boolean, cleanAyah: Boolean, style: TextStyle,
    harakaOnly: Boolean = false, suspect: Boolean = false, onTap: (() -> Unit)? = null,
) {
    val markColor = if (harakaOnly) Palette.Haraka else MistakeRed
    val color by animateColorAsState(if (mistake) markColor else if (recited) Palette.GreenText else Palette.Ink, tween(WORD_FADE_MS), label = "word")
    val bg by animateColorAsState(
        when {
            current -> Palette.SoftGold
            mistake -> if (harakaOnly) Palette.HarakaBg else MistakeBg
            cleanAyah -> Palette.GreenTint
            else -> Palette.Card.copy(alpha = 0f)
        },
        tween(WORD_FADE_MS),
        label = "wordBg",
    )
    // A mistake lands with a brief red flash on the word, then settles to the usual red marking.
    val flash = remember { Animatable(0f) }
    LaunchedEffect(mistake) {
        if (mistake) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(FLASH_MS))
        } else {
            flash.snapTo(0f)
        }
    }
    Text(
        text,
        style = style.copy(color = color),
        modifier = Modifier
            .background(bg, RoundedCornerShape(8.dp))
            .drawBehind { if (flash.value > 0f) drawRoundRect(markColor.copy(alpha = 0.55f * flash.value), cornerRadius = CornerRadius(8.dp.toPx())) }
            .then(if (mistake) Modifier.underline(markColor) else if (suspect) Modifier.suspectDashes() else Modifier)
            .then(if (mistake && onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(horizontal = 2.dp),
    )
}

/** One ayah's words, lit up as they are recited; an ayah recited cleanly gets a soft green background. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AyahWords(
    ayah: Ayah, ui: ReciteUi, clean: Boolean, mistakes: Set<WordPos>, style: TextStyle, modifier: Modifier = Modifier,
    onTap: ((WordPos) -> Unit)? = null,
    onlyHeard: Boolean = false,
) {
    val haraka = ui.harakaWords
    // The ayah as the Complex's Mushaf writes it, word by word, with its pause marks; each word stands for one word of
    // the reading text the listener follows (two for the three words the Mushaf joins), and takes their state.
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ayah.shown.forEachIndexed { k, word ->
            val all = ayah.readingOf(k + 1).map { WordPos(ayah.surah, ayah.number, it) }
            val pos = all.first()
            // Free recitation shows only what was said: a word joins the line when it is heard (or marked as a mistake).
            if (onlyHeard && all.none { it in ui.recited || it in mistakes }) return@forEachIndexed
            Word(
                word,
                current = ui.listening && ui.current in all,
                recited = all.all { it in ui.recited },
                mistake = all.any { it in mistakes },
                cleanAyah = clean,
                style = style,
                harakaOnly = all.any { it in haraka },
                suspect = all.any { it in ui.suspects },
                onTap = onTap?.let { { it(all.firstOrNull { p -> p in mistakes } ?: pos) } },
            )
        }
        if (!onlyHeard || WordPos(ayah.surah, ayah.number, ayah.words.size) in ui.recited) {
            Text(ayahMarker(ayah.number), style = style.copy(color = if (clean) Palette.GreenText else Palette.Gold))
        }
    }
}

private fun Modifier.underline(color: Color) = drawBehind {
    val y = size.height - 6.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.5.dp.toPx())
}

/** A word the fast tashkeel check flagged, waiting for the accurate check to confirm or clear it: a light dashed violet line. */
private fun Modifier.suspectDashes() = drawBehind {
    val y = size.height - 6.dp.toPx()
    drawLine(
        Palette.Haraka.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
    )
}

/** Hide mode: an ayah stays covered until it is recited from memory. */
@Composable
private fun HiddenAyah(ayah: Ayah, isNext: Boolean, hint: Boolean, hintAt: WordPos?, style: TextStyle) {
    val width = (0.25f + ayah.words.size / 20f).coerceAtMost(1f)
    // A hint shows the first word; the automatic hint after too many tries shows the ayah up to the word where it went wrong.
    val upTo = if (hintAt != null && hintAt.surah == ayah.surah && hintAt.ayah == ayah.number) hintAt.word.coerceIn(1, ayah.words.size) else 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .fillMaxWidth(if (isNext && hint) 0.9f else width)
                .heightIn(min = 40.dp)
                .background(if (isNext) Palette.NextBg else Palette.Line, RoundedCornerShape(10.dp))
                .then(if (isNext) Modifier.dashedBorder() else Modifier)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isNext && hint) Text(ayah.shown.take(ayah.shownOf(upTo)).joinToString(" ") + " …", style = style.copy(color = Palette.GoldText))
        }
        Spacer(Modifier.size(6.dp))
        Text(ayahMarker(ayah.number), style = style.copy(color = Palette.Gold))
    }
}

/** Free recitation: the ayahs recognised so far, each run of one surah under its title. */
private sealed interface FreeEntry {
    val key: String

    data class Title(val surah: Int, val at: Int) : FreeEntry {
        override val key get() = "t$at:$surah"
    }

    data class Verse(val ref: AyahRef) : FreeEntry {
        override val key get() = "v${ref.surah}:${ref.ayah}"
    }
}

private fun freeEntries(heard: List<AyahRef>): List<FreeEntry> {
    val out = ArrayList<FreeEntry>()
    var last = -1
    heard.forEachIndexed { i, ref ->
        if (ref.surah != last) {
            last = ref.surah
            out += FreeEntry.Title(ref.surah, i)
        }
        out += FreeEntry.Verse(ref)
    }
    return out
}

/**
 * Brings item [index] into comfortable view: nothing moves while it is already in the upper part of the text, so the
 * page doesn't jump on every word; otherwise it glides up to just below the top.
 */
private suspend fun LazyListState.follow(index: Int) {
    val info = layoutInfo
    val height = info.viewportEndOffset - info.viewportStartOffset
    if (height <= 0) return
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        animateScrollToItem(index)
        return
    }
    val top = item.offset - info.viewportStartOffset
    if (top >= 0 && top + minOf(item.size, height / 2) <= height * 2 / 3) return
    animateScrollBy((top - height / 8).toFloat(), tween(FOLLOW_MS))
}

/**
 * Hide mode: a mistake is only announced, without naming the word, so the ayah stays a test of memory. It says which try
 * this was, and once the hint is up, to use it.
 */
@Composable
private fun HiddenMistakeCard(m: Mistake, tries: Int, hint: Boolean, onRetry: () -> Unit, onClose: () -> Unit) {
    val body = when {
        tries <= ReciteViewModel.MAX_TRIES -> stringResource(R.string.hide_mistake_try, num(tries), num(ReciteViewModel.MAX_TRIES))
        hint -> stringResource(R.string.hide_mistake_hint)
        else -> stringResource(R.string.hide_mistake_more)
    }
    MistakeNote(MistakeRed, MistakeBg, body, stringResource(R.string.retry_ayah_short, num(m.at.ayah)), onRetry, onClose)
}

/** The name of a short vowel (fatha, damma or kasra). */
@Composable
private fun harakaName(c: Char): String = when (c) {
    Harakat.FATHA -> stringResource(R.string.haraka_fatha)
    Harakat.DAMMA -> stringResource(R.string.haraka_damma)
    Harakat.KASRA -> stringResource(R.string.haraka_kasra)
    else -> stringResource(R.string.haraka_other)
}

/** The latest mistake, said plainly in one short line under the page, with a way to recite that ayah again. */
@Composable
private fun MistakeCard(quran: Quran, m: Mistake, free: Boolean, onRetry: () -> Unit, onClose: () -> Unit) {
    val word = runCatching { quran.ayah(m.at.surah, m.at.ayah).let { it.shown[it.shownOf(m.at.word) - 1] } }.getOrDefault("")
    val retry = if (free) stringResource(R.string.retry_short) else stringResource(R.string.retry_ayah_short, num(m.at.ayah))
    MistakeNote(mistakeColor(m), mistakeBg(m), mistakeText(m, word), retry, onRetry, onClose)
}

/**
 * A small note for a mistake: a coloured dot, one or two lines of text, a short retry button and a close button. It
 * keeps the Mushaf page in view; the full explanation opens from the coloured word itself.
 */
@Composable
private fun MistakeNote(tint: Color, bg: Color, text: String, retry: String, onRetry: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(12.dp))
            .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(tint, CircleShape))
        Spacer(Modifier.size(8.dp))
        Text(
            text, style = MaterialTheme.typography.bodySmall, color = Palette.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(retry, color = tint, style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
            Icon(ItqanIcons.Close, contentDescription = stringResource(R.string.close), tint = Palette.Muted, modifier = Modifier.size(18.dp))
        }
    }
}

private fun mistakeColor(m: Mistake) = if (m.light) Palette.Haraka else MistakeRed
private fun mistakeBg(m: Mistake) = if (m.light) Palette.HarakaBg else MistakeBg

/** A mistake said plainly, around the [word] it concerns. */
@Composable
private fun mistakeText(m: Mistake, word: String): String = when (m.errorClass) {
    "omitted_word" -> stringResource(R.string.mistake_omitted, word)
    "added_word" -> stringResource(R.string.mistake_added, word)
    "skipped_passage" -> stringResource(R.string.mistake_skipped, word)
    HARAKA -> {
        val d = m.detail.orEmpty()
        when {
            d == Harakat.DETAIL_LETTER -> stringResource(R.string.mistake_letter, word)
            d == Harakat.DETAIL_LIVE -> stringResource(R.string.mistake_haraka_or_letter, word)
            d == Harakat.DETAIL_SHADDA_MISSING -> stringResource(R.string.mistake_shadda_missing, word)
            d == Harakat.DETAIL_SHADDA_ADDED -> stringResource(R.string.mistake_shadda_added, word)
            d == Harakat.DETAIL_LONG_CUT -> stringResource(R.string.mistake_long_cut, word)
            d == Harakat.DETAIL_DRAWN_OUT -> stringResource(R.string.mistake_drawn_out, word)
            d == Harakat.DETAIL_SUKOON -> stringResource(R.string.mistake_sukoon, word)
            d == Harakat.DETAIL_HARAKA -> stringResource(R.string.mistake_haraka_short, word)
            d.length == 2 && d[1] == Harakat.DETAIL_MISSING -> stringResource(R.string.mistake_haraka_missing, word, harakaName(d[0]))
            d.length >= 3 -> stringResource(R.string.mistake_haraka_letter, word, d[2].toString(), harakaName(d[1]), harakaName(d[0]))
            d.length == 2 -> stringResource(R.string.mistake_haraka, word, harakaName(d[1]), harakaName(d[0]))
            else -> stringResource(R.string.mistake_haraka_short, word)
        }
    }
    TAJWEED -> {
        val d = m.detail.orEmpty()
        when (d.firstOrNull()) {
            'Q' -> stringResource(R.string.tajweed_qalqalah, word)
            'H' -> stringResource(R.string.tajweed_ikhfa, word)
            'I' -> stringResource(R.string.tajweed_iqlab, word)
            'W' -> stringResource(R.string.tajweed_ikhfa_shafawi, word)
            'M' -> stringResource(R.string.tajweed_idgham_shafawi, word)
            'T' -> stringResource(R.string.tajweed_madd_muttasil, word)
            'L' -> stringResource(R.string.tajweed_madd_lazim, word)
            'N' -> stringResource(R.string.tajweed_madd_tabii, word)
            else -> if (d.getOrNull(1) == 'ن') stringResource(R.string.tajweed_idgham_noon, word) else stringResource(R.string.tajweed_idgham, word, d.drop(1))
        }
    }
    else -> stringResource(R.string.mistake_wrong, word)
}

/** The two mistake colours, said once under the page while there are mistakes on it. */
@Composable
private fun MistakeLegend() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        LegendDot(MistakeRed, stringResource(R.string.legend_word))
        LegendDot(Palette.Haraka, stringResource(R.string.legend_haraka_tajweed))
        Text(stringResource(R.string.legend_tap), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(50)))
        Spacer(Modifier.size(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Ink)
    }
}

/**
 * What went wrong on a tapped word: each mistake on it said plainly, the word as written in the Mushaf, what was heard
 * instead when the engine gives it, and the ayah recited by the chosen reciter to listen to (once the microphone is off,
 * so it doesn't hear the reciter).
 */
@Composable
private fun MistakeDialog(
    quran: Quran, at: WordPos, list: List<Mistake>, listening: Boolean, reciter: String,
    retryLabel: String, onRetry: () -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val word = runCatching { quran.ayah(at.surah, at.ayah).let { it.shown[it.shownOf(at.word) - 1] } }.getOrDefault("")
    val haraka = list.all { it.light }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        title = {
            Text(
                stringResource(if (list.all { it.errorClass == TAJWEED }) R.string.explain_title_tajweed else if (haraka && list.any { it.errorClass == TAJWEED }) R.string.legend_haraka_tajweed else if (haraka) R.string.explain_title_haraka else R.string.explain_title_word),
                color = if (haraka) Palette.Haraka else MistakeRed,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.explain_correct), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                Text(word, style = QuranStyle.copy(fontSize = 28.sp, lineHeight = 52.sp, color = Palette.GreenText), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                for (m in list) {
                    Text(mistakeText(m, word), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    val heard = m.detail?.takeIf { !m.light }
                    if (heard != null) Text(stringResource(R.string.explain_heard, heard), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Text(
                    stringResource(if (listening) R.string.explain_listen_later else R.string.explain_listen_note, num(at.ayah)),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onRetry) { Text(retryLabel, color = if (haraka) Palette.Haraka else MistakeRed) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok), color = Palette.GreenText) }
            }
        },
        dismissButton = {
            if (!listening) {
                TextButton(onClick = {
                    AyahPlayer.play(context, quran, AyahPlayer.Plan(listOf(at.ayahRef), reciter, 1, 1))
                    onDismiss()
                }) { Text(stringResource(R.string.explain_listen), color = Palette.GoldText) }
            }
        },
    )
}

/** Recited from outside the chosen passage: shows what was recognised and where to start again. */
@Composable
private fun OffPassageCard(quran: Quran, passage: Passage, at: WordPos, onRetry: () -> Unit) {
    val context = LocalContext.current
    val offMarks by produceState(emptyMap<Long, Map<Int, String>>()) { value = AyahText.load(context) }
    val ayah = runCatching { quran.ayah(at.surah, at.ayah) }.getOrNull()
    Column(
        Modifier
            .fillMaxWidth()
            .background(MistakeBg, RoundedCornerShape(16.dp))
            .border(1.dp, MistakeRed.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.off_title), style = MaterialTheme.typography.titleSmall, color = MistakeRed, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.off_heard, surahLabel(quran.surah(at.surah)), num(at.ayah)),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Ink,
        )
        if (ayah != null) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    AyahText.text(ayah, offMarks) + " " + ayahMarker(ayah.number),
                    style = QuranStyle.copy(fontSize = 20.sp, lineHeight = 40.sp, color = MistakeRed),
                    maxLines = 3,
                )
            }
        }
        Text(
            stringResource(R.string.off_expected, surahLabel(quran.surah(passage.surah)), num(passage.fromAyah), num(passage.toAyah)),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Muted,
        )
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.off_retry), color = MistakeRed) }
    }
}

@Composable
private fun errorText(code: String): String = when (code) {
    ReciteViewModel.ERR_ENGINE -> stringResource(R.string.err_engine)
    ReciteViewModel.ERR_MIC -> stringResource(R.string.err_mic)
    ReciteViewModel.ERR_MIC_BUSY -> stringResource(R.string.err_mic_busy)
    else -> stringResource(R.string.error_detail, code)
}

@Composable
private fun ReadyControls(quran: Quran, ui: ReciteUi, vm: ReciteViewModel, mode: ReciteMode, ayahCount: Int, compact: Boolean = false, onStart: () -> Unit) {
    val summary = ui.summary
    val free = mode == ReciteMode.FREE
    if (summary != null && !ui.listening) {
        ItqanCard(padding = 14.dp) {
            if (free) {
                Text(stringResource(R.string.free_summary, num(summary.total)), style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
            } else {
                Text(
                    stringResource(if (summary.graduated) R.string.portion_learned else R.string.session_saved),
                    style = MaterialTheme.typography.titleSmall,
                    color = Palette.GreenText,
                )
                Text(stringResource(R.string.session_summary, num(summary.solid), num(summary.total)), style = MaterialTheme.typography.bodyMedium)
            }
            if (summary.mistakes > 0) {
                Text(stringResource(R.string.session_mistakes, num(summary.mistakes)), style = MaterialTheme.typography.bodySmall, color = MistakeRed)
            }
            summary.percent?.let { pct ->
                Text(stringResource(R.string.session_accuracy, num(pct)), style = MaterialTheme.typography.bodyMedium, color = Palette.GreenText)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { vm.clearSummary() }) { Text(stringResource(R.string.session_again), color = Palette.GreenText) }
        }
        return
    }

    val reached = vm.reachedAyahs(ui)
    val next = vm.nextAyah(ui)
    val current = ui.current
    // Hide mode counts the ayahs from the one the reader started at (the page needn't be recited from its top).
    val first = ui.passage?.let { p -> (ui.startAyah ?: p.fromAyah).coerceIn(p.fromAyah, p.toAyah) }
    val due = if (first == null) ayahCount else ayahCount - (first - (ui.passage?.fromAyah ?: first))
    val reachedDue = if (first == null) reached.size else reached.count { it >= first }
    val status = when {
        ui.phase == Phase.STARTING -> stringResource(R.string.status_starting)
        ui.phase == Phase.FINISHING -> stringResource(R.string.status_saving)
        !ui.listening -> stringResource(if (free) R.string.free_ready else R.string.status_ready)
        ui.silent -> stringResource(R.string.status_silent)
        mode == ReciteMode.HIDE && reachedDue >= due && ui.mistakes.none { it.errorClass == HARAKA } -> stringResource(R.string.hide_done)
        ui.tracking == "lost" -> stringResource(R.string.status_lost)
        ui.tracking == "locked" && current != null && free ->
            stringResource(R.string.where_surah_ayah, surahLabel(quran.surah(current.surah)), num(current.ayah))
        ui.tracking == "locked" && current != null && mode == ReciteMode.HIDE ->
            stringResource(if (ui.hint) R.string.hide_hint_msg else R.string.hide_next)
        ui.tracking == "locked" && current != null -> stringResource(R.string.status_following, num(current.ayah))
        ui.tracking == "ambiguous" || ui.tracking == "acquiring" -> stringResource(R.string.status_finding)
        free -> stringResource(R.string.free_listening)
        else -> stringResource(R.string.status_begin, num(next ?: ui.passage?.fromAyah ?: 1))
    }
    val info: @Composable () -> Unit = {
        if (mode == ReciteMode.HIDE) {
            Text(
                stringResource(R.string.hide_count, num(reachedDue), num(due)),
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Muted,
            )
        }
        Text(
            status,
            style = MaterialTheme.typography.bodyMedium,
            color = if (ui.listening && ui.silent) MistakeRed else Palette.Ink,
            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
        )
        if (ui.listening) LevelMeter(vm, active = ui.phase == Phase.LISTENING)
        if (ui.phase == Phase.STARTING || ui.phase == Phase.FINISHING) {
            LinearProgressIndicator(Modifier.fillMaxWidth(0.5f), color = Palette.GreenText, trackColor = Palette.Line)
        }
        ui.error?.let { Text(errorText(it), style = MaterialTheme.typography.bodySmall, color = MistakeRed, textAlign = if (compact) TextAlign.Start else TextAlign.Center) }
    }
    val buttons: @Composable () -> Unit = {
        if (mode == ReciteMode.HIDE) {
            OutlinedButton(onClick = { vm.toggleHint() }, enabled = ui.listening) {
                Icon(if (ui.hint) ItqanIcons.Eye else ItqanIcons.Bulb, contentDescription = null, modifier = Modifier.size(18.dp), tint = Palette.GoldText)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(if (ui.hint) R.string.hide_again else R.string.hint), color = Palette.GoldText)
            }
        }
        val label = stringResource(if (ui.listening) R.string.stop_listening else R.string.start_listening)
        Box(
            Modifier
                .size(if (compact) 60.dp else 72.dp)
                .background(if (ui.listening) Palette.Gold else Palette.Green, CircleShape)
                .clickable(enabled = ui.phase != Phase.FINISHING, onClickLabel = label) { if (ui.listening) vm.stop() else onStart() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (ui.listening) ItqanIcons.Stop else ItqanIcons.Mic, contentDescription = label, tint = Color.White, modifier = Modifier.size(if (compact) 30.dp else 34.dp))
        }
    }
    if (compact) {
        // On a phone the status sits beside the microphone, in one row, so the page keeps the height.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { info() }
            buttons()
        }
    } else {
        info()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) { buttons() }
    }
}

/** A small bar that moves with the voice, so it's clear the microphone is hearing. */
@Composable
private fun LevelMeter(vm: ReciteViewModel, active: Boolean) {
    val level by vm.level.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth(0.6f).height(8.dp).background(Palette.Line, RoundedCornerShape(50)),
    ) {
        if (active && level > 0.01f) {
            Box(Modifier.fillMaxWidth(level.coerceIn(0.02f, 1f)).fillMaxHeight().background(Palette.Green, RoundedCornerShape(50)))
        }
    }
}

private fun Modifier.dashedBorder() = drawBehind {
    drawRoundRect(
        color = Palette.Gold,
        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
    )
}


/**
 * Before the first recitation: the models recitation needs (Tilawa and the tashkeel/tajweed model, one set), their size and
 * one Download; then one progress; on failure, why, Try again, and (when Tilawa can listen) reciting now without the
 * tashkeel and tajweed check, said as such.
 */
@Composable
private fun ModelsCard(m: ReciteModels.State, noticeSeen: Boolean, onDownload: () -> Unit, onWithout: () -> Unit) {
    when (m) {
        is ReciteModels.State.Missing -> if (m.mb == 0 && noticeSeen) {
            ModelsLoading(null)
        } else {
            Text(
                when {
                    m.mb == 0 -> stringResource(R.string.models_notice_first)
                    // A reader who has Tilawa from an earlier version: only the tashkeel and tajweed model is left.
                    m.mb <= com.hazem.itqan.harakat.HarakatModel.SIZE_MB && ReciteEngine.isDownloaded(LocalContext.current) -> stringResource(R.string.models_aio_download, num(m.mb))
                    else -> stringResource(R.string.models_first_download, num(m.mb))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Muted,
                textAlign = TextAlign.Center,
            )
            Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center)
            Button(onClick = onDownload, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green), shape = RoundedCornerShape(14.dp)) {
                if (m.mb > 0) {
                    Icon(ItqanIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (m.mb > 0) stringResource(R.string.models_download, num(m.mb)) else stringResource(R.string.models_continue))
            }
        }
        is ReciteModels.State.Running -> ModelsLoading(m.fraction)
        is ReciteModels.State.Failed -> {
            Text(stringResource(R.string.models_error), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
            Text(stringResource(R.string.error_detail, m.message), style = MaterialTheme.typography.bodySmall, color = MistakeRed, textAlign = TextAlign.Center)
            Button(onClick = onDownload, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)) {
                Text(stringResource(R.string.retry))
            }
            if (m.engineReady && noticeSeen) {
                TextButton(onClick = onWithout) { Text(stringResource(R.string.models_without), color = Palette.GoldText, textAlign = TextAlign.Center) }
            }
        }
        ReciteModels.State.Ready -> ModelsLoading(null)
    }
}

@Composable
private fun ModelsLoading(fraction: Float?) {
    if (fraction == null || fraction >= 1f) {
        Text(stringResource(R.string.engine_loading), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
    } else {
        Text(stringResource(R.string.models_downloading, num((fraction * 100).toInt())), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
    }
}

@Composable
fun SurahPicker(quran: Quran, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        title = { Text(stringResource(R.string.choose_surah)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(quran.surahs) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(s.number) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(num(s.number), style = MaterialTheme.typography.labelMedium, color = Palette.GoldText, modifier = Modifier.size(width = 36.dp, height = 22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(surahLabel(s), style = MaterialTheme.typography.titleSmall)
                        }
                        Text(num(s.ayahCount), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    HorizontalDivider(color = Palette.Line)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.GreenText) } },
    )
}

/** While listening: whether the accurate check runs in this take, how many checks ran and how long the last took. */
@Composable
private fun AccurateLive(ui: ReciteUi, modifier: Modifier = Modifier) {
    if (!ui.accurateOn) return
    val last = ui.accurateLastMs
    val text = if (last == null) stringResource(R.string.accurate_live_wait)
    else stringResource(R.string.accurate_live, num(ui.accurateRuns), String.format(java.util.Locale.US, "%.1f", last / 1000f))
    Text(text, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, modifier = modifier.fillMaxWidth())
}

/**
 * Where the tashkeel check stands: while listening, whether it runs in this take, how many checks ran and how long the
 * last took; between takes, the model's download (or that it is missing, with a button to get it).
 */
@Composable
private fun HarakatStatus(ui: ReciteUi, busy: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val model by com.hazem.itqan.harakat.HarakatModel.state.collectAsStateWithLifecycle()
    if (busy) {
        val on = ui.harakatOn ?: return
        val last = ui.harakatLastMs
        val text = when {
            !on -> stringResource(R.string.aio_live_off)
            last == null -> stringResource(R.string.aio_live_wait)
            else -> stringResource(R.string.aio_live, num(ui.harakatRuns), String.format(java.util.Locale.US, "%.1f", last / 1000f))
        }
        Text(text, style = MaterialTheme.typography.labelSmall, color = if (on) Palette.Muted else Palette.GoldText, modifier = modifier.fillMaxWidth())
        return
    }
    when (val m = model) {
        com.hazem.itqan.harakat.HarakatModel.State.Missing -> Row(
            modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.harakat_missing_now, localDigits("${com.hazem.itqan.harakat.HarakatModel.sizeMb(context)}", isArabic())), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText, modifier = Modifier.weight(1f))
            TextButton(onClick = { com.hazem.itqan.harakat.HarakatModel.ensure(context) }) { Text(stringResource(R.string.harakat_download), color = Palette.GreenText) }
        }
        is com.hazem.itqan.harakat.HarakatModel.State.Downloading -> Column(
            modifier.fillMaxWidth().background(Palette.GreenTint, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.harakat_downloading, num((m.fraction * 100).toInt())), style = MaterialTheme.typography.bodySmall, color = Palette.GreenText)
            Text(stringResource(R.string.harakat_pending), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        is com.hazem.itqan.harakat.HarakatModel.State.Failed -> Row(
            modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.harakat_failed), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText, modifier = Modifier.weight(1f))
            TextButton(onClick = { com.hazem.itqan.harakat.HarakatModel.ensure(context) }) { Text(stringResource(R.string.harakat_retry), color = Palette.GreenText) }
        }
        else -> {}
    }
}
