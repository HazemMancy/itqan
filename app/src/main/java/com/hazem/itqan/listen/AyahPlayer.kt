package com.hazem.itqan.listen

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.data.Quran
import com.hazem.itqan.recite.AyahRef
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** A reciter of the Islamic Network audio CDN (one file per ayah). */
data class Reciter(val id: String, val nameAr: String, val nameEn: String)

/**
 * Listen and repeat: plays a range of ayahs in a chosen recitation, each ayah [Plan.ayahRepeat] times and the whole
 * range [Plan.rangeRepeat] times. Each ayah's file (about 100 KB) is downloaded the first time it is played and kept in
 * the app's cache, so repeats and replays work without the network. Audio: cdn.islamic.network (alquran.cloud), the
 * open CDN its authors offer for apps.
 */
object AyahPlayer {
    val RECITERS: List<Reciter> = listOf(
        Reciter("ar.husary", "محمود خليل الحصري", "Mahmoud Khalil Al-Husary"),
        Reciter("ar.minshawi", "محمد صديق المنشاوي", "Mohamed Siddiq Al-Minshawi"),
        Reciter("ar.alafasy", "مشاري العفاسي", "Mishary Alafasy"),
        Reciter("ar.abdulbasitmurattal", "عبد الباسط عبد الصمد (مرتل)", "Abdul Basit (Murattal)"),
        Reciter("ar.mahermuaiqly", "ماهر المعيقلي", "Maher Al-Muaiqly"),
        Reciter("ar.abdurrahmaansudais", "عبد الرحمن السديس", "Abdurrahman As-Sudais"),
        Reciter("ar.hudhaify", "علي الحذيفي", "Ali Al-Hudhaify"),
        Reciter("ar.muhammadayyoub", "محمد أيوب", "Muhammad Ayyoub"),
        Reciter("ar.abdullahbasfar", "عبد الله بصفر", "Abdullah Basfar"),
        Reciter("ar.shaatree", "أبو بكر الشاطري", "Abu Bakr Ash-Shaatree"),
    )

    fun reciter(id: String): Reciter = RECITERS.firstOrNull { it.id == id } ?: RECITERS.first()

    /** What to play. */
    data class Plan(val ayahs: List<AyahRef>, val reciter: String, val ayahRepeat: Int, val rangeRepeat: Int)

    sealed interface State {
        data object Idle : State
        /** [ayah] is playing (or loading, when [loading]): its [rep]th time of [reps], in round [round] of [rounds]. */
        data class Playing(val ayah: AyahRef, val rep: Int, val reps: Int, val round: Int, val rounds: Int, val loading: Boolean) : State
        data class Failed(val message: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    private var job: Job? = null
    private var player: MediaPlayer? = null

    val playing: Boolean get() = _state.value is State.Playing

    fun play(context: Context, quran: Quran, plan: Plan) {
        stop()
        if (plan.ayahs.isEmpty()) return
        val app = context.applicationContext
        job = scope.launch {
            try {
                val files = HashMap<AyahRef, Deferred<File>>()
                fun fetch(ref: AyahRef) = files.getOrPut(ref) { async(Dispatchers.IO) { file(app, quran, plan.reciter, ref) } }
                val rounds = plan.rangeRepeat.coerceAtLeast(1)
                val reps = plan.ayahRepeat.coerceAtLeast(1)
                for (round in 1..rounds) {
                    for ((i, ref) in plan.ayahs.withIndex()) {
                        _state.value = State.Playing(ref, 1, reps, round, rounds, loading = true)
                        val f = fetch(ref).await()
                        // Fetch the next ayah while this one plays.
                        plan.ayahs.getOrNull(i + 1)?.let { fetch(it) }
                        for (rep in 1..reps) {
                            _state.value = State.Playing(ref, rep, reps, round, rounds, loading = false)
                            playFile(f)
                            if (rep < reps) delay(GAP_MS)
                        }
                        delay(GAP_MS)
                    }
                }
                _state.value = State.Idle
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            } finally {
                release()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        release()
        if (_state.value !is State.Failed) _state.value = State.Idle
    }

    fun clearError() {
        if (_state.value is State.Failed) _state.value = State.Idle
    }

    private fun release() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    private suspend fun playFile(f: File) = suspendCancellableCoroutine<Unit> { cont ->
        release()
        val mp = MediaPlayer()
        player = mp
        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
        mp.setOnErrorListener { _, what, _ ->
            f.delete() // a broken file is fetched again next time
            if (cont.isActive) cont.resumeWith(Result.failure(IOException("playback error $what")))
            true
        }
        try {
            mp.setDataSource(f.path)
            mp.setOnPreparedListener { it.start() }
            mp.prepareAsync()
        } catch (e: Throwable) {
            if (cont.isActive) cont.resumeWith(Result.failure(e))
        }
        cont.invokeOnCancellation { scope.launch { if (player === mp) release() } }
    }

    /** The ayah's number in the whole Quran (1..6236), as the CDN names its files. */
    fun globalNumber(quran: Quran, ref: AyahRef): Int {
        var n = 0
        for (s in 1 until ref.surah) n += quran.surah(s).ayahCount
        return n + ref.ayah
    }

    /**
     * Reciter audio lives in the app's own storage, which Android keeps through updates and doesn't clear when space runs
     * low. 1.2.1 and older kept it in the cache; that folder is moved over once.
     */
    fun audioRoot(context: Context): File {
        val app = context.applicationContext
        val root = File(app.filesDir, "audio")
        val old = File(app.cacheDir, "audio")
        if (old.isDirectory) {
            root.mkdirs()
            old.listFiles()?.forEach { reciterDir ->
                val dest = File(root, reciterDir.name)
                if (!dest.exists() && reciterDir.renameTo(dest)) return@forEach
                dest.mkdirs()
                reciterDir.listFiles()?.forEach { f ->
                    val to = File(dest, f.name)
                    if (!to.exists()) f.renameTo(to) || runCatching { f.copyTo(to); true }.getOrDefault(false)
                }
            }
            old.deleteRecursively()
        }
        return root
    }

    private suspend fun file(context: Context, quran: Quran, reciter: String, ref: AyahRef): File = withContext(Dispatchers.IO) {
        val dir = File(audioRoot(context), reciter).apply { mkdirs() }
        val n = globalNumber(quran, ref)
        val f = File(dir, "$n.mp3")
        if (f.isFile && f.length() > 1_000) return@withContext f
        var last: Throwable? = null
        for (bitrate in listOf(128, 64)) {
            try {
                download("https://cdn.islamic.network/quran/audio/$bitrate/$reciter/$n.mp3", f)
                return@withContext f
            } catch (e: Throwable) {
                last = e
            }
        }
        throw last ?: IOException("download failed")
    }

    private fun download(url: String, target: File) {
        val part = File(target.path + ".part")
        var u = URL(url)
        repeat(5) {
            val conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val next = URL(u, conn.getHeaderField("Location") ?: throw IOException("redirect without location"))
                    if (next.protocol != "https") throw IOException("insecure redirect")
                    u = next
                    return@repeat
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                conn.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            } finally {
                conn.disconnect()
            }
            if (part.length() < 1_000 || !part.renameTo(target)) {
                part.delete()
                throw IOException("bad audio file")
            }
            return
        }
        throw IOException("too many redirects")
    }

    private const val GAP_MS = 350L
}
