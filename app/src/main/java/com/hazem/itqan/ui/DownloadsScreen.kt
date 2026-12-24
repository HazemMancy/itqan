package com.hazem.itqan.ui

import android.content.Context
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hazem.itqan.R
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.data.Store
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.IsnadData
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.hadith.RijalMore
import com.hazem.itqan.hadith.SharhData
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.listen.ReciterDownload
import com.hazem.itqan.listen.SurahAudio
import com.hazem.itqan.mushaf.RiwayatData
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.tafsir.TafsirData
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where one download stands, the same for every kind of resource on the Downloads page. */
sealed interface Dl {
    data object Missing : Dl
    /** Part of it is on the phone (a paused Mushaf, or a reciter's ayahs played so far). */
    data class Partial(val fraction: Float) : Dl
    data class Running(val fraction: Float?) : Dl
    data object Waiting : Dl
    data object Ready : Dl
    data class Failed(val message: String?) : Dl
}

/** One row of the Downloads page: a book, a model, the Mushaf pages or a reciter. */
class DlEntry(
    val key: String,
    val title: @Composable () -> String,
    /** Download size in MB, or null when it isn't known before downloading. */
    val mb: Int?,
    val state: Flow<Dl>,
    val refresh: (Context) -> Unit,
    val start: (Context) -> Unit,
    val pause: ((Context) -> Unit)? = null,
    val delete: ((Context) -> Unit)? = null,
    /** The accurate model: the user agrees to its licence before the first download. */
    val consent: Boolean = false,
    /** Deleting it also turns off the check that uses it. */
    val turnsOff: Boolean = false,
)

/** Every resource the app downloads, in the sections of the Downloads page. */
object Downloads {
    private fun SinglePack.entry(key: String, onDelete: ((Context) -> Unit)? = null, title: @Composable () -> String) = DlEntry(
        key, title, downloadMb,
        state.map {
            when (it) {
                SinglePack.State.Missing -> Dl.Missing
                is SinglePack.State.Downloading -> Dl.Running(if (it.unpacking) null else it.fraction)
                SinglePack.State.Ready -> Dl.Ready
                is SinglePack.State.Failed -> Dl.Failed(it.message)
            }
        },
        refresh = { refresh(it) }, start = { ensure(it) }, delete = { c -> onDelete?.invoke(c) ?: delete(c) },
    )

    fun quran(context: Context, store: Store): List<DlEntry> {
    val app = context.applicationContext
    // A Mushaf on hold isn't offered for download; a copy already on the phone stays there for when it comes back.
    return RiwayatData.shown.filter { !it.onHold }.map { r ->
        r.pack.entry("riwaya-${r.id}", onDelete = { c -> RiwayatData.delete(c, r) }) {
            stringResource(R.string.dl_riwaya, if (isArabic()) r.nameAr else r.nameEn)
        }
    } + listOf(
        DlEntry(
            "engine", { stringResource(R.string.dl_engine) }, ReciteEngine.FIRST_DOWNLOAD_MB,
            ReciteEngine.state.map {
                when (it) {
                    EngineState.Idle -> if (ReciteEngine.isDownloaded(app)) Dl.Ready else Dl.Missing
                    is EngineState.Loading -> Dl.Running(it.fraction)
                    EngineState.Ready -> Dl.Ready
                    is EngineState.Failed -> Dl.Failed(it.message)
                }
            }.flowOn(Dispatchers.IO),
            refresh = {}, start = { ReciteEngine.load(it) },
        ),
        DlEntry(
            "harakat", { stringResource(when (HarakatModel.choice(app)) { HarakatModel.Choice.AIO -> R.string.dl_harakat_aio; HarakatModel.Choice.ITQAN -> R.string.dl_harakat_itqan; else -> R.string.dl_harakat }) }, HarakatModel.sizeMb(app),
            HarakatModel.state.map {
                when (it) {
                    HarakatModel.State.Missing -> Dl.Missing
                    is HarakatModel.State.Downloading -> Dl.Running(it.fraction)
                    HarakatModel.State.Ready -> Dl.Ready
                    is HarakatModel.State.Failed -> Dl.Failed(it.message)
                }
            },
            refresh = { HarakatModel.refresh(it) }, start = { HarakatModel.ensure(it) },
            delete = { c -> store.updateSettings { s -> s.copy(harakatCheck = false) }; HarakatModel.delete(c) },
            turnsOff = true,
        ),
    )
    }

