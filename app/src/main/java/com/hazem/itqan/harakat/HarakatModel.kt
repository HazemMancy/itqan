package com.hazem.itqan.harakat

import android.content.Context
import android.os.SystemClock
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.data.Store
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The tashkeel check (1.16.0): itqan-aio run 4, one streaming model for letters, harakat, shadda and vowel length (Hafs),
 * read in steps of 0.24 s as the reader recites and judged against the ayah's known text ([Aio4], from the package on
 * branch claude/aio-run4-app). Tilawa still places the reader and finds words left out or added; this model is the only
 * tashkeel check, with no choice of model (Hazem, Dec 30, 2026). Measured live on people and reciters it was not trained
 * on: 0.4 to 0.8 false alerts per 100 right words, and 60 to 97 of 100 mistakes caught.
 *
 * Its weights are a fine-tuned copy of obadx/muaalem-fastconformer-base-v1 (Quran Muaalem License 1.0): the app stays
 * free and without ads, credits it in About, and shows its notice before the model is first used ([noticeSeen]).
 *
 * The model (111 MB) downloads once, from this repository only, in two parts (GitHub keeps files under 100 MB), each
 * checked by size and SHA-256, then joined and checked again. Until it is on the phone recitation goes on with Tilawa
 * alone. The files of the models before it (itqan-aio run 3, Itqan v3, HisnLabs) are removed once it is.
 */
object HarakatModel {
    /** The model's name in the delay record. */
    const val KEY = "aio4"

    private class Part(val url: String, val sha256: String, val bytes: Long)

    private val PARTS = listOf(
        Part(
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run4/aio-run4-stream-int8.onnx.part1",
            "01f448b259fa9fd8633bbb9da40fc5f85ee73af4699aa486d3f1d6abe2a4fca0",
            56_000_000L,
        ),
        Part(
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run4/aio-run4-stream-int8.onnx.part2",
            "462427c5efbbea94eb82cad86d39dcdd848bdd4d0aaeff6953b65e0334c7d59f",
            55_356_229L,
        ),
    )
    private const val FILE = "aio-run4-stream-int8.onnx"
    private const val SHA256 = "0661ca912a8653c9d5c063d8ff31758f280290ca22ea56b7c219ec59299833c2"
    private const val BYTES = 111_356_229L

    /** The download, in megabytes, for the texts that say so. */
    const val SIZE_MB = 111

    @Suppress("UNUSED_PARAMETER")
    fun sizeMb(context: Context): Int = SIZE_MB

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** Everything that touches the model, one thing at a time, beside the recognition engine. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val worker = Dispatchers.Default.limitedParallelism(1)

