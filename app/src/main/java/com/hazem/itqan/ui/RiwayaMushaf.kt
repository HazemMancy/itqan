package com.hazem.itqan.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.data.Store
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.listen.SurahAudio
import com.hazem.itqan.mushaf.MushafFonts
import com.hazem.itqan.mutun.Mutun
import com.hazem.itqan.mushaf.MushafLayout
import com.hazem.itqan.mushaf.Riwaya
import com.hazem.itqan.mushaf.RiwayaDiff
import com.hazem.itqan.mushaf.RiwayaKind
import com.hazem.itqan.mushaf.RiwayatData
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.LocalNightPage
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Mushaf in the riwaya the reader chose: the default Hafs Mushaf, or one of the King Fahd Complex riwayat Mushafs
 * ([RiwayatData]). A search from the Quran tab always opens the Hafs pages, where the search's ayahs are.
 */
@Composable
fun MushafHost(quran: Quran, store: Store, onBack: () -> Unit, onRecite: (Passage) -> Unit, search: String? = null) {
    val data by store.data.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var mutun by rememberSaveable { mutableStateOf(false) }
    var mutunBayt by rememberSaveable { mutableIntStateOf(0) }
    val riwaya = if (search == null) RiwayatData.of(data.settings.mushafRiwaya) else null
    if (mutun) {
        androidx.activity.compose.BackHandler { mutun = false; mutunBayt = 0 }
        MutunScreen(onBack = { mutun = false; mutunBayt = 0 }, startBayt = mutunBayt)
        return
    }
    // A Mushaf on hold opens as Hafs, with one line saying why; the reader's choice stays for when it comes back.
    val held = if (search == null) RiwayatData.held(data.settings.mushafRiwaya) else null
    val heldNote = held?.let { stringResource(R.string.riwaya_on_hold_notice, if (isArabic()) it.shortAr else it.shortEn) }
    if (riwaya == null) {
        MushafScreen(quran, store, onBack, onRecite, search, onPickRiwaya = if (RiwayatData.shown.isEmpty()) null else ({ picking = true }), notice = heldNote)
    } else {
        androidx.compose.runtime.key(riwaya.id) {
            RiwayaMushafScreen(quran, store, riwaya, onBack, onPickRiwaya = { picking = true }, onBayt = { n -> mutunBayt = n; mutun = true })
        }
    }
    if (picking) {
        RiwayaPicker(data.settings.mushafRiwaya, onDismiss = { picking = false }, onMutun = { picking = false; mutun = true }) { id ->
            picking = false
            store.updateSettings { it.copy(mushafRiwaya = id) }
        }
    }
}

/** The button in the Mushaf's top bar that names the riwaya shown ("حفص") and opens the choice of riwaya. */
@Composable
internal fun RiwayaButton(riwaya: Riwaya?, onClick: () -> Unit) {
    val label = riwaya?.let { if (isArabic()) it.shortAr else it.shortEn } ?: stringResource(R.string.riwaya_hafs_short)
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 6.dp)) {
        Text(label, color = Palette.GoldText, maxLines = 1)
    }
}

