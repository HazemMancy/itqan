package com.hazem.itqan.recite

import android.content.Context
import java.io.File
import dev.tilawa.DownloadProgress
import dev.tilawa.Tilawa
import dev.tilawa.TilawaOptions
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EngineState {
    data object Idle : EngineState
    /** [fraction] is null while the size isn't known yet. */
    data class Loading(val fraction: Float?) : EngineState
    data object Ready : EngineState
    data class Failed(val message: String) : EngineState
}

/**
 * Holds the one Tilawa engine for the app. The first load downloads the recognition model and the Quran reference into
 * the app's private storage; later loads are offline.
 */
object ReciteEngine {
    /**
     * Our copy of https://tilawa.dev/v3/ (the models and the Quran reference, same layout, CC BY 4.0), kept on this
     * repository's "resources" branch by the "Resources mirror" workflow. The engine loads from it first and from
     * tilawa.dev if it can't. Downloads are checked against the SHA-256 the library bundles either way.
     */
    private const val MIRROR = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/tilawa/v3/"

    /** Shown before the first download: the lite model plus the reference, roughly. */
    const val FIRST_DOWNLOAD_MB = 35

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    @Volatile var tilawa: Tilawa? = null
        private set

    private val progress = ConcurrentHashMap<String, DownloadProgress>()

    /** True once the model has been downloaded at least once (so loading needs no network). */
    fun isDownloaded(context: Context): Boolean =
        context.getSharedPreferences("itqan", Context.MODE_PRIVATE).getBoolean("engineReady", false) &&
            File(context.applicationContext.noBackupFilesDir, "tilawa").walkTopDown().any { it.isFile && it.length() > 1_000_000 }

    /**
     * ONNX Runtime threads for the model. One thread (Tilawa's default) can fall behind real time on a mid-range phone,
     * and every second of backlog is a second of delay before a word turns green or a mistake shows.
     */
    private val THREADS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    /**
     * Runs the model once on a second of silence, so the first real take doesn't pay for ONNX Runtime's first-run
     * allocations. Failures here are ignored: the take itself will report any real problem.
     */
    private suspend fun warmUp(t: Tilawa) {
        runCatching {
            val s = t.startFreeRecitation()
            try {
                s.pushAudio(FloatArray(16_000), 16_000)
                s.end()
            } finally {
                s.dispose()
            }
        }
    }

    private suspend fun create(app: Context, assetBase: String?): Tilawa {
        progress.clear()
        return Tilawa.create(
            app,
            TilawaOptions(
                tier = "auto",
                assetBase = assetBase,
                threads = THREADS,
                // Itqan sends nothing anywhere: no usage counts, no audio.
                telemetry = false,
                onProgress = { p ->
                    progress[p.key] = p
                    val total = progress.values.sumOf { it.total }
                    val loaded = progress.values.sumOf { it.loaded }
                    _state.value = EngineState.Loading(if (total > 0) (loaded.toFloat() / total).coerceIn(0f, 1f) else null)
                },
            ),
        )
    }

    fun load(context: Context) {
        val current = _state.value
        if (current is EngineState.Loading || current is EngineState.Ready) return
        val app = context.applicationContext
        _state.value = EngineState.Loading(null)
        progress.clear()
        scope.launch {
            try {
                val t = runCatching { create(app, MIRROR) }.getOrElse { create(app, null) }
                warmUp(t)
                LatencyLog.engine(THREADS, listOfNotNull(t.model.tier, t.model.backend).joinToString(" · ").ifEmpty { t.model.id })
                tilawa = t
                app.getSharedPreferences("itqan", Context.MODE_PRIVATE).edit().putBoolean("engineReady", true).apply()
                _state.value = EngineState.Ready
            } catch (e: Throwable) {
                tilawa = null
                _state.value = EngineState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}
