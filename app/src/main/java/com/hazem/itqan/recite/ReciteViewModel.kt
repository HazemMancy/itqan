package com.hazem.itqan.recite

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import dev.tilawa.Microphone
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import dev.tilawa.Passage as TilawaPassage

/** A word position inside the passage: ayah number and 1-based word index. */
data class WordPos(val ayah: Int, val word: Int) : Comparable<WordPos> {
    override fun compareTo(other: WordPos): Int = compareValuesBy(this, other, { it.ayah }, { it.word })
}

data class TakeSummary(val solid: Int, val total: Int, val mistakes: Int, val graduated: Boolean)

data class ReciteUi(
    val passage: Passage? = null,
    val listening: Boolean = false,
    /** Where the reciter is now (the word to highlight). */
    val current: WordPos? = null,
    /** The furthest word reached in this take. */
    val furthest: WordPos? = null,
    /** `acquiring`, `locked`, `ambiguous` or `lost`, from the engine. */
    val tracking: String? = null,
    /** Mistakes shown to the reciter, by checker id. The location is the correct word, which gets underlined. */
    val mistakes: Map<String, WordPos> = emptyMap(),
    /** Hide mode: the next ayah's first word is shown as a hint. */
    val hint: Boolean = false,
    val summary: TakeSummary? = null,
    val error: String? = null,
) {
    val mistakeWords: Set<WordPos> get() = mistakes.values.toSet()
}

/**
 * One recitation take over a passage. It starts a Tilawa memorization session, streams the microphone into it and
 * follows `position` and `checker` events. At the end it records which ayahs were recited cleanly.
 */
class ReciteViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store.get(app)
    private val _ui = MutableStateFlow(ReciteUi())
    val ui: StateFlow<ReciteUi> = _ui.asStateFlow()

    private var quran: Quran? = null
    private var session: TilawaSession? = null
    private var mic: Microphone? = null
    private var collector: Job? = null
    private var finishing = false

    fun setPassage(p: Passage) {
        if (_ui.value.passage == p) return
        cancelTake()
        _ui.value = ReciteUi(passage = p)
        viewModelScope.launch { quran = Quran.load(getApplication()) }
    }

    fun toggleHint() = _ui.update { it.copy(hint = !it.hint) }

    fun clearSummary() = _ui.update { it.copy(summary = null, current = null, furthest = null, mistakes = emptyMap(), hint = false, error = null) }

    fun start() {
        val p = _ui.value.passage ?: return
        val tilawa = ReciteEngine.tilawa ?: return
        if (_ui.value.listening) return
        finishing = false
        _ui.update { it.copy(listening = true, current = null, furthest = null, mistakes = emptyMap(), summary = null, error = null, tracking = null, hint = false) }
        viewModelScope.launch {
            try {
                quran = quran ?: Quran.load(getApplication())
                val s = tilawa.startMemorization(TilawaPassage(p.surah, p.fromAyah, p.toAyah))
                session = s
                collector = launch {
                    try {
                        s.events.collect { onEvent(it) }
                    } catch (e: Throwable) {
                        _ui.update { it.copy(error = e.message, listening = false) }
                    }
                }
                mic = s.listen()
            } catch (e: Throwable) {
                session?.dispose()
                session = null
                _ui.update { it.copy(listening = false, error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    /** Stops listening and records the take. */
    fun stop() {
        if (finishing) return
        val m = mic
        val s = session
        finishing = true
        viewModelScope.launch {
            try {
                val tail = when {
                    m != null -> m.stop()
                    s != null -> s.end()
                    else -> emptyList()
                }
                tail.forEach(::onEvent)
            } catch (_: Throwable) {
                // The session may already have ended; what was seen so far still counts.
            }
            collector?.cancel()
            session?.dispose()
            session = null
            mic = null
            record()
        }
    }

    private fun cancelTake() {
        collector?.cancel()
        session?.dispose()
        session = null
        mic = null
        finishing = false
    }

    private fun onEvent(e: TilawaEvent) {
        val p = _ui.value.passage ?: return
        when (e) {
            is TilawaEvent.Position -> {
                val w = e.observed.firstOrNull()?.word
                val pos = w?.takeIf { p.contains(it.surah, it.ayah) }?.let { WordPos(it.ayah, it.word) }
                _ui.update { u ->
                    val furthest = listOfNotNull(u.furthest, pos).maxOrNull()
                    u.copy(current = pos ?: u.current, furthest = furthest, tracking = e.state)
                }
                if (pos != null && isLastWord(p, pos)) autoFinish()
            }
            is TilawaEvent.Checker -> {
                val loc = e.location.takeIf { p.contains(it.surah, it.ayah) }?.toPos() ?: return
                _ui.update { u ->
                    when {
                        e.state == "confirmed" || (e.state == "suspected" && e.due) -> u.copy(mistakes = u.mistakes + (e.id to loc))
                        e.state == "resolved" || e.state == "uncertain" -> u.copy(mistakes = u.mistakes - e.id)
                        else -> u
                    }
                }
            }
            else -> {}
        }
    }

    private fun WordRef.toPos() = WordPos(ayah, word)

    private fun isLastWord(p: Passage, pos: WordPos): Boolean {
        val q = quran ?: return false
        return pos.ayah == p.toAyah && pos.word >= q.ayah(p.surah, p.toAyah).words.size
    }

    /** Once the last word of the passage is heard, wait a moment for any late mistake, then end the take. */
    private fun autoFinish() {
        if (finishing) return
        viewModelScope.launch {
            delay(2_000)
            if (_ui.value.listening) stop()
        }
    }

    /** Ayahs recited to their last word in this take. */
    fun reachedAyahs(u: ReciteUi = _ui.value): Set<Int> {
        val p = u.passage ?: return emptySet()
        val f = u.furthest ?: return emptySet()
        val q = quran ?: return emptySet()
        return (p.fromAyah..p.toAyah).filter { a -> f.ayah > a || (f.ayah == a && f.word >= q.ayah(p.surah, a).words.size) }.toSet()
    }

    private fun record() {
        val u = _ui.value
        val p = u.passage ?: return
        val reached = reachedAyahs(u)
        val mistaken = u.mistakes.values.map { it.ayah }.toSet()
        val today = Store.today()
        val before: PortionState = store.portion(p)
        val after = if (reached.isEmpty()) before else Srs.applyTake(before, reached, mistaken, today)
        if (reached.isNotEmpty()) store.savePortion(after, today)
        val graduated = before.stage != Stage.REVIEW && after.stage == Stage.REVIEW
        _ui.update {
            it.copy(
                listening = false,
                summary = TakeSummary((reached - mistaken).size, p.size, u.mistakes.size, graduated),
            )
        }
    }

    override fun onCleared() {
        cancelTake()
        super.onCleared()
    }
}