/** The choice of riwaya: Hafs (always on the phone) and the seven King Fahd Complex Mushafs, each a small download. */
@Composable
private fun RiwayaPicker(current: String, onDismiss: () -> Unit, onMutun: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RiwayatData.shown.forEach { it.pack.refresh(context) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.riwaya_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                item {
                    Text(stringResource(if (RiwayatData.allHeld) R.string.riwaya_note_held else R.string.riwaya_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(bottom = 6.dp))
                    PickerRow(stringResource(R.string.riwaya_hafs), stringResource(R.string.riwaya_default), RiwayatData.of(current) == null) { onPick(RiwayatData.HAFS) }
                }
                items(RiwayatData.shown) { r ->
                    val state by r.pack.state.collectAsStateWithLifecycle()
                    val note = if (r.onHold) stringResource(R.string.riwaya_under_review) else when (val s = state) {
                        SinglePack.State.Ready -> stringResource(R.string.riwaya_ready)
                        is SinglePack.State.Downloading -> stringResource(R.string.dl_state_running, num((s.fraction * 100).toInt().coerceIn(0, 100)))
                        else -> stringResource(R.string.riwaya_download_size, num(r.pack.downloadMb))
                    }
                    PickerRow(if (isArabic()) r.nameAr else r.nameEn, note, current == r.id && !r.onHold, enabled = !r.onHold) {
                        r.pack.ensure(context)
                        onPick(r.id)
                    }
                }
                item { PickerRow(stringResource(R.string.mutun_row), stringResource(R.string.mutun_row_note), false, onClick = onMutun) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

@Composable
private fun PickerRow(title: String, note: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (on) Palette.GreenText else if (enabled) Palette.Ink else Palette.Muted)
                Text(note, style = MaterialTheme.typography.bodySmall, color = if (enabled) Palette.Muted else Palette.GoldText)
            }
            if (on) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText)
        }
        HorizontalDivider(color = Palette.Line)
    }
}

/**
 * A riwaya Mushaf page by page, as the King Fahd Complex prints it: 604 pages of 15 lines in the Complex's font for
 * that riwaya. Holding (or tapping) an ayah shows it with buttons to copy or share it. Search runs over this riwaya's
 * own text, and listening plays only this riwaya's own recording (whole surahs), never Hafs audio; when Itqan has no
 * recording of the riwaya it says so. Reciting and tafsir stay with the Hafs Mushaf.
 */
