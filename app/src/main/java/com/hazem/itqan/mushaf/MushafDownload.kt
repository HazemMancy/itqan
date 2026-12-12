package com.hazem.itqan.mushaf

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads the whole Mushaf (the 604 page fonts) in one go, the first time the app opens, so every page opens at once
 * afterwards, with or without the internet. It picks up where it stopped: fonts already on the phone are skipped, so a
 * dropped connection or a closed app only costs the page that was on its way.
 */
object MushafDownload {
    sealed interface State {
        /** Not checked yet. */
        data object Unknown : State
        data class Idle(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long) : State
        data class Running(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long) : State
        data class Failed(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long, val reason: String?) : State
        data object Complete : State
    }

    private const val WORKERS = 4
    private const val ROUNDS = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Unknown)
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    /** Reads how much of the Mushaf is on the phone, without downloading. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (job?.isActive == true) return
        scope.launch { if (job?.isActive != true) _state.value = idle(app) }
    }

    /** Starts the download, or does nothing when it is running or done. */
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            val m = MushafFonts.manifest(app)
            val total = MushafLayout.PAGE_COUNT
            val totalBytes = m.totalBytes
            var missing = (1..total).filter { !MushafFonts.isCached(app, it) }
            val done = AtomicInteger(total - missing.size)
            val missingSet = missing.toSet()
            val bytes = AtomicLong((1..total).filter { it !in missingSet }.sumOf { m.sizes[it] })
            if (missing.isEmpty()) {
                _state.value = State.Complete
                return@launch
            }
            _state.value = State.Running(done.get(), total, bytes.get(), totalBytes)
            // A few rounds: a page that failed once is tried again after the others, after a short pause.
            repeat(ROUNDS) { round ->
                if (missing.isEmpty() || !isActive) return@repeat
                if (round > 0) delay(5_000L * round)
                val queue = ConcurrentLinkedQueue(missing)
                val failed = ConcurrentLinkedQueue<Int>()
                (1..WORKERS).map {
                    async {
                        while (isActive) {
                            val p = queue.poll() ?: break
                            if (MushafFonts.ensure(app, p)) {
                                _state.value = State.Running(done.incrementAndGet(), total, bytes.addAndGet(m.sizes[p]), totalBytes)
                            } else {
                                failed += p
                            }
                        }
                    }
                }.awaitAll()
                missing = failed.sorted()
            }
            _state.value = if (missing.isEmpty()) State.Complete
            else State.Failed(done.get(), total, bytes.get(), totalBytes, MushafFonts.lastError)
        }
    }

    /** Stops the download; what came already stays on the phone. */
    @Synchronized
    fun pause(context: Context) {
        val app = context.applicationContext
        val running = job
        job = null
        scope.launch {
            running?.cancel()
            running?.join()
            _state.value = idle(app)
        }
    }

    private fun idle(app: Context): State {
        val m = MushafFonts.manifest(app)
        val (n, bytes) = MushafFonts.cachedCount(app)
        return if (n == MushafLayout.PAGE_COUNT) State.Complete else State.Idle(n, MushafLayout.PAGE_COUNT, bytes, m.totalBytes)
    }
}