    private var ear: Aio4Ear? = null
    private var reference: Aio4.Reference? = null
    private var nets: Aio4.Nets? = null
    /** Each place's own limit ([Aio4.Limits]). */
    private var limits: Aio4.Limits? = null

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "harakat")
    private fun file(context: Context) = File(dir(context), FILE)
    private fun onPhone(context: Context) = file(context).let { it.isFile && it.length() == BYTES }

    val ready: Boolean get() = _state.value == State.Ready

    /** The licence's notice was shown to the reader (before the model's first use). */
    fun noticeSeen(context: Context): Boolean = Store.get(context).current.settings.aioNoticeSeen

    /** Looks for the model on the phone (call when the app starts or the screen opens). */
    fun refresh(context: Context) {
        if (job?.isActive == true) return
        if (onPhone(context)) {
            _state.value = State.Ready
            // The models before this one, and any download that stopped half way, go once this one is here.
            dir(context).listFiles()?.forEach { if (it.name != FILE) it.delete() }
        } else if (_state.value !is State.Failed) {
            _state.value = State.Missing
        }
    }

    /** Downloads the model if it isn't on the phone. */
    fun ensure(context: Context) {
        refresh(context)
        if (job?.isActive == true || _state.value == State.Ready) return
        val app = context.applicationContext
        _state.value = State.Downloading(0f)
        job = scope.launch {
            val d = dir(app).apply { mkdirs() }
            val joined = File(d, "$FILE.part")
            try {
                if (d.usableSpace < BYTES * 2 + 20L * 1024 * 1024) throw IOException("not enough space")
                val total = PARTS.sumOf { it.bytes }.toFloat()
                var before = 0L
                val parts = PARTS.mapIndexed { i, p ->
                    val f = File(d, "$FILE.part${i + 1}")
                    // A part that arrived whole before a stopped download needn't come again.
                    if (!(f.isFile && f.length() == p.bytes && sha(f) == p.sha256)) {
                        fetch(p, f) { done -> _state.value = State.Downloading(((before + done) / total).coerceIn(0f, 1f)) }
                    }
                    before += p.bytes
                    f
                }
                joined.outputStream().use { out -> parts.forEach { f -> f.inputStream().use { it.copyTo(out, 256 * 1024) } } }
                if (joined.length() != BYTES || sha(joined) != SHA256) throw IOException("the joined file is not the expected model")
                parts.forEach { it.delete() }
                val target = file(app)
                if (!joined.renameTo(target)) throw IOException("could not save the model")
                // Make sure it really opens before calling it ready.
                try {
                    withContext(worker) { openEar(app) }
                } catch (e: Throwable) {
                    target.delete()
                    throw e
                }
                job = null
                refresh(app)
            } catch (e: Throwable) {
                joined.delete()
                job = null
                if (e !is kotlinx.coroutines.CancellationException) _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun sha(f: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** One part into [target], checked by size and SHA-256 before it is kept; [progress] gets the bytes so far. */
    private fun fetch(p: Part, target: File, progress: (Long) -> Unit) {
        val tmp = File(target.path + ".tmp")
        tmp.delete()
        val conn = open(p.url)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        try {
            val total = conn.contentLengthLong
            if (total > 0 && total != p.bytes) throw IOException("unexpected size $total")
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (done > p.bytes) throw IOException("too large")
                        if (done - shown > 512 * 1024) {
                            shown = done
                            progress(done)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (tmp.length() != p.bytes || digest.digest().joinToString("") { "%02x".format(it) } != p.sha256) {
            tmp.delete()
            throw IOException("the downloaded file is not the expected model")
        }
        if (!tmp.renameTo(target)) throw IOException("could not save the model")
    }

    /** Removes the model. */
    fun delete(context: Context) {
        job?.cancel()
        job = null
        scope.launch(worker) {
            ear?.close()
            ear = null
            dir(context).listFiles()?.forEach { it.delete() }
            _state.value = State.Missing
        }
    }

    /**
     * Threads for the model: the recognition engine keeps two, the rest of a phone's big cores can serve this one (two on
     * a 4-core emulator, three on an 8-core phone).
     */
    fun threads(): Int = (Runtime.getRuntime().availableProcessors() - 5).coerceIn(2, 3)

    private fun openEar(context: Context): Aio4Ear {
        ear?.let { return it }
        return Aio4Ear(file(context).path, threads()).also { ear = it }
    }

    private fun texts(context: Context): Pair<Aio4.Reference, Aio4.Nets> {
        val r = reference ?: context.assets.open("aio4/aio4-ref.tsv").use { Aio4.Reference(it) }.also { reference = it }
        val n = nets ?: Aio4.Nets(context.assets.open("aio4/judge3-nets.json").use { it.readBytes().toString(Charsets.UTF_8) }).also { nets = it }
        if (limits == null) limits = context.assets.open("aio4/aio4-places.txt").use { Aio4.Limits(it) }
        return r to n
    }

    /** The model and the known text loaded now, so that the first recitation isn't slowed by either. */
    suspend fun warmUp(context: Context) = withContext(worker) {
        if (!ready || !noticeSeen(context)) return@withContext
        runCatching {
            openEar(context)
            texts(context)
        }
        Unit
    }

    /**
     * A listener for one recitation of [ayahs] from word [start] (counted over all of them), made on the [worker]: it is
     * fed and asked only there. [onStep] gets each 0.24 s step's time in milliseconds. Null when the model isn't ready or
     * its notice wasn't seen.
     */
    suspend fun listener(context: Context, ayahs: List<Pair<Int, Int>>, start: Int, tajweed: Boolean = false, tashkeel: Boolean = true, onStep: (Long) -> Unit): Aio4.Listener? = withContext(worker) {
        if (!ready || !noticeSeen(context) || ayahs.isEmpty()) return@withContext null
        runCatching {
            val e = openEar(context)
            val (r, n) = texts(context)
            val timed = object : Aio4.Ear {
                override fun step(mel: FloatArray): List<FloatArray> {
                    val t0 = SystemClock.elapsedRealtime()
                    return e.step(mel).also { onStep(SystemClock.elapsedRealtime() - t0) }
                }
                override fun reset() = e.reset()
            }
            Aio4.Listener(timed, Aio4.Session(r, n, ayahs, start, tajweed = tajweed, leftOut = true, rulesAlways = !tashkeel, limits = limits))
        }.getOrNull()
    }

    /** Closes the model when memory runs short; it opens again at the next recitation. */
    fun release() {
        scope.launch(worker) {
            ear?.close()
            ear = null
        }
    }

    private fun open(url: String): HttpURLConnection {
        var target = URL(url)
        repeat(6) {
            val conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                conn.disconnect()
                val next = URL(target, location)
                if (next.protocol != "https") throw IOException("insecure redirect")
                target = next
            } else if (code !in 200..299) {
                conn.disconnect()
                throw IOException("HTTP $code")
            } else {
                return conn
            }
        }
        throw IOException("too many redirects")
    }
}