@Composable
private fun RiwayaMushafScreen(quran: Quran, store: Store, riwaya: Riwaya, onBack: () -> Unit, onPickRiwaya: () -> Unit, onBayt: (Int) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val data by store.data.collectAsStateWithLifecycle()
    val wide = wideScreen(config)
    val fit = wide && data.settings.mushafFitWidth
    val night = data.settings.mushafNight
    val packState by riwaya.pack.state.collectAsStateWithLifecycle()
    // A reader who had this Mushaf's older pack gets the new one without pressing download again.
    LaunchedEffect(Unit) { riwaya.pack.ensureIfReplaced(context) }
    val diffsOn = data.settings.riwayaDiffs
    val loaded by produceState<RiwayatData.Loaded?>(null, packState) {
        value = if (packState == SinglePack.State.Ready) RiwayatData.load(context, riwaya) else null
    }
    var page by rememberSaveable { mutableIntStateOf(store.current.settings.lastMushafPage.coerceIn(1, Mushaf.PAGES)) }
    var shown by remember { mutableStateOf<AyahRef?>(null) }
    var shownWord by remember { mutableStateOf<MushafLayout.Word?>(null) }
    var goTo by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var noAudio by remember { mutableStateOf(false) }
    // The riwaya's own recitation, when Itqan has one (whole surahs only); never another riwaya's.
    val audio = remember(riwaya.id) { SurahAudio.RECITERS.firstOrNull { it.riwayaAr == riwaya.nameAr } }
    // Whatever was playing (a Hafs recitation) stops here, and this Mushaf's recitation stops when it closes.
    DisposableEffect(riwaya.id) {
        AyahPlayer.stop()
        onDispose { AyahPlayer.stop() }
    }
    val scope = rememberCoroutineScope()
    // Two facing pages in landscape and on a tablet, as in the Hafs Mushaf (the same setting).
    val twoPages = data.settings.mushafTwoPages && wide
    val pager = key(twoPages) {
        rememberPagerState(initialPage = if (twoPages) (page - 1) / 2 else page - 1) { if (twoPages) Mushaf.PAGES / 2 else Mushaf.PAGES }
    }
    LaunchedEffect(pager, twoPages) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { i ->
            // On a spread the reader's page stays when it is on it already; otherwise the spread's right page.
            page = if (twoPages) { if ((page - 1) / 2 == i) page else 2 * i + 1 } else i + 1
            if (store.current.settings.lastMushafPage != page) store.updateSettings { it.copy(lastMushafPage = page) }
        }
    }
    fun unitOfPage(p: Int) = if (twoPages) (p - 1) / 2 else p - 1
    // The reading wird counts here as in the Hafs Mushaf: both have the same 604 pages.
    val inView = remember(page, twoPages) { if (twoPages) ((page - 1) / 2 * 2 + 1).let { listOf(it, it + 1) } else listOf(page) }
    ReadingTimer(quran, store, inView, active = loaded != null && !searching && shown == null && !goTo)
    val name = if (isArabic()) riwaya.nameAr else riwaya.nameEn
    val surah = loaded?.surahOn(page)
    var listenSettings by remember { mutableStateOf(false) }
    fun listen() {
        val r = audio
        if (r == null) noAudio = true
        else {
            val s = store.current.settings
            AyahPlayer.setSpeed(s.listenSpeed)
            AyahPlayer.playSurahs(context, r.id, listOf(surah ?: 1), s.rangeRepeat)
        }
    }

    if (!searching) CompositionLocalProvider(LocalNightPage provides night) {
        Column(Modifier.fillMaxSize().background(if (night && Palette.dark) Color.Black else Palette.Cream)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = if (wide) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
                val title = surah?.let { stringResource(R.string.surah_name, surahLabel(quran.surah(it))) } ?: stringResource(R.string.riwaya_mushaf)
                if (loaded != null && !wide) {
                    // On a phone the surah's name opens Go to and listening moves under the page, so the name fits.
                    GoToTitle(title, stringResource(R.string.riwaya_of, name), Modifier.weight(1f)) { goTo = true }
                } else {
                    Text(title, style = if (wide) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                RiwayaButton(riwaya, onPickRiwaya)
                if (loaded != null) {
                    IconButton(onClick = { searching = true }, modifier = BarIcon) { Icon(ItqanIcons.Search, contentDescription = stringResource(R.string.riwaya_search_hint), tint = Palette.GreenText) }
                    if (wide) IconButton(onClick = ::listen) { Icon(ItqanIcons.Headphones, contentDescription = stringResource(R.string.riwaya_listen_surah), tint = Palette.GreenText) }
                    if (wide) IconButton(onClick = { listenSettings = true }) { Icon(ItqanIcons.Tune, contentDescription = stringResource(R.string.listen_settings), tint = Palette.GreenText) }
                    DiffToggle(diffsOn, BarIcon) { on -> store.updateSettings { it.copy(riwayaDiffs = on) } }
                }
                if (wide) FitToggle(fit) { on -> store.updateSettings { it.copy(mushafFitWidth = on) } }
                NightToggle(night, BarIcon) { on -> store.updateSettings { it.copy(mushafNight = on) } }
                if (loaded != null && wide) TextButton(onClick = { goTo = true }) { Text(stringResource(R.string.mushaf_goto), color = Palette.GreenText) }
            }
            val l = loaded
            if (l == null) {
                RiwayaDownload(riwaya, packState, Modifier.weight(1f).fillMaxWidth())
            } else {
                if (diffsOn) DiffLegend(l.kinds)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { i ->
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            if (twoPages && fit) {
                                // Both pages as wide as the screen allows, scrolled together; the right page is the odd one.
                                Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                    RiwayaPage(l, 2 * i + 2, Modifier.weight(1f), fitWidth = true, diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                                    Spacer(Modifier.width(6.dp))
                                    RiwayaPage(l, 2 * i + 1, Modifier.weight(1f), fitWidth = true, diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                                }
                            } else if (twoPages) {
                                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
                                    RiwayaPage(l, 2 * i + 2, Modifier.weight(1f), diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                                    Spacer(Modifier.width(2.dp).fillMaxHeight().background(Palette.Line))
                                    RiwayaPage(l, 2 * i + 1, Modifier.weight(1f), diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                                }
                            } else if (fit) {
                                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                                    RiwayaPage(l, i + 1, Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), fitWidth = true, diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                                }
                            } else {
                                RiwayaPage(l, i + 1, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), diffs = diffsOn, onWord = { shownWord = it }) { shown = it }
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ListenBar(quran, store, showSurah = true, onSettings = { listenSettings = true })
                    if (config.screenHeightDp >= 500) WirdStrip(store, inView)
                    if (!wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip(ItqanIcons.Headphones, stringResource(R.string.riwaya_listen_surah), Modifier.weight(1f), ::listen)
                        ListenSettingsButton { listenSettings = true }
                    }
                }
            }
        }
    }

    if (listenSettings) ListenPanel(quran, store, reciters = listOfNotNull(audio?.id), range = null, riwayaName = name) { listenSettings = false }
    val l = loaded
    if (searching && l != null) {
        val family = remember(l) { FontFamily(androidx.compose.ui.text.font.Typeface(l.face)) }
        QuranSearchContent(
            quran, searchQuery, { searchQuery = it }, onBack = { searching = false },
            index = l.searchIndex, pageOf = l::pageOf, font = family,
        ) { ref ->
            searching = false
            val p = l.pageOf(ref.surah, ref.ayah)
            page = p
            scope.launch { pager.scrollToPage(unitOfPage(p)) }
        }
    }
    if (noAudio) {
        AlertDialog(
            onDismissRequest = { noAudio = false },
            title = { Text(stringResource(R.string.riwaya_no_audio_title)) },
            text = { Text(stringResource(R.string.riwaya_no_audio, name)) },
            confirmButton = { TextButton(onClick = { noAudio = false }) { Text(stringResource(R.string.close), color = Palette.GreenText) } },
        )
    }
    shown?.let { ref -> if (l != null) RiwayaAyahDialog(quran, l, ref) { shown = null } }
    shownWord?.let { w ->
        val d = l?.diffOf(w)
        val bayts by produceState<IntArray?>(null, w) {
            value = withContext(Dispatchers.IO) { l?.diffOf(w)?.bayts ?: Mutun.bayts(context, riwaya.id)[RiwayatData.diffKey(w)] }
        }
        if (l != null && d != null) RiwayaDiffDialog(
            quran, l, w, d, bayts,
            onBayt = { n -> shownWord = null; onBayt(n) },
            onAyah = { shownWord = null; shown = AyahRef(w.surah, w.ayah) },
        ) { shownWord = null }
    }
    if (goTo && l != null) {
        AlertDialog(
            onDismissRequest = { goTo = false },
            title = { Text(stringResource(R.string.mushaf_goto_surah)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(quran.surahs) { s ->
                        val p = l.surahPages[s.number - 1]
                        Column(Modifier.fillMaxWidth().clickable {
                            goTo = false
                            page = p
                            scope.launch { pager.scrollToPage(unitOfPage(p)) }
                        }) {
                            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(num(s.number) + ". " + surahLabel(s), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(stringResource(R.string.mushaf_page, num(p)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                            }
                            HorizontalDivider(color = Palette.Line)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { goTo = false }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
}

/** The riwaya's Mushaf isn't on the phone yet: its size, the download and its progress. */
@Composable
private fun RiwayaDownload(riwaya: Riwaya, state: SinglePack.State, modifier: Modifier) {
    val context = LocalContext.current
    val name = if (isArabic()) riwaya.nameAr else riwaya.nameEn
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.riwaya_mushaf_of, name), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        when (state) {
            is SinglePack.State.Downloading -> {
                Text(
                    if (state.unpacking) stringResource(R.string.dl_state_preparing)
                    else stringResource(R.string.dl_state_running, num((state.fraction * 100).toInt().coerceIn(0, 100))),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { state.fraction }, color = Palette.GreenText, modifier = Modifier.fillMaxWidth(0.7f))
            }
            SinglePack.State.Ready -> CircularProgressIndicator(color = Palette.GreenText, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            else -> {
                Text(
                    stringResource(R.string.riwaya_download_note, num(riwaya.pack.downloadMb)),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center,
                )
                if (state is SinglePack.State.Failed) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.riwaya_failed), style = MaterialTheme.typography.bodySmall, color = Palette.Red, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(14.dp))
                Button(onClick = { riwaya.pack.ensure(context) }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)) {
                    Icon(ItqanIcons.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (state is SinglePack.State.Failed) R.string.retry else R.string.riwaya_download))
                }
            }
        }
    }
}

/** One page of a riwaya Mushaf: the 15 lines as printed, scaled to the space, with the page number below. */
@Composable
private fun RiwayaPage(
    loaded: RiwayatData.Loaded,
    page: Int,
    modifier: Modifier,
    fitWidth: Boolean = false,
    diffs: Boolean = false,
    onWord: (MushafLayout.Word) -> Unit = {},
    onAyah: (AyahRef) -> Unit,
) {
    val night = LocalNightPage.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onAyah)
    val tapWord by rememberUpdatedState(onWord)
    val pageLayout = loaded.pages[page - 1]
    val face = loaded.face
    Column(
        modifier.background(Palette.page(night) { Palette.Card }, RoundedCornerShape(16.dp))
            .border(1.dp, if (night) NightBorder else Palette.Line, RoundedCornerShape(16.dp)).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(if (fitWidth) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth()) {
            val w = constraints.maxWidth.toFloat()
            val h = if (fitWidth) 0f else constraints.maxHeight.toFloat()
            val geo = remember(pageLayout, face, w, h, fitWidth) { layoutPage(pageLayout, face, w, h, fitWidth) }
            val ink = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face } }
            val frame = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = MushafFonts.titles(context) } }
            Canvas(
                (if (fitWidth) Modifier.fillMaxWidth().height(with(density) { geo.height.toDp() }) else Modifier.fillMaxSize())
                    .pointerInput(geo, diffs) {
                        detectTapGestures(
                            onLongPress = { pos -> geo.ayahAt(pos.x, pos.y)?.let { haptic.performHapticFeedback(HapticFeedbackType.LongPress); tap(it) } },
                            onTap = { pos ->
                                // A tap on a coloured word shows how Hafs reads it; anywhere else, the ayah.
                                val w = if (diffs) geo.wordAt(pos.x, pos.y)?.takeIf { loaded.diffOf(it) != null } else null
                                if (w != null) tapWord(w) else geo.ayahAt(pos.x, pos.y)?.let { tap(it) }
                            },
                        )
                    },
            ) {
                Palette.page(night) {
                    drawIntoCanvas { c ->
                        val canvas = c.nativeCanvas
                        ink.typeface = face
                        for (row in geo.rows) {
                            when (val line = row.line) {
                                is MushafLayout.Line.Text -> {
                                    ink.textSize = geo.textSize
                                    for (p in row.words) {
                                        val d = if (diffs) loaded.diffOf(p.word) else null
                                        val spans = d?.spansFor(p.word.glyph)
                                        if (spans != null) {
                                            drawColouredWord(canvas, p.word.glyph, p.left, row.baseline, ink, spans, Palette.Ink.toArgb())
                                            continue
                                        }
                                        ink.color = when {
                                            p.word.marker -> Palette.Marker
                                            d == null -> Palette.Ink
                                            else -> Palette.riwayaKind(RiwayaKind.USUL.ordinal)
                                        }.toArgb()
                                        canvas.drawText(p.word.glyph, p.left, row.baseline, ink)
                                    }
                                }
                                is MushafLayout.Line.SurahTitle -> drawRiwayaTitle(canvas, frame, ink, line.text ?: "", geo, row)
                                is MushafLayout.Line.RiwayaBasmala -> drawRiwayaBasmala(canvas, ink, line.text, geo, row)
                                MushafLayout.Line.Basmala -> Unit
                                MushafLayout.Line.Empty -> Unit
                            }
                        }
                    }
                }
            }
        }
        Text(num(page), style = MaterialTheme.typography.labelMedium, color = Palette.page(night) { Palette.PageLabel })
    }
}

