package com.hazem.itqan.recite

import android.content.Context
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
        context.getSharedPreferences("itqan", Context.MODE_PRIVATE).getBoolean("engineReady", false)

    fun load(context: Context, telemetry: Boolean) {
        val current = _state.value
        if (current is EngineState.Loading || current is EngineState.Ready) return
        val app = context.applicationContext
        _state.value = EngineState.Loading(null)
        progress.clear()
        scope.launch {
            try {
                tilawa = Tilawa.create(
                    app,
                    TilawaOptions(
                        tier = "auto",
                        telemetry = telemetry,
                        onProgress = { p ->
                            progress[p.key] = p
                            val total = progress.values.sumOf { it.total }
                            val loaded = progress.values.sumOf { it.loaded }
                            _state.value = EngineState.Loading(if (total > 0) (loaded.toFloat() / total).coerceIn(0f, 1f) else null)
                        },
                    ),
                )
                app.getSharedPreferences("itqan", Context.MODE_PRIVATE).edit().putBoolean("engineReady", true).apply()
                _state.value = EngineState.Ready
            } catch (e: Throwable) {
                tilawa = null
                _state.value = EngineState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}
