package com.hazem.itqan.mushaf

import android.content.Context
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Downloads the whole Mushaf (the 604 page fonts) in one go, the first time the app opens, so every page opens at once
 * afterwards, with or without the internet.
 *
 * It fetches the eight zip packs of [MushafPacks] (about 130 MB in all), three at a time, each resumed where it stopped
 * when the connection drops or the app closes, then unpacks them and checks every font. Pages the packs didn't bring are
 * then fetched one by one from the mirrors. The screen shows the speed and, when something goes wrong, why.
 */
object MushafDownload {
    sealed interface State {
        /** Not checked yet. */
        data object Unknown : State
        data class Idle(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long) : State

        /** [speed] is in bytes a second; [error] is the last problem met while it carries on (see mushafErrorText). */
        data class Running(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long, val speed: Long, val error: String?) : State
        data class Failed(val done: Int, val total: Int, val bytes: Long, val totalBytes: Long, val reason: String?) : State
        data object Complete : State
    }

    /** The eight packs together, in megabytes, for the text before the download starts. */
    const val DOWNLOAD_MB = 130

    private const val PARALLEL_PACKS = 3
    private const val PACK_TRIES = 4
    private const val WORKERS = 4
    private const val ROUNDS = 2
    private const val NEEDED_SPACE = 260L * 1024 * 1024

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
            if ((1..total).all { MushafFonts.isCached(app, it) }) {
                MushafFonts.clearPacks(app)
                _state.value = State.Complete
                return@launch
            }
            // Font bytes still on their way inside each pack being downloaded, so the bar moves while a pack comes.
            val inFlight = ConcurrentHashMap<String, Long>()
            var error: String? = null
            fun snapshot(speed: Long): State.Running {
                val (n, bytes) = MushafFonts.cachedCount(app)
                return State.Running(n, total, (bytes + inFlight.values.sum()).coerceAtMost(m.totalBytes), m.totalBytes, speed, error)
            }
            _state.value = snapshot(0)

            if (MushafFonts.folder(app).usableSpace < NEEDED_SPACE) {
                val (n, bytes) = MushafFonts.cachedCount(app)
                _state.value = State.Failed(n, total, bytes, m.totalBytes, "storage")
                return@launch
            }

            // Pack downloads still running; once every page is on the phone they are stopped, so the banner never
            // reads 604/604 while a pack whose pages already came (from another pack or page by page) goes on.
            val packJobs = ConcurrentLinkedQueue<Job>()
            val ticker = launch {
                var lastBytes = MushafFonts.received.get()
                var lastTime = System.currentTimeMillis()
                var speed = -1.0
                while (isActive) {
                    delay(1_000)
                    val now = System.currentTimeMillis()
                    val bytes = MushafFonts.received.get()
                    val instant = (bytes - lastBytes) * 1000.0 / (now - lastTime).coerceAtLeast(1)
                    speed = if (speed < 0) instant else speed * 0.6 + instant * 0.4
                    lastBytes = bytes
                    lastTime = now
                    val snap = snapshot(speed.toLong())
                    if (snap.done >= total) packJobs.forEach { it.cancel() }
                    _state.value = snap
                }
            }

            // The packs first: eight requests for the whole Mushaf.
            val gate = Semaphore(PARALLEL_PACKS)
            MushafFonts.packs(app)
                .filter { pack -> pack.pages.any { !MushafFonts.isCached(app, it) } }
                .map { pack ->
                    launch {
                        gate.withPermit {
                            val waitingPages = pack.pages.filter { !MushafFonts.isCached(app, it) }
                            // Its pages may have come while it waited for its turn.
                            if (waitingPages.isEmpty()) return@withPermit
                            val waiting = waitingPages.sumOf { m.sizes[it] }
                            for (attempt in 1..PACK_TRIES) {
                                if (!isActive) break
                                try {
                                    val zip = MushafFonts.downloadPack(app, pack) { got, length ->
                                        inFlight[pack.name] = if (length > 0) waiting * got / length else 0L
                                    }
                                    val result = MushafFonts.installPack(app, pack, zip)
                                    inFlight.remove(pack.name)
                                    zip.delete()
                                    if (result.bad > 0) error = "broken"
                                    break
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    inFlight.remove(pack.name)
                                    MushafFonts.noteError(e)
                                    error = MushafFonts.lastError
                                    if (attempt < PACK_TRIES) delay(3_000L * attempt)
                                }
                            }
                        }
                    }.also { packJobs += it }
                }.joinAll()
            packJobs.clear()

            // Whatever the packs didn't bring, page by page from the mirrors.
            var missing = (1..total).filter { !MushafFonts.isCached(app, it) }
            repeat(ROUNDS) { round ->
                if (missing.isEmpty() || !isActive) return@repeat
                if (round > 0) delay(5_000)
                val queue = ConcurrentLinkedQueue(missing)
                val failed = ConcurrentLinkedQueue<Int>()
                (1..WORKERS).map {
                    async {
                        while (isActive) {
                            val p = queue.poll() ?: break
                            if (!MushafFonts.ensure(app, p)) {
                                failed += p
                                error = MushafFonts.lastError
                            }
                        }
                    }
                }.awaitAll()
                missing = failed.sorted()
            }
            ticker.cancel()
            if (missing.isEmpty()) {
                MushafFonts.clearPacks(app)
                _state.value = State.Complete
            } else {
                val (n, bytes) = MushafFonts.cachedCount(app)
                _state.value = State.Failed(n, total, bytes, m.totalBytes, error ?: MushafFonts.lastError)
            }
        }
    }

    /** Stops the download; what came already stays on the phone, and a pack on its way resumes next time. */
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
