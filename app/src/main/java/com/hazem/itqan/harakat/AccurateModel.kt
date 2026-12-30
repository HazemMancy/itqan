package com.hazem.itqan.harakat

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.hazem.itqan.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.security.MessageDigest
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
import org.json.JSONObject

/**
 * The optional accurate check: the phoneme level of Quran Muaalem (obadx/muaalem-model-v3_2, a Wav2Vec2-BERT model of
 * about 600 million weights, QML 1.0), converted to ONNX with 4-bit weights by this repository's workflow "Muaalem model" and kept in
 * its prerelease. It is much bigger and slower than the fast check ([HarakatModel]): while the reader recites it checks
 * at once each word the fast check flags (and the other words now and then), and the rest of each ayah once it ends.
 * It is downloaded once, after the reader has seen its size and notice.
 *
 * The model takes raw 16 kHz audio and gives phoneme log-probabilities 50 times a second, in a script of Arabic letters
 * with fatha, damma and kasra after them (a doubled letter is a shadda), which [Harakat.heard] reads as it does the fast
 * model's.
 */
object AccurateModel {
    private const val BASE = "https://github.com/HazemMancy/itqan/releases/download/muaalem-onnx-v1/"
    /** 4-bit weights in blocks of 128: 372 MB instead of 652 MB for 8-bit, with the same output on every test ayah. */
    private const val MODEL = "muaalem-int4-b128.onnx"
    private const val VOCAB = "muaalem-vocab.json"
    /** The model file's SHA-256 and exact size, as the workflow published them. */
    const val MODEL_SHA256 = "cb3e4df578887e5f193becd0bd5793ab52daf49e233e2abb56cd0f47a09c146c"
    const val MODEL_BYTES = 372464203L
    /** The download, in megabytes, shown before it starts. */
    const val SIZE_MB = 372
    /** At most this much audio per check (16 s): its memory grows with the audio, and a longer stretch is checked on its last 16 s. */
    const val MAX_SAMPLES = 16 * 16_000

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()
    val ready: Boolean get() = _state.value == State.Ready

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.Default.limitedParallelism(1)
    private var session: OrtSession? = null
    private var table: Table? = null

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "accurate")
    private fun modelFile(context: Context) = File(dir(context), MODEL)
    private fun vocabFile(context: Context) = File(dir(context), VOCAB)

    fun refresh(context: Context) {
        if (job?.isActive == true || _state.value == State.Ready) return
        val m = modelFile(context)
        val v = vocabFile(context)
        // A model file from another version goes; a download on its way (.part) stays, to be resumed.
        dir(context).listFiles()?.forEach { if (it.name != MODEL && it.name != VOCAB && it.name != "$MODEL.part") it.delete() }
        _state.value = if (m.isFile && m.length() == MODEL_BYTES && v.isFile) State.Ready else State.Missing
    }

    fun ensure(context: Context) {
        refresh(context)
        if (_state.value == State.Ready || job?.isActive == true) return
        _state.value = State.Downloading(0f)
        job = scope.launch {
            val model = modelFile(context)
            val vocab = vocabFile(context)
            try {
                dir(context).mkdirs()
                download(BASE + VOCAB, vocab, 1L shl 20, null) {}
                parse(vocab.readText())
                download(BASE + MODEL, model, MODEL_BYTES, MODEL_SHA256) { _state.value = State.Downloading(it) }
                _state.value = State.Ready
            } catch (e: Throwable) {
                // What came of the model stays (as .part) and the next try resumes from there.
                model.delete()
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun delete(context: Context) {
        job?.cancel()
        scope.launch(worker) {
            session?.close()
            session = null
            table = null
            dir(context).listFiles()?.forEach { it.delete() }
            _state.value = State.Missing
        }
    }

    /** Frees the model's memory (about as much as its file) when no recitation needs it. */
    fun release() {
        scope.launch(worker) {
            session?.close()
            session = null
        }
    }

    /** The same share of cores as the fast check: the recognition engine keeps two, and the reader goes on reciting. */
    private fun threads(): Int = HarakatModel.threads()

    /**
     * Checks the harakat of [audio] (the rest of an ayah, to its end, 16 kHz) against its Uthmani [words]: the words read
     * with another haraka, and the last word judged (see [Harakat.Open]; -1 when nothing could be judged). With
     * [skipFirst] the first word is a lead-in, already judged. Null when the model isn't ready.
     */
    suspend fun check(context: Context, audio: FloatArray, words: List<String>, skipFirst: Boolean): Harakat.Open? = withContext(worker) {
        if (!ready) return@withContext null
        val clip = if (audio.size <= MAX_SAMPLES) audio else audio.copyOfRange(audio.size - MAX_SAMPLES, audio.size)
        if (clip.size < 16_000 / 2) return@withContext Harakat.Open(emptyList(), -1)
        val c = decode(context, clip)
        Harakat.compareOpen(words, Harakat.heard(c.symbols, c.probs, c.frames, c.vowels), Int.MAX_VALUE, true, skipFirst, limit = 3)
    }

    /**
     * Like [check], for the last few seconds of an ayah still being recited (see [Harakat.compareOpen]): [words] may run
     * past what was heard, and the last [CUT_MS] of the audio, which may end inside a letter, aren't judged yet. With
     * [skipFirst] the first word is a lead-in already judged. Null when the model isn't ready.
     */
    suspend fun checkOpen(
        context: Context,
        audio: FloatArray,
        words: List<String>,
        lastIsAyahEnd: Boolean,
        skipFirst: Boolean,
        sample: Boolean = false,
    ): Harakat.Open? = withContext(worker) {
        if (!ready) return@withContext null
        val clip = if (audio.size <= OPEN_MAX_SAMPLES) audio else audio.copyOfRange(audio.size - OPEN_MAX_SAMPLES, audio.size)
        if (clip.size < 16_000 / 2) return@withContext Harakat.Open(emptyList(), -1)
        val c = decode(context, clip, sample)
        if (c.count <= 0) return@withContext Harakat.Open(emptyList(), -1)
        // The model's output step, measured (40 ms: one output for every two 20 ms feature frames).
        val audioMs = clip.size * 1000f / 16_000
        val frameMs = audioMs / c.count
        Harakat.compareOpen(words, Harakat.heard(c.symbols, c.probs, c.frames, c.vowels), ((audioMs - CUT_MS) / frameMs).toInt(), lastIsAyahEnd, skipFirst, limit = 3, fromFirstFound = true)
    }

    /** The audio at the end of an open check not judged yet (it may end inside a letter), and an open check's longest audio. */
    private const val CUT_MS = 220f
    private const val OPEN_MAX_SAMPLES = 8 * 16_000
    /** Tries of a download (each resuming the one before) before it is shown as failed. */
    private const val TRIES = 4

    /** Loads the model and runs it on a second of silence, so the first ayah isn't slowed by either. */
    suspend fun warmUp(context: Context) = withContext(worker) {
        if (!ready || session != null) return@withContext
        runCatching { decode(context, FloatArray(16_000)) }
        Unit
    }

    /** The run in progress, and whether it is a sampling check that a word waiting for an answer may stop. */
    @Volatile private var running: OrtSession.RunOptions? = null
    @Volatile private var runningSample = false

    /**
     * Stops a sampling check in progress (it throws, and its caller gets no answer), so that a word the fast check just
     * flagged is checked at once instead of after it. A check of a flagged word is never stopped.
     */
    fun interruptSample() {
        if (runningSample) runCatching { running?.setTerminate(true) }
    }

    private fun decode(context: Context, audio: FloatArray, sample: Boolean = false): Ctc {
        val t = table ?: parse(vocabFile(context).readText())
        val s = session ?: OrtEnvironment.getEnvironment().createSession(
            modelFile(context).path,
            OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads())
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                // Without these, onnxruntime keeps the memory of the longest audio it ever heard (well over a gigabyte
                // after a long ayah on the test emulator) for as long as the model is loaded; now it is freed after each check.
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
            },
        ).also { session = it }
        val env = OrtEnvironment.getEnvironment()
        OrtSession.RunOptions().use { options ->
            running = options
            runningSample = sample
            try {
                OnnxTensor.createTensor(env, FloatBuffer.wrap(audio), longArrayOf(audio.size.toLong())).use { input ->
                    s.run(mapOf(s.inputNames.first() to input), options).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val lp = result.get(0).value as Array<FloatArray>
                        return ctc(lp, t)
                    }
                }
            } finally {
                runningSample = false
                running = null
            }
        }
    }

    /** The model's output symbols: one character per output (or null for one Itqan doesn't use), and the CTC blank. */
    class Table(val chars: Array<Char?>, val blank: Int) {
        val vowelIds: IntArray = charArrayOf(Harakat.FATHA, Harakat.DAMMA, Harakat.KASRA).map { v -> chars.indexOf(v) }.toIntArray()
    }

    fun parse(json: String): Table {
        val o = JSONObject(json)
        val v = o.getJSONArray("vocab")
        val chars = Array(v.length()) { i -> v.optString(i, "").takeIf { it.length == 1 }?.get(0) }
        val t = Table(chars, o.optInt("blank", 0))
        if (t.vowelIds.any { it < 0 } || chars.size < 30) throw IOException("not the Muaalem vocabulary")
        table = t
        return t
    }

    /** Best-path CTC over [t]'s symbols, with each symbol's probability, surest frame and (vowels) vowel probabilities. */
    fun ctc(logprobs: Array<FloatArray>, t: Table): Ctc {
        val symbols = ArrayList<Char>()
        val probs = ArrayList<Float>()
        val frames = ArrayList<Int>()
        val vowels = ArrayList<FloatArray?>()
        var prev = -1
        for ((f, frame) in logprobs.withIndex()) {
            var best = 0
            for (i in 1 until frame.size) if (frame[i] > frame[best]) best = i
            val ch = t.chars.getOrNull(best)
            if (best == t.blank || ch == null) {
                prev = best
                continue
            }
            val p = exp(frame[best])
            val isVowel = best in t.vowelIds
            if (best != prev) {
                symbols += ch
                probs += p
                frames += f
                vowels += if (isVowel) vowelProbs(frame, t) else null
            } else if (probs.isNotEmpty() && p > probs.last()) {
                probs[probs.size - 1] = p
                frames[frames.size - 1] = f
                if (isVowel) vowels[vowels.size - 1] = vowelProbs(frame, t)
            }
            prev = best
        }
        return Ctc(symbols, probs, frames, vowels, logprobs.size)
    }

    private fun vowelProbs(frame: FloatArray, t: Table): FloatArray {
        val e = FloatArray(3) { exp(frame[t.vowelIds[it]]) }
        val sum = e.sum().takeIf { it > 0f } ?: return e
        return FloatArray(3) { e[it] / sum }
    }

    /**
     * Downloads [url] to [target], checked against [sha256] when given. A download cut off (a weak network, the app
     * closed) is kept as target.part and resumed from where it stopped, by the next try or the next launch; a dropped
     * connection is tried again a few times by itself before giving up.
     */
    private fun download(url: String, target: File, maxBytes: Long, sha256: String?, progress: (Float) -> Unit) {
        val part = File(target.path + ".part")
        var tries = 0
        while (true) {
            try {
                fetch(url, part, maxBytes, progress)
                break
            } catch (e: IOException) {
                if (++tries >= TRIES || e is Damaged) throw e
                Thread.sleep(2_000L * tries)
            }
        }
        if (sha256 != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            part.inputStream().use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                }
            }
            val got = digest.digest().joinToString("") { "%02x".format(it) }
            if (got != sha256) {
                part.delete()
                throw IOException("the download is damaged")
            }
        }
        target.delete()
        if (!part.renameTo(target)) throw IOException("could not save the file")
    }

    private class Damaged(message: String) : IOException(message)

    /** One try at [url] into [part], from its current length when it has some (an HTTP Range request). */
    private fun fetch(url: String, part: File, maxBytes: Long, progress: (Float) -> Unit) {
        val have = if (part.isFile) part.length() else 0L
        if (have > maxBytes) part.delete()
        val from = if (have in 1..maxBytes) have else 0L
        val conn = open(url, from.takeIf { it > 0 })
        try {
            if (conn.responseCode == 416) return // nothing left to send: the file may be whole (the checksum says)
            val resumed = conn.responseCode == 206
            val total = if (resumed) from + conn.contentLengthLong else conn.contentLengthLong
            if (total > maxBytes) throw Damaged("unexpected size $total")
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, resumed).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = if (resumed) from else 0L
                    var shown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > maxBytes) throw Damaged("too large")
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        if (pct != shown) {
                            shown = pct
                            progress((pct / 100f).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, from: Long? = null): HttpURLConnection {
        var target = URL(url)
        repeat(6) {
            val conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
                if (from != null) setRequestProperty("Range", "bytes=$from-")
            }
            val code = conn.responseCode
            if (code == 416) return conn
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

    /** The model's best reading with each symbol's frame and, for a short vowel, the three short vowels' probabilities at its surest frame. */
    class Ctc(val symbols: List<Char>, val probs: List<Float>, val frames: List<Int>, val vowels: List<FloatArray?>, val count: Int = 0)
}