    fun tafsir(): List<DlEntry> = TafsirData.BOOKS.map { b ->
        DlEntry(
            "tafsir-${b.id}", { if (isArabic()) b.titleAr else b.titleEn }, b.downloadMb,
            TafsirData.states.map {
                when (val s = it[b.id] ?: TafsirData.State.Missing) {
                    TafsirData.State.Missing -> Dl.Missing
                    is TafsirData.State.Downloading -> Dl.Running(if (s.unpacking) null else s.fraction)
                    TafsirData.State.Ready -> Dl.Ready
                    is TafsirData.State.Failed -> Dl.Failed(s.message)
                }
            },
            refresh = { TafsirData.refresh(it) }, start = { TafsirData.ensure(it, b.id) }, delete = { TafsirData.delete(it, b.id) },
        )
    }

    fun hadith(): List<DlEntry> = listOf(
        DlEntry(
            "hadith", { stringResource(R.string.dl_hadith) }, HadithData.DOWNLOAD_MB,
            HadithData.state.map {
                when (it) {
                    HadithData.State.Missing -> Dl.Missing
                    is HadithData.State.Downloading -> Dl.Running(if (it.unpacking) null else it.fraction)
                    HadithData.State.Ready -> Dl.Ready
                    is HadithData.State.Failed -> Dl.Failed(it.message)
                }
            },
            refresh = { HadithData.refresh(it) }, start = { HadithData.ensure(it) }, delete = { HadithData.delete(it) },
        ),
        HadithData.MORE.entry("hadith-more") { stringResource(R.string.hadith_more_title) },
    ) + SharhData.DOWNLOADS.map { b -> b.pack.entry("sharh-${b.nameEn}") { if (isArabic()) b.nameAr else b.nameEn } }

    fun narrators(): List<DlEntry> = listOf(
        RijalData.PACK.entry("rijal") { stringResource(R.string.rijal_title) },
        RijalMore.PACK.entry("rijal-more") { stringResource(R.string.rijal_more_title) },
        IsnadData.PACK.entry("isnad") { stringResource(R.string.isnad_pack_title) },
    )

    fun reciters(quran: Quran): List<DlEntry> = AyahPlayer.RECITERS.map { r ->
        reciterEntry(quran, r.id) { if (isArabic()) r.nameAr else r.nameEn }
    }

    /** The whole-surah recitations, each named with its riwaya and kind. */
    fun wholeSurahs(quran: Quran): List<DlEntry> = SurahAudio.RECITERS.map { r ->
        reciterEntry(quran, r.id) { surahReciterName(r) }
    }

    private fun reciterEntry(quran: Quran, id: String, title: @Composable () -> String): DlEntry {
        val total = ReciterDownload.total(id)
        return DlEntry(
            "reciter-$id", title, ReciterDownload.SIZE_MB[id],
            ReciterDownload.states.map {
                when (val s = it[id] ?: ReciterDownload.State.Idle(0)) {
                    is ReciterDownload.State.Idle -> when {
                        s.have >= total -> Dl.Ready
                        s.have <= 0 -> Dl.Missing
                        else -> Dl.Partial(s.have.toFloat() / total)
                    }
                    is ReciterDownload.State.Waiting -> Dl.Waiting
                    is ReciterDownload.State.Running -> Dl.Running(s.have.toFloat() / total)
                    is ReciterDownload.State.Failed -> Dl.Failed(s.message)
                }
            },
            refresh = { ReciterDownload.refresh(it) }, start = { ReciterDownload.start(it, quran, id) },
            pause = { ReciterDownload.pause(it, id) }, delete = { ReciterDownload.delete(it, id) },
        )
    }
}

/** "Download all": the books and models one after another, so one slow file doesn't hold up the rest. */
object DownloadAll {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var current: DlEntry? = null
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    /** (the one downloading now, how many) while it runs. */
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()

    fun run(context: Context, entries: List<DlEntry>) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            try {
                val todo = entries.filter { it.state.first() != Dl.Ready }
                todo.forEachIndexed { i, e ->
                    _progress.value = (i + 1) to todo.size
                    if (e.state.first() == Dl.Ready) return@forEachIndexed
                    current = e
                    e.start(app)
                    // It starts, finishes, or fails; then wait until it is no longer downloading.
                    withTimeoutOrNull(20_000) { e.state.first { it is Dl.Running || it is Dl.Waiting || it == Dl.Ready || it is Dl.Failed } }
                    e.state.first { it !is Dl.Running && it !is Dl.Waiting }
                }
            } finally {
                current = null
                _progress.value = null
            }
        }
    }

    /** Stops the queue; the one downloading now is paused when it can be, and otherwise finishes. */
    fun stop(context: Context) {
        job?.cancel()
        current?.pause?.invoke(context.applicationContext)
    }
}

@Composable
private fun mbText(mb: Int?): String = if (mb == null) "" else num(mb)