/** A riwaya's surah title: the ornamented frame across the line, the title as that Mushaf writes it inside. */
private fun drawRiwayaTitle(canvas: android.graphics.Canvas, frame: Paint, ink: Paint, text: String, geo: PageGeometry, row: PlacedRow) {
    val glyph = MushafLayout.TITLE_FRAME.toString()
    frame.textSize = 100f
    val b = Rect()
    frame.getTextBounds(glyph, 0, glyph.length, b)
    val cx = geo.left + geo.width / 2f
    val cy = row.top + row.height / 2f
    var boxW = geo.width * 0.6f
    var boxH = row.height * 0.6f
    if (b.width() > 0 && b.height() > 0) {
        val size = minOf(geo.width * 0.98f / b.width(), row.height * 0.92f / b.height()) * 100f
        frame.textSize = size
        frame.color = Palette.Frame.toArgb()
        drawCentered(canvas, frame, glyph, cx, cy)
        boxW = b.width() * size / 100f * 0.5f
        boxH = b.height() * size / 100f * 0.62f
    }
    if (text.isEmpty()) return
    ink.textSize = 100f
    ink.getTextBounds(text, 0, text.length, b)
    if (b.width() == 0 || b.height() == 0) return
    ink.textSize = minOf(boxW / b.width(), boxH / b.height(), geo.textSize / 100f) * 100f
    ink.color = Palette.Ink.toArgb()
    drawCentered(canvas, ink, text, cx, cy)
}

