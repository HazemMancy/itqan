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
    data class Alert(val word: WordPos, val errorClass: String, val early: Boolean, val fromWordMs: Long?, val fromSuspectMs: Long?)

    data class Stats(
        /** How far the engine's answers trail the microphone: model look-ahead plus processing, per event. */
        val lagLastMs: Long? = null,
        val lagAvgMs: Long? = null,
        val lagMaxMs: Long? = null,
        val events: Int = 0,
        val alerts: List<Alert> = emptyList(),
        val threads: Int = 0,
        val model: String? = null,
    )

    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private var lagSum = 0L

    fun engine(threads: Int, model: String?) = _stats.update { it.copy(threads = threads, model = model) }

    fun lag(ms: Long) {
        if (ms < 0) return
        _stats.update {
            val n = it.events + 1
            lagSum += ms
            it.copy(lagLastMs = ms, lagAvgMs = lagSum / n, lagMaxMs = maxOf(it.lagMaxMs ?: 0, ms), events = n)
        }
    }

    fun alert(a: Alert) = _stats.update { it.copy(alerts = (it.alerts + a).takeLast(MAX_ALERTS)) }

    fun clear() {
        lagSum = 0
        _stats.update { Stats(threads = it.threads, model = it.model) }
    }

    private const val MAX_ALERTS = 30
}