@Composable
fun DownloadsScreen(quran: Quran, store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by store.data.collectAsState()
    val quranEntries = remember { Downloads.quran(context, store) }
    val tafsir = remember { Downloads.tafsir() }
    val hadith = remember { Downloads.hadith() }
    val narrators = remember { Downloads.narrators() }
    val reciters = remember { Downloads.reciters(quran) }
    val wholeSurahs = remember { Downloads.wholeSurahs(quran) }
    val books = remember { quranEntries + tafsir + hadith + narrators }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { (books + reciters).forEach { runCatching { it.refresh(context) } } } }

    val states = books.associate { e -> e.key to e.state.collectAsState(initial = Dl.Missing).value }
    val reciterStates = (reciters + wholeSurahs).associate { e -> e.key to e.state.collectAsState(initial = Dl.Missing).value }
    val agreed = settings.settings.accurateAgreed
    val remainingMb = books.sumOf { e ->
        val mb = e.mb ?: 0
        when (val s = states[e.key]) {
            Dl.Ready -> 0
            is Dl.Partial -> (mb * (1f - s.fraction)).toInt()
            is Dl.Running -> (mb * (1f - (s.fraction ?: 0f))).toInt()
            else -> mb
        }
    }
    val queue by DownloadAll.progress.collectAsState()
    var askConsent by remember { mutableStateOf<(() -> Unit)?>(null) }
    var skipConsent by remember { mutableStateOf<(() -> Unit)?>(null) }
    var askReciters by remember { mutableStateOf(false) }

    // Only the entries that ask for a licence first wait for it; the rest download straight away. Since 1.9.0 no entry
    // asks (the accurate model is gone), and "first { it.consent }" on an empty match crashed the app here.
    fun downloadAll() {
        val needConsent = books.filter { it.consent && states[it.key] != Dl.Ready }
        if (!agreed && needConsent.isNotEmpty()) {
            askConsent = { agreeAccurate(store, context); DownloadAll.run(context, books) }
            skipConsent = { DownloadAll.run(context, books.filter { !it.consent }) }
        } else DownloadAll.run(context, books)
    }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.downloads_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(10.dp))
                val q = queue
                when {
                    q != null -> {
                        Text(stringResource(R.string.dl_all_running, num(q.first), num(q.second)), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { DownloadAll.stop(context) }) { Text(stringResource(R.string.dl_stop), color = Palette.Red) }
                    }
                    remainingMb <= 0 && books.all { states[it.key] == Dl.Ready } ->
                        Text(stringResource(R.string.dl_all_done), style = MaterialTheme.typography.bodyMedium, color = Palette.GreenText)
                    else -> Button(
                        onClick = { downloadAll() },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Green),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.dl_all, num(remainingMb.coerceAtLeast(1)))) }
                }
            }

            DlSection(stringResource(R.string.dl_section_quran), quranEntries, states, agreed) { e, go -> askConsent = { agreeAccurate(store, context); go() }; skipConsent = {} }
            DlSection(stringResource(R.string.dl_section_tafsir), tafsir, states, agreed)
            DlSection(stringResource(R.string.dl_section_hadith), hadith, states, agreed)
            DlSection(stringResource(R.string.dl_section_narrators), narrators, states, agreed)

            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.dl_section_reciters), style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                Text(stringResource(R.string.dl_reciters_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(8.dp))
                if (reciters.any { reciterStates[it.key] != Dl.Ready }) {
                    OutlinedButton(onClick = { askReciters = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.dl_reciters_all), color = Palette.GreenText)
                    }
                }
                reciters.forEach { e ->
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Palette.Line)
                    DlRow(e, reciterStates[e.key] ?: Dl.Missing, agreed, onConsent = null)
                }
            }

            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.dl_section_whole), style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                Text(stringResource(R.string.dl_whole_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                wholeSurahs.forEach { e ->
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Palette.Line)
                    DlRow(e, reciterStates[e.key] ?: Dl.Missing, agreed, onConsent = null)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    askConsent?.let { agree ->
        AccurateConsentDialog(
            onAgree = { askConsent = null; skipConsent = null; agree() },
            onDismiss = { val skip = skipConsent; askConsent = null; skipConsent = null; skip?.invoke() },
        )
    }
    if (askReciters) {
        val freeGb = remember { runCatching { StatFs(context.filesDir.path).availableBytes / 1_000_000_000.0 }.getOrDefault(0.0) }
        val knownGb = (AyahPlayer.RECITERS.sumOf { ReciterDownload.SIZE_MB[it.id] ?: 0 } + 500) / 1000
        AlertDialog(
            onDismissRequest = { askReciters = false },
            containerColor = Palette.Card,
            title = { Text(stringResource(R.string.dl_reciters_confirm_title, num(AyahPlayer.RECITERS.size))) },
            text = {
                Text(
                    stringResource(R.string.dl_reciters_confirm, num(knownGb), localDigits("%.1f".format(java.util.Locale.US, freeGb), isArabic())),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askReciters = false
                    reciters.forEach { e -> if (reciterStates[e.key] != Dl.Ready) e.start(context) }
                }) { Text(stringResource(R.string.dl_reciters_yes), color = Palette.GreenText) }
            },
            dismissButton = { TextButton(onClick = { askReciters = false }) { Text(stringResource(R.string.hadith_delete_no), color = Palette.Muted) } },
        )
    }
}