/** A riwaya's basmala, in that Mushaf's font, in the middle of its line. */
private fun drawRiwayaBasmala(canvas: android.graphics.Canvas, ink: Paint, text: String, geo: PageGeometry, row: PlacedRow) {
    ink.textSize = 100f
    val b = Rect()
    ink.getTextBounds(text, 0, text.length, b)
    if (b.width() == 0 || b.height() == 0) return
    ink.textSize = minOf(geo.width * 0.7f / b.width() * 100f, row.height * 0.9f / b.height() * 100f, geo.textSize)
    ink.color = Palette.Ink.toArgb()
    drawCentered(canvas, ink, text, geo.left + geo.width / 2f, row.top + row.height / 2f)
}

/**
 * An ayah of a riwaya Mushaf, as that Mushaf writes it, with buttons to copy or share it with its surah, number and
 * riwaya: "… ﴿٥﴾" then "[سورة البقرة، الآية ٥، برواية ورش عن نافع]". The number is the riwaya's own count of the ayah.
 */
@Composable
private fun RiwayaAyahDialog(quran: Quran, loaded: RiwayatData.Loaded, ref: AyahRef, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val riwaya = loaded.riwaya
    val name = if (isArabic()) riwaya.nameAr else riwaya.nameEn
    val text = remember(ref) { loaded.ayahText(ref.surah, ref.ayah) }
    val body = text + " " + AyahText.number(ref.ayah)
    val source = stringResource(R.string.riwaya_share_ref, surahLabel(quran.surah(ref.surah)), num(ref.ayah), name)
    val full = "$body\n[$source]"
    val copied = stringResource(R.string.ayah_copied)
    val shareTitle = stringResource(R.string.ayah_share)
    val family = remember(loaded) { FontFamily(androidx.compose.ui.text.font.Typeface(loaded.face)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mushaf_ayah_title, surahLabel(quran.surah(ref.surah)), num(ref.ayah))) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.riwaya_of, name), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(6.dp))
                Text(text, style = QuranStyle.copy(fontFamily = family, fontSize = 24.sp, lineHeight = 52.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { copyAyah(context, full, copied); onDismiss() }) {
                    Icon(ItqanIcons.Copy, contentDescription = null, tint = Palette.GreenText)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ayah_copy), color = Palette.GreenText)
                }
                TextButton(onClick = { shareAyah(context, full, shareTitle); onDismiss() }) {
                    Icon(ItqanIcons.Share, contentDescription = null, tint = Palette.GreenText)
                    Spacer(Modifier.width(6.dp))
                    Text(shareTitle, color = Palette.GreenText)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Palette.Muted) } },
    )
}

