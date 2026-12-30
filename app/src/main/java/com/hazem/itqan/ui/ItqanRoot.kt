package com.hazem.itqan.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hazem.itqan.R
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.GoalPlan
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.Progress
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.Revision
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.Task
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.mushaf.MushafFonts
import com.hazem.itqan.mushaf.MushafLayout
import com.hazem.itqan.recite.ReciteMode
import com.hazem.itqan.recite.ReciteViewModel
import com.hazem.itqan.salah.WirdAlarms
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.update.Updater
import com.hazem.itqan.widget.SalahWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** In the bar's order (right to left in Arabic): Quran, Hadith, Home in the middle (where the app opens), Prayer, Adhkar. */
enum class Tab(val label: Int) { QURAN(R.string.tab_quran), HADITH(R.string.tab_hadith), HOME(R.string.tab_home), SALAH(R.string.tab_salah), ADHKAR(R.string.tab_adhkar) }

enum class Overlay { NONE, SETTINGS, ABOUT, LATENCY, DOWNLOADS, MUSHAF, MISTAKES, ADHKAR, TASBIH, DHIKR_STATS, QIBLA, SALAH_SETTINGS, CITY, RECITE, MUTUN, AWRAD, READING_GOAL, REVISION, REMINDERS, TASKS, TASK_EDIT, BACKUP }

/** The pages of the awrad and the to-do list: what is opened from one of them comes back to it. */
private val AWRAD_PAGES = setOf(Overlay.AWRAD, Overlay.READING_GOAL, Overlay.REVISION, Overlay.REMINDERS, Overlay.TASKS, Overlay.TASK_EDIT)

/**
 * What a tapped notification or the widget asked to open ("salah", "adhkar:<chapter>", "tasbih", "wird",
 * "mushaf", "awrad", "revision", "tasks", "task:<id>"). MainActivity
 * sets it; ItqanRoot opens it and clears it.
 */