@Composable
private fun DlSection(
    title: String,
    entries: List<DlEntry>,
    states: Map<String, Dl>,
    agreed: Boolean,
    onConsent: ((DlEntry, () -> Unit) -> Unit)? = null,
) {
    ItqanCard(padding = 16.dp) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
        entries.forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Palette.Line) else Spacer(Modifier.height(6.dp))
            DlRow(e, states[e.key] ?: Dl.Missing, agreed, onConsent)
        }
    }
}

@Composable
private fun DlRow(e: DlEntry, state: Dl, agreed: Boolean, onConsent: ((DlEntry, () -> Unit) -> Unit)?) {
    val context = LocalContext.current
    val title = e.title()
    var asking by remember { mutableStateOf(false) }
    fun start() {
        if (e.consent && !agreed && onConsent != null) onConsent(e) { e.start(context) } else e.start(context)
    }
    // The name and its state on the left, a short button on the right (its full words, such as "Download Saud
    // Al-Shuraim", are read out by TalkBack): the button used to repeat the reciter's long name, and in Arabic it took
    // two or three lines under each one, which left wide empty gaps between the reciters.
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = Palette.Ink)
                val size = if (e.mb == null) stringResource(R.string.dl_size_unknown) else stringResource(R.string.dl_size, mbText(e.mb))
                val line = when (state) {
                    Dl.Ready -> stringResource(R.string.dl_state_ready, size)
                    Dl.Missing -> stringResource(R.string.dl_state_missing, size)
                    is Dl.Partial -> stringResource(R.string.dl_state_partial, num((state.fraction * 100).toInt().coerceIn(1, 99)), size)
                    is Dl.Running -> if (state.fraction == null) stringResource(R.string.dl_state_preparing)
                        else stringResource(R.string.dl_state_running, num((state.fraction * 100).toInt().coerceIn(0, 100)))
                    Dl.Waiting -> stringResource(R.string.dl_state_waiting)
                    is Dl.Failed -> stringResource(R.string.dl_state_failed)
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = if (state is Dl.Failed) Palette.Red else if (state == Dl.Ready) Palette.GreenText else Palette.Muted)
            }
            when (state) {
                Dl.Missing, is Dl.Failed -> RowButton(
                    stringResource(if (state is Dl.Failed) R.string.dl_btn_retry else R.string.dl_btn_download),
                    stringResource(if (state is Dl.Failed) R.string.dl_retry else R.string.dl_download, title), Palette.GreenText,
                ) { start() }
                is Dl.Partial -> RowButton(stringResource(R.string.dl_btn_resume), stringResource(R.string.dl_resume, title), Palette.GreenText) { start() }
                is Dl.Running, Dl.Waiting -> e.pause?.let { p -> RowButton(stringResource(R.string.dl_btn_pause), stringResource(R.string.dl_pause, title), Palette.GoldText) { p(context) } }
                Dl.Ready -> Unit
            }
            val canDelete = state == Dl.Ready || (state is Dl.Partial && e.pause != null) || (state is Dl.Failed && e.pause != null)
            if (e.delete != null && canDelete) {
                RowButton(stringResource(R.string.dl_btn_delete), stringResource(R.string.pack_delete, title), Palette.Muted) { asking = true }
            }
        }
        if (state is Dl.Running) {
            Spacer(Modifier.height(4.dp))
            if (state.fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.Line)
            else LinearProgressIndicator(progress = { state.fraction ?: 0f }, modifier = Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.Line)
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            containerColor = Palette.Card,
            title = { Text(stringResource(R.string.pack_delete, title)) },
            text = { Text(stringResource(if (e.turnsOff) R.string.dl_delete_model_confirm else R.string.dl_delete_confirm), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { asking = false; e.delete?.invoke(context) }) { Text(stringResource(R.string.hadith_delete_yes), color = Palette.Red) } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.hadith_delete_no), color = Palette.GreenText) } },
        )
    }
}

/** A download row's short button; [full] names the item, for TalkBack and the screen checks. */
@Composable
private fun RowButton(label: String, full: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp), modifier = Modifier.semantics { contentDescription = full }) {
        Text(label, color = color, maxLines = 1)
    }
}