/** The page word under a tap, when the tap is on the word itself (or within a little of it). */
private fun PageGeometry.wordAt(x: Float, y: Float): MushafLayout.Word? {
    val row = rows.firstOrNull { y >= it.top && y < it.top + it.height && it.words.isNotEmpty() } ?: return null
    val slack = textSize * 0.1f
    return row.words.firstOrNull { x >= it.left - slack && x <= it.left + it.width + slack && !it.word.marker }?.word
}

/**
 * Draws [text] (a right-to-left word) with its left edge at [left]: each run of letters in the colour of its kind by
 * [spans] (triples of kind, start and end), the rest in [ink]. Each run is drawn with the whole word as its context, so
 * the letters join and the marks sit as in the plain word.
 */
internal fun drawColouredWord(canvas: android.graphics.Canvas, text: String, left: Float, y: Float, paint: Paint, spans: IntArray, ink: Int) {
    val n = text.length
    val total = paint.getRunAdvance(text, 0, n, 0, n, true, n)
    val runs = com.hazem.itqan.mushaf.colourRuns(n, spans)
    var i = 0
    while (i < runs.size) {
        val s = runs[i]; val e = runs[i + 1]; val kind = runs[i + 2]
        val end = paint.getRunAdvance(text, 0, n, 0, n, true, e)
        paint.color = if (kind < 0) ink else Palette.riwayaKind(kind).toArgb()
        canvas.drawTextRun(text, s, e, 0, n, left + total - end, y, true, paint)
        i += 3
    }
}


