package com.hazem.itqan.harakat

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.data.Store
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer
import kotlin.math.exp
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
 * The fast harakat check: a Whisper-base encoder with a CTC head over the Quranic phonetic script, run on the phone with
 * ONNX Runtime. Two interchangeable models (the same input, output and 43 symbols, fed the same way), chosen in Settings:
 *
 * - [Choice.ITQAN], the default since 1.9.8: Itqan's own model, distilled from Quran Muaalem (training/distill.py, round
 *   3, step 48,000). On the 144-clip test it was right 96.1 / 94.7 / 77.8% (clean / noise / phone audio).
 * - [Choice.HISN]: HisnLabs Tajweed v2 (Apache-2.0), the check from 1.9.0 to 1.9.7: 95.6 / 93.9 / 78.7%.
 *
 * Both models' int8 files are downloaded once, from this repository only, and kept in the app's files, so switching
 * between them is instant (Itqan's only after its notice was seen). The chosen one downloads first.
 */
object HarakatModel {
    enum class Choice(val key: String, val url: String, val sha256: String, val file: String, val sizeMb: Int) {
        /** Our "student-v3" prerelease (student-model.yml), checked against the SHA-256 in its SHA256SUMS.txt. */
        ITQAN(
            "itqan",
            "https://github.com/HazemMancy/itqan/releases/download/student-v3/student-int8.onnx",
            "f84861d39c0515d2ff0fcc5c32db4151c1cdfe46ab33194435452e63731ef873",
            "itqan-student-v3-int8.onnx",
            26,
        ),
        /**
         * Our unchanged copy of HisnLabs' int8 file (huggingface.co/HisnLabs/tajweed-v2, onnx/model-int8.onnx), in this
         * repository's "resources-v1" prerelease.
         */
        HISN(
            "hisn",
            "https://github.com/HazemMancy/itqan/releases/download/resources-v1/tajweed-v2-int8.onnx",
            "79cca1a2fc7ef81e325a3071a5f26cfec69203ef2c63177549065cdc1022c373",
            "tajweed-v2-int8.onnx",
            23,
        );

        companion object {
            fun of(key: String): Choice = entries.firstOrNull { it.key == key } ?: ITQAN
        }
    }

    /** The model the settings call for now. */
    fun choice(context: Context): Choice = Choice.of(Store.get(context).current.settings.harakatModel)

    /**
     * Itqan's model is a derivative of Quran Muaalem: its licence asks that the reader see its notice before first use
     * ([com.hazem.itqan.ui.HarakatNoticeDialog]). Until then it is neither downloaded nor used.
     */
    private fun allowed(context: Context): Boolean =
        choice(context) != Choice.ITQAN || Store.get(context).current.settings.harakatNoticeSeen

    /** The end of audio still being recited isn't judged yet: the last letter may be cut in half. */
    private const val CUT_MS = 220f

    /** What still has to download, in megabytes (both models when neither is on the phone), for the texts that say so. */
    fun sizeMb(context: Context): Int =
        Choice.entries.filter { !isOnPhone(fileOf(context, it)) }.sumOf { it.sizeMb }.takeIf { it > 0 } ?: choice(context).sizeMb
    /** Both int8 files are 23 to 26 MB; anything far from that is not the model. */
    private const val MIN_BYTES = 10L * 1024 * 1024
    private const val MAX_BYTES = 60L * 1024 * 1024
    /** The model pads 0.4 s of silence on each side (as its own inference does). */
    private const val LEAD = 6_400
    /** The encoder takes at most 3000 frames (30 s). */
    private const val MAX_FRAMES = 3_000
    /** Longest audio checked (with the padding it stays under [MAX_FRAMES]). */
    const val MAX_SAMPLES = (MAX_FRAMES - 2 * LEAD / LogMel.HOP - 2) * LogMel.HOP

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
    /** One check at a time, beside the recognition engine. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.Default.limitedParallelism(1)
    private var session: OrtSession? = null
    private var melInput = ""
    private var riwayaInput: String? = null
    private var riwayaInt32 = false
    /** The model the state and the open session are for. */
    @Volatile private var current: Choice? = null

    private fun fileOf(context: Context, c: Choice) = File(File(context.applicationContext.filesDir, "harakat"), c.file)
    private fun file(context: Context) = fileOf(context, choice(context))
    private fun isOnPhone(f: File) = f.isFile && f.length() in MIN_BYTES..MAX_BYTES

    /** Looks for the model on the phone (call when the app starts or the screen opens). */
    fun refresh(context: Context) {
        val want = choice(context)
        if (current != want) {
            // The reader chose the other model: drop the one in use (its download, its session, its file below).
            job?.cancel()
            job = null
            val old = session
            session = null
            scope.launch(worker) { old?.close() }
            current = want
            _state.value = State.Missing
        }
        if (job?.isActive == true || _state.value == State.Ready) return
        val f = file(context)
        // Both models stay on the phone; only what is neither of them (an older model's file, a download that stopped
        // half way) is removed.
        val keep = Choice.entries.map { it.file }.toSet()
        if (job?.isActive != true) f.parentFile?.listFiles()?.forEach { if (it.name !in keep) it.delete() }
        _state.value = if (isOnPhone(f)) State.Ready else State.Missing
    }

    val ready: Boolean get() = _state.value == State.Ready

    /**
     * Downloads the models that aren't on the phone yet: the chosen one first (its progress is [state]), then the other
     * one quietly, so that switching models later needs no download. Itqan's model waits for its notice.
     */
    fun ensure(context: Context) {
        refresh(context)
        if (job?.isActive == true) return
        val model = choice(context)
        val chosenNeeded = _state.value != State.Ready && allowed(context)
        val other = Choice.entries.first { it != model }
        val otherAllowed = other != Choice.ITQAN || Store.get(context).current.settings.harakatNoticeSeen
        val otherNeeded = otherAllowed && !isOnPhone(fileOf(context, other))
        if (!chosenNeeded && !otherNeeded) return
        if (chosenNeeded) _state.value = State.Downloading(0f)
        job = scope.launch {
            if (chosenNeeded) {
                val target = fileOf(context, model)
                try {
                    fetch(model, target) { if (current == model) _state.value = State.Downloading(it) }
                    // Make sure the file really is the model before calling it ready.
                    withContext(worker) { load(target) }
                    if (current == model) _state.value = State.Ready
                } catch (e: Throwable) {
                    target.delete()
                    // A download stopped because the reader chose the other model is not a failure.
                    if (current == model && e !is kotlinx.coroutines.CancellationException) _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
                    return@launch
                }
            }
            if (otherNeeded) {
                val target = fileOf(context, other)
                try {
                    fetch(other, target, null)
                } catch (e: Throwable) {
                    target.delete()  // it downloads again the next time
                }
            }
        }
    }

    /** One model's file into [target], checked by size and SHA-256 before it is kept. */
    private fun fetch(model: Choice, target: File, progress: ((Float) -> Unit)?) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        part.delete()
        val conn = open(model.url)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        try {
            val total = conn.contentLengthLong
            if (total > MAX_BYTES) throw IOException("unexpected size $total")
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (done > MAX_BYTES) throw IOException("too large")
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (progress != null && pct != shown) {
                            shown = pct
                            progress((pct / 100f).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (part.length() !in MIN_BYTES..MAX_BYTES) {
            part.delete()
            throw IOException("unexpected size ${part.length()}")
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != model.sha256) {
            part.delete()
            throw IOException("the downloaded file is not the expected model")
        }
        if (!part.renameTo(target)) throw IOException("could not save the model")
    }

    /** Removes both downloaded models. */
    fun delete(context: Context) {
        job?.cancel()
        scope.launch(worker) {
            session?.close()
            session = null
            Choice.entries.forEach { fileOf(context, it).delete() }
            _state.value = State.Missing
        }
    }

    /**
     * Threads for the tashkeel model: the recognition engine keeps two, the rest of a phone's big cores can serve this
     * model (two on a 4-core emulator, three on an 8-core phone such as the Galaxy M52).
     */
    fun threads(): Int = (Runtime.getRuntime().availableProcessors() - 5).coerceIn(2, 3)

    private fun load(f: File): OrtSession {
        session?.let { return it }
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads())
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val s = env.createSession(f.path, opts)
        var mel: String? = null
        var riwaya: String? = null
        var int32 = false
        for ((name, node) in s.inputInfo) {
            val info = node.info as? TensorInfo ?: continue
            when (info.type) {
                OnnxJavaType.FLOAT -> mel = name
                OnnxJavaType.INT64 -> riwaya = name
                OnnxJavaType.INT32 -> {
                    riwaya = name
                    int32 = true
                }
                else -> {}
            }
        }
        if (mel == null) {
            s.close()
            throw IOException("not the harakat model")
        }
        melInput = mel
        riwayaInput = riwaya
        riwayaInt32 = int32
        session = s
        return s
    }

    /**
     * Checks the harakat of [audio] (16 kHz, one ayah with a little before and after) against the ayah's Uthmani [words].
     * Returns the words read with another haraka; empty when nothing clear was found or the model isn't ready.
     */
    suspend fun check(context: Context, audio: FloatArray, words: List<String>): List<Harakat.Wrong> = withContext(worker) {
        if (!ready || !allowed(context)) return@withContext emptyList()
        val s = load(file(context))
        val d = decode(s, audio.takeLast(MAX_SAMPLES))
        Harakat.compare(words, Harakat.heard(d.symbols, d.probs, d.frames, d.vowels))
    }

    /**
     * Checks [audio] that ends while the reader is still reciting (see [Harakat.compareOpen]): the letters in its last
     * [CUT_MS] aren't judged yet. Null when the model isn't ready.
     */
    suspend fun checkOpen(context: Context, audio: FloatArray, words: List<String>, lastIsAyahEnd: Boolean, skipFirst: Boolean): Harakat.Open? = withContext(worker) {
        if (!ready || !allowed(context)) return@withContext null
        val s = load(file(context))
        val clip = audio.takeLast(MAX_SAMPLES)
        val d = decode(s, clip)
        if (d.frameMs <= 0f) return@withContext Harakat.Open(emptyList(), -1)
        // Model frames count from the padding before the audio.
        val endMs = (LEAD + clip.size) * 1000f / 16_000 - CUT_MS
        Harakat.compareOpen(words, Harakat.heard(d.symbols, d.probs, d.frames, d.vowels), (endMs / d.frameMs).toInt(), lastIsAyahEnd, skipFirst)
    }

    /** Loads the model and runs it once on a second of silence, so the first real check isn't slowed by either. */
    suspend fun warmUp(context: Context) = withContext(worker) {
        if (!ready || !allowed(context) || session != null) return@withContext
        runCatching { decode(load(file(context)), FloatArray(16_000)) }
        Unit
    }

    private fun FloatArray.takeLast(n: Int): FloatArray = if (size <= n) this else copyOfRange(size - n, size)

    /** The model's best reading of some audio: symbols with their probability, model frame and (vowels) vowel probabilities. */
    class Decoded(val symbols: List<Char>, val probs: List<Float>, val frames: List<Int>, val vowels: List<FloatArray?>, val frameMs: Float)

    private fun decode(s: OrtSession, audio: FloatArray): Decoded {
        val padded = FloatArray(audio.size + 2 * LEAD)
        audio.copyInto(padded, LEAD)
        val full = LogMel.compute(padded)
        val n = LogMel.frames(padded.size)
        val t = minOf(MAX_FRAMES, n / 2 * 2)
        if (t < 2) return Decoded(emptyList(), emptyList(), emptyList(), emptyList(), 0f)
        val mel = if (t == n) full else FloatArray(LogMel.N_MELS * t) { k -> full[(k / t) * n + k % t] }
        val env = OrtEnvironment.getEnvironment()
        val inputs = HashMap<String, OnnxTensor>()
        try {
            inputs[melInput] = OnnxTensor.createTensor(env, FloatBuffer.wrap(mel), longArrayOf(1, LogMel.N_MELS.toLong(), t.toLong()))
            // Riwaya 0 is Hafs.
            riwayaInput?.let {
                inputs[it] = if (riwayaInt32) OnnxTensor.createTensor(env, IntBuffer.wrap(intArrayOf(0)), longArrayOf(1))
                else OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(0L)), longArrayOf(1))
            }
            s.run(inputs).use { result ->
                @Suppress("UNCHECKED_CAST")
                val lp = (result.get(0).value as Array<Array<FloatArray>>)[0]
                val c = ctcFull(lp)
                return Decoded(c.symbols, c.probs, c.frames, c.vowels, if (lp.isEmpty()) 0f else t * LogMel.HOP * 1000f / 16_000 / lp.size)
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }

    /** [ctc] with each symbol's frame and, for a short vowel, the three short vowels' probabilities at its surest frame. */
    class Ctc(val symbols: List<Char>, val probs: List<Float>, val frames: List<Int>, val vowels: List<FloatArray?>, val count: Int = 0)

    private val VOWEL_IDS = listOf(Harakat.FATHA, Harakat.DAMMA, Harakat.KASRA).map { Harakat.SYMBOLS.indexOf(it) + 1 }

    fun ctcFull(logprobs: Array<FloatArray>): Ctc {
        val symbols = ArrayList<Char>()
        val probs = ArrayList<Float>()
        val frames = ArrayList<Int>()
        val vowels = ArrayList<FloatArray?>()
        var prev = -1
        for ((t, frame) in logprobs.withIndex()) {
            var best = 0
            for (i in 1 until frame.size) if (frame[i] > frame[best]) best = i
            val p = exp(frame[best])
            val isVowel = best in VOWEL_IDS
            if (best != prev && best != 0 && best - 1 < Harakat.SYMBOLS.size) {
                symbols += Harakat.SYMBOLS[best - 1]
                probs += p
                frames += t
                vowels += if (isVowel) vowelProbs(frame) else null
            } else if (best == prev && best != 0 && best - 1 < Harakat.SYMBOLS.size && probs.isNotEmpty() && p > probs.last()) {
                // The same symbol held over more frames: keep its surest frame.
                probs[probs.size - 1] = p
                frames[frames.size - 1] = t
                if (isVowel) vowels[vowels.size - 1] = vowelProbs(frame)
            }
            prev = best
        }
        return Ctc(symbols, probs, frames, vowels)
    }

    /** The three short vowels' probabilities in one frame, out of the three (so they add up to 1). */
    private fun vowelProbs(frame: FloatArray): FloatArray {
        val e = FloatArray(3) { exp(frame[VOWEL_IDS[it]]) }
        val sum = e.sum().takeIf { it > 0f } ?: return e
        return FloatArray(3) { e[it] / sum }
    }

    /** Best-path CTC: the most likely symbol per frame, repeats collapsed, blanks dropped (with each symbol's probability). */
    fun ctc(logprobs: Array<FloatArray>): Pair<List<Char>, List<Float>> {
        val symbols = ArrayList<Char>()
        val probs = ArrayList<Float>()
        var prev = -1
        for (frame in logprobs) {
            var best = 0
            for (i in 1 until frame.size) if (frame[i] > frame[best]) best = i
            if (best != prev && best != 0 && best - 1 < Harakat.SYMBOLS.size) {
                symbols += Harakat.SYMBOLS[best - 1]
                probs += exp(frame[best])
            }
            prev = best
        }
        return symbols to probs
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
