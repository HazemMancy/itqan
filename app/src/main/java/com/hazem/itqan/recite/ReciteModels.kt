package com.hazem.itqan.recite

import android.content.Context
import android.net.ConnectivityManager
import com.hazem.itqan.harakat.HarakatModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The models recitation needs, as one set (1.17.0, Hazem, Dec 30: «وتحميلهم جميعا مع نموذج تلاوة عند التسميع لأول مرة»):
 * Tilawa, which listens and places the reader, and itqan-aio, which checks tashkeel and tajweed. Both are always on, with no
 * switches; at the first recitation they download together, with one size and one progress. On Wi-Fi the download starts by
 * itself; on mobile data it waits for the reader's tap (Hazem, Dec 30: «سيبه كده محتاج ضغطة مع الداتا»). A reader who has
 * Tilawa from an earlier version downloads only what is missing.
 */
object ReciteModels {
    sealed interface State {
        /** Both on the phone and loaded. */
        data object Ready : State
        /** Something is missing and nothing is downloading: [mb] to download. */
        data class Missing(val mb: Int) : State
        /** Downloading (or loading from the phone); [fraction] is null while the size isn't known yet. */
        data class Running(val fraction: Float?) : State
        /** A download failed and nothing is running. [engineReady]: Tilawa alone can listen. */
        data class Failed(val message: String, val engineReady: Boolean) : State
    }

    /** What is left to download, in megabytes. */
    fun missingMb(context: Context): Int {
        HarakatModel.refresh(context)
        return (if (ReciteEngine.isDownloaded(context)) 0 else ReciteEngine.FIRST_DOWNLOAD_MB) +
            (if (HarakatModel.ready) 0 else HarakatModel.SIZE_MB)
    }

    /** Starts whatever is missing (and loads Tilawa from the phone when it is there). */
    fun start(context: Context) {
        ReciteEngine.load(context)
        HarakatModel.ensure(context)
    }

    fun metered(context: Context): Boolean =
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered != false

    fun state(context: Context): Flow<State> {
        val app = context.applicationContext
        // The share of the whole each model has in the one progress: by its size, while it downloads.
        val engineMb = if (ReciteEngine.isDownloaded(app)) 0 else ReciteEngine.FIRST_DOWNLOAD_MB
        return combine(ReciteEngine.state, HarakatModel.state) { e, h -> of(e, h, engineMb, app) }
    }

    internal fun of(e: EngineState, h: HarakatModel.State, engineMb: Int, context: Context? = null): State {
        val aioMb = HarakatModel.SIZE_MB
        val eRunning = e is EngineState.Loading
        val hRunning = h is HarakatModel.State.Downloading
        return when {
            e == EngineState.Ready && h == HarakatModel.State.Ready -> State.Ready
            eRunning || hRunning -> {
                val eShare = if (e == EngineState.Ready) 0 else engineMb
                val hShare = if (h == HarakatModel.State.Ready) 0 else aioMb
                val ef = when (e) { EngineState.Ready -> 1f; is EngineState.Loading -> e.fraction; else -> 0f }
                val hf = when (h) { HarakatModel.State.Ready -> 1f; is HarakatModel.State.Downloading -> h.fraction; else -> 0f }
                val total = eShare + hShare
                when {
                    total == 0 -> State.Running(null)
                    // Tilawa's own size comes a little after its download starts.
                    eShare > 0 && ef == null -> State.Running(if (hShare > 0) (hf * hShare) / total else null)
                    else -> State.Running((((ef ?: 1f) * eShare + hf * hShare) / total).coerceIn(0f, 1f))
                }
            }
            e is EngineState.Failed -> State.Failed(e.message, false)
            h is HarakatModel.State.Failed -> State.Failed(h.message ?: "", e == EngineState.Ready)
            else -> State.Missing((if (e == EngineState.Ready) 0 else engineMb) + (if (h == HarakatModel.State.Ready) 0 else aioMb))
        }
    }
}
