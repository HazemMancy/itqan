package com.hazem.itqan.recite

import android.annotation.SuppressLint
import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hazem.itqan.data.DetectSpeed
import com.hazem.itqan.data.HarakatAlert
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.harakat.AudioRing
import com.hazem.itqan.harakat.Harakat
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.harakat.Aio4
import com.hazem.itqan.harakat.HarakatModel
import dev.tilawa.SessionPolicy
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef
import kotlin.concurrent.thread
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import dev.tilawa.Passage as TilawaPassage

/** How the Recite tab listens: the passage shown, the passage hidden, or free recitation from anywhere in the Quran. */
enum class ReciteMode { SHOW, HIDE, FREE }

/** A word anywhere in the Quran: surah, ayah and 1-based word index (Tilawa's reference numbering). */
data class WordPos(val surah: Int, val ayah: Int, val word: Int) : Comparable<WordPos> {
    override fun compareTo(other: WordPos): Int = compareValuesBy(this, other, { it.surah }, { it.ayah }, { it.word })
}

/** An ayah anywhere in the Quran. */
data class AyahRef(val surah: Int, val ayah: Int)

val WordPos.ayahRef: AyahRef get() = AyahRef(surah, ayah)

/**
 * A mistake shown to the reciter. [at] is the first word it concerns, in the reference. For a haraka mistake, [detail]
 * holds the haraka written and the one heard, then the letter (when known). For a word mistake it holds what the engine
 * heard instead, when that is Arabic text.
 */
data class Mistake(val id: String, val at: WordPos, val errorClass: String, val detail: String? = null) {
    /** A tashkeel or tajweed mistake: its own colour and a lighter alert than a word mistake. */
    val light: Boolean get() = errorClass == HARAKA || errorClass == TAJWEED
}

/** The class of a letter read with another haraka, found by the harakat check after the ayah. */
const val HARAKA = "haraka"

/**
 * The class of a tajweed mistake (itqan-aio): shown and announced as lightly as a tashkeel mistake, and never counted: not in the
 * accuracy, the ayah's result, Hide mode's tries or the review plan.
 */
const val TAJWEED = "tajweed"

/**
 * What a take did: [solid] of the [total] ayahs the reader went through were recited with no mistake, [mistakes] ayahs had
 * one, and [right] of the [words] words the reader went through were heard as written (the accuracy shown).
 */
data class TakeSummary(val solid: Int, val total: Int, val mistakes: Int, val graduated: Boolean, val words: Int = 0, val right: Int = 0) {
    /** Words heard as written, out of 100; null when no word was heard. */
    val percent: Int? get() = if (words <= 0) null else (right * 100 + words / 2) / words

    operator fun plus(o: TakeSummary) = TakeSummary(solid + o.solid, total + o.total, mistakes + o.mistakes, graduated || o.graduated, words + o.words, right + o.right)
}

enum class Phase { IDLE, STARTING, LISTENING, FINISHING }

data class ReciteUi(
    val passage: Passage? = null,
    val mode: ReciteMode = ReciteMode.SHOW,
    val phase: Phase = Phase.IDLE,
    /** The word the reader is on, once the engine has locked on. */
    val current: WordPos? = null,
    /** `acquiring`, `locked`, `ambiguous` or `lost`, from the engine. */
    val tracking: String? = null,
    /** Words heard and placed in this take. */
    val recited: Set<WordPos> = emptySet(),
    /** Mistakes on screen now, oldest first. */
    val mistakes: List<Mistake> = emptyList(),
    /** Ayahs that had a confirmed mistake in this take (they don't count as clean). */
    val mistakenAyahs: Set<AyahRef> = emptySet(),
    /** Memorization: the reader is clearly reciting outside the chosen passage, here. */
    val offPassage: WordPos? = null,
    /**
     * Memorization: the ayah the reader started this take at. Null until the take starts; it moves when the reader starts
     * at a later ayah of the page than its first (the page doesn't have to be recited from its top).
     */
    val startAyah: Int? = null,
    /** Free recitation: the ayahs recognised so far, in the order they were reached. */
    val heardAyahs: List<AyahRef> = emptyList(),
    /** True when the microphone has sent only silence for a few seconds. */
    val silent: Boolean = false,
    val hint: Boolean = false,
    /**
     * Hide mode: failed tries per ayah in this take (a new mistake in an ayah that had none on screen is one more failed
     * try). Kept across "try again" so the count carries on.
     */
    val tries: Map<AyahRef, Int> = emptyMap(),
    /** Hide mode: the hint shown automatically after too many tries reveals the ayah up to this word (the stuck place). */
    val hintAt: WordPos? = null,
    val summary: TakeSummary? = null,
    /** An error code from [ReciteViewModel] (`engine`, `mic`, `mic-busy`) or the engine's own message. */
    val error: String? = null,
    /** Whether this take checks tashkeel (null before a take), how many checks ran and how long the last one took. */
    val harakatOn: Boolean? = null,
    val harakatRuns: Int = 0,
    val harakatLastMs: Long? = null,
    /** Whether this take runs the accurate check, how many of its checks ran and how long the last one took. */
    val accurateOn: Boolean = false,
    val accurateRuns: Int = 0,
    val accurateLastMs: Long? = null,
    /** Words the fast tashkeel check flagged that wait for the accurate check (with both on): marked lightly until then. */
    val suspects: Set<WordPos> = emptySet(),
    /** Pages finished earlier in this take, before it went on to the passage on screen. */
    val pagesDone: Int = 0,
) {
    val listening: Boolean get() = phase == Phase.STARTING || phase == Phase.LISTENING
    val mistakeWords: Set<WordPos> get() = mistakes.map { it.at }.toSet()
    /** The words that count as wrong: all but those with only a tajweed mistake. */
    val wrongWords: Set<WordPos> get() = mistakes.filter { it.errorClass != TAJWEED }.map { it.at }.toSet()
    /** Words with only a haraka mistake (shown in their own colour); a word mistake on the same word takes precedence. */
    val harakaWords: Set<WordPos> get() = mistakes.filter { it.light }.map { it.at }.toSet() -
        mistakes.filter { !it.light }.map { it.at }.toSet()
    /** Ayahs that don't count as clean on screen: a confirmed mistake, or a mistake shown now (even one not yet confirmed). */
    val flaggedAyahs: Set<AyahRef> get() = mistakenAyahs + mistakes.filter { it.errorClass != TAJWEED }.map { it.at.ayahRef }
}

/**
 * One recitation take. A memorization take starts a Tilawa memorization session on the passage; free recitation starts a
 * free session that finds the place anywhere in the Quran. The microphone is read here (16 kHz mono) so the screen can show
 * that sound is arriving, and every `position` and `checker` event is turned into what the screen shows.
 */
class ReciteViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store.get(app)
    private val _ui = MutableStateFlow(ReciteUi())
    val ui: StateFlow<ReciteUi> = _ui.asStateFlow()

    /**
     * Microphone loudness, 0 to 1. Kept apart from [ui] because it changes many times a second: only the level bar
     * redraws, not the Mushaf text.
     */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val alert = MistakeAlert(app)
    /** Mistakes already announced with a vibration or tone in this take, so each is announced once. */
    private val alerted = HashSet<String>()
    /** The first word of the passage this take started from. */
    private var takeStart: WordPos? = null
    /** Whether the reader was outside the passage at the last event: the alert sounds when an excursion starts. */
    private var wasOff = false
    /** Wall-clock time (elapsedRealtime) of the take's audio time 0, set by the first microphone chunk. */
    @Volatile private var audioStart = 0L
    /** Audio time (ms) at which the engine first placed the reader on each word in this take. */
    private val firstSeen = HashMap<WordPos, Long>()
    /** When each word mistake was first suspected (wall clock), for the latency screen. */
    private val suspectedAt = HashMap<String, Long>()
    /** Suspected wrong or added words waiting out [EARLY_HOLD_MS] before they show and alert. */
    private val pending = HashMap<String, TilawaEvent.Checker>()

    /** Engine reports found to be the basmala or the isti'adha before an ayah: dropped, whatever the engine says of them later. */
    private val preambleIds = HashSet<String>()
    /** Mistakes the engine has confirmed in this take. */
    private val confirmedIds = HashSet<String>()
    /** Mistakes shown before the engine confirmed them (early), for counting the ones it later drops. */
    private val shownEarly = HashSet<String>()
    /** The detection speed this take started with (a change in Settings applies from the next take). */
    private var speed = DetectSpeed.INSTANT

    /** The last [AUDIO_KEEP_S] seconds of the take's audio, for the harakat check of each ayah once it ends. */
    private val ring = AudioRing(AUDIO_KEEP_S * MicReader.RATE)
    /** Whether this take checks harakat (the setting is on and the model is on the phone). */
    private var harakatOn = false
    /** What the reader asked of it: tashkeel, tajweed or both. */
    private var tashkeelOn = false
    private var tajweedOn = false
    /** The ayah the engine is placing the reader in, and the audio time (ms) it first did. */
    private var lastAyah: AyahRef? = null
    private var ayahStartMs = 0L
    /** The harakat check of the ayah in progress, run on its words heard so far, and how many words it has covered. */
    private var partialJob: Job? = null
    private var partialDone = 0
    /**
     * The first word the fast check skipped while reciting (it fell more than [OPEN_MAX_MS] behind, on a busy phone, and
     * went on nearer the reader), or 0: the check at the ayah's end goes back to it.
     */
    private var partialSkipped = 0
    /**
     * The tashkeel model while the take listens (itqan-aio run 4, [aioStart]): what is sent to it, in order, on its own
     * worker; the ayahs it follows with each one's first word in its count; the take's audio time its sound starts at;
     * its place (its count, -1 in a basmala, null before it heard a word); and since when the engine has placed the
     * reader elsewhere.
     */
    private sealed interface AioCmd {
        class Sound(val x: FloatArray) : AioCmd
        class Move(val index: Int, val ms: Int) : AioCmd
        class Flush(val finish: Boolean, val done: CompletableDeferred<Unit>) : AioCmd
    }
    private val aioLock = Any()
    @Volatile private var aioCmds: Channel<AioCmd>? = null
    private var aioFirst: Map<AyahRef, Int> = emptyMap()
    /** The words it follows, in its count, and the marks of words left out that it told ([LeftOut]), by their id. */
    private var aioWords: List<WordPos> = emptyList()
    private val leftOut = HashMap<String, LeftOut.Place>()
    /** The engine's reports of words left out: how many words each covers, by its id. */
    private val engineSpans = HashMap<String, Int>()
    private var aioFromMs = 0L
    @Volatile private var aioPos: Int? = null
    /** itqan-aio followed the isti'adha or the basmala before this take's first word. */
    @Volatile private var aioPrelude = false
    /** The engine's last word on each first word that may be the isti'adha or the basmala, for when [aioPrelude] comes after it. */
    private val firstWordReports = HashMap<String, TilawaEvent.Checker>()
    private var aioOffSince = -1L
    /** Ayahs whose harakat were checked in this take, and the checks still running. */
    private val harakatChecked = HashSet<AyahRef>()
    private val harakatJobs = ArrayList<Job>()
    /** Whether this take also runs the accurate check after each ayah (the setting is on and its model is on the phone). */
    private var accurateOn = false
    private val accurateJobs = ArrayList<Job>()
    /** The accurate check running while the reader recites (one at a time), and how many words of the ayah it judged. */
    private var accurateLive: Job? = null
    /** Whether [accurateLive] is a sampling check (which a newly flagged word may stop), not a check of a flagged word. */
    private var accurateLiveSample = false
    private var accurateDone = 0
    /** Audio time (ms) the last live accurate check started at. */
    private var accurateAt = -1L
    /** For tests: the fast and the accurate check on or off, in place of the settings. */
    internal var testChecks: Pair<Boolean, Boolean>? = null
    /** For the speed test on a slow emulator: how long a flagged word waits for the accurate check, in place of [flagWaitMs]. */
    internal var testFlagWaitMs: Long? = null
    /**
     * The two tashkeel checks linked: what the accurate check last said of each word it judged (true: a haraka read
     * wrong), and the words the fast check flagged that wait for its answer, each with the fast check's finding and when
     * it flagged the word (wall clock).
     */
    private val verdict = HashMap<WordPos, Boolean>()
    private val flagged = LinkedHashMap<WordPos, Flag>()
    /** Flagged words shown before the accurate check answered (it was too slow); its later "read right" takes them off. */
    private val harakaEarly = HashSet<WordPos>()
    /** How long an accurate check takes on this phone, averaged over the last few (ms); -1 before the first. */
    private var accurateAvgMs = -1L
    private class Flag(val pos: WordPos, val ref: AyahRef, val wrong: Harakat.Wrong, val at: Long) {
        /** Audio time (ms) the accurate check last started on this word. */
        var triedAt = -1L
    }
    private var autoFinishing = false

    /**
     * Where a take goes once the passage's last ayah is recited: the next page of the Mushaf (set by the screen), or null
     * to end the take there.
     */
    var nextPassage: ((Passage) -> Passage?)? = null
    /** The take is moving on to the next passage, and the passage that will be. */
    private var rolling = false
    @Volatile private var rollTo: Passage? = null
    /** Audio time (ms) of the current session's own time 0: after moving on to a new page, its session starts later. */
    @Volatile private var timeOffsetMs = 0L
    /** The pages finished earlier in this take, added up for its summary. */
    private var done = TakeSummary(0, 0, 0, false)
    /** Audio time (ms) the last open tashkeel check ran up to. */
    private var openAt = -1L

    private var quran: Quran? = null
    private var session: TilawaSession? = null
    private var collector: Job? = null
    private var feeder: Job? = null
    private var mic: AudioSource? = null
    private var finishing = false

    /** Test only: when set, a take reads this 16 kHz audio at real speed instead of the microphone. */
    internal var testAudio: FloatArray? = null
    /** Test only: changes the expected words of an ayah before its harakat check (to make a tashkeel mistake). */
    internal var testWords: ((AyahRef, List<String>) -> List<String>)? = null
    /** Test only: the wall-clock time of the take's audio time 0, and when the engine first placed the reader on each word. */
    internal val testAudioStart: Long get() = audioStart
    /** Test only: every engine event as it arrives, with the audio time it arrived at (ms since the take's audio began). */
    internal var testOnEvent: ((Long, TilawaEvent) -> Unit)? = null
    /** Test only: the word mistakes that may show on suspicion, in place of [EARLY_CLASSES]. */
    internal var testEarlyClasses: Set<String>? = null

    /** For tests: how many engine reports of the last take were the basmala or the isti'adha. */
    internal val testPreamble: Int get() = preambleIds.size
    internal fun testFirstSeen(): Map<WordPos, Long> = HashMap(firstSeen)

    private var takeId = 0

    init {
        viewModelScope.launch { quran = Quran.load(getApplication()) }
    }

    fun setPassage(p: Passage, mode: ReciteMode) {
        val u = _ui.value
        if (u.passage == p && u.mode == mode) return
        if (u.listening || u.phase == Phase.FINISHING) cancelTake()
        _ui.value = ReciteUi(passage = p, mode = mode)
    }

    fun toggleHint() = _ui.update { it.copy(hint = !it.hint, hintAt = if (it.hint) null else it.hintAt) }

    fun clearSummary() = _ui.update { ReciteUi(passage = it.passage, mode = it.mode) }

    /** Starts a take over the whole passage (or a free take). */
    fun start() {
        val u = _ui.value
        if (u.listening || u.phase == Phase.FINISHING) return
        _ui.value = ReciteUi(passage = u.passage, mode = u.mode)
        begin(u.passage?.fromAyah)
    }

    /**
     * Listens again from [ayah] of the passage, keeping what was already recited before it. Used after a mistake or after
     * reciting outside the passage. In free recitation it simply listens again.
     */
    fun retryFrom(ayah: Int?) {
        if (_ui.value.phase == Phase.FINISHING) return
        val from = ayah ?: _ui.value.passage?.fromAyah
        stopQuietly {
            _ui.update { s ->
                val keep = if (s.mode == ReciteMode.FREE || from == null) s.recited else s.recited.filter { it.ayah < from }.toSet()
                s.copy(recited = keep, mistakes = emptyList(), offPassage = null, current = null, tracking = null, error = null, summary = null, silent = false)
            }
            begin(from)
        }
    }

    private fun policy() = POLICY

    private fun begin(fromAyah: Int?) {
        val u = _ui.value
        val tilawa = ReciteEngine.tilawa
        if (tilawa == null) {
            _ui.update { it.copy(phase = Phase.IDLE, error = ERR_ENGINE) }
            return
        }
        finishing = false
        val id = ++takeId
        _ui.update { it.copy(phase = Phase.STARTING, error = null, silent = false) }
        _level.value = 0f
        alerted.clear()
        wasOff = false
        audioStart = 0L
        firstSeen.clear()
        suspectedAt.clear()
        pending.clear()
        confirmedIds.clear()
        shownEarly.clear()
        preambleIds.clear()
        firstWordReports.clear()
        aioPrelude = false
        speed = store.current.settings.detectSpeed
        ring.clear()
        // Each take's own figures, for the delay record kept on the phone (DelayLog).
        if (testAudio == null) LatencyLog.clear()
        DelayLog.begin()
        HarakatModel.refresh(getApplication())
        // 1.17.0: both always on with Tilawa (a test may ask for tashkeel alone).
        tashkeelOn = testChecks?.first ?: true
        tajweedOn = testChecks == null
        leftOut.clear()
        engineSpans.clear()
        harakatOn = (tashkeelOn || tajweedOn) && HarakatModel.ready && HarakatModel.noticeSeen(getApplication())
        _ui.update { it.copy(harakatOn = harakatOn, harakatRuns = 0, harakatLastMs = null, pagesDone = 0) }
        rolling = false
        rollTo = null
        timeOffsetMs = 0L
        done = TakeSummary(0, 0, 0, false)
        openAt = -1L
        // The tashkeel model's first run is slow (loading and first-run allocations): pay for it now, not at the first word.
        if (harakatOn) viewModelScope.launch { HarakatModel.warmUp(getApplication()) }
        // 1.9.0: one model checks recitation and tashkeel. The accurate model runs only in the latency benchmark.
        if (testChecks?.second == true) AccurateModel.refresh(getApplication())
        accurateOn = (testChecks?.second ?: false) && AccurateModel.ready
        _ui.update { it.copy(accurateOn = accurateOn, accurateRuns = 0, accurateLastMs = null, suspects = emptySet()) }
        if (accurateOn) viewModelScope.launch { AccurateModel.warmUp(getApplication()) }
        accurateJobs.clear()
        accurateLive = null
        accurateDone = 0
        accurateAt = -1L
        verdict.clear()
        flagged.clear()
        harakaEarly.clear()
        lastAyah = null
        ayahStartMs = 0L
        partialJob = null
        partialDone = 0
        partialSkipped = 0
        harakatChecked.clear()
        harakatJobs.clear()
        aioStop()
        autoFinishing = false
        val p0 = u.passage
        takeStart = if (u.mode == ReciteMode.FREE || p0 == null) null else WordPos(p0.surah, (fromAyah ?: p0.fromAyah).coerceIn(p0.fromAyah, p0.toAyah), 1)
        takeStart?.let { t -> _ui.update { it.copy(startAyah = minOf(it.startAyah ?: t.ayah, t.ayah)) } }
        viewModelScope.launch {
            try {
                quran = quran ?: Quran.load(getApplication())
                val p = u.passage
                val s = if (u.mode == ReciteMode.FREE || p == null) {
                    tilawa.startFreeRecitation(policy())
                } else {
                    val from = (fromAyah ?: p.fromAyah).coerceIn(p.fromAyah, p.toAyah)
                    tilawa.startMemorization(TilawaPassage(p.surah, from, p.toAyah), policy())
                }
                if (id != takeId) {
                    s.dispose()
                    return@launch
                }
                session = s
                collector = launch {
                    try {
                        s.events.collect { onEvent(it) }
                    } catch (e: CancellationException) {
                        throw e // the session ended (a page turn or the take's end): not an error
                    } catch (e: Throwable) {
                        if (id == takeId) _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
                    }
                }
                // The tashkeel model follows the passage and the ayahs after it in the surah from the take's first sound; in
                // free recitation it starts where the engine first places the reader ([aioCheckPlace]).
                if (harakatOn && u.mode != ReciteMode.FREE && p != null) {
                    val q0 = quran
                    if (q0 != null) aioStart(q0, AyahRef(p.surah, (fromAyah ?: p.fromAyah).coerceIn(p.fromAyah, p.toAyah)), 0, 0L, id)
                }
                openMic(s, id)
                _ui.update { it.copy(phase = Phase.LISTENING) }
            } catch (e: Throwable) {
                closeMic()
                collector?.cancel()
                session?.dispose()
                session = null
                if (id == takeId) _ui.update { it.copy(phase = Phase.IDLE, error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    /** Reads the microphone on a thread of its own and hands the audio to the session in order. */
    private fun openMic(s: TilawaSession, id: Int) {
        val chunks = Channel<FloatArray>(Channel.UNLIMITED)
        val fed = testAudio
        val reader: AudioSource = if (fed != null) PcmFeed(fed, onChunk = { samples ->
            if (audioStart == 0L) audioStart = SystemClock.elapsedRealtime() - samples.size * 1000L / MicReader.RATE
            chunks.trySend(samples)
        }, onStop = { chunks.close() }) else MicReader(
            onChunk = { samples ->
                if (audioStart == 0L) audioStart = SystemClock.elapsedRealtime() - samples.size * 1000L / MicReader.RATE
                chunks.trySend(samples)
            },
            onLevel = { level, silentFor ->
                if (id == takeId) {
                    _level.value = level
                    val silent = silentFor >= SILENCE_MS
                    if (_ui.value.silent != silent) _ui.update { it.copy(silent = silent) }
                }
            },
            onStop = { chunks.close() },
        )
        reader.start()
        mic = reader
        if (harakatOn || accurateOn) harakatTicker(id)
        feeder = viewModelScope.launch(Dispatchers.Default) {
            try {
                for (c in chunks) {
                    rollTo?.let { next ->
                        rollTo = null
                        withContext(Dispatchers.Main.immediate) { moveOn(next, id) }
                    }
                    if (id != takeId) break
                    val cur = session ?: break
                    if (cur.isEnded) break
                    // Kept for the tashkeel check, and to hand the start of the next page to its session; the tashkeel
                    // model hears every piece in order (the lock keeps a listener started meanwhile from missing one).
                    synchronized(aioLock) {
                        ring.append(c)
                        aioCmds?.trySend(AioCmd.Sound(c))
                    }
                    cur.pushAudio(c, MicReader.RATE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (id == takeId && !finishing) _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    /** While the take listens, keeps the tashkeel model on the reader's place ([aioCheckPlace]) and runs the accurate check's looks. */
    private fun harakatTicker(id: Int) {
        viewModelScope.launch {
            while (id == takeId && !finishing) {
                delay(TICK_MS)
                if (_ui.value.phase != Phase.LISTENING || audioStart == 0L) continue
                aioCheckPlace(id)
                checkAccurateOpen()
                expireFlags()
            }
        }
    }

    private suspend fun closeMic() {
        val m = mic ?: return
        mic = null
        withContext(Dispatchers.IO) { m.stop() }
    }

    /** Stops listening and records the take. */
    fun stop() {
        if (finishing || !_ui.value.listening) return
        finishing = true
        _ui.update { it.copy(phase = Phase.FINISHING, silent = false) }
        _level.value = 0f
        viewModelScope.launch {
            val s = session
            try {
                closeMic()
                feeder?.join()
                val tail = s?.end().orEmpty()
                collector?.cancel()
                tail.forEach(::onEvent)
            } catch (_: Throwable) {
                // The session may already have ended; what was seen so far still counts.
            }
            collector?.cancel()
            s?.dispose()
            session = null
            // The last ayah's harakat, if it was recited to its end, and any check still running count in this take: the
            // tashkeel model reads a second of quiet after the last sound, so its last words are judged.
            checkLastAyah()
            aioFlush(finish = true)
            aioStop()
            awaitHarakat()
            awaitAccurate()
            settleFlags()
            record()
        }
    }

    /** Ends the current session without recording it, then runs [then]. */
    private fun stopQuietly(then: () -> Unit) {
        takeId++
        aioStop()
        finishing = true
        viewModelScope.launch {
            closeMic()
            feeder?.cancel()
            collector?.cancel()
            session?.dispose()
            session = null
            finishing = false
            then()
        }
    }

    private fun cancelTake() {
        takeId++
        aioStop()
        mic?.halt()
        mic = null
        feeder?.cancel()
        collector?.cancel()
        session?.dispose()
        session = null
        finishing = false
    }

    /** Audio time now, in ms since the take's first microphone chunk. */
    private fun audioNow(wall: Long = SystemClock.elapsedRealtime()) = wall - audioStart

    private fun onEvent(raw: TilawaEvent) {
        // A session started for a later page counts its time from its own start.
        val off = timeOffsetMs
        val e = if (off == 0L) raw else when (raw) {
            is TilawaEvent.Position -> raw.copy(timeMs = raw.timeMs + off)
            is TilawaEvent.Checker -> raw.copy(timeMs = raw.timeMs + off)
            else -> raw
        }
        val t = when (e) {
            is TilawaEvent.Position -> e.timeMs
            is TilawaEvent.Checker -> e.timeMs
            else -> null
        }
        if (t != null && audioStart != 0L && !finishing && _ui.value.phase == Phase.LISTENING) LatencyLog.lag(audioNow() - t)
        testOnEvent?.invoke(if (audioStart != 0L) audioNow() else -1L, e)
        when (e) {
            is TilawaEvent.Position -> onPosition(e)
            is TilawaEvent.Checker -> onChecker(e)
            else -> {}
        }
    }

    private fun onPosition(e: TilawaEvent.Position) {
        val q = quran
        val top = e.observed.firstOrNull()
        // A lock somewhere the reader wasn't heading waits for a few words before anything on the page moves: one word
        // that sounds like another ayah's (a repeated phrase, a similar opening) is not yet a jump there.
        // The basmala said before the ayah due: the engine may place the reader on al-Fatiha 1:1 (or the basmala in
        // an-Naml 30), which would count as reciting from outside the passage. It is left out (1.10.0).
        if (e.state == "locked" && top != null && q != null && basmalaLock(q, _ui.value, top)) {
            if (e.withdrawn.isNotEmpty()) _ui.update { u -> u.copy(recited = u.recited - e.withdrawn.map { it.toPos() }.toSet()) }
            return
        }
        if (e.state == "locked" && top != null && q != null && unconfirmed(q, _ui.value, top)) {
            if (e.withdrawn.isNotEmpty()) _ui.update { u -> u.copy(recited = u.recited - e.withdrawn.map { it.toPos() }.toSet()) }
            return
        }
        if (e.state == "locked") e.observed.firstOrNull()?.let { firstSeen.getOrPut(it.word.toPos()) { e.timeMs } }
        if (e.state == "locked") e.observed.firstOrNull()?.let { onAyahPlaced(it.word.toPos().ayahRef, e.timeMs) }
        _ui.update { u0 ->
            var u = u0
            var recited = u.recited
            if (e.withdrawn.isNotEmpty()) recited = recited - e.withdrawn.map { it.toPos() }.toSet()
            if (e.state != "locked" || top == null || q == null) return@update u.copy(tracking = e.state, recited = recited)

            val word = top.word.toPos()
            val start = top.spanStart.toPos()
            val span = Words.between(q, start, word)
            val p = u.passage
            val ts = takeStart
            // The reader started further into the page than its first ayah: the take starts there, and the ayahs before
            // it are neither skipped nor mistakes.
            if (u.mode != ReciteMode.FREE && p != null && ts != null && start > ts && p.contains(start.surah, start.ayah) &&
                u.recited.none { it >= ts }
            ) {
                takeStart = start
                u = u.copy(
                    startAyah = if (u.recited.isEmpty()) start.ayah else u.startAyah,
                    mistakes = u.mistakes.filterNot { it.at < start && it.at >= ts },
                    mistakenAyahs = u.mistakenAyahs.filterNot { it.surah == start.surah && it.ayah < start.ayah && it.ayah >= ts.ayah }.toSet(),
                )
            }
            recited = recited + span
            when {
                u.mode == ReciteMode.FREE || p == null -> {
                    // Free recitation shows only the words heard, so an ayah joins the list with its first word heard.
                    val heard = (u.heardAyahs + span.map { it.ayahRef }).distinct()
                        .filter { ref -> recited.any { it.surah == ref.surah && it.ayah == ref.ayah } }
                        .takeLast(MAX_HEARD)
                    u.copy(tracking = e.state, current = word, recited = recited, heardAyahs = heard)
                }
                p.contains(word.surah, word.ayah) -> {
                    val skipped = skippedBefore(q, start, recited, firstLock = takeStart.let { t -> t == null || u.recited.none { it >= t } })
                    // A local skip whose words were heard after all (the engine placed them late) comes off, and its ayah
                    // counts as clean again when nothing else is marked in it.
                    // (itqan-aio takes its own back; here when it was started again since, and the reader is now on that word.)
                    val gone = u.mistakes.filter { it.id.startsWith(SKIP_ID) && it.at in recited || it.id.startsWith(LeftOut.ID) && it.at == word }
                    val mistakes = u.mistakes - gone.toSet()
                    val mistaken = u.mistakenAyahs - gone.map { it.at.ayahRef }.filter { ref -> mistakes.none { it.at.ayahRef == ref && it.errorClass != TAJWEED } }.toSet()
                    if (skipped != null && mistakes.none { it.at == skipped.at } && LeftOut.covered(leftOut.values, skipped.at).isEmpty()) {
                        u.copy(
                            tracking = e.state, current = word, recited = recited, offPassage = null,
                            mistakes = mistakes + skipped, mistakenAyahs = mistaken + skipped.at.ayahRef,
                        )
                    } else {
                        u.copy(tracking = e.state, current = word, recited = recited, offPassage = null, mistakes = mistakes, mistakenAyahs = mistaken)
                    }
                }
                else -> {
                    // Recited from somewhere else: show what was heard, and the ayah that was due counts as not recalled.
                    val due = if (u.offPassage == null) nextAyah(u.copy(recited = recited), q) else null
                    u.copy(
                        tracking = e.state,
                        current = null,
                        recited = recited,
                        offPassage = word,
                        mistakenAyahs = if (due != null) u.mistakenAyahs + AyahRef(p.surah, due) else u.mistakenAyahs,
                    )
                }
            }
        }
        val u = _ui.value
        val p = u.passage
        announce(u)
        if (e.state == "locked" && u.phase == Phase.LISTENING) aioCheckPlace(takeId)
        if (q != null && p != null && u.mode != ReciteMode.FREE && u.phase == Phase.LISTENING && nextAyah(u, q) == null && reachedAyahs(u, q).isNotEmpty()) endOfPassage()
    }

    /**
     * Whether the lock [top] moves the reader somewhere new on too little: fewer than [CONFIRM_WORDS] words heard there
     * (a short ayah heard whole is enough). Somewhere new is anywhere in free recitation before the first words are
     * placed, or a jump of more than two words away from the word the reader was on; in memorization, outside the page,
     * a start at a later ayah than the page's first, or a jump forward that would leave words unheard.
     */
    /**
     * Whether the lock [top] is only the basmala (al-Fatiha 1:1, or the end of an-Naml 30), outside the passage, said
     * before the ayah due where the basmala may come ([Preamble.accepted]) and before any of its words were heard.
     */
    private fun basmalaLock(q: Quran, u: ReciteUi, top: TilawaEvent.Candidate): Boolean {
        val p = u.passage ?: return false
        if (u.mode == ReciteMode.FREE) return false
        val start = top.spanStart.toPos()
        val word = top.word.toPos()
        fun inBasmala(w: WordPos) = (w.surah == 1 && w.ayah == 1) || (w.surah == 27 && w.ayah == 30 && w.word >= 5)
        if (!inBasmala(start) || !inBasmala(word) || p.contains(word.surah, word.ayah)) return false
        val due = nextAyah(u, q) ?: return false
        if (u.recited.any { it.surah == p.surah && it.ayah == due }) return false
        return Preamble.accepted(p.surah, due, 1, takeStart ?: WordPos(p.surah, due, 1)).first
    }

    private fun unconfirmed(q: Quran, u: ReciteUi, top: TilawaEvent.Candidate): Boolean {
        val start = top.spanStart.toPos()
        val word = top.word.toPos()
        if (word < start) return false
        val span = Words.between(q, start, word)
        if (span.size >= CONFIRM_WORDS) return false
        val words = runCatching { q.ayah(word.surah, word.ayah).words.size }.getOrNull() ?: return false
        if (start.ayah == word.ayah && start.surah == word.surah && start.word == 1 && word.word == words) return false
        val p = u.passage
        if (u.mode == ReciteMode.FREE || p == null) return jumped(q, u.current, start)
        if (!p.contains(word.surah, word.ayah)) return true
        val ts = takeStart ?: return false
        if (u.recited.none { it >= ts }) return start.ayahRef != ts.ayahRef
        return Words.skippedRun(q, ts, start, u.recited + span, minRun = 2).isNotEmpty()
    }

    /** Free recitation: whether a run starting at [start] is somewhere else than where the reader was ([cur]). */
    private fun jumped(q: Quran, cur: WordPos?, start: WordPos): Boolean {
        if (cur == null || start.surah != cur.surah) return true
        if (start > cur) return Words.between(q, cur, start).size > 3
        return start.ayah < cur.ayah - 1
    }

    /**
     * The reader jumped ahead inside the passage: two or more words right before [spanStart] were never heard (three on
     * the first lock of a take, when the engine may still be finding its place). The engine reports a skipped word only
     * an ayah or two later; this shows it at once. Null when nothing was skipped.
     */
    private fun skippedBefore(q: Quran, spanStart: WordPos, recited: Set<WordPos>, firstLock: Boolean): Mistake? {
        val start = takeStart ?: return null
        val run = Words.skippedRun(q, start, spanStart, recited, minRun = if (firstLock) 3 else 2)
        if (run.isEmpty()) return null
        val at = run.first()
        val wholeAyah = run.size >= q.ayah(at.surah, at.ayah).words.size && at.word == 1
        return Mistake("$SKIP_ID${at.surah}:${at.ayah}:${at.word}", at, if (wholeAyah) "skipped_passage" else "omitted_word")
    }

    /** One vibration and tone for each mistake, and for the start of reciting outside the passage. */
    private fun announce(u: ReciteUi) {
        if (u.phase != Phase.LISTENING && u.phase != Phase.STARTING) return
        val fresh = u.mistakes.filter { alerted.add(it.id) }
        val counted = fresh.filter { it.errorClass != TAJWEED }
        if (u.mode == ReciteMode.HIDE && counted.isNotEmpty()) countTries(u, counted)
        val off = u.offPassage != null && !wasOff
        wasOff = u.offPassage != null
        if (fresh.isEmpty() && !off) return
        val s = store.current.settings
        // A word mistake (or leaving the passage) gets the full alert; a tashkeel mistake alone a lighter one.
        if (off || fresh.any { !it.light }) {
            if (s.mistakeVibrate || s.mistakeSound) alert.fire(s.mistakeVibrate, s.mistakeSound, s.alertStrength)
        } else if (s.harakatAlert != HarakatAlert.SCREEN && (u.mode != ReciteMode.HIDE || counted.isNotEmpty())) {
            alert.fireLight(vibrate = true, sound = s.harakatAlert == HarakatAlert.VIBRATE_SOUND)
        }
        val now = SystemClock.elapsedRealtime()
        for (m in fresh) {
            if (m.light) {
                // From the end of the word: when the engine placed the next one (the next ayah's first word for a last word).
                val next = firstSeen[WordPos(m.at.surah, m.at.ayah, m.at.word + 1)]
                    ?: firstSeen.filterKeys { it > m.at }.minByOrNull { it.key }?.value
                DelayLog.mark(DelayLog.Mark(m.errorClass, m.at, if (next != null && audioStart != 0L) audioNow(now) - next else null, m.detail))
                continue // timed from the next word, not a detection-speed measure for the latency screen
            }
            val start = firstSeen.filterKeys { it < m.at }.maxByOrNull { it.key }?.value
            LatencyLog.alert(
                LatencyLog.Alert(
                    word = m.at,
                    errorClass = m.errorClass,
                    early = m.id !in confirmedIds && !m.id.startsWith(SKIP_ID) && !m.id.startsWith(LeftOut.ID),
                    mode = speed.name,
                    fromWordMs = if (start != null && audioStart != 0L) audioNow(now) - start else null,
                    fromSuspectMs = suspectedAt[m.id]?.let { now - it },
                ),
            )
            DelayLog.mark(DelayLog.Mark(m.errorClass, m.at, if (start != null && audioStart != 0L) audioNow(now) - start else null, m.detail))
        }
    }

    /**
     * Hide mode: a mistake keeps the ayah covered and only alerts. Each new mistake in a still-covered ayah that had no
     * mistake on screen is one failed try; after [MAX_TRIES] failed tries, the next mistake shows a hint up to the word
     * where the reader stopped, unless the reader already asked for a hint.
     */
    private fun countTries(u: ReciteUi, fresh: List<Mistake>) {
        val q = quran ?: return
        val reached = reachedAyahs(u, q)
        val freshIds = fresh.map { it.id }.toSet()
        for ((ref, list) in fresh.groupBy { it.at.ayahRef }) {
            // A haraka mistake is found once the ayah is over, so it counts even for an ayah already reached.
            if (ref.ayah in reached && list.none { it.errorClass == HARAKA }) continue
            if (u.mistakes.any { it.at.ayahRef == ref && it.id !in freshIds && it.errorClass != TAJWEED }) continue
            _ui.update { s ->
                val n = (s.tries[ref] ?: 0) + 1
                val auto = n > MAX_TRIES && !s.hint
                s.copy(
                    tries = s.tries + (ref to n),
                    hint = s.hint || auto,
                    hintAt = if (auto) list.minOf { it.at } else s.hintAt,
                )
            }
        }
    }

    /**
     * A wrong or added word the engine suspects is shown and announced once the suspicion has held for [EARLY_HOLD_MS]
     * (about one more model step), without waiting for the reader to start the next word as confirmation needs. If the
     * engine drops it later, it comes off the screen and doesn't count.
     */
    private fun holdThenShow(e: TilawaEvent.Checker) {
        if (pending.put(e.id, e) != null) return
        val id = takeId
        viewModelScope.launch {
            delay(EARLY_HOLD_MS)
            val still = pending.remove(e.id) ?: return@launch
            if (id == takeId) showEarly(still)
        }
    }

    /** How many words the engine says were left out, from its place on. */
    private fun leftSpan(e: TilawaEvent.Checker): Int =
        if (e.errorClass in RECOVERABLE) (e.expected?.trim()?.split(Regex("\\s+"))?.size ?: 1).coerceAtLeast(1) else 1

    /** Shows and announces a suspected mistake now, before the engine confirms it. */
    private fun showEarly(e: TilawaEvent.Checker) {
        pending.remove(e.id)
        if (_ui.value.phase != Phase.LISTENING) return
        val at = e.location.toPos()
        if (e.errorClass in RECOVERABLE) {
            // itqan-aio told of these words already: its mark stays until the engine confirms, since a suspicion may be dropped.
            if (LeftOut.covered(leftOut.values, at, leftSpan(e)).isNotEmpty()) return
            engineSpans[e.id] = leftSpan(e)
        }
        shownEarly += e.id
        _ui.update { u -> if (u.mistakes.any { it.id == e.id }) u else u.copy(mistakes = u.mistakes + Mistake(e.id, at, e.errorClass, heardText(e))) }
        announce(_ui.value)
    }

    private fun onChecker(e: TilawaEvent.Checker) {
        val at = e.location.toPos()
        val u0 = _ui.value
        val p0 = u0.passage
        if (u0.mode != ReciteMode.FREE && p0 != null && !p0.contains(at.surah, at.ayah)) return
        // Before the place the reader started at: those words weren't part of this take.
        if (u0.mode != ReciteMode.FREE && p0 != null && takeStart?.let { at < it } == true) return
        // The experimental tajweed notes are gone: only word mistakes count.
        if (e.errorClass !in WORD_CLASSES) return
        // The basmala or the isti'adha said before the first ayah: not words added to it (1.10.0). And a word whose last
        // sounds the engine gave to the next word that starts with the same sounds (1.16.0, see [splitAtSameSounds]).
        // Known only by its beginning ([afterPreamble]): asked again each time, the engine may come to hear another word there.
        if (e.id in preambleIds || isPreamble(e, at) || splitAtSameSounds(e, at)) preambleIds.add(e.id)
        if (e.id in preambleIds || afterPreamble(e, at)) {
            pending.remove(e.id)
            // As below, a report the engine gives up ("uncertain", "resolved") also clears its ayah: the isti'adha may first have been
            // taken for a place where it is part of the text (2:67), which had counted the ayah due as not recalled.
            if (_ui.value.mistakes.any { it.id == e.id } || e.state != "suspected" && e.state != "confirmed") _ui.update { u ->
                val left = u.mistakes.filterNot { it.id == e.id }
                val clean = left.none { it.at.ayahRef == at.ayahRef && it.errorClass != TAJWEED }
                u.copy(mistakes = left, mistakenAyahs = if (clean) u.mistakenAyahs - at.ayahRef else u.mistakenAyahs)
            }
            return
        }
        if (!aioPrelude && beginsPreamble(e, at)) firstWordReports[e.id] = e else firstWordReports.remove(e.id)
        // The reader went on past the page's last ayah into the next page: not a word added to this one.
        if (rolling && e.errorClass == "added_word" && p0 != null && at.surah == p0.surah && at.ayah == p0.toAyah) return
        if (e.errorClass in WORD_CLASSES) {
            if (e.state == "suspected") suspectedAt.getOrPut(e.id) { SystemClock.elapsedRealtime() }
            if (e.state == "suspected" && !e.due) {
                when {
                    // Already shown early: the engine changed its mind about the kind of mistake, not about the place.
                    u0.mistakes.any { it.id == e.id } ->
                        _ui.update { u -> u.copy(mistakes = u.mistakes.map { if (it.id == e.id) it.copy(errorClass = e.errorClass) else it }) }
                    speed == DetectSpeed.CONFIRMED || e.errorClass !in (testEarlyClasses ?: EARLY_CLASSES) || e.confidence < EARLY_CONFIDENCE -> pending.remove(e.id)
                    // Where the basmala or the isti'adha may come first, nothing shows on suspicion before the ayah's first
                    // word is placed: the engine hears their start as a wrong first word (Husary's "bismillahi" before
                    // al-A'la 1 showed red on its first word for 4.5 s) and only knows them once it has heard more.
                    beforePreambleEnds(at, u0) -> pending.remove(e.id)
                    // A clear divergence from the expected sounds shows at once; a less clear one waits one model step.
                    speed == DetectSpeed.INSTANT && e.confidence >= INSTANT_CONFIDENCE -> showEarly(e)
                    else -> holdThenShow(e)
                }
                return
            }
            pending.remove(e.id)
            if (e.state == "confirmed") confirmedIds += e.id
            // Shown early, then dropped by the engine: a false alarm of the faster modes.
            if ((e.state == "resolved" || e.state == "uncertain") && e.id in shownEarly && e.id !in confirmedIds) {
                shownEarly -= e.id
                LatencyLog.withdrawn(speed.name)
            }
        }
        // The engine confirming a skip already shown (and announced) here doesn't announce it twice.
        // The engine's skip covers the words it says were left out ([Checker.expected]); a local skip inside them is the
        // same mistake (Hazem's 8:15 of Dec 30: the local skip at word 2, the engine's from word 1, gave two marks).
        val span = leftSpan(e)
        fun covered(m: Mistake) = m.id.startsWith(SKIP_ID) && m.at.ayahRef == at.ayahRef && m.at.word <= at.word + span - 1
        if (_ui.value.mistakes.any { covered(it) }) alerted.add(e.id)
        // The same for words left out that itqan-aio told first: the engine's report takes that mark's place, with no second alert.
        // Told once even when the mark is gone (the reader went back and said them): [leftOut] keeps the take's places.
        val told = if (e.errorClass in RECOVERABLE) LeftOut.covered(leftOut.values, at, span) else emptySet()
        if (told.isNotEmpty() && (e.state == "confirmed" || e.state == "suspected")) alerted.add(e.id)
        if (e.errorClass in RECOVERABLE) engineSpans[e.id] = span
        _ui.update { u ->
            val p = u.passage
            if (u.mode != ReciteMode.FREE && p != null && !p.contains(at.surah, at.ayah)) return@update u
            val shown = e.state == "confirmed" || (e.state == "suspected" && e.due)
            when {
                shown -> u.copy(
                    // The engine's own report replaces a local skip at the same place.
                    mistakes = u.mistakes.filterNot { it.id == e.id || it.id in told || covered(it) } +
                        Mistake(e.id, at, e.errorClass, heardText(e)),
                    mistakenAyahs = u.mistakenAyahs + at.ayahRef,
                )
                // Corrected by the reader: it comes off the screen, but the ayah still wasn't clean this time.
                e.state == "resolved" && e.errorClass !in RECOVERABLE -> u.copy(mistakes = u.mistakes.filterNot { it.id == e.id })
                // Unclear, or a skip that was recovered (the words were heard after all): it never happened.
                e.state == "uncertain" || e.state == "resolved" -> {
                    val left = u.mistakes.filterNot { it.id == e.id }
                    val ayahs = if (left.any { it.at.ayahRef == at.ayahRef && it.errorClass != TAJWEED }) u.mistakenAyahs else u.mistakenAyahs - at.ayahRef
                    u.copy(mistakes = left, mistakenAyahs = ayahs)
                }
                else -> u
            }
        }
        announce(_ui.value)
    }

    private fun WordRef.toPos() = WordPos(surah, ayah, word)

    /** Whether [at] is in an ayah that may follow the basmala or the isti'adha ([Preamble.accepted]) and none of its words is placed yet. */
    private fun beforePreambleEnds(at: WordPos, u: ReciteUi): Boolean {
        val (basmala, istiadha) = Preamble.accepted(at.surah, at.ayah, 1, takeStart)
        return (basmala || istiadha) && u.recited.none { it.surah == at.surah && it.ayah == at.ayah }
    }

    /**
     * Whether [e] is the basmala or the isti'adha said before the ayah that opens a surah or the take ([Preamble]): an
     * added word made of them, or a "wrong" first word that is all of them (the engine took them for that word).
     */
    private fun isPreamble(e: TilawaEvent.Checker, at: WordPos): Boolean {
        val (basmala, istiadha) = Preamble.accepted(at.surah, at.ayah, at.word, takeStart)
        if (!basmala && !istiadha) return false
        return when (e.errorClass) {
            "added_word" -> Preamble.matches(e.observed, basmala, istiadha)
            "wrong_word" -> Preamble.matches(e.observed, basmala, istiadha, minConsonants = 5) ||
                (istiadha && Preamble.opensWithIstiadha(e.observed))
            else -> false
        }
    }

    /**
     * Where itqan-aio followed the isti'adha or the basmala itself ([aioPrelude]), a first word heard as their beginning run into
     * the ayah's isn't a mistake (the long isti'adha before 2:255 gave "عوذ بالله ءَ" as its first word). itqan-aio judges that
     * word itself, and tells it when it was left out.
     */
    private fun afterPreamble(e: TilawaEvent.Checker, at: WordPos): Boolean = aioPrelude && beginsPreamble(e, at)

    private fun beginsPreamble(e: TilawaEvent.Checker, at: WordPos): Boolean {
        if (e.errorClass != "added_word" && e.errorClass != "wrong_word") return false
        val (basmala, istiadha) = Preamble.accepted(at.surah, at.ayah, at.word, takeStart)
        return Preamble.begins(e.observed, basmala, istiadha)
    }

    /**
     * A "wrong word" that is only the engine putting a word boundary in the wrong place between two words where one ends
     * with the sounds the next begins with: in 2:13 "إِنَّهُمْ هُمُ" it heard the word as "إنّ" (its "hum" taken for the next
     * word's), on all five reciters read right (Dec 30). It applies only when what was heard is the word with its end
     * missing, and the missing end is the same letters that end this word and begin the next. The tashkeel model still
     * judges the word, so a "hum" left out is still caught there.
     */
    private fun splitAtSameSounds(e: TilawaEvent.Checker, at: WordPos): Boolean {
        if (e.errorClass != "wrong_word") return false
        val exp = skeleton(e.expected ?: return false)
        val obs = skeleton(e.observed ?: return false)
        if (obs.isEmpty() || obs.length >= exp.length || !exp.startsWith(obs)) return false
        val missing = exp.substring(obs.length)
        val words = quran?.ayah(at.surah, at.ayah)?.words ?: return false
        val word = words.getOrNull(at.word - 1) ?: return false
        val next = words.getOrNull(at.word) ?: return false
        return missing.length >= 2 && skeleton(word).endsWith(missing) && skeleton(next).startsWith(missing)
    }

    /** The consonants of a word, in the Quran's spelling or the engine's sound notation: hamza in one form, long vowels, harakat and doubling left out. */
    private fun skeleton(t: String): String {
        val b = StringBuilder()
        for (c in t) {
            val k = when (c) {
                'أ', 'إ', 'آ', 'ؤ', 'ئ', 'ء', 'ٔ', 'ٕ' -> 'ء'
                'ا', 'ٱ', 'ى', 'و', 'ي', 'ٰ', 'ـ' -> continue
                in 'ب'..'ي', 'ة', 'ت' -> c
                else -> continue
            }
            if (b.isEmpty() || b.last() != k) b.append(k)
        }
        return b.toString()
    }

    /** What the engine heard instead of the expected word, when it gives it as Arabic text (for the mistake popup). */
    private fun heardText(e: TilawaEvent.Checker): String? =
        e.observed?.trim()?.takeIf { t -> t.isNotEmpty() && t.length <= 40 && t.any { it in '\u0621'..'\u064A' } }

    /** The first ayah of the passage not yet recited to its last word. */
    fun nextAyah(u: ReciteUi = _ui.value): Int? = quran?.let { nextAyah(u, it) }

    private fun nextAyah(u: ReciteUi, q: Quran): Int? {
        val p = u.passage ?: return null
        val reached = reachedAyahs(u, q)
        return ((u.startAyah ?: p.fromAyah).coerceIn(p.fromAyah, p.toAyah)..p.toAyah).firstOrNull { it !in reached }
    }

    /**
     * The passage's last ayah was recited: the take goes on to the next page when there is one (and the setting is on),
     * else it ends as before. In Hide mode a haraka mistake keeps the reader on this page to recite that ayah again.
     */
    private fun endOfPassage() {
        if (finishing || autoFinishing || rolling) return
        val u = _ui.value
        val p = u.passage
        val next = if (u.mode != ReciteMode.FREE && p != null && store.current.settings.reciteContinue) nextPassage?.invoke(p) else null
        if (next == null) {
            autoFinish()
            return
        }
        rolling = true
        val id = takeId
        viewModelScope.launch {
            // A moment for a mistake in the last word to show (the reader goes on meanwhile; nothing is lost).
            delay(ROLL_WAIT_MS)
            if (id != takeId || _ui.value.phase != Phase.LISTENING) return@launch
            val now = _ui.value
            if (now.mode == ReciteMode.HIDE && now.mistakes.any { it.errorClass == HARAKA && p?.contains(it.at.surah, it.at.ayah) == true }) {
                rolling = false
                return@launch
            }
            rollTo = next
        }
    }

    /**
     * Moves the take on to [next] without stopping the microphone: the page just finished is saved, its session is ended
     * (its last mistakes still count), and a session for [next] starts on the audio from the page's last word on, which
     * is kept, so the words recited meanwhile are heard too. Runs between two chunks of audio, so none is lost.
     */
    private suspend fun moveOn(next: Passage, id: Int) {
        val old = session ?: return
        val q = quran ?: return
        val tilawa = ReciteEngine.tilawa ?: return
        if (id != takeId) return
        val u0 = _ui.value
        val p0 = u0.passage ?: return
        collector?.cancel()
        runCatching { old.end() }.getOrDefault(emptyList()).forEach(::onEvent)
        old.dispose()
        checkLastAyah()
        // This page's last tashkeel checks count on it (the audio meanwhile waits in the queue; none is lost).
        withTimeoutOrNull(HARAKAT_WAIT_MS) { partialJob?.join() }
        aioFlush(finish = false)
        awaitHarakat()
        harakatJobs.clear()
        awaitAccurate()
        settleFlags()
        accurateJobs.clear()
        val lastWord = WordPos(p0.surah, p0.toAyah, q.ayah(p0.surah, p0.toAyah).words.size)
        val endMs = ring.total * 1000 / MicReader.RATE
        val replayMs = (firstSeen[lastWord] ?: (endMs - REPLAY_MS)).coerceIn(maxOf(0L, endMs - AUDIO_KEEP_S * 1000L + 1_000), endMs)
        done += savePage(_ui.value)
        // A fresh page: what was shown for the last one goes; the take, its alerts and its tashkeel figures go on.
        alerted.clear()
        wasOff = false
        firstSeen.clear()
        suspectedAt.clear()
        pending.clear()
        confirmedIds.clear()
        shownEarly.clear()
        preambleIds.clear()
        lastAyah = null
        ayahStartMs = 0L
        partialJob = null
        partialDone = 0
        partialSkipped = 0
        openAt = -1L
        accurateLive = null
        accurateDone = 0
        accurateAt = -1L
        verdict.clear()
        flagged.clear()
        harakaEarly.clear()
        harakatChecked.clear()
        autoFinishing = false
        takeStart = WordPos(next.surah, next.fromAyah, 1)
        _ui.update { s ->
            ReciteUi(
                passage = next, mode = s.mode, phase = Phase.LISTENING, silent = s.silent, startAyah = next.fromAyah,
                harakatOn = s.harakatOn, harakatRuns = s.harakatRuns, harakatLastMs = s.harakatLastMs, pagesDone = s.pagesDone + 1,
                accurateOn = s.accurateOn, accurateRuns = s.accurateRuns, accurateLastMs = s.accurateLastMs,
            )
        }
        try {
            val s = tilawa.startMemorization(TilawaPassage(next.surah, next.fromAyah, next.toAyah), policy())
            if (id != takeId) {
                s.dispose()
                return
            }
            timeOffsetMs = replayMs
            session = s
            collector = viewModelScope.launch {
                try {
                    s.events.collect { onEvent(it) }
                } catch (e: CancellationException) {
                    throw e // the next page turn ends this session too: not an error
                } catch (e: Throwable) {
                    if (id == takeId) _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
                }
            }
            // The audio since the page's last word, in pieces the size the microphone sends.
            val audio = ring.slice(replayMs * MicReader.RATE / 1000, ring.total)
            if (audio != null) withContext(Dispatchers.Default) {
                var at = 0
                val step = MicReader.RATE / 2
                while (at < audio.size && id == takeId) {
                    s.pushAudio(audio.copyOfRange(at, minOf(audio.size, at + step)), MicReader.RATE)
                    at += step
                }
            }
        } catch (e: CancellationException) {
            throw e // the take was stopped while the page turned
        } catch (e: Throwable) {
            session = null
            _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
        } finally {
            rolling = false
        }
    }

    /**
     * Once the last ayah is heard, wait a moment for any late mistake (and the last ayah's harakat check), then end the
     * take. In Hide mode a haraka mistake keeps the take open, so the reader can recite that ayah again.
     */
    private fun autoFinish() {
        if (finishing || autoFinishing) return
        autoFinishing = true
        val id = takeId
        viewModelScope.launch {
            delay(2_000)
            if (id != takeId || _ui.value.phase != Phase.LISTENING) return@launch
            checkLastAyah()
            aioFlush(finish = false)
            awaitHarakat()
            awaitAccurate()
            settleFlags()
            val u = _ui.value
            if (id != takeId || u.phase != Phase.LISTENING) return@launch
            if (u.mode == ReciteMode.HIDE && u.mistakes.any { it.errorClass == HARAKA }) return@launch
            stop()
        }
    }

    /** The engine placed the reader in [ref] at audio time [timeMs]: when that is a new ayah, the one before is over. */
    private fun onAyahPlaced(ref: AyahRef, timeMs: Long) {
        val last = lastAyah
        if (last == ref) return
        if (last != null) checkHarakat(last, ayahStartMs, timeMs)
        lastAyah = ref
        ayahStartMs = timeMs
        partialDone = 0
        partialSkipped = 0
        accurateDone = 0
        accurateAt = -1L
    }

    /** Checks the ayah the reader is in now, up to the end of the audio (when the take ends). */
    private fun checkLastAyah() {
        val last = lastAyah ?: return
        checkHarakat(last, ayahStartMs, ring.total * 1000 / MicReader.RATE)
    }

    /** Waits (a few seconds at most) for the harakat checks still running. */
    private suspend fun awaitHarakat() {
        val jobs = harakatJobs.toList()
        if (jobs.isEmpty()) return
        withTimeoutOrNull(HARAKAT_WAIT_MS) { jobs.forEach { it.join() } }
    }

    /** Waits (longer than for the fast check: the accurate model is slower) for the accurate checks still running. */
    private suspend fun awaitAccurate() {
        val jobs = accurateJobs.toList()
        if (jobs.isEmpty()) return
        withTimeoutOrNull(ACCURATE_WAIT_MS) { jobs.forEach { it.join() } }
    }

    /**
     * Checks the harakat of [ref], heard from about [startMs] to [endMs] (audio time), when it was recited to its last
     * word. A letter read clearly with another haraka becomes a mistake on its word, announced like any other.
     */
    private fun checkHarakat(ref: AyahRef, startMs: Long, endMs: Long) {
        if (!accurateOn || !harakatChecked.add(ref)) return
        val q = quran ?: return
        val u = _ui.value
        val p = u.passage
        if (u.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val words = expectedWords(q, ref)
        if (WordPos(ref.surah, ref.ayah, words.size) !in u.recited) return
        val rate = MicReader.RATE / 1000L
        val to = (endMs + HARAKAT_TAIL_MS) * rate
        // The words the checks during the ayah already covered aren't checked again: from the last of them (as a lead-in)
        // to the ayah's end. This also lets a long ayah be checked, which didn't fit the model whole.
        val whole = maxOf(0L, startMs - HARAKAT_LEAD_MS) * rate
        if (accurateOn) {
            var lead = if (ref == lastAyah && accurateDone >= 1) accurateDone else 1
            // At most the last [ACCURATE_CLOSED_MAX_MS] of the ayah: the model's memory grows with the audio (a 30-second
            // ayah took more than a gigabyte), and the checks during the ayah have heard what came before.
            val limit = to - ACCURATE_CLOSED_MAX_MS * rate
            while (lead < words.size - 1 && (if (lead == 1) whole else windowStartMs(ref, lead) * rate) < limit &&
                firstSeen[WordPos(ref.surah, ref.ayah, lead)] != null) lead++
            val from = if (lead == 1) whole else windowStartMs(ref, lead) * rate
            if (lead < words.size) checkAccurate(ref, words, lead, from, to)
        }
        // The tashkeel model judges each word as it is recited ([aioStart]): nothing waits for the ayah's end.
    }

    /**
     * The accurate check of [ref] (its Uthmani [words]) on the whole ayah's audio, samples [from] to [to]: run once the
     * ayah has ended, beside the fast check. Its mistakes join the fast check's (a word already marked isn't marked twice).
     */
    private fun checkAccurate(ref: AyahRef, words: List<String>, lead: Int, from: Long, to: Long) {
        val audio = ring.slice(from, to) ?: return
        val id = takeId
        val app = getApplication<Application>()
        val skip = if (lead > 1) 1 else 0
        accurateJobs += viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val open = runCatching { AccurateModel.check(app, audio, words.subList(lead - 1, words.size), skipFirst = skip == 1) }.getOrNull()
            val ms = SystemClock.elapsedRealtime() - t0
            LatencyLog.accurate(ms)
            noteAccurateMs(ms)
            if (id == takeId && open != null) {
                _ui.update { it.copy(accurateRuns = it.accurateRuns + 1, accurateLastMs = ms) }
                if (open.doneWord >= 0) accurateFound(ref, shift(open.wrong, lead - 1, 0), lead - 1 + skip, lead - 1 + open.doneWord, open.right.mapTo(HashSet()) { it + lead - 1 })
            }
        }
    }

    /**
     * The accurate check while the reader recites (test builds only), with the bigger model: from the last word
     * it judged (as a lead-in) to a few words past the reader, on at most [ACCURATE_OPEN_MAX_MS] of audio, one check at
     * a time and at most every [ACCURATE_STEP_MS] of new audio. Being slower, a check may end after the ayah does; its
     * mistakes still count (each word is marked once), and the words it didn't reach are checked when the ayah ends.
     */
    private fun checkAccurateOpen() {
        if (!accurateOn || accurateLive?.isActive == true) return
        val ref = lastAyah ?: return
        if (ref in harakatChecked) return
        val nowMs = ring.total * 1000 / MicReader.RATE
        val q = quran ?: return
        val u = _ui.value
        val p = u.passage
        if (u.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val words = expectedWords(q, ref)
        // A word the fast check flagged comes first: checked at once, on a short stretch of audio around it.
        val flag = flagged.values.firstOrNull { it.ref == ref && (it.triedAt < 0 || nowMs - it.triedAt >= ACCURATE_STEP_MS) }
        if (flag != null) return checkFlag(ref, words, flag, nowMs)
        // Alone it is the only check while reciting, so it runs as often as it can; beside the fast check, which flags
        // words for it, it only samples the rest now and then, to catch what the fast check missed (and spare the battery).
        val step = if (harakatOn) ACCURATE_SAMPLE_MS else ACCURATE_STEP_MS
        if (accurateAt >= 0 && nowMs - accurateAt < step) return
        val cur = u.current?.takeIf { it.ayahRef == ref }?.word ?: 1
        var lead = maxOf(1, accurateDone)
        if (lead >= words.size) return
        if (nowMs - windowStartMs(ref, lead) > ACCURATE_OPEN_MAX_MS) lead = maxOf(lead, minOf(words.size - 1, cur - 1))
        val from = maxOf(windowStartMs(ref, lead), nowMs - ACCURATE_OPEN_MAX_MS)
        val upTo = minOf(words.size, maxOf(cur, lead) + OPEN_AHEAD_WORDS)
        val rate = MicReader.RATE / 1000L
        val audio = ring.slice(from * rate, ring.total) ?: return
        if (audio.size < MicReader.RATE) return
        accurateAt = nowMs
        val skipFirst = accurateDone >= 1
        val id = takeId
        val app = getApplication<Application>()
        val job = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val open = runCatching { AccurateModel.checkOpen(app, audio, words.subList(lead - 1, upTo), upTo == words.size, skipFirst, sample = harakatOn) }.getOrNull()
            val ms = SystemClock.elapsedRealtime() - t0
            if (open == null) {
                // Stopped for a word the fast check flagged: that word is checked now.
                if (id == takeId && flagged.isNotEmpty()) viewModelScope.launch { checkAccurateOpen() }
                return@launch
            }
            LatencyLog.accurate(ms)
            noteAccurateMs(ms)
            if (id != takeId) return@launch
            _ui.update { it.copy(accurateRuns = it.accurateRuns + 1, accurateLastMs = ms) }
            if (open.doneWord < 0) return@launch
            if (ref == lastAyah) accurateDone = maxOf(accurateDone, lead + open.doneWord)
            accurateFound(ref, shift(open.wrong, lead - 1, 0), lead - 1 + (if (skipFirst) 1 else 0), lead - 1 + open.doneWord, open.right.mapTo(HashSet()) { it + lead - 1 })
        }
        accurateLive = job
        accurateLiveSample = harakatOn
        accurateJobs += job
    }

    /**
     * The accurate check of one word the fast check flagged ([flag]), on the audio from the word before it (a lead-in, not
     * judged) to now, at most [FLAG_AUDIO_MS]: a short check, so its answer comes soon after the light mark, but long
     * enough for the model to hear the word in context (with 2.5 seconds it judged under half of the test words).
     */
    private fun checkFlag(ref: AyahRef, words: List<String>, flag: Flag, nowMs: Long) {
        flag.triedAt = nowMs
        val word = flag.pos.word
        val lead = maxOf(1, word - 1)
        val skipFirst = lead < word
        val upTo = minOf(words.size, word + 1)
        // The word, the one before as a lead-in, and what was said since: at most 4 seconds, so the check is short.
        val from = maxOf(windowStartMs(ref, lead), nowMs - FLAG_AUDIO_MS)
        val rate = MicReader.RATE / 1000L
        val audio = ring.slice(from * rate, ring.total) ?: return
        val id = takeId
        val app = getApplication<Application>()
        val job = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val open = runCatching { AccurateModel.checkOpen(app, audio, words.subList(lead - 1, upTo), upTo == words.size, skipFirst) }.getOrNull()
            val ms = SystemClock.elapsedRealtime() - t0
            if (open == null) return@launch
            LatencyLog.accurate(ms)
            noteAccurateMs(ms)
            if (id != takeId) return@launch
            _ui.update { it.copy(accurateRuns = it.accurateRuns + 1, accurateLastMs = ms) }
            if (open.doneWord >= 0) accurateFound(ref, shift(open.wrong, lead - 1, 0), lead - 1 + (if (skipFirst) 1 else 0), lead - 1 + open.doneWord, open.right.mapTo(HashSet()) { it + lead - 1 })
        }
        accurateLive = job
        accurateLiveSample = false
        accurateJobs += job
    }

    /**
     * The fast check found [wrong] in [ref]. Alone, they show at once. Linked to the accurate check, a word the accurate
     * check already judged follows its answer, and any other is marked lightly ([ReciteUi.suspects], no alert) and checked
     * by the accurate check at once, which confirms it (shown and announced) or clears it.
     */
    private fun fastFound(ref: AyahRef, wrong: List<Harakat.Wrong>) {
        if (!accurateOn) return addHaraka(ref, wrong)
        if (wrong.isEmpty()) return
        val u = _ui.value
        val p = u.passage
        if (u.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val now = SystemClock.elapsedRealtime()
        val show = ArrayList<Harakat.Wrong>()
        var added = false
        for (w in wrong) {
            val pos = WordPos(ref.surah, ref.ayah, w.word + 1)
            when (verdict[pos]) {
                true -> show += w
                false -> Unit // the accurate check heard this word read right
                null -> if (pos !in flagged && u.mistakes.none { it.at == pos && it.errorClass == HARAKA }) {
                    flagged[pos] = Flag(pos, ref, w, now)
                    LatencyLog.suspected()
                    added = true
                }
            }
        }
        if (added) {
            publishFlags()
            // A sampling check in progress would keep the flagged word waiting for its whole run: it stops, and the word goes first.
            if (accurateLive?.isActive == true && accurateLiveSample) AccurateModel.interruptSample()
            else checkAccurateOpen()
        }
        addHaraka(ref, show)
    }

    /**
     * The accurate check judged the words [from] to [to] of [ref] (0-based), found [wrong] among them and heard [right] read
     * right: its findings show (confirming a word the fast check flagged), and a flagged word it heard clearly read right
     * is cleared. A word it didn't hear clearly gets no verdict: a flag on it waits for another check, or shows on the
     * fast check's finding when the wait is over, and a mistake already shown stays.
     */
    private fun accurateFound(ref: AyahRef, wrong: List<Harakat.Wrong>, from: Int, to: Int, right: Set<Int>) {
        // It stops after a few mistakes: the words after the last one it reported weren't judged.
        val last = if (wrong.size >= ACCURATE_LIMIT) minOf(to, wrong.maxOf { it.word }) else to
        val now = SystemClock.elapsedRealtime()
        var changed = false
        for (i in from..last) {
            val pos = WordPos(ref.surah, ref.ayah, i + 1)
            val bad = wrong.any { it.word == i }
            if (!bad && i !in right) continue
            verdict[pos] = bad
            val f = flagged.remove(pos)
            if (f != null) {
                LatencyLog.verdict(bad, now - f.at)
                changed = true
            } else if (!bad && harakaEarly.remove(pos)) {
                // Shown before the accurate check answered, and it heard the word read right: it comes off the screen.
                LatencyLog.clearedLate()
                clearHaraka(pos)
            } else if (bad && pos in harakaEarly) {
                harakaEarly -= pos
            } else if (bad && _ui.value.mistakes.none { it.at == pos && it.errorClass == HARAKA }) {
                LatencyLog.accurateOnly()
            }
        }
        if (changed) publishFlags()
        addHaraka(ref, wrong)
    }

    private fun publishFlags() = _ui.update { it.copy(suspects = flagged.keys.toSet()) }

    private fun noteAccurateMs(ms: Long) {
        accurateAvgMs = if (accurateAvgMs < 0) ms else (accurateAvgMs * 2 + ms) / 3
    }

    /**
     * How long a flagged word waits for the accurate check before it shows on the fast check's finding alone: about one
     * and a half accurate checks on this phone (one may be running already), between [FLAG_MIN_MS] and [FLAG_MAX_MS].
     * On a phone where the accurate check is slow, the reader isn't kept waiting for it.
     */
    private fun flagWaitMs(): Long = testFlagWaitMs ?:
        if (accurateAvgMs < 0) FLAG_FIRST_MS else (accurateAvgMs * 3 / 2 + 300).coerceIn(FLAG_MIN_MS, FLAG_MAX_MS)

    /**
     * A flagged word the accurate check couldn't judge within [flagWaitMs] (or by the time the page or take ends, with
     * [all]) shows on the fast check's finding alone, as it would without the accurate check.
     */
    private fun expireFlags(all: Boolean = false) {
        if (flagged.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val wait = flagWaitMs()
        val due = flagged.values.filter { all || now - it.at > wait }
        if (due.isEmpty()) return
        for (f in due) {
            flagged.remove(f.pos)
            if (!all) harakaEarly += f.pos
            LatencyLog.fallback()
        }
        publishFlags()
        due.groupBy { it.ref }.forEach { (ref, fs) -> addHaraka(ref, fs.map { it.wrong }) }
    }

    private fun settleFlags() = expireFlags(all = true)

    /**
     * Starts the tashkeel model on a recitation from word [word] (0-based) of [from]: it follows that ayah and the ones
     * after it in the surah (up to [AIO_AYAHS]), and hears the take's audio from [fromMs] on, then every new piece. Its
     * alerts are final ([onAioAlerts]). Any listener before it stops.
     */
    private fun aioStart(q: Quran, from: AyahRef, word: Int, fromMs: Long, id: Int) {
        aioStop()
        if (!harakatOn) return
        val count = runCatching { q.surah(from.surah).ayahCount }.getOrNull() ?: return
        val ayahs = (from.ayah..minOf(count, from.ayah + AIO_AYAHS - 1)).map { AyahRef(from.surah, it) }
        val first = HashMap<AyahRef, Int>()
        var n = 0
        for (r in ayahs) {
            first[r] = n
            n += q.ayah(r.surah, r.ayah).words.size
        }
        val app = getApplication<Application>()
        val ch = Channel<AioCmd>(Channel.UNLIMITED)
        aioFirst = first
        aioWords = ayahs.flatMap { r -> List(q.ayah(r.surah, r.ayah).words.size) { WordPos(r.surah, r.ayah, it + 1) } }
        aioFromMs = fromMs
        aioPos = null
        aioOffSince = -1L
        synchronized(aioLock) {
            ring.slice(fromMs * MicReader.RATE / 1000, ring.total)?.let { if (it.isNotEmpty()) ch.trySend(AioCmd.Sound(it)) }
            aioCmds = ch
        }
        viewModelScope.launch(HarakatModel.worker) {
            val l = HarakatModel.listener(app, ayahs.map { it.surah to it.ayah }, word, tajweed = tajweedOn, tashkeel = tashkeelOn) { ms -> LatencyLog.aioStep(ms) }
            if (l == null) {
                ch.close()
                for (c in ch) if (c is AioCmd.Flush) c.done.complete(Unit)
                return@launch
            }
            suspend fun tell(a: List<Aio4.Alert>) {
                if (a.isEmpty()) return
                withContext(Dispatchers.Main) { if (id == takeId && aioCmds === ch) onAioAlerts(a) }
            }
            for (c in ch) {
                when (c) {
                    is AioCmd.Sound -> {
                        tell(runCatching { l.push(c.x) }.getOrDefault(emptyList()))
                        aioPos = l.session.position
                        if (l.session.prelude && !aioPrelude) withContext(Dispatchers.Main) {
                            if (id == takeId && aioCmds === ch) {
                                aioPrelude = true
                                val said = firstWordReports.values.toList()
                                firstWordReports.clear()
                                said.forEach(::onChecker)
                            }
                        }
                    }
                    is AioCmd.Move -> runCatching { l.session.moveTo(c.index, c.ms) }
                    is AioCmd.Flush -> {
                        if (c.finish) tell(runCatching { l.finish() }.getOrDefault(emptyList()))
                        c.done.complete(Unit)
                    }
                }
            }
        }
    }

    /** Stops the tashkeel model's listener (what was sent to it and not yet heard is dropped). */
    private fun aioStop() {
        synchronized(aioLock) {
            aioCmds?.close()
            aioCmds = null
        }
    }

    /**
     * Waits until the tashkeel model has heard everything sent to it (a few seconds at most), and with [finish] reads a
     * second of quiet after it, so the last words are judged too (at the take's end).
     */
    private suspend fun aioFlush(finish: Boolean) {
        val ch = aioCmds ?: return
        val done = CompletableDeferred<Unit>()
        if (!ch.trySend(AioCmd.Flush(finish, done)).isSuccess) return
        withTimeoutOrNull(AIO_WAIT_MS) { done.await() }
    }

    /**
     * Keeps the tashkeel model where the engine places the reader. It follows the reader by itself; when the engine has
     * placed the reader more than [AIO_DRIFT_WORDS] words from it for [AIO_DRIFT_MS], it moves there (from the time the
     * engine first heard that word), and when the reader is in an ayah it doesn't follow (another surah, a jump back
     * before its first ayah, or free recitation's start), it starts again there.
     */
    private fun aioCheckPlace(id: Int) {
        if (!harakatOn || finishing || id != takeId) return
        val q = quran ?: return
        val cur = _ui.value.current ?: return
        val seen = firstSeen[cur] ?: return
        val curMs = seen + timeOffsetMs
        val now = SystemClock.elapsedRealtime()
        val base = aioFirst[cur.ayahRef]
        if (aioCmds == null || base == null) {
            // Free recitation starts the model at the first word placed; elsewhere it waits a moment, so that one word
            // placed by mistake doesn't restart it.
            if (aioCmds != null && aioOffSince < 0) {
                aioOffSince = now
                return
            }
            if (aioCmds != null && now - aioOffSince < AIO_DRIFT_MS) return
            aioStart(q, cur.ayahRef, cur.word - 1, maxOf(0L, curMs - AIO_LEAD_MS), id)
            return
        }
        val target = base + cur.word - 1
        val pos = aioPos
        if (pos == -1 || (pos != null && kotlin.math.abs(pos - target) <= AIO_DRIFT_WORDS)) {
            aioOffSince = -1L
            return
        }
        if (aioOffSince < 0) {
            aioOffSince = now
            return
        }
        if (now - aioOffSince < AIO_DRIFT_MS) return
        aioOffSince = -1L
        aioCmds?.trySend(AioCmd.Move(target, (curMs - aioFromMs).toInt().coerceAtLeast(0)))
    }

    /**
     * The tashkeel model's alerts: each on its word at once, as a haraka mistake, unless the engine places the reader in
     * another ayah (what was heard may not be this text), or the engine already marked the word left out or added.
     */
    private fun onAioAlerts(alerts: List<Aio4.Alert>) {
        if (!harakatOn) return
        val u = _ui.value
        val here = lastAyah
        for (a in alerts) if (a.kind == 'S' || a.kind == 's') onLeftOut(a)
        val keep = alerts.filter { a -> a.kind != 'S' && a.kind != 's' && (if (a.tajweed) tajweedOn else tashkeelOn) }.filter { a ->
            val pos = WordPos(a.surah, a.ayah, a.word + 1)
            (here == null || (here.surah == a.surah && kotlin.math.abs(here.ayah - a.ayah) <= 1)) &&
                u.mistakes.none { it.at == pos && !it.light } && leftOnScreen(u.mistakes).none { pos in it.words }
        }
        if (keep.isEmpty()) return
        _ui.update { it.copy(harakatRuns = it.harakatRuns + 1) }
        for ((ref, group) in keep.groupBy { AyahRef(it.surah, it.ayah) }) {
            addHaraka(ref, group.filter { !it.tajweed }.map(::aioWrong))
            addTajweed(ref, group.filter { it.tajweed })
        }
    }

    /** The marks of words left out told by itqan-aio that are on the screen. */
    private fun leftOnScreen(mistakes: List<Mistake>): List<LeftOut.Place> =
        if (leftOut.isEmpty()) emptyList() else mistakes.mapNotNull { leftOut[it.id] }

    /**
     * Words left out, as itqan-aio tells them, about a second after the reader went on: marked and announced as the engine's own
     * "word left out" is, once for the place ([LeftOut]). Taken back when the reader says them after all, unless the engine's
     * report took the mark's place.
     */
    private fun onLeftOut(a: Aio4.Alert) {
        val q = quran ?: return
        val place = LeftOut.place(aioWords, a.index, a.upTo) { q.ayah(it.surah, it.ayah).words.size } ?: return
        val m = place.mistake
        val here = lastAyah
        val u0 = _ui.value
        val p = u0.passage
        if (a.kind == 's') {
            if (u0.mistakes.none { it.id == m.id }) return
            _ui.update { s ->
                val left = s.mistakes.filterNot { it.id == m.id }
                val clean = left.none { it.at.ayahRef == m.at.ayahRef && it.errorClass != TAJWEED }
                s.copy(mistakes = left, mistakenAyahs = if (clean) s.mistakenAyahs - m.at.ayahRef else s.mistakenAyahs)
            }
            return
        }
        if (here != null && (here.surah != m.at.surah || kotlin.math.abs(here.ayah - m.at.ayah) > 1)) return
        if (u0.mode != ReciteMode.FREE && p != null && (!p.contains(m.at.surah, m.at.ayah) || takeStart?.let { m.at < it } == true)) return
        // Free recitation: a jump far ahead is the reader's choice of another place, not words left out.
        if (u0.mode == ReciteMode.FREE && a.upTo - a.index >= FREE_LEFT_MAX) return
        leftOut[m.id] = place
        _ui.update { s -> LeftOut.add(s.mistakes, place, engineSpans)?.let { s.copy(mistakes = it, mistakenAyahs = s.mistakenAyahs + m.at.ayahRef) } ?: s }
        announce(_ui.value)
    }

    /** Tajweed mistakes in [ref]: on their words in the tashkeel colour, with its light alert; they don't count ([TAJWEED]). */
    private fun addTajweed(ref: AyahRef, found: List<Aio4.Alert>) {
        if (found.isEmpty()) return
        val p = _ui.value.passage
        if (_ui.value.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val marks = found.map { a ->
            val at = WordPos(ref.surah, ref.ayah, a.word + 1)
            Mistake("$TAJWEED_ID${at.surah}:${at.ayah}:${at.word}:${a.kind}", at, TAJWEED, "${a.kind}${a.expected}")
        }
        _ui.update { s -> s.copy(mistakes = s.mistakes + marks.filter { m -> s.mistakes.none { it.id == m.id } }) }
        announce(_ui.value)
    }

    /** What the tashkeel model found, said as a mistake: the kind of mistake, on its word. */
    private fun aioWrong(a: Aio4.Alert): Harakat.Wrong = Harakat.Wrong(a.word, a.expected, a.heard ?: a.expected).also {
        it.detail = when (a.kind) {
            'c' -> Harakat.DETAIL_LETTER
            'g' -> Harakat.DETAIL_SHADDA_MISSING
            'd' -> Harakat.DETAIL_SHADDA_ADDED
            'm' -> Harakat.DETAIL_LONG_CUT
            'l' -> Harakat.DETAIL_DRAWN_OUT
            'o' -> Harakat.DETAIL_SUKOON
            else -> Harakat.DETAIL_HARAKA
        }
    }

    /**
     * Audio time to start a harakat check of [ref] from, when its word [lead] (1-based) is the first word checked: a
     * little before the engine placed the reader on the word before it, or the ayah's start for its first word.
     */
    private fun windowStartMs(ref: AyahRef, lead: Int): Long {
        val ayahFrom = maxOf(0L, ayahStartMs - HARAKAT_LEAD_MS)
        if (lead <= 1) return ayahFrom
        val before = firstSeen[WordPos(ref.surah, ref.ayah, lead - 1)] ?: return ayahFrom
        return (before - WINDOW_MARGIN_MS).coerceAtLeast(ayahFrom)
    }

    /** Moves results of a check that started at word [offset] (0-based) back to the ayah's numbering, dropping the first [skip]. */
    private fun shift(wrong: List<Harakat.Wrong>, offset: Int, skip: Int): List<Harakat.Wrong> =
        wrong.filter { it.word >= skip }.map { w -> Harakat.Wrong(w.word + offset, w.expected, w.heard).also { it.letter = w.letter; it.detail = w.detail } }

    private fun expectedWords(q: Quran, ref: AyahRef): List<String> {
        val words = q.ayah(ref.surah, ref.ayah).words
        return testWords?.invoke(ref, words) ?: words
    }

    private fun harakaDetail(w: Harakat.Wrong) = w.detail ?: "${w.expected}${w.heard}${w.letter ?: ""}"

    /** Shows and announces the haraka mistakes [wrong] found in [ref] (each word once). */
    /** Takes a tashkeel mistake at [pos] off the screen (the ayah counts as clean again if nothing else is marked in it). */
    private fun clearHaraka(pos: WordPos) {
        _ui.update { s ->
            val left = s.mistakes.filterNot { it.at == pos && it.errorClass == HARAKA }
            if (left.size == s.mistakes.size) s
            else s.copy(mistakes = left, mistakenAyahs = if (left.any { it.at.ayahRef == pos.ayahRef && it.errorClass != TAJWEED }) s.mistakenAyahs else s.mistakenAyahs - pos.ayahRef)
        }
    }

    private fun addHaraka(ref: AyahRef, wrong: List<Harakat.Wrong>) {
        if (wrong.isEmpty()) return
        val p = _ui.value.passage
        // A check of the page before, ending after the take moved on, has nothing to mark here.
        if (_ui.value.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val found = wrong.map {
            val at = WordPos(ref.surah, ref.ayah, it.word + 1)
            Mistake("$HARAKA_ID${at.surah}:${at.ayah}:${at.word}", at, HARAKA, harakaDetail(it))
        }
        _ui.update { s ->
            val add = found.filter { m -> s.mistakes.none { it.id == m.id } }
            if (add.isEmpty()) s else s.copy(mistakes = s.mistakes + add, mistakenAyahs = s.mistakenAyahs + ref)
        }
        announce(_ui.value)
    }

    /** Ayahs of the passage recited to their last word in this take. */
    fun reachedAyahs(u: ReciteUi = _ui.value): Set<Int> = quran?.let { reachedAyahs(u, it) } ?: emptySet()

    private fun reachedAyahs(u: ReciteUi, q: Quran): Set<Int> {
        val p = u.passage ?: return emptySet()
        return (p.fromAyah..p.toAyah).filter { a -> WordPos(p.surah, a, q.ayah(p.surah, a).words.size) in u.recited }.toSet()
    }

    private fun record() {
        val u = _ui.value
        if (testAudio == null) {
            val model = if (harakatOn) HarakatModel.KEY else "off"
            DelayLog.end(getApplication(), LatencyLog.stats.value, model, u.mode.name.lowercase())
        }
        val p = u.passage
        if (u.mode == ReciteMode.FREE || p == null) {
            val q = quran
            val wrong = u.wrongWords
            val whole = if (q == null) emptyList() else u.heardAyahs.filter { ref ->
                runCatching { WordPos(ref.surah, ref.ayah, q.ayah(ref.surah, ref.ayah).words.size) in u.recited }.getOrDefault(false)
            }
            val bad = u.mistakenAyahs.filter { it in u.heardAyahs }
            store.recordAyahs(bad.map { it.surah to it.ayah }, whole.filter { it !in u.mistakenAyahs }.map { it.surah to it.ayah })
            val words = u.recited.size + wrong.count { it !in u.recited }
            val right = u.recited.count { it !in wrong }
            _ui.update {
                it.copy(
                    phase = Phase.IDLE, current = null,
                    summary = TakeSummary(whole.count { r -> r !in u.mistakenAyahs }, u.heardAyahs.size, bad.size, false, words, right),
                )
            }
            return
        }
        val page = savePage(u)
        val d = done
        _ui.update { it.copy(phase = Phase.IDLE, current = null, summary = d + page) }
    }

    /**
     * Saves what this take did on the passage [u] shows (its portion's progress and each ayah's result), and sums it up
     * over the part of the page the reader went through: from the first word heard (or marked) to the last, so a take
     * that starts mid-page or stops early isn't scored on ayahs it never reached.
     */
    private fun savePage(u: ReciteUi): TakeSummary {
        val p = u.passage ?: return TakeSummary(0, 0, 0, false)
        val q = quran
        val reached = reachedAyahs(u)
        val mistaken = u.mistakenAyahs.filter { it.surah == p.surah }.map { it.ayah }.toSet()
        val today = Store.today()
        val before: PortionState = store.portion(p)
        val after = if (reached.isEmpty()) before else Srs.applyTake(before, reached, mistaken, today)
        if (reached.isNotEmpty()) store.savePortion(after, today)
        val wrongHere = mistaken intersect (p.fromAyah..p.toAyah).toSet()
        store.recordAyahs(wrongHere.map { p.surah to it }, (reached - mistaken).map { p.surah to it }, today)
        val graduated = before.stage != Stage.REVIEW && after.stage == Stage.REVIEW
        val marked = u.wrongWords.filter { p.contains(it.surah, it.ayah) }.toSet()
        val touched = u.recited.filter { p.contains(it.surah, it.ayah) } + marked
        if (q == null || touched.isEmpty()) return TakeSummary(0, 0, 0, graduated)
        val covered = Words.between(q, touched.minOrNull()!!, touched.maxOrNull()!!)
        val right = covered.count { it in u.recited && it !in marked }
        val ayahs = (touched.minOf { it.ayah }..touched.maxOf { it.ayah }).toSet()
        return TakeSummary((reached intersect ayahs - mistaken).size, ayahs.size, (wrongHere intersect ayahs).size, graduated, covered.size, right)
    }

    override fun onCleared() {
        cancelTake()
        alert.release()
        super.onCleared()
    }

    companion object {
        const val ERR_ENGINE = "engine"
        const val ERR_MIC = "mic"
        const val ERR_MIC_BUSY = "mic-busy"
        const val SILENCE_MS = 4_000L
        private const val MAX_HEARD = 30
        /** Hide mode: failed tries at an ayah before the next mistake brings up a hint. */
        const val MAX_TRIES = 3
        private const val SKIP_ID = "itqan-skip-"
        private const val HARAKA_ID = "itqan-haraka-"
        private const val TAJWEED_ID = "itqan-tajweed-"
        /** Free recitation: the most words left out that are marked. */
        private const val FREE_LEFT_MAX = 4

        /** Audio kept for the harakat check: enough for the longest ayah it checks and the next one starting. */
        private const val AUDIO_KEEP_S = 45
        /** The engine places the reader a little after an ayah starts: the check listens from this much earlier. */
        private const val HARAKAT_LEAD_MS = 1_500L
        private const val HARAKAT_TAIL_MS = 300L
        private const val HARAKAT_WAIT_MS = 6_000L
        private const val ACCURATE_WAIT_MS = 20_000L
        /** New audio between two live accurate checks (they also never overlap), and the longest audio one hears. */
        private const val ACCURATE_STEP_MS = 700L
        private const val ACCURATE_OPEN_MAX_MS = 5_000L
        /** The longest audio the accurate check hears once an ayah has ended. */
        private const val ACCURATE_CLOSED_MAX_MS = 12_000L
        /** New audio between two sampling accurate checks when the fast check runs too (it flags words at once). */
        private const val ACCURATE_SAMPLE_MS = 2_500L
        /** The most mistakes one accurate check reports (see [AccurateModel.check]). */
        private const val ACCURATE_LIMIT = 3
        /** How long a word the fast check flagged waits for the accurate check before it shows on the fast check alone. */
        private const val FLAG_MAX_MS = 4_000L
        private const val FLAG_MIN_MS = 1_500L
        private const val FLAG_FIRST_MS = 3_000L
        /**
         * The longest audio a check of a flagged word hears. Measured on three ayahs of Husary with a haraka changed in each
         * word in turn: with 4 seconds the check judged all 32 changed words (28 at its first try) and 30 of 32 words read
         * right, wrongly judging none; with 2.5 seconds it judged 18 of the 32.
         */
        private const val FLAG_AUDIO_MS = 4_000L
        /** How far before the engine placed the reader on a word a windowed harakat check starts. */
        private const val WINDOW_MARGIN_MS = 400L
        private const val TICK_MS = 80L
        /** New audio between two tashkeel checks while the reader recites. */
        private const val OPEN_STEP_MS = 200L
        /** The longest audio one of those checks hears. */
        private const val OPEN_MAX_MS = 6_000L
        /** The tashkeel model: ayahs it follows at once, its wait at the take's end, and how it keeps to the engine's place. */
        private const val AIO_AYAHS = 200
        private const val AIO_WAIT_MS = 8_000L
        private const val AIO_DRIFT_WORDS = 3
        private const val AIO_DRIFT_MS = 2_000L
        private const val AIO_LEAD_MS = 1_000L
        /** Words past the one the engine places the reader on that a check may judge (the engine lags behind the voice). */
        private const val OPEN_AHEAD_WORDS = 3
        /** After a page's last ayah, how long to wait for a late mistake there before moving on to the next page. */
        private const val ROLL_WAIT_MS = 900L
        /** Audio handed to the next page's session when the page's last word wasn't placed (rare). */
        private const val REPLAY_MS = 2_000L

        /** Words heard in a new place before the page follows the reader there (see [unconfirmed]). */
        private const val CONFIRM_WORDS = 3
        /** Mistakes that end `resolved` when the words were heard after all, not because the reader corrected one. */
        private val RECOVERABLE = setOf("omitted_word", "skipped_passage")

        /**
         * Wrong and left-out words can be shown on suspicion; added words wait for the engine to confirm them. A left-out
         * word shows about 3 s sooner this way (the engine suspects it 1 to 1.5 s into the next word, and is "due" about
         * 3 s later); on 40 right recordings it added no mark (study of Dec 30, DelayTrace#skipEarlyCheck). An added
         * word suspected early was nearly always dropped by the engine: on Hazem's correct tasmee' (Dec 26) all three
         * early marks were added words it took back, and on Husary's 67:2 with two words of another surah inserted it
         * confirmed none either way (the tashkeel check marked that word).
         */
        private val EARLY_CLASSES = setOf("wrong_word", "omitted_word")
        private const val EARLY_CONFIDENCE = 0.6
        /** About one model step (320 ms of audio): a suspicion that survives it is rarely dropped. */
        private const val EARLY_HOLD_MS = 200L
        /** Instant mode: a suspicion this clear (the engine's confidence in what it heard) shows with no wait at all. */
        private const val INSTANT_CONFIDENCE = 0.75

        /** Word-level mistakes. Every other checker class is a pronunciation note, which Itqan doesn't ask for. */
        private val WORD_CLASSES = setOf("wrong_word", "omitted_word", "added_word", "skipped_passage")

        /**
         * Stricter and quicker than Tilawa's defaults: a mistake is confirmed as soon as the next word starts (instead of
         * 2.5 s later), with a lower confidence bar, and a mistake the reader corrects still counts against the ayah.
         * Tilawa's experimental Pronunciation Mode stays off: the tashkeel checks do that job.
         */
        val POLICY = SessionPolicy(
            confirm = SessionPolicy.Confirm.AfterNextWord,
            minConfidence = 0.5,
            countSelfCorrections = true,
            pronunciation = null,
        )
    }
}

/** Where a take's audio comes from: the microphone, or (in tests) a recording played at real speed. */
internal interface AudioSource {
    fun start()
    fun halt()
    fun stop()
}

/**
 * Test only: hands [audio] (16 kHz mono) over in 40 ms chunks at real speed, as the microphone would, then [tailMs] of
 * silence, so a test measures the same delays a reader would see.
 */
internal class PcmFeed(
    private val audio: FloatArray,
    private val onChunk: (FloatArray) -> Unit,
    private val onStop: () -> Unit,
    private val tailMs: Long = 3_000,
) : AudioSource {
    @Volatile private var running = true
    private var feeder: Thread? = null

    override fun start() {
        feeder = thread(name = "itqan-test-audio") {
            val chunk = MicReader.RATE / 25
            val total = audio.size + (tailMs * MicReader.RATE / 1000).toInt()
            val t0 = SystemClock.elapsedRealtime()
            var at = 0
            try {
                while (running && at < total) {
                    val due = t0 + at * 1000L / MicReader.RATE
                    val wait = due - SystemClock.elapsedRealtime()
                    if (wait > 0) Thread.sleep(wait)
                    val n = minOf(chunk, total - at)
                    onChunk(FloatArray(n) { i -> if (at + i < audio.size) audio[at + i] else 0f })
                    at += n
                }
            } catch (_: InterruptedException) {
            } finally {
                onStop()
            }
        }
    }

    override fun halt() {
        running = false
    }

    override fun stop() {
        halt()
        feeder?.join(1_000)
    }
}

/**
 * The microphone at 16 kHz mono (`VOICE_RECOGNITION`, so no echo cancellation or gain control), read in 40 ms chunks on
 * a thread of its own. Reports loudness and how long it has heard only silence, so a muted or busy microphone shows.
 */
internal class MicReader(
    private val onChunk: (FloatArray) -> Unit,
    private val onLevel: (level: Float, silentForMs: Long) -> Unit,
    private val onStop: () -> Unit,
) : AudioSource {
    @Volatile private var running = true
    private var reader: Thread? = null

    @SuppressLint("MissingPermission") // The screen asks for RECORD_AUDIO before starting a take.
    override fun start() {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) throw IllegalStateException(ReciteViewModel.ERR_MIC)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(min, RATE * 2),
            )
        } catch (_: Exception) {
            throw IllegalStateException(ReciteViewModel.ERR_MIC)
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException(ReciteViewModel.ERR_MIC)
        }
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record.release()
            throw IllegalStateException(ReciteViewModel.ERR_MIC_BUSY)
        }
        reader = thread(name = "itqan-microphone") {
            val pcm = ShortArray(RATE / 25)
            var silentMs = 0L
            try {
                while (running) {
                    val n = record.read(pcm, 0, pcm.size)
                    if (n < 0) break
                    if (n == 0) continue
                    var sum = 0.0
                    val samples = FloatArray(n) { i ->
                        val f = pcm[i] / 32768f
                        sum += f * f
                        f
                    }
                    val rms = sqrt(sum / n).toFloat()
                    silentMs = if (rms < SILENCE_RMS) silentMs + n * 1000L / RATE else 0L
                    onLevel((rms * 8f).coerceIn(0f, 1f), silentMs)
                    onChunk(samples)
                }
            } finally {
                runCatching { record.stop() }
                record.release()
                onStop()
            }
        }
    }

    /** Stops within one read, from any thread. */
    override fun halt() {
        running = false
    }

    /** Stops and waits for the last chunk to be handed over. */
    override fun stop() {
        halt()
        reader?.join(1_000)
    }

    companion object {
        const val RATE = 16_000
        /** About -60 dBFS: below this a chunk counts as silence. */
        private const val SILENCE_RMS = 0.001f
    }
}