/** The word [glyph] with its parts in the colours of their kinds, for showing it in Compose text. */
internal fun colouredWord(glyph: String, spans: IntArray?): AnnotatedString = buildAnnotatedString {
    append(glyph)
    if (spans == null) {
        addStyle(SpanStyle(color = Palette.riwayaKind(RiwayaKind.USUL.ordinal)), 0, glyph.length)
        return@buildAnnotatedString
    }
    var i = 0
    while (i + 2 < spans.size) {
        val st = spans[i + 1].coerceIn(0, glyph.length)
        val en = spans[i + 2].coerceIn(st, glyph.length)
        addStyle(SpanStyle(color = Palette.riwayaKind(spans[i])), st, en)
        i += 3
    }
}

/**
 * The book's words for each kind of its key (and our own for the grey), as the key and the word's card show them;
 * [short] gives the short names of the legend above the page.
 */
@Composable
internal fun kindLabel(k: RiwayaKind, short: Boolean = false): String = stringResource(
    if (short) when (k) {
        RiwayaKind.USUL -> R.string.riwaya_kind_usul_short
        RiwayaKind.NAQL -> R.string.riwaya_kind_naql_short
        RiwayaKind.IMALA -> R.string.riwaya_kind_imala_short
        RiwayaKind.IBDAL -> R.string.riwaya_kind_ibdal_short
        RiwayaKind.IDGHAM -> R.string.riwaya_kind_idgham_short
        RiwayaKind.GREY -> R.string.riwaya_kind_grey_short
    } else when (k) {
        RiwayaKind.USUL -> R.string.riwaya_kind_usul
        RiwayaKind.NAQL -> R.string.riwaya_kind_naql
        RiwayaKind.IMALA -> R.string.riwaya_kind_imala
        RiwayaKind.IBDAL -> R.string.riwaya_kind_ibdal
        RiwayaKind.IDGHAM -> R.string.riwaya_kind_idgham
        RiwayaKind.GREY -> R.string.riwaya_kind_grey
    },
)

@Composable
private fun KindSwatch(k: RiwayaKind) {
    Box(Modifier.size(10.dp).background(Palette.riwayaKind(k.ordinal), RoundedCornerShape(3.dp)))
}

/** Turns the colouring of the words read differently from Hafs on and off. */
@Composable
private fun DiffToggle(on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!on) }, modifier = modifier) {
        Icon(
            ItqanIcons.Eye,
            contentDescription = stringResource(if (on) R.string.riwaya_diff_off else R.string.riwaya_diff_on),
            tint = if (on) Palette.GoldText else Palette.Muted,
        )
    }
}

