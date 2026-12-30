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
 * ONNX Runtime. Three models (the same input, output and 43 symbols, fed the same way), chosen in Settings:
 *
 * - [Choice.AIO], the default from 1.15.0: itqan-aio run 3, two files (a full model and a live one, which hears 0.32 s
 *   ahead at most), judged against the ayah's known text by [AioJudge]. On fresh reciters it confirmed 98.4 / 97.7 /
 *   93.9% of right words (clean / noise / phone audio) and flagged 0.3 / 0.3 / 0.6%; it caught 35.6% of people's real
 *   mistakes in al-Ikhlas, against 5.6 to 6.9% for the two below (aio-run3-app/HANDOFF.md).
 * - [Choice.ITQAN], the default from 1.9.8 to 1.14: Itqan's own model, distilled from Quran Muaalem (training/distill.py,
 *   round 3, step 48,000). On the 144-clip test it was right 96.1 / 94.7 / 77.8%.
 * - [Choice.HISN]: HisnLabs Tajweed v2 (Apache-2.0), the check from 1.9.0 to 1.9.7: 95.6 / 93.9 / 78.7%.
 *
 * Every model's int8 files are downloaded once, from this repository only, and kept in the app's files, so switching
 * between them is instant (Itqan's only after its notice was seen). The chosen one downloads first.
 */
object HarakatModel {
    /** One file of a model: where it downloads from (this repository only), its SHA-256 and its name on the phone. */
    class Part(val url: String, val sha256: String, val file: String, val sizeMb: Int)

    enum class Choice(val key: String, val parts: List<Part>) {
        /**
         * itqan-aio run 3: the full model first, the live one second. Copies in this repository's "resources" branch
         * (harakat/aio-run3, with its SHA256SUMS), from the package on branch claude/aio-run3-app.
         */
        AIO(
            "aio",
            listOf(
                Part(
                    "https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run3/aio-run3-full-int8.onnx",
                    "16ffe6e8fecdfc2ff3212e738d2818138b6adf58f29bed2006c0fb36cb3c9b91",
                    "aio-run3-full-int8.onnx",
                    26,
                ),
                Part(
                    "https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run3/aio-run3-live-int8.onnx",
                    "8f871201c8e8fc064a5e497b69b69d870d3c1081bd33c109ae989efb526b8b18",
                    "aio-run3-live-int8.onnx",
                    26,
                ),
            ),
        ),
        /** Our "student-v3" prerelease (student-model.yml), checked against the SHA-256 in its SHA256SUMS.txt. */
        ITQAN(
            "itqan",
            listOf(
                Part(
                    "https://github.com/HazemMancy/itqan/releases/download/student-v3/student-int8.onnx",
                    "f84861d39c0515d2ff0fcc5c32db4151c1cdfe46ab33194435452e63731ef873",
                    "itqan-student-v3-int8.onnx",
                    26,
                ),
            ),
        ),
        /**
         * Our unchanged copy of HisnLabs' int8 file (huggingface.co/HisnLabs/tajweed-v2, onnx/model-int8.onnx), in this
         * repository's "resources-v1" prerelease.
         */
        HISN(
            "hisn",
            listOf(
                Part(
                    "https://github.com/HazemMancy/itqan/releases/download/resources-v1/tajweed-v2-int8.onnx",
                    "79cca1a2fc7ef81e325a3071a5f26cfec69203ef2c63177549065cdc1022c373",
                    "tajweed-v2-int8.onnx",
                    23,
                ),
            ),
        );

        val sizeMb: Int get() = parts.sumOf { it.sizeMb }

        companion object {
            fun of(key: String): Choice = entries.firstOrNull { it.key == key } ?: AIO
        }
    }

    /** The model the check uses now: the chosen one, or one already on the phone while it downloads ([effective]). */
    fun inUse(context: Context): Choice = current ?: effective(context)

    /** The chosen model is itqan-aio, judged by [AioJudge] (its words are the Complex's own). */
    val isAio: Boolean get() = current == Choice.AIO

    /** The model the settings call for now. */
    fun choice(context: Context): Choice = Choice.of(Store.get(context).current.settings.harakatModel)

    /**
     * Itqan's model is a derivative of Quran Muaalem: its licence asks that the reader see its notice before first use
     * ([com.hazem.itqan.ui.HarakatNoticeDialog]). Until then it is neither downloaded nor used.
     */
    private fun allowed(context: Context): Boolean =
        (current ?: choice(context)) != Choice.ITQAN || Store.get(context).current.settings.harakatNoticeSeen

    /**
     * The model in use: the chosen one once it is on the phone, and until then one already there (Itqan's, once its
     * notice was read, then the previous one), so the check goes on while the chosen one downloads (1.15.0: the new model
     * became the default for those who hadn't picked one, and arrives after the update).
     */
    private fun effective(context: Context): Choice {
        val chosen = choice(context)
        if (onPhone(context, chosen)) return chosen
        val seen = Store.get(context).current.settings.harakatNoticeSeen
        return listOf(Choice.ITQAN, Choice.HISN, Choice.AIO)
            .firstOrNull { it != chosen && (it != Choice.ITQAN || seen) && onPhone(context, it) } ?: chosen
    }

    /** The end of audio still being recited isn't judged yet: the last letter may be cut in half. */
    private const val CUT_MS = 220f

    /** What still has to download, in megabytes (every model not on the phone yet), for the texts that say so. */
    fun sizeMb(context: Context): Int =
        Choice.entries.filter { !onPhone(context, it) }.sumOf { it.sizeMb }.takeIf { it > 0 } ?: choice(context).sizeMb
    /** Every int8 file is 23 to 26 MB; anything far from that is not the model. */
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
    /** An open model file, with the names of its inputs. */
    private class Loaded(val session: OrtSession, val mel: String, val riwaya: String?, val int32: Boolean)
    /** The open files of the chosen model, by file name. */
    private val sessions = LinkedHashMap<String, Loaded>()
    /** The model the state and the open session are for. */
    @Volatile private var current: Choice? = null

    private fun fileOf(context: Context, p: Part) = File(File(context.applicationContext.filesDir, "harakat"), p.file)
    private fun files(context: Context) = (current ?: choice(context)).parts.map { fileOf(context, it) }
    private fun isOnPhone(f: File) = f.isFile && f.length() in MIN_BYTES..MAX_BYTES
    private fun onPhone(context: Context, c: Choice) = c.parts.all { isOnPhone(fileOf(context, it)) }

    /** Closes the open files (on the worker). */
    private fun closeAll() {
        sessions.values.forEach { runCatching { it.session.close() } }
        sessions.clear()
    }

    /** Looks for the model on the phone (call when the app starts or the screen opens). */
    fun refresh(context: Context) {
        val want = effective(context)
        if (current != want) {
            // Another model is in use now: drop the open one and any download for the one before.
            job?.cancel()
            job = null
            scope.launch(worker) { closeAll() }
            current = want
            _state.value = State.Missing
        }
        if (job?.isActive == true || _state.value == State.Ready) return
        // Every model stays on the phone; only what is none of them (an older model's file, a download that stopped
        // half way) is removed.
        val keep = Choice.entries.flatMap { c -> c.parts.map { it.file } }.toSet()
        if (job?.isActive != true) files(context).first().parentFile?.listFiles()?.forEach { if (it.name !in keep) it.delete() }
        _state.value = if (onPhone(context, want)) State.Ready else State.Missing
    }

    val ready: Boolean get() = _state.value == State.Ready

    /**
     * Downloads the models that aren't on the phone yet: the chosen one first (its progress is [state]), then the others
     * quietly, so that switching models later needs no download. Itqan's model waits for its notice.
     */
    fun ensure(context: Context) {
        refresh(context)
        if (job?.isActive == true) return
        val model = choice(context)
        // The chosen model while another one is in use until it arrives: downloaded quietly, then put in use.
        if (current != model && _state.value == State.Ready && !onPhone(context, model) && (model != Choice.ITQAN || Store.get(context).current.settings.harakatNoticeSeen)) {
            job = scope.launch {
                for (part in model.parts) {
                    val target = fileOf(context, part)
                    if (isOnPhone(target)) continue
                    try {
                        fetch(part, target, null)
                    } catch (e: Throwable) {
                        target.delete()  // it downloads again the next time
                        return@launch
                    }
                }
                job = null
                // In use from the next check on; the open model's files close.
                refresh(context)
                ensure(context)
            }
            return
        }
        val chosenNeeded = _state.value != State.Ready && allowed(context)
        val noticeSeen = Store.get(context).current.settings.harakatNoticeSeen
        val others = Choice.entries.filter { it != model && (it != Choice.ITQAN || noticeSeen) && !onPhone(context, it) }
        if (!chosenNeeded && others.isEmpty()) return
        if (chosenNeeded) _state.value = State.Downloading(0f)
        job = scope.launch {
            if (chosenNeeded) {
                val missing = model.parts.filter { !isOnPhone(fileOf(context, it)) }
                val total = missing.sumOf { it.sizeMb }.coerceAtLeast(1).toFloat()
                var before = 0
                try {
                    for (part in missing) {
                        val target = fileOf(context, part)
                        try {
                            fetch(part, target) { f -> if (current == model) _state.value = State.Downloading((before + f * part.sizeMb) / total) }
                        } catch (e: Throwable) {
                            target.delete()
                            throw e
                        }
                        before += part.sizeMb
                    }
                    // Make sure each file really is the model before calling it ready.
                    withContext(worker) { model.parts.forEach { load(fileOf(context, it)) } }
                    if (current == model) _state.value = State.Ready
                } catch (e: Throwable) {
                    // A download stopped because the reader chose another model is not a failure.
                    if (current == model && e !is kotlinx.coroutines.CancellationException) _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
                    return@launch
                }
            }
            for (other in others) for (part in other.parts) {
                val target = fileOf(context, part)
                if (isOnPhone(target)) continue
                try {
                    fetch(part, target, null)
                } catch (e: Throwable) {
                    target.delete()  // it downloads again the next time
                }
            }
        }
    }

    /** One model file into [target], checked by size and SHA-256 before it is kept. */
    private fun fetch(model: Part, target: File, progress: ((Float) -> Unit)?) {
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

    /** Removes every downloaded model. */
    fun delete(context: Context) {
        job?.cancel()
        scope.launch(worker) {
            closeAll()
            Choice.entries.forEach { c -> c.parts.forEach { fileOf(context, it).delete() } }
            _state.value = State.Missing
        }
    }

    /**
     * Threads for the tashkeel model: the recognition engine keeps two, the rest of a phone's big cores can serve this
     * model (two on a 4-core emulator, three on an 8-core phone such as the Galaxy M52).
     */
    fun threads(): Int = (Runtime.getRuntime().availableProcessors() - 5).coerceIn(2, 3)

    private fun load(f: File): Loaded {
        sessions[f.name]?.let { return it }
        // Only the chosen model's files stay open.
        val wanted = current?.parts?.map { it.file }.orEmpty()
        sessions.keys.filter { it !in wanted }.forEach { sessions.remove(it)?.session?.runCatching { close() } }
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads())
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            // Between runs its threads sleep instead of spinning: the recognition engine runs beside it on the same
            // cores, and every millisecond it waits for a core is delay before a word is placed or a mistake shows.
            addConfigEntry("session.intra_op.allow_spinning", "0")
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
        return Loaded(s, mel, riwaya, int32).also { sessions[f.name] = it }
    }

    /**
     * Checks the harakat of [audio] (16 kHz, one ayah with a little before and after) against the ayah's Uthmani [words]
     * (for itqan-aio, against [kfgqpc], the same words as the Complex writes them, one for each of [words]; a word the
     * Complex joins to the one before it is empty). Returns the words read with another haraka (for itqan-aio, also
     * those with a haraka or a letter not heard as written); empty when nothing clear was found or the model isn't ready.
     */
    suspend fun check(context: Context, audio: FloatArray, words: List<String>, kfgqpc: List<String> = words, openWords: Int = 0): List<Harakat.Wrong> = withContext(worker) {
        if (!ready || !allowed(context)) return@withContext emptyList()
        val clip = audio.takeLast(MAX_SAMPLES)
        if (current == Choice.AIO) {
            val (full, live) = files(context).map { logp(load(it), clip) }
            // Where the reader paused for breath, the ending may be dropped as at a stop sign.
            val pauses = AioJudge.pausesAfter(full, clip, kfgqpc, LEAD / LogMel.HOP / 2, openWords)
            return@withContext AioJudge.verdict(full, live, kfgqpc, openWords, pauses).mapIndexedNotNull { w, (score, v) ->
                if (v == AioJudge.Verdict.WRONG) aioWrong(w, score) else null
            }
        }
        val d = decode(load(files(context).first()), clip)
        Harakat.compare(words, Harakat.heard(d.symbols, d.probs, d.frames, d.vowels))
    }

    /** What itqan-aio found in word [w], said as the other models' findings are: the haraka heard, or what is missing. */
    private fun aioWrong(w: Int, s: AioJudge.WordScore): Harakat.Wrong {
        val exp = s.expected ?: Harakat.FATHA
        val heard = s.heard ?: exp
        return Harakat.Wrong(w, exp, heard).also {
            it.detail = when {
                s.letter || s.expected == null -> Harakat.DETAIL_LETTER
                s.heard == null -> "${s.expected}${Harakat.DETAIL_MISSING}"
                else -> null
            }
        }
    }

    /** itqan-aio's verdict on each of [kfgqpc] for [audio], for the speed and port checks; null when it isn't ready. */
    suspend fun aioVerdicts(context: Context, audio: FloatArray, kfgqpc: List<String>): List<Pair<AioJudge.WordScore, AioJudge.Verdict>>? = withContext(worker) {
        if (current != Choice.AIO || !ready) return@withContext null
        val clip = audio.takeLast(MAX_SAMPLES)
        val (full, live) = files(context).map { logp(load(it), clip) }
        AioJudge.verdict(full, live, kfgqpc)
    }

    /**
     * Times one run of each of itqan-aio's two models on [audio] (milliseconds: full, live), for the speed check. Null
     * when it isn't the chosen model or isn't ready.
     */
    suspend fun aioTimes(context: Context, audio: FloatArray): LongArray? = withContext(worker) {
        if (current != Choice.AIO || !ready) return@withContext null
        val clip = audio.takeLast(MAX_SAMPLES)
        LongArray(2) { i ->
            val m = load(files(context)[i])
            val t0 = android.os.SystemClock.elapsedRealtime()
            logp(m, clip, dropTail = i == 1)
            android.os.SystemClock.elapsedRealtime() - t0
        }
    }

    /** Word scores of itqan-aio's live model while the reader recites; null when it isn't the chosen model or isn't ready. */
    suspend fun liveScores(context: Context, audio: FloatArray, kfgqpc: List<String>, openWords: Int = 0): DoubleArray? = withContext(worker) {
        if (current != Choice.AIO || !ready) return@withContext null
        val clip = audio.takeLast(MAX_SAMPLES)
        // The live model's frames past the audio's end (the silence padded after it) aren't heard yet.
        val lp = logp(load(files(context)[1]), clip, dropTail = true)
        AioJudge.liveScores(lp, kfgqpc, openWords, AioJudge.pausesAfter(lp, clip, kfgqpc, 0, openWords, openEnd = true))
    }

    /**
     * Checks [audio] that ends while the reader is still reciting (see [Harakat.compareOpen]): the letters in its last
     * [CUT_MS] aren't judged yet. Null when the model isn't ready.
     */
    suspend fun checkOpen(context: Context, audio: FloatArray, words: List<String>, lastIsAyahEnd: Boolean, skipFirst: Boolean): Harakat.Open? = withContext(worker) {
        if (!ready || !allowed(context) || current == Choice.AIO) return@withContext null
        val s = load(files(context).first())
        val clip = audio.takeLast(MAX_SAMPLES)
        val d = decode(s, clip)
        if (d.frameMs <= 0f) return@withContext Harakat.Open(emptyList(), -1)
        // Model frames count from the padding before the audio.
        val endMs = (LEAD + clip.size) * 1000f / 16_000 - CUT_MS
        Harakat.compareOpen(words, Harakat.heard(d.symbols, d.probs, d.frames, d.vowels), (endMs / d.frameMs).toInt(), lastIsAyahEnd, skipFirst)
    }

    /** Loads the model and runs it once on a second of silence, so the first real check isn't slowed by either. */
    suspend fun warmUp(context: Context) = withContext(worker) {
        if (!ready || !allowed(context) || sessions.isNotEmpty()) return@withContext
        runCatching { files(context).forEach { logp(load(it), FloatArray(16_000)) } }
        Unit
    }

    private fun FloatArray.takeLast(n: Int): FloatArray = if (size <= n) this else copyOfRange(size - n, size)

    /** The model's best reading of some audio: symbols with their probability, model frame and (vowels) vowel probabilities. */
    class Decoded(val symbols: List<Char>, val probs: List<Float>, val frames: List<Int>, val vowels: List<FloatArray?>, val frameMs: Float)

    private fun decode(m: Loaded, audio: FloatArray): Decoded {
        val t = melFrames(audio.size)
        if (t < 2) return Decoded(emptyList(), emptyList(), emptyList(), emptyList(), 0f)
        val lp = logp(m, audio)
        val c = ctcFull(lp)
        return Decoded(c.symbols, c.probs, c.frames, c.vowels, if (lp.isEmpty()) 0f else t * LogMel.HOP * 1000f / 16_000 / lp.size)
    }

    /** The mel frames the model is fed for [samples] of audio, with the silence padded on each side. */
    private fun melFrames(samples: Int): Int = minOf(MAX_FRAMES, LogMel.frames(samples + 2 * LEAD) / 2 * 2)

    /**
     * The model's log-probabilities for [audio], [frames][43], fed as its own inference does: 0.4 s of silence on each
     * side. With [dropTail], the frames that heard only the silence after the audio are left out, and those of the
     * silence before it too (for itqan-aio's live judge, as its package measured it).
     */
    private fun logp(m: Loaded, audio: FloatArray, dropTail: Boolean = false): Array<FloatArray> {
        val padded = FloatArray(audio.size + 2 * LEAD)
        audio.copyInto(padded, LEAD)
        val full = LogMel.compute(padded)
        val n = LogMel.frames(padded.size)
        val t = minOf(MAX_FRAMES, n / 2 * 2)
        if (t < 2) return emptyArray()
        val mel = if (t == n) full else FloatArray(LogMel.N_MELS * t) { k -> full[(k / t) * n + k % t] }
        val env = OrtEnvironment.getEnvironment()
        val inputs = HashMap<String, OnnxTensor>()
        try {
            inputs[m.mel] = OnnxTensor.createTensor(env, FloatBuffer.wrap(mel), longArrayOf(1, LogMel.N_MELS.toLong(), t.toLong()))
            // Riwaya 0 is Hafs.
            m.riwaya?.let {
                inputs[it] = if (m.int32) OnnxTensor.createTensor(env, IntBuffer.wrap(intArrayOf(0)), longArrayOf(1))
                else OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(0L)), longArrayOf(1))
            }
            m.session.run(inputs).use { result ->
                @Suppress("UNCHECKED_CAST")
                val lp = (result.get(0).value as Array<Array<FloatArray>>)[0]
                if (!dropTail) return lp
                // One output frame is two mel frames (20 ms); the lead silence is 0.4 s.
                val lead = LEAD / LogMel.HOP / 2
                val end = minOf(lp.size, (LEAD + audio.size) / LogMel.HOP / 2)
                return if (end <= lead) emptyArray() else lp.copyOfRange(lead, end)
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
