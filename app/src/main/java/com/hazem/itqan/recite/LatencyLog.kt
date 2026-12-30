package com.hazem.itqan.recite

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * How quickly mistakes are caught on this phone, for the hidden latency screen. Kept in memory only, for the last few
 * takes; nothing is saved or sent anywhere.
 */
object LatencyLog {
    /**
     * One mistake alert. [fromWordMs]: from about when the reader started the word to the alert (from when the engine
     * placed the reader on the word before it, so a rough figure). [fromSuspectMs]: from the engine's first suspicion to
     * the alert. [early]: alerted on the suspicion, before the engine confirmed it.
     */
    data class Alert(val word: WordPos, val errorClass: String, val early: Boolean, val fromWordMs: Long?, val fromSuspectMs: Long?, val mode: String = "")

    /** One detection speed's results, to compare the modes before and after a change. */
    data class ModeStats(val mode: String, val alerts: Int, val avgFromWordMs: Long?, val avgFromSuspectMs: Long?, val withdrawn: Int)

    data class Stats(
        /** How far the engine's answers trail the microphone: model look-ahead plus processing, per event. */
        val lagLastMs: Long? = null,
        val lagAvgMs: Long? = null,
        val lagMaxMs: Long? = null,
        val events: Int = 0,
        val alerts: List<Alert> = emptyList(),
        /** Early marks the engine later dropped, per detection speed. */
        val withdrawn: Map<String, Int> = emptyMap(),
        /** Every alert since the last clear, kept for the per-mode figures (the list above keeps only the latest). */
        val all: List<Alert> = emptyList(),
        val threads: Int = 0,
        val model: String? = null,
        /** How long the tashkeel model took per check, on average and at most, and how many checks ran. */
        val harakatAvgMs: Long? = null,
        val harakatMaxMs: Long? = null,
        val harakatRuns: Int = 0,
        /** The same for the accurate check (Quran Muaalem). */
        val accurateAvgMs: Long? = null,
        val accurateMaxMs: Long? = null,
        val accurateRuns: Int = 0,
        /**
         * The linked check: words the fast check flagged lightly, and what became of them: confirmed by the accurate check,
         * cleared by it, or shown on the fast check's word when the accurate check couldn't judge the word in time. Also
         * the mistakes only the accurate check found, and the time from a light mark to the accurate check's answer.
         */
        val suspected: Int = 0,
        val confirmed: Int = 0,
        val cleared: Int = 0,
        val fallback: Int = 0,
        val accurateOnly: Int = 0,
        val verdictAvgMs: Long? = null,
        /**
         * itqan-aio while reciting: its looks (live model) and its checks after an ayah (both models), each with the time
         * it took and the seconds of audio it heard, the latest [MAX_AIO] of each.
         */
        val aioLooks: List<Pair<Long, Long>> = emptyList(),
        val aioChecks: List<Pair<Long, Long>> = emptyList(),
        /** itqan-aio run 4 (1.16.0): each 0.24 s step's time while reciting, the latest [MAX_STEPS]. */
        val aioSteps: List<Long> = emptyList(),
    )

    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private var lagSum = 0L
    private var harakatSum = 0L

    fun harakat(ms: Long) = _stats.update {
        val n = it.harakatRuns + 1
        harakatSum += ms
        it.copy(harakatAvgMs = harakatSum / n, harakatMaxMs = maxOf(it.harakatMaxMs ?: 0, ms), harakatRuns = n)
    }

    /** One itqan-aio run that took [ms] on [audioMs] of audio: a check [after] an ayah, or a look while reciting. */
    fun aio(ms: Long, audioMs: Long, after: Boolean) = _stats.update {
        if (after) it.copy(aioChecks = (it.aioChecks + (ms to audioMs)).takeLast(MAX_AIO))
        else it.copy(aioLooks = (it.aioLooks + (ms to audioMs)).takeLast(MAX_AIO))
    }

    /** One 0.24 s step of itqan-aio run 4 while reciting, that took [ms]. */
    fun aioStep(ms: Long) = _stats.update { it.copy(aioSteps = (it.aioSteps + ms).takeLast(MAX_STEPS)) }

    private var accurateSum = 0L

    fun accurate(ms: Long) = _stats.update {
        val n = it.accurateRuns + 1
        accurateSum += ms
        it.copy(accurateAvgMs = accurateSum / n, accurateMaxMs = maxOf(it.accurateMaxMs ?: 0, ms), accurateRuns = n)
    }

    private var verdictSum = 0L
    private var verdicts = 0

    fun suspected() = _stats.update { it.copy(suspected = it.suspected + 1) }
    fun fallback() = _stats.update { it.copy(fallback = it.fallback + 1) }
    fun accurateOnly() = _stats.update { it.copy(accurateOnly = it.accurateOnly + 1) }

    /** The accurate check answered on a word the fast check flagged [ms] earlier: [wrong] confirms it, else clears it. */
    fun verdict(wrong: Boolean, ms: Long) = _stats.update {
        verdictSum += ms
        verdicts++
        if (wrong) it.copy(confirmed = it.confirmed + 1, verdictAvgMs = verdictSum / verdicts)
        else it.copy(cleared = it.cleared + 1, verdictAvgMs = verdictSum / verdicts)
    }

    /** A word shown before the accurate check answered, taken off when it heard the word read right. */
    fun clearedLate() = _stats.update { it.copy(cleared = it.cleared + 1) }

    fun engine(threads: Int, model: String?) = _stats.update { it.copy(threads = threads, model = model) }

    fun lag(ms: Long) {
        if (ms < 0) return
        _stats.update {
            val n = it.events + 1
            lagSum += ms
            it.copy(lagLastMs = ms, lagAvgMs = lagSum / n, lagMaxMs = maxOf(it.lagMaxMs ?: 0, ms), events = n)
        }
    }

    fun alert(a: Alert) = _stats.update { it.copy(alerts = (it.alerts + a).takeLast(MAX_ALERTS), all = (it.all + a).takeLast(MAX_ALL)) }

    fun withdrawn(mode: String) = _stats.update { it.copy(withdrawn = it.withdrawn + (mode to (it.withdrawn[mode] ?: 0) + 1)) }

    /** Per-mode figures, in the order the modes are given. */
    fun byMode(st: Stats, modes: List<String>): List<ModeStats> = modes.mapNotNull { m ->
        val list = st.all.filter { it.mode == m }
        val dropped = st.withdrawn[m] ?: 0
        if (list.isEmpty() && dropped == 0) return@mapNotNull null
        fun avg(xs: List<Long>) = if (xs.isEmpty()) null else xs.sum() / xs.size
        ModeStats(m, list.size, avg(list.mapNotNull { it.fromWordMs }), avg(list.mapNotNull { it.fromSuspectMs }), dropped)
    }

    fun clear() {
        lagSum = 0
        harakatSum = 0
        accurateSum = 0
        verdictSum = 0
        verdicts = 0
        _stats.update { Stats(threads = it.threads, model = it.model) }
    }

    private const val MAX_ALERTS = 30
    private const val MAX_ALL = 500
    private const val MAX_AIO = 400
    private const val MAX_STEPS = 2_000
}
