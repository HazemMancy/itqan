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
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.harakat.AudioRing
import com.hazem.itqan.harakat.Harakat
import com.hazem.itqan.harakat.HarakatModel
import dev.tilawa.SessionPolicy
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef
import kotlin.concurrent.thread
import kotlin.math.sqrt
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
data class Mistake(val id: String, val at: WordPos, val errorClass: String, val detail: String? = null)

/** The class of a letter read with another haraka, found by the harakat check after the ayah. */
const val HARAKA = "haraka"

data class TakeSummary(val solid: Int, val total: Int, val mistakes: Int, val graduated: Boolean, val tajweed: Int = 0)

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
    /**
     * Experimental tajweed notes (harakat, makharij, madd, shadda, ghunna, tafkheem, qalqalah), oldest first. They are
     * hints only: they never count against an ayah, never alert, and never stop the take.
     */
    val tajweed: List<Mistake> = emptyList(),
    /** Ayahs that had a confirmed mistake in this take (they don't count as clean). */
    val mistakenAyahs: Set<AyahRef> = emptySet(),
    /** Memorization: the reader is clearly reciting outside the chosen passage, here. */
    val offPassage: WordPos? = null,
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
) {
    val listening: Boolean get() = phase == Phase.STARTING || phase == Phase.LISTENING
    val mistakeWords: Set<WordPos> get() = mistakes.map { it.at }.toSet()
    /** Words with only a haraka mistake (shown in their own colour); a word mistake on the same word takes precedence. */
    val harakaWords: Set<WordPos> get() = mistakes.filter { it.errorClass == HARAKA }.map { it.at }.toSet() -
        mistakes.filter { it.errorClass != HARAKA }.map { it.at }.toSet()
    val tajweedWords: Set<WordPos> get() = tajweed.map { it.at }.toSet()
    /** Ayahs that don't count as clean on screen: a confirmed mistake, or a mistake shown now (even one not yet confirmed). */
    val flaggedAyahs: Set<AyahRef> get() = mistakenAyahs + mistakes.map { it.at.ayahRef }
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
    /** The ayah the engine is placing the reader in, and the audio time (ms) it first did. */
    private var lastAyah: AyahRef? = null
    private var ayahStartMs = 0L
    /** The harakat check of the ayah in progress, run on its words heard so far, and how many words it has covered. */
    private var partialJob: Job? = null
    private var partialDone = 0
    /** Ayahs whose harakat were checked in this take, and the checks still running. */
    private val harakatChecked = HashSet<AyahRef>()
    private val harakatJobs = ArrayList<Job>()
    private var autoFinishing = false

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
                s.copy(recited = keep, mistakes = emptyList(), tajweed = emptyList(), offPassage = null, current = null, tracking = null, error = null, summary = null, silent = false)
            }
            begin(from)
        }
    }

    private fun policy() = policy(store.current.settings.tajweedCheck)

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
        speed = store.current.settings.detectSpeed
        ring.clear()
        HarakatModel.refresh(getApplication())
        harakatOn = store.current.settings.harakatCheck && HarakatModel.ready
        // The tashkeel model's first run is slow (loading and first-run allocations): pay for it now, not at the first word.
        if (harakatOn) viewModelScope.launch { HarakatModel.warmUp(getApplication()) }
        lastAyah = null
        ayahStartMs = 0L
        partialJob = null
        partialDone = 0
        harakatChecked.clear()
        harakatJobs.clear()
        autoFinishing = false
        val p0 = u.passage
        takeStart = if (u.mode == ReciteMode.FREE || p0 == null) null else WordPos(p0.surah, (fromAyah ?: p0.fromAyah).coerceIn(p0.fromAyah, p0.toAyah), 1)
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
                    } catch (e: Throwable) {
                        if (id == takeId) _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
                    }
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
        if (harakatOn) harakatTicker(id)
        feeder = viewModelScope.launch(Dispatchers.Default) {
            try {
                for (c in chunks) {
                    if (s.isEnded) break
                    if (harakatOn) ring.append(c)
                    s.pushAudio(c, MicReader.RATE)
                }
            } catch (e: Throwable) {
                if (id == takeId && !finishing) _ui.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    /** While the take listens, checks the word being recited once it has settled (see [checkHarakatSoFar]). */
    private fun harakatTicker(id: Int) {
        viewModelScope.launch {
            while (id == takeId && !finishing) {
                delay(TICK_MS)
                val u = _ui.value
                if (u.phase != Phase.LISTENING || audioStart == 0L) continue
                val word = u.current ?: continue
                val seen = firstSeen[word] ?: continue
                if (audioNow() - seen >= SETTLE_MS) checkHarakatSoFar(word, settled = true)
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
            // The last ayah's harakat, if it was recited to its end, and any check still running count in this take.
            checkLastAyah()
            awaitHarakat()
            record()
        }
    }

    /** Ends the current session without recording it, then runs [then]. */
    private fun stopQuietly(then: () -> Unit) {
        takeId++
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

    private fun onEvent(e: TilawaEvent) {
        val t = when (e) {
            is TilawaEvent.Position -> e.timeMs
            is TilawaEvent.Checker -> e.timeMs
            else -> null
        }
        if (t != null && audioStart != 0L && !finishing && _ui.value.phase == Phase.LISTENING) LatencyLog.lag(audioNow() - t)
        when (e) {
            is TilawaEvent.Position -> onPosition(e)
            is TilawaEvent.Checker -> onChecker(e)
            else -> {}
        }
    }

    private fun onPosition(e: TilawaEvent.Position) {
        val q = quran
        if (e.state == "locked") e.observed.firstOrNull()?.let { firstSeen.getOrPut(it.word.toPos()) { e.timeMs } }
        if (e.state == "locked") e.observed.firstOrNull()?.let { onAyahPlaced(it.word.toPos().ayahRef, e.timeMs) }
        _ui.update { u ->
            var recited = u.recited
            if (e.withdrawn.isNotEmpty()) recited = recited - e.withdrawn.map { it.toPos() }.toSet()
            val top = e.observed.firstOrNull()
            if (e.state != "locked" || top == null || q == null) return@update u.copy(tracking = e.state, recited = recited)

            val word = top.word.toPos()
            val span = Words.between(q, top.spanStart.toPos(), word)
            recited = recited + span
            val p = u.passage
            when {
                u.mode == ReciteMode.FREE || p == null -> {
                    val heard = (u.heardAyahs + span.map { it.ayahRef }).distinct().takeLast(MAX_HEARD)
                    u.copy(tracking = e.state, current = word, recited = recited, heardAyahs = heard)
                }
                p.contains(word.surah, word.ayah) -> {
                    val skipped = skippedBefore(q, top.spanStart.toPos(), recited, firstLock = takeStart.let { t -> t == null || u.recited.none { it >= t } })
                    val mistakes = u.mistakes
                        // A local skip whose words were heard after all (the engine placed them late) comes off.
                        .filterNot { it.id.startsWith(SKIP_ID) && it.at in recited }
                    if (skipped != null && mistakes.none { it.at == skipped.at }) {
                        u.copy(
                            tracking = e.state, current = word, recited = recited, offPassage = null,
                            mistakes = mistakes + skipped, mistakenAyahs = u.mistakenAyahs + skipped.at.ayahRef,
                        )
                    } else {
                        u.copy(tracking = e.state, current = word, recited = recited, offPassage = null, mistakes = mistakes)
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
        if (e.state == "locked" && u.phase == Phase.LISTENING) u.current?.let(::checkHarakatSoFar)
        if (q != null && p != null && u.mode != ReciteMode.FREE && u.phase == Phase.LISTENING && reachedAyahs(u, q).size >= p.size) autoFinish()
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
        if (u.mode == ReciteMode.HIDE && fresh.isNotEmpty()) countTries(u, fresh)
        val off = u.offPassage != null && !wasOff
        wasOff = u.offPassage != null
        if (fresh.isEmpty() && !off) return
        val s = store.current.settings
        if (s.mistakeVibrate || s.mistakeSound) alert.fire(s.mistakeVibrate, s.mistakeSound, s.alertStrength)
        val now = SystemClock.elapsedRealtime()
        for (m in fresh) {
            if (m.errorClass == HARAKA) continue // found after the ayah: not a detection-speed measure
            val start = firstSeen.filterKeys { it < m.at }.maxByOrNull { it.key }?.value
            LatencyLog.alert(
                LatencyLog.Alert(
                    word = m.at,
                    errorClass = m.errorClass,
                    early = m.id !in confirmedIds && !m.id.startsWith(SKIP_ID),
                    mode = speed.name,
                    fromWordMs = if (start != null && audioStart != 0L) audioNow(now) - start else null,
                    fromSuspectMs = suspectedAt[m.id]?.let { now - it },
                ),
            )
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
            if (u.mistakes.any { it.at.ayahRef == ref && it.id !in freshIds }) continue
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

    /** Shows and announces a suspected mistake now, before the engine confirms it. */
    private fun showEarly(e: TilawaEvent.Checker) {
        pending.remove(e.id)
        if (_ui.value.phase != Phase.LISTENING) return
        val at = e.location.toPos()
        shownEarly += e.id
        _ui.update { u -> if (u.mistakes.any { it.id == e.id }) u else u.copy(mistakes = u.mistakes + Mistake(e.id, at, e.errorClass, heardText(e))) }
        announce(_ui.value)
    }

    private fun onChecker(e: TilawaEvent.Checker) {
        val at = e.location.toPos()
        val u0 = _ui.value
        val p0 = u0.passage
        if (u0.mode != ReciteMode.FREE && p0 != null && !p0.contains(at.surah, at.ayah)) return
        if (e.errorClass in WORD_CLASSES) {
            if (e.state == "suspected") suspectedAt.getOrPut(e.id) { SystemClock.elapsedRealtime() }
            if (e.state == "suspected" && !e.due) {
                when {
                    // Already shown early: the engine changed its mind about the kind of mistake, not about the place.
                    u0.mistakes.any { it.id == e.id } ->
                        _ui.update { u -> u.copy(mistakes = u.mistakes.map { if (it.id == e.id) it.copy(errorClass = e.errorClass) else it }) }
                    speed == DetectSpeed.CONFIRMED || e.errorClass !in EARLY_CLASSES || e.confidence < EARLY_CONFIDENCE -> pending.remove(e.id)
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
        if (_ui.value.mistakes.any { it.id.startsWith(SKIP_ID) && it.at.ayahRef == at.ayahRef && it.at <= at }) alerted.add(e.id)
        _ui.update { u ->
            val p = u.passage
            if (u.mode != ReciteMode.FREE && p != null && !p.contains(at.surah, at.ayah)) return@update u
            if (e.errorClass !in WORD_CLASSES) {
                // A tajweed note: shown gently while the engine is sure of it, taken down when it isn't.
                val left = u.tajweed.filterNot { it.id == e.id }
                return@update if (e.state == "confirmed") {
                    u.copy(tajweed = (left + Mistake(e.id, at, e.errorClass)).takeLast(MAX_TAJWEED))
                } else {
                    u.copy(tajweed = left)
                }
            }
            val shown = e.state == "confirmed" || (e.state == "suspected" && e.due)
            when {
                shown -> u.copy(
                    // The engine's own report replaces a local skip at the same place.
                    mistakes = u.mistakes.filterNot { it.id == e.id || (it.id.startsWith(SKIP_ID) && it.at.ayahRef == at.ayahRef && it.at <= at) } +
                        Mistake(e.id, at, e.errorClass, heardText(e)),
                    mistakenAyahs = u.mistakenAyahs + at.ayahRef,
                )
                // Corrected by the reader: it comes off the screen, but the ayah still wasn't clean this time.
                e.state == "resolved" -> u.copy(mistakes = u.mistakes.filterNot { it.id == e.id })
                e.state == "uncertain" -> {
                    val left = u.mistakes.filterNot { it.id == e.id }
                    val ayahs = if (left.any { it.at.ayahRef == at.ayahRef }) u.mistakenAyahs else u.mistakenAyahs - at.ayahRef
                    u.copy(mistakes = left, mistakenAyahs = ayahs)
                }
                else -> u
            }
        }
        announce(_ui.value)
    }

    private fun WordRef.toPos() = WordPos(surah, ayah, word)

    /** What the engine heard instead of the expected word, when it gives it as Arabic text (for the mistake popup). */
    private fun heardText(e: TilawaEvent.Checker): String? =
        e.observed?.trim()?.takeIf { t -> t.isNotEmpty() && t.length <= 40 && t.any { it in '\u0621'..'\u064A' } }

    /** The first ayah of the passage not yet recited to its last word. */
    fun nextAyah(u: ReciteUi = _ui.value): Int? = quran?.let { nextAyah(u, it) }

    private fun nextAyah(u: ReciteUi, q: Quran): Int? {
        val p = u.passage ?: return null
        val reached = reachedAyahs(u, q)
        return (p.fromAyah..p.toAyah).firstOrNull { it !in reached }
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
            awaitHarakat()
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

    /**
     * Checks the harakat of [ref], heard from about [startMs] to [endMs] (audio time), when it was recited to its last
     * word. A letter read clearly with another haraka becomes a mistake on its word, announced like any other.
     */
    private fun checkHarakat(ref: AyahRef, startMs: Long, endMs: Long) {
        if (!harakatOn || !harakatChecked.add(ref)) return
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
        val lead = if (ref == lastAyah && partialDone >= 1) partialDone else 1
        val from = if (lead == 1) whole else windowStartMs(ref, lead) * rate
        if (to - from > HarakatModel.MAX_SAMPLES) return // still too long to check
        val audio = ring.slice(from, to) ?: return
        val skip = if (lead > 1) 1 else 0
        val id = takeId
        val app = getApplication<Application>()
        harakatJobs += viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val wrong = runCatching { HarakatModel.check(app, audio, words.subList(lead - 1, words.size)) }.getOrDefault(emptyList())
            LatencyLog.harakat(SystemClock.elapsedRealtime() - t0)
            if (id == takeId) addHaraka(ref, shift(wrong, lead - 1, skip))
        }
    }

    /**
     * Checks the harakat of the ayah in progress on the words heard so far, while the reader goes on: a word read with
     * another haraka is flagged and announced a word or so after it, not only once the ayah is over. The word being
     * recited is left out (it may be half said), and so is the last letter checked, which may still be a pause. One check
     * runs at a time; the next starts from the word the reader has reached by then. The words not checked yet are
     * checked at the ayah's end ([checkHarakat]), and a mistake already shown isn't announced twice. With [settled] the
     * word being recited is checked too: [harakatTicker] passes it once [SETTLE_MS] of audio have come after the engine
     * placed the reader on it, so a wrong haraka doesn't wait for the next word to be recited.
     */
    private fun checkHarakatSoFar(word: WordPos, settled: Boolean = false) {
        if (!harakatOn || partialJob?.isActive == true) return
        val ref = word.ayahRef
        if (ref != lastAyah || ref in harakatChecked) return
        val upTo = if (settled) word.word else word.word - 1
        if (upTo < PARTIAL_MIN_WORDS || upTo <= partialDone) return
        val q = quran ?: return
        val u = _ui.value
        val p = u.passage
        if (u.mode != ReciteMode.FREE && p != null && !p.contains(ref.surah, ref.ayah)) return
        val words = expectedWords(q, ref)
        if (upTo >= words.size) return
        // Only the new words are checked, with the last word already checked as a lead-in and the audio from just before
        // it: the model then hears a second or two instead of the whole ayah so far, so each check takes a fraction of
        // the time and leaves the processor to the recognition engine.
        val lead = maxOf(1, partialDone)
        val rate = MicReader.RATE / 1000L
        val from = windowStartMs(ref, lead) * rate
        val to = ring.total
        if (to - from > HarakatModel.MAX_SAMPLES) return
        val audio = ring.slice(from, to) ?: return
        val skip = if (partialDone >= 1) 1 else 0
        partialDone = upTo
        val id = takeId
        val app = getApplication<Application>()
        partialJob = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val wrong = runCatching { HarakatModel.check(app, audio, words.subList(lead - 1, upTo)) }.getOrDefault(emptyList())
            LatencyLog.harakat(SystemClock.elapsedRealtime() - t0)
            if (id == takeId && _ui.value.phase == Phase.LISTENING) addHaraka(ref, shift(wrong, lead - 1, skip))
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
        wrong.filter { it.word >= skip }.map { w -> Harakat.Wrong(w.word + offset, w.expected, w.heard).also { it.letter = w.letter } }

    private fun expectedWords(q: Quran, ref: AyahRef): List<String> {
        val words = q.ayah(ref.surah, ref.ayah).words
        return testWords?.invoke(ref, words) ?: words
    }

    /** Shows and announces the haraka mistakes [wrong] found in [ref] (each word once). */
    private fun addHaraka(ref: AyahRef, wrong: List<Harakat.Wrong>) {
        if (wrong.isEmpty()) return
        val found = wrong.map {
            val at = WordPos(ref.surah, ref.ayah, it.word + 1)
            Mistake("$HARAKA_ID${at.surah}:${at.ayah}:${at.word}", at, HARAKA, "${it.expected}${it.heard}${it.letter ?: ""}")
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
        val p = u.passage
        if (u.mode == ReciteMode.FREE || p == null) {
            val bad = u.mistakenAyahs.map { it.surah to it.ayah }
            store.recordAyahs(bad, u.heardAyahs.filter { it !in u.mistakenAyahs }.map { it.surah to it.ayah })
            _ui.update { it.copy(phase = Phase.IDLE, current = null, summary = TakeSummary(it.heardAyahs.size, it.heardAyahs.size, it.mistakenAyahs.size, false, it.tajweed.size)) }
            return
        }
        val reached = reachedAyahs(u)
        val mistaken = u.mistakenAyahs.filter { it.surah == p.surah }.map { it.ayah }.toSet()
        val today = Store.today()
        val before: PortionState = store.portion(p)
        val after = if (reached.isEmpty()) before else Srs.applyTake(before, reached, mistaken, today)
        if (reached.isNotEmpty()) store.savePortion(after, today)
        store.recordAyahs(
            (mistaken intersect (p.fromAyah..p.toAyah).toSet()).map { p.surah to it },
            (reached - mistaken).map { p.surah to it },
            today,
        )
        val graduated = before.stage != Stage.REVIEW && after.stage == Stage.REVIEW
        _ui.update {
            it.copy(
                phase = Phase.IDLE,
                current = null,
                summary = TakeSummary((reached - mistaken).size, p.size, (mistaken intersect (p.fromAyah..p.toAyah).toSet()).size, graduated, it.tajweed.size),
            )
        }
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

        /** Audio kept for the harakat check: enough for the longest ayah it checks and the next one starting. */
        private const val AUDIO_KEEP_S = 45
        /** The engine places the reader a little after an ayah starts: the check listens from this much earlier. */
        private const val HARAKAT_LEAD_MS = 1_500L
        private const val HARAKAT_TAIL_MS = 300L
        private const val HARAKAT_WAIT_MS = 6_000L
        /** The harakat check during an ayah starts once this many of its words are fully heard. */
        private const val PARTIAL_MIN_WORDS = 2
        /** How far before the engine placed the reader on a word a windowed harakat check starts. */
        private const val WINDOW_MARGIN_MS = 400L
        /** Audio after the engine placed the reader on a word before the word itself is checked for harakat. */
        private const val SETTLE_MS = 350L
        private const val TICK_MS = 80L

        private const val MAX_TAJWEED = 20

        /** Wrong and added words can be shown on suspicion; omissions wait for the engine (it needs to hear what follows). */
        private val EARLY_CLASSES = setOf("wrong_word", "added_word")
        private const val EARLY_CONFIDENCE = 0.6
        /** About one model step (320 ms of audio): a suspicion that survives it is rarely dropped. */
        private const val EARLY_HOLD_MS = 200L
        /** Instant mode: a suspicion this clear (the engine's confidence in what it heard) shows with no wait at all. */
        private const val INSTANT_CONFIDENCE = 0.75

        /** Word-level mistakes. Every other checker class is a pronunciation (tajweed) note. */
        private val WORD_CLASSES = setOf("wrong_word", "omitted_word", "added_word", "skipped_passage")

        /**
         * Stricter and quicker than Tilawa's defaults: a mistake is confirmed as soon as the next word starts (instead of
         * 2.5 s later), with a lower confidence bar, and a mistake the reader corrects still counts against the ayah.
         * With [tajweed], Tilawa's Pronunciation Mode is on too.
         */
        fun policy(tajweed: Boolean) = SessionPolicy(
            confirm = SessionPolicy.Confirm.AfterNextWord,
            minConfidence = 0.5,
            countSelfCorrections = true,
            pronunciation = if (tajweed) SessionPolicy.Pronunciation.All else null,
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