object PendingOpen {
    val target = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

@Composable
fun ItqanRoot() {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val data by store.data.collectAsStateWithLifecycle()
    val quran by produceState<Quran?>(null) { value = Quran.load(context) }
    // The chosen listening speed holds wherever a recitation starts.
    LaunchedEffect(Unit) { com.hazem.itqan.listen.AyahPlayer.setSpeed(store.current.settings.listenSpeed) }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var quranPane by rememberSaveable { mutableStateOf(QuranPane.MUSHAF) }
    var mutunBook by rememberSaveable { mutableStateOf(com.hazem.itqan.mutun.Mutun.Book.SHATIBIYYA) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var passageId by rememberSaveable { mutableStateOf<String?>(null) }
    var reciteMode by rememberSaveable { mutableStateOf(ReciteMode.SHOW) }
    // The mistake review still to go (passage ids), after the one open in Recite.
    var reviewQueue by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var adhkarId by rememberSaveable { mutableStateOf("morning") }
    // Where the city list goes back to: Prayer settings, or the Qibla screen it was opened from.
    var cityBack by rememberSaveable { mutableStateOf(Overlay.SALAH_SETTINGS) }
    // Where the dhikr statistics go back to: the tasbih, or the Adhkar tab.
    var statsBack by rememberSaveable { mutableStateOf(Overlay.NONE) }
    // Where a page of the awrad goes back to, and where a screen opened from one of them does.
    var pageBack by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var contentBack by rememberSaveable { mutableStateOf(Overlay.NONE) }
    LaunchedEffect(overlay) { if (overlay == Overlay.NONE || overlay in AWRAD_PAGES) contentBack = Overlay.NONE }
    var editTask by rememberSaveable { mutableStateOf<String?>(null) }
    var hifzGoal by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val reciteVm: ReciteViewModel = viewModel()

    // A quiet update check each time the app opens, and when it comes back to the front after a few hours. A new
    // version shows the update popup (UpdateDialog below). Coming back after allowing installs goes on with the update.
    var checkedThisLaunch by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        Updater.onResume(context)
        val s = store.current.settings
        val now = System.currentTimeMillis()
        if (s.autoUpdateCheck && (!checkedThisLaunch || now - s.lastUpdateCheck > 6 * 60 * 60 * 1000L)) {
            checkedThisLaunch = true
            Updater.check(quiet = true, skipped = s.skippedVersion) {
                store.updateSettings { it.copy(lastUpdateCheck = now) }
            }
        }
    }

    // The harakat check is on by default: fetch its model in the background, so it's ready by the first recitation. It is
    // 111 MB (1.16.0): on a metered connection it waits for the reader's tap (the recitation screen and Settings say its
    // size), and once the notice is read.
    LaunchedEffect(Unit) {
        HarakatModel.refresh(context)
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        // 1.17.0: the check is always on; a reader who has seen its notice (and so recited with it) gets a missing model back on Wi-Fi.
        if (store.current.settings.aioNoticeSeen && cm?.isActiveNetworkMetered == false) HarakatModel.ensure(context)
        // 1.9.9: Itqan's two adhans are the prayers' sound by default; they download by themselves (about 6 MB), and until
        // they are on the phone the alert uses Android's notification sound.
        store.current.settings.salah.sounds.filter { it.startsWith("adhan:") }.distinct()
            .mapNotNull { com.hazem.itqan.salah.Adhans.byId(it.removePrefix("adhan:")) }
            .forEach { if (com.hazem.itqan.salah.Adhans.uri(context, it.id) == null) com.hazem.itqan.salah.Adhans.download(context, it) }
        // 1.9.0: one model checks recitation and tashkeel, so the accurate model (372 MB) that earlier versions downloaded
        // is no longer used: give the phone its space back.
        if (java.io.File(context.filesDir, "accurate").listFiles()?.isNotEmpty() == true) AccurateModel.delete(context)
    }

    // The Mushaf is inside the app (the King Fahd Complex's Hafs font and pages); its pages are read once now, so
    // recitation can open on the page at once. Up to 1.10, its 604 page fonts were downloaded: they are removed here.
    LaunchedEffect(Unit) {
        runCatching { MushafLayout.pages(context) }
        MushafFonts.removeOldDownload(context)
        // A riwaya Mushaf on the phone whose text has a newer version in this one: fetched now (about 1 MB each), not when
        // the reader next opens it, perhaps with no network.
        // While the riwayat are out of the app, their downloads leave the phone; the reader's choice and progress stay.
        withContext(Dispatchers.IO) {
            com.hazem.itqan.mushaf.RiwayatData.removeFromPhone(context)
            com.hazem.itqan.mushaf.RiwayatData.shown.filterNot { it.onHold }.forEach { it.pack.ensureIfReplaced(context) }
        }
    }

    UpdateDialog(store)
    AfterUpdateDialog(store)

    val q = quran
    if (q == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.GreenText) }
        return
    }
    val plan = remember(q) { Plan.build(q) }
    val progress = remember(q, plan, data) { Progress(q, plan, data) }

    val today = rememberToday().toEpochDay()
    DayPlan(store, data, progress, today)

    // Today's wird as the Today screen shows it, kept for the home screen widget and the reminder after Fajr.
    val wirdPortion = remember(progress, data.goalToday) {
        data.goalToday.mapNotNull(Passage::parse).map { progress.state(it) }.firstOrNull { it.stage != Stage.REVIEW } ?: progress.currentWird
    }
    val wirdText = wirdPortion?.passage?.let { stringResource(R.string.surah_name, passageTitle(q, it)) + " · " + passageRange(it) }
    LaunchedEffect(wirdText) { withContext(Dispatchers.Default) { SalahWidget.saveWird(context, wirdText) } }

    val weak = remember(progress) { progress.weakAyahs.map { it.first } }

    val pendingOpen by PendingOpen.target.collectAsStateWithLifecycle()

    fun openRecite(p: Passage, hide: Boolean, review: Boolean = false) {
        if (!review) {
            reviewing = false
            reviewQueue = emptyList()
        }
        if (overlay in AWRAD_PAGES) contentBack = overlay
        passageId = p.id
        reciteMode = if (hide) ReciteMode.HIDE else ReciteMode.SHOW
        overlay = Overlay.RECITE
    }

    /** Opens one of the awrad pages, coming back to the one it was opened from. */
    fun openPage(o: Overlay) {
        pageBack = if (overlay == Overlay.AWRAD || overlay == Overlay.TASKS || overlay == Overlay.SETTINGS) overlay else Overlay.NONE
        overlay = o
    }

    fun openContent(o: Overlay) {
        if (overlay in AWRAD_PAGES) contentBack = overlay
        overlay = o
    }

    /** The Mushaf at the page the reading wird goes on from. */
    fun openReading() {
        val g = store.current.awrad.reading
        if (g != null) {
            val t = Reading.today(g, store.current.awrad.pages, today)
            if (!t.done) store.updateSettings { it.copy(lastMushafPage = t.next) }
        }
        openContent(Overlay.MUSHAF)
    }

    fun openHifz() {
        wirdPortion?.let { openRecite(it.passage, false) } ?: run { overlay = Overlay.NONE; quranPane = QuranPane.MEMORIZE; tab = Tab.QURAN }
    }

    fun openWird(k: WirdKind) = when (k) {
        WirdKind.READING -> if (data.awrad.reading == null) openPage(Overlay.READING_GOAL) else openReading()
        WirdKind.REVISION -> openPage(Overlay.REVISION)
        WirdKind.HIFZ -> openHifz()
    }

    fun openLink(link: String) {
        when {
            link == "mushaf" -> openReading()
            link == "wird" -> openHifz()
            link == "revision" -> openPage(Overlay.REVISION)
            link == "mistakes" -> openContent(Overlay.MISTAKES)
            link.startsWith("adhkar:") -> { adhkarId = link.removePrefix("adhkar:"); openContent(Overlay.ADHKAR) }
            link == "tasbih" -> openContent(Overlay.TASBIH)
            link == "mutun" -> { mutunBook = com.hazem.itqan.mutun.Mutun.Book.SHATIBIYYA; openContent(Overlay.MUTUN) }
            link == "qibla" -> openContent(Overlay.QIBLA)
            link == "hadith" -> { overlay = Overlay.NONE; tab = Tab.HADITH }
            link == "salah" -> { overlay = Overlay.NONE; tab = Tab.SALAH }
        }
    }

    /** A task leads to its place in the app; one of the reader's own with no place opens to be read or changed. */
    fun openTask(t: Task) {
        when (t.id) {
            Task.READING -> openWird(WirdKind.READING)
            Task.REVISION -> openWird(WirdKind.REVISION)
            Task.HIFZ -> openWird(WirdKind.HIFZ)
            Task.MORNING -> openLink("adhkar:" + com.hazem.itqan.adhkar.Adhkar.MORNING)
            Task.EVENING -> openLink("adhkar:" + com.hazem.itqan.adhkar.Adhkar.EVENING)
            Task.SLEEP -> openLink("adhkar:" + com.hazem.itqan.adhkar.Adhkar.SLEEP)
            Task.WEAK -> openLink("mistakes")
            Task.HADITH -> scope.launch {
                val id = withContext(Dispatchers.IO) {
                    runCatching {
                        com.hazem.itqan.hadith.HadithData.refresh(context)
                        if (com.hazem.itqan.hadith.HadithData.state.value == com.hazem.itqan.hadith.HadithData.State.Ready) com.hazem.itqan.data.Daily.hadithId(context, today) else null
                    }.getOrNull()
                }
                if (id != null) {
                    HadithOpen.hadith.value = id
                    markDone(context, store, Task.HADITH, today)
                }
                openLink("hadith")
            }
            else -> if (t.link.isNotBlank()) openLink(t.link) else { editTask = t.id; openPage(Overlay.TASK_EDIT) }
        }
    }

    fun setGoal(id: String) = openPage(if (id == Task.READING) Overlay.READING_GOAL else Overlay.REVISION)

    // A search the notification-style intent asked the Mushaf to open with (used by the UI check).
    var mushafSearch by rememberSaveable { mutableStateOf<String?>(null) }
    var mushafSearchTurn by rememberSaveable { mutableStateOf(0) }
    // A search link opens the Mushaf on its search once; the Mushaf opened any other way opens on its pages.
    LaunchedEffect(overlay) { if (overlay != Overlay.MUSHAF) mushafSearch = null }
    LaunchedEffect(pendingOpen) {
        val open = pendingOpen ?: return@LaunchedEffect
        PendingOpen.target.value = null
        when {
            open == "salah" -> { overlay = Overlay.NONE; tab = Tab.SALAH }
            open == "tasbih" -> { tab = Tab.ADHKAR; overlay = Overlay.TASBIH }
            open.startsWith("tasbih:") -> {
                // The dhikr reminder opens the tasbih on its own dhikr (an index into the reminders, nothing else).
                open.removePrefix("tasbih:").toIntOrNull()?.let { com.hazem.itqan.adhkar.Adhkar.REMINDERS.getOrNull(it) }?.let { TasbihOpen.dhikr.value = it }
                tab = Tab.ADHKAR
                overlay = Overlay.TASBIH
            }
            open == "wird" -> wirdPortion?.let { openRecite(it.passage, false) } ?: run { overlay = Overlay.NONE; tab = Tab.HOME }
            open == "mushaf" -> openReading()
            open == "backup" -> overlay = Overlay.BACKUP
            open == "awrad" -> overlay = Overlay.AWRAD
            open == "revision" -> { pageBack = Overlay.NONE; overlay = Overlay.REVISION }
            open == "tasks" -> overlay = Overlay.TASKS
            open.startsWith("task:") -> store.current.awrad.tasks.firstOrNull { it.id == open.removePrefix("task:") }?.let { openTask(it) } ?: run { overlay = Overlay.TASKS }
            open.startsWith("adhkar:") -> { adhkarId = open.removePrefix("adhkar:"); tab = Tab.ADHKAR; overlay = Overlay.ADHKAR }
            open.startsWith("quran-search:") -> {
                mushafSearch = android.net.Uri.decode(open.removePrefix("quran-search:"))
                mushafSearchTurn++
                overlay = Overlay.MUSHAF
            }
            open.startsWith("narrator-search:") -> {
                HadithOpen.narrators.value = android.net.Uri.decode(open.removePrefix("narrator-search:"))
                overlay = Overlay.NONE
                tab = Tab.HADITH
            }
            // One hadith's page by its id (the sharh preview, .github/scripts/sharh6-preview.sh).
            open.startsWith("hadith:") -> {
                HadithOpen.hadith.value = open.removePrefix("hadith:").toIntOrNull()
                overlay = Overlay.NONE
                tab = Tab.HADITH
            }
            open.startsWith("hadith-search:") -> {
                HadithOpen.search.value = android.net.Uri.decode(open.removePrefix("hadith-search:"))
                overlay = Overlay.NONE
                tab = Tab.HADITH
            }
        }
    }

    BackHandler(enabled = overlay != Overlay.NONE || tab != Tab.HOME) {
        when (overlay) {
            Overlay.ABOUT, Overlay.LATENCY, Overlay.BACKUP, Overlay.DOWNLOADS -> overlay = Overlay.SETTINGS
            Overlay.SETTINGS, Overlay.SALAH_SETTINGS, Overlay.AWRAD, Overlay.TASKS -> overlay = Overlay.NONE
            Overlay.MUSHAF, Overlay.MISTAKES, Overlay.ADHKAR, Overlay.TASBIH, Overlay.QIBLA, Overlay.MUTUN -> overlay = contentBack
            Overlay.READING_GOAL, Overlay.REVISION, Overlay.REMINDERS, Overlay.TASK_EDIT -> overlay = pageBack
            Overlay.RECITE -> {
                overlay = contentBack
                reviewing = false
                reviewQueue = emptyList()
            }
            Overlay.CITY -> overlay = cityBack
            Overlay.DHIKR_STATS -> overlay = statsBack
            Overlay.NONE -> tab = Tab.HOME
        }
    }

    when (overlay) {
        Overlay.SETTINGS -> {
            SafeArea {
                SettingsScreen(q, store, data, onBack = { overlay = Overlay.NONE }, onAbout = { overlay = Overlay.ABOUT }, onLatency = { overlay = Overlay.LATENCY }, onDownloads = { overlay = Overlay.DOWNLOADS }, onReminders = { openPage(Overlay.REMINDERS) }, onBackup = { overlay = Overlay.BACKUP })
            }
            return
        }
        Overlay.LATENCY -> {
            SafeArea {
                LatencyScreen(onBack = { overlay = Overlay.SETTINGS })
            }
            return
        }
        Overlay.ABOUT -> {
            SafeArea {
                AboutScreen(onBack = { overlay = Overlay.SETTINGS })
            }
            return
        }
        Overlay.DOWNLOADS -> {
            SafeArea {
                DownloadsScreen(q, store, onBack = { overlay = Overlay.SETTINGS })
            }
            return
        }
        Overlay.MUSHAF -> {
            SafeArea {
                androidx.compose.runtime.key(mushafSearchTurn) {
                    MushafHost(q, store, onBack = { overlay = contentBack; mushafSearch = null }, onRecite = { mushafSearch = null; openRecite(it, false) }, search = mushafSearch)
                }
            }
            return
        }
        Overlay.MISTAKES -> {
            SafeArea {
                MistakesScreen(q, store, progress, onBack = { overlay = contentBack }, onReview = { list ->
                    if (list.isNotEmpty()) {
                        openRecite(list.first(), true, review = true)
                        reviewQueue = list.drop(1).map { it.id }
                        reviewing = true
                    }
                })
            }
            return
        }
        Overlay.ADHKAR -> {
            SafeArea { AdhkarScreen(adhkarId, onBack = { overlay = contentBack }, onAllSaid = {
                when (adhkarId) {
                    com.hazem.itqan.adhkar.Adhkar.MORNING -> markDone(context, store, Task.MORNING, today)
                    com.hazem.itqan.adhkar.Adhkar.EVENING -> markDone(context, store, Task.EVENING, today)
                    com.hazem.itqan.adhkar.Adhkar.SLEEP -> markDone(context, store, Task.SLEEP, today)
                }
            }) }
            return
        }
        Overlay.TASBIH -> {
            SafeArea { TasbihScreen(onBack = { overlay = contentBack }, onStats = { statsBack = Overlay.TASBIH; overlay = Overlay.DHIKR_STATS }) }
            return
        }
        Overlay.DHIKR_STATS -> {
            SafeArea { DhikrStatsScreen(onBack = { overlay = statsBack }) }
            return
        }
        Overlay.QIBLA -> {
            SafeArea { QiblaScreen(store, onBack = { overlay = contentBack }, onSetPlace = { cityBack = Overlay.QIBLA; overlay = Overlay.SALAH_SETTINGS }) }
            return
        }
        Overlay.SALAH_SETTINGS -> {
            SafeArea {
                SalahSettingsScreen(
                    store,
                    onBack = { overlay = if (cityBack == Overlay.QIBLA) Overlay.QIBLA else Overlay.NONE; cityBack = Overlay.SALAH_SETTINGS },
                    onCity = { overlay = Overlay.CITY },
                )
            }
            return
        }
        Overlay.CITY -> {
            SafeArea { CityPickerScreen(store, onBack = { overlay = Overlay.SALAH_SETTINGS }) }
            return
        }
        Overlay.RECITE -> {
            SafeArea {
                val passage = passageId?.let(Passage::parse) ?: progress.currentWird?.passage ?: plan.first()
                ReciteScreen(
                    q, store, reciteVm, passage, reciteMode,
                    onMode = { reciteMode = it },
                    onPassage = { passageId = it.id },
                    reviewLeft = reviewQueue.size,
                    onReviewNext = if (reviewing) ({
                        reviewQueue.firstOrNull()?.let { next ->
                            reviewQueue = reviewQueue.drop(1)
                            passageId = next
                            reciteMode = ReciteMode.HIDE
                        }
                    }) else null,
                    onReviewEnd = if (reviewing) ({
                        reviewing = false
                        reviewQueue = emptyList()
                    }) else null,
                    onBack = {
                        overlay = contentBack
                        reviewing = false
                        reviewQueue = emptyList()
                    },
                )
            }
            return
        }
        Overlay.MUTUN -> {
            SafeArea { MutunScreen(onBack = { overlay = contentBack }, startBook = mutunBook) }
            return
        }
        Overlay.AWRAD -> {
            SafeArea {
                AwradScreen(
                    q, store, wirdPortion, onBack = { overlay = Overlay.NONE }, onRead = ::openReading,
                    onReadingGoal = { openPage(Overlay.READING_GOAL) }, onRevision = { openPage(Overlay.REVISION) },
                    onHifz = ::openHifz, onHifzGoal = { hifzGoal = true }, onReminders = { openPage(Overlay.REMINDERS) },
                )
            }
            if (hifzGoal) GoalDialog(data.settings.goal, onDismiss = { hifzGoal = false }) { g -> hifzGoal = false; saveHifzGoal(store, g) }
            return
        }
        Overlay.READING_GOAL -> {
            SafeArea { ReadingGoalScreen(q, store, onBack = { overlay = pageBack }) }
            return
        }
        Overlay.REVISION -> {
            SafeArea { RevisionScreen(q, store, plan, progress, onBack = { overlay = pageBack }, onRecite = { openRecite(it, true) }) }
            return
        }
        Overlay.REMINDERS -> {
            SafeArea { RemindersScreen(store, onBack = { overlay = pageBack }) }
            return
        }
        Overlay.TASKS -> {
            SafeArea {
                TasksScreen(
                    q, store, wirdPortion, weak, onBack = { overlay = Overlay.NONE }, onOpen = ::openTask, onSetGoal = ::setGoal,
                    onEdit = { id -> editTask = id; openPage(Overlay.TASK_EDIT) },
                )
            }
            return
        }
        Overlay.BACKUP -> {
            SafeArea { BackupScreen(store, onBack = { overlay = Overlay.SETTINGS }) }
            return
        }
        Overlay.TASK_EDIT -> {
            SafeArea { TaskEditScreen(store, editTask, onBack = { overlay = pageBack }) }
            return
        }
        Overlay.NONE -> {}
    }

    val screens: @Composable () -> Unit = {
        when (tab) {
            Tab.HOME -> HomeScreen(
                q, store, wirdPortion, weak,
                HomeNav(
                    settings = { overlay = Overlay.SETTINGS },
                    prayer = { tab = Tab.SALAH },
                    mushaf = { overlay = Overlay.MUSHAF },
                    recite = {
                        val p = passageId?.let(Passage::parse) ?: progress.currentWird?.passage ?: plan.first()
                        openRecite(p, false)
                    },
                    awrad = { overlay = Overlay.AWRAD },
                    openWird = { openWird(it) },
                    tasks = { overlay = Overlay.TASKS },
                    openTask = { openTask(it) },
                    setGoal = { setGoal(it) },
                    mutun = { mutunBook = com.hazem.itqan.mutun.Mutun.Book.SHATIBIYYA; overlay = Overlay.MUTUN },
                    qibla = { overlay = Overlay.QIBLA },
                    tasbih = { overlay = Overlay.TASBIH },
                    adhkar = { adhkarId = it; overlay = Overlay.ADHKAR },
                    hadith = { id -> if (id != null) { HadithOpen.hadith.value = id; markDone(context, store, Task.HADITH, today) }; tab = Tab.HADITH },
                ),
            )
            Tab.QURAN -> QuranTab(
                q, store, progress,
                pane = quranPane,
                onPane = { quranPane = it },
                onOpenMushaf = { overlay = Overlay.MUSHAF },
                onRecite = { openRecite(it, false) },
                onReviewRecite = { openRecite(it, true) },
                onMistakes = { overlay = Overlay.MISTAKES },
                onMutun = { mutunBook = it; overlay = Overlay.MUTUN },
                onSettings = { overlay = Overlay.SETTINGS },
                onReminders = { openPage(Overlay.REMINDERS) },
                onAwrad = { openPage(Overlay.REVISION) },
            )
            Tab.SALAH -> SalahScreen(
                store,
                onSettings = { overlay = Overlay.SALAH_SETTINGS },
                onQibla = { overlay = Overlay.QIBLA },
                onAppSettings = { overlay = Overlay.SETTINGS },
            )
            Tab.HADITH -> HadithScreen(onSettings = { overlay = Overlay.SETTINGS })
            Tab.ADHKAR -> AdhkarTab(
                q, store,
                onAdhkar = { adhkarId = it; overlay = Overlay.ADHKAR },
                onTasbih = { overlay = Overlay.TASBIH },
                onStats = { statsBack = Overlay.NONE; overlay = Overlay.DHIKR_STATS },
                onSettings = { overlay = Overlay.SETTINGS },
            )
        }
    }
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = Palette.Green,
        selectedTextColor = Palette.Green,
        indicatorColor = Palette.GreenTint,
        unselectedIconColor = Palette.Muted,
        unselectedTextColor = Palette.Muted,
    )

    // The window already sits between the status bar and the navigation bar (see MainActivity), so nothing here adds
    // inset padding of its own: that would leave a gap above the screens.
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // Landscape: the tabs go down the side, so the screens keep the little height there is.
        Row(Modifier.fillMaxSize().background(Palette.Cream)) {
            NavigationRail(containerColor = Palette.Card, windowInsets = WindowInsets(0, 0, 0, 0)) {
                Spacer(Modifier.weight(1f))
                Tab.entries.forEach { t ->
                    NavigationRailItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon(), contentDescription = null) },
                        label = { Text(stringResource(t.label)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = Palette.Green,
                            selectedTextColor = Palette.Green,
                            indicatorColor = Palette.GreenTint,
                            unselectedIconColor = Palette.Muted,
                            unselectedTextColor = Palette.Muted,
                        ),
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) { screens() }
        }
        return
    }
    Scaffold(
        containerColor = Palette.Cream,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = Palette.Card, windowInsets = WindowInsets(0, 0, 0, 0)) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon(), contentDescription = null) },
                        label = { Text(stringResource(t.label)) },
                        colors = itemColors,
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.padding(inner)) { screens() }
    }
}