/**
 * What the colours mean, above the page while the colouring is on: the kinds of al-Ma'sarawi's key that this riwaya
 * has, in the book's words, and a button that opens the whole key with its source.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiffLegend(kinds: List<RiwayaKind>) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in kinds) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                    KindSwatch(k)
                    Spacer(Modifier.width(4.dp))
                    Text(kindLabel(k, short = true), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                }
            }
        }
        TextButton(onClick = { open = true }) { Text(stringResource(R.string.riwaya_key_open), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText) }
    }
    if (open) DiffKeyDialog(kinds) { open = false }
}

/** The whole colour key: each kind in the book's words, what is coloured, the grey's own line and the book it follows. */
@Composable
private fun DiffKeyDialog(kinds: List<RiwayaKind>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.riwaya_key_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                for (k in kinds) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 4.dp)) {
                        Box(Modifier.padding(top = 5.dp)) { KindSwatch(k) }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (k == RiwayaKind.GREY) stringResource(R.string.riwaya_key_grey) else kindLabel(k),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.riwaya_key_how), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.riwaya_key_source), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.riwaya_diff_tap), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Palette.GreenText) } },
    )
}

/**
 * A word of a riwaya Mushaf read differently from Hafs: the word as this Mushaf writes it, the Hafs word at that place
 * as the Complex's Hafs Mushaf writes it (in that Mushaf's font) with its ayah, and whether the letters or only the
 * vowels and signs differ.
 */
@Composable
private fun RiwayaDiffDialog(
    quran: Quran, loaded: RiwayatData.Loaded, word: MushafLayout.Word, diff: RiwayaDiff, bayts: IntArray?,
    onBayt: (Int) -> Unit, onAyah: () -> Unit, onDismiss: () -> Unit,
) {
    val riwaya = loaded.riwaya
    val name = if (isArabic()) riwaya.nameAr else riwaya.nameEn
    val family = remember(loaded) { FontFamily(androidx.compose.ui.text.font.Typeface(loaded.face)) }
    val hafsFamily = remember(loaded) { loaded.hafsFace?.let { FontFamily(androidx.compose.ui.text.font.Typeface(it)) } ?: QuranStyle.fontFamily }
    val big = QuranStyle.copy(fontSize = 30.sp, lineHeight = 60.sp)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.riwaya_diff_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.riwaya_diff_in, name), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Text(colouredWord(word.glyph, diff.spansFor(word.glyph)), style = big.copy(fontFamily = family, color = Palette.Ink), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.riwaya_diff_place, surahLabel(quran.surah(word.surah)), num(word.ayah)),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Palette.Line)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.riwaya_diff_in, stringResource(R.string.riwaya_hafs)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                if (diff.hafs.isEmpty()) {
                    Text(stringResource(R.string.riwaya_diff_not_in_hafs), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                } else {
                    Text(diff.hafs, style = big.copy(fontFamily = hafsFamily), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.riwaya_diff_place, surahLabel(quran.surah(diff.hafsSurah)), num(diff.hafsAyah)),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                for (k in diff.kinds) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 2.dp)) {
                        Box(Modifier.padding(top = 5.dp)) { KindSwatch(k) }
                        Spacer(Modifier.width(8.dp))
                        Text(if (k == RiwayaKind.GREY) stringResource(R.string.riwaya_key_grey) else kindLabel(k), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val note = if (isArabic()) diff.noteAr else diff.noteEn
                if (note != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium)
                }
                if (note != null) Text(stringResource(R.string.riwaya_diff_unwritten), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                if (bayts != null && bayts.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = Palette.Line)
                    Spacer(Modifier.height(10.dp))
                    val names = bayts.map { num(it) }
                    Text(
                        stringResource(R.string.riwaya_diff_bayt, names.joinToString(stringResource(R.string.riwaya_diff_bayt_and))),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    bayts.forEachIndexed { i, n ->
                        TextButton(onClick = { onBayt(n) }) { Text(stringResource(R.string.riwaya_diff_bayt_open, names[i]), color = Palette.GreenText) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onAyah) { Text(stringResource(R.string.riwaya_diff_ayah), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Palette.Muted) } },
    )
}