private fun markDone(context: android.content.Context, store: Store, id: String, today: Long) {
    store.updateAwrad { Awrad.setDone(it, id, today, true) }
    WirdAlarms.clearTask(context, id)
}

/**
 * The day's shares of the memorizing and revision goals, chosen once a day so the lists don't shift while the reader works
 * through them; and the days each wird was done, for the week's marks. A reminder of what was just done goes away.
 */
@Composable
private fun DayPlan(store: Store, data: AppData, progress: Progress, today: Long) {
    val context = LocalContext.current
    val goal = data.settings.goal
    LaunchedEffect(goal, data.goalDay, today) {
        if (goal != null && data.goalDay != today) {
            val left = progress.goalLeft(goal)
            val daily = GoalPlan.dailyWords(left.sumOf { progress.words(it) }, today, goal.endDay)
            val ids = GoalPlan.today(left, daily) { progress.words(it) }.map { it.id }
            store.update { it.copy(goalDay = today, goalToday = ids) }
        }
    }
    val revision = data.awrad.revision
    LaunchedEffect(revision, data.awrad.revisionDay, today) {
        if (revision != null && data.awrad.revisionDay != today) {
            val weak = progress.weakAyahs.map { it.first }
            val ids = Revision.choose(
                data.portions.values.filter { it.stage == Stage.REVIEW }, revision, today,
                weak = { p -> weak.any { (s, a) -> p.contains(s, a) } }, words = { progress.words(it) },
            ).map { it.id }
            store.updateAwrad { it.copy(revisionDay = today, revisionToday = ids) }
        }
    }
    LaunchedEffect(today) { store.updateAwrad { Awrad.tidy(it, today) } }
    val done = WirdKind.entries.filter { Awrad.has(it, data) && Awrad.wirdDone(it, data, today) }
    LaunchedEffect(done, today) {
        store.updateAwrad { a ->
            WirdKind.entries.fold(a) { d, k ->
                val id = Awrad.taskOf(k)
                val marked = today in d.done[id].orEmpty()
                val now = k in done && !(k == WirdKind.REVISION && d.revisionToday.isEmpty())
                // A page unticked by hand takes the reading's mark back; the others are done by reciting and stay done.
                if (now == marked || (marked && k != WirdKind.READING)) d else Awrad.setDone(d, id, today, now)
            }
        }
        WirdAlarms.clearDone(context, store.current)
    }
}

/** A full-screen page over the tabs. The window keeps it clear of the status bar and the navigation bar. */
@Composable
private fun SafeArea(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.Cream)) { content() }
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.HOME -> ItqanIcons.Home
    Tab.QURAN -> ItqanIcons.Quran
    Tab.SALAH -> ItqanIcons.Mosque
    Tab.HADITH -> ItqanIcons.Quote
    Tab.ADHKAR -> ItqanIcons.Touch
}
