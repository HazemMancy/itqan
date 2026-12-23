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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * A reciter with one audio file per ayah: on the Islamic Network audio CDN by default, or, when [everyAyah] names its
 * folders (tried in order), on EveryAyah.
 */
data class Reciter(val id: String, val nameAr: String, val nameEn: String, val everyAyah: List<String> = emptyList())

/**
 * Listen and repeat: plays a range of ayahs in a chosen recitation, each ayah [Plan.ayahRepeat] times and the whole
 * range [Plan.rangeRepeat] times. Each ayah's file (about 100 KB) is downloaded the first time it is played and kept in
 * the app's storage, so repeats and replays work without the network. Audio comes first from our own copy in the Itqan
 * repository (one file per surah per reciter, the prereleases "audio-v1-<reciter>", read one ayah at a time with a range
 * request and checked against the reciter's index), and only when that fails from where it was copied:
 * cdn.islamic.network (alquran.cloud) or, for a few reciters, EveryAyah (everyayah.com).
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
        Reciter("ea.alijaber", "علي عبد الله جابر", "Ali Abdullah Jaber", listOf("Ali_Jaber_64kbps")),
        Reciter("ea.yasserdossari", "ياسر الدوسري", "Yasser Al-Dosari", listOf("Yasser_Ad-Dussary_128kbps")),
        Reciter("ea.nasserqatami", "ناصر القطامي", "Nasser Al-Qatami", listOf("Nasser_Alqatami_128kbps")),
        Reciter("ea.saudshuraim", "سعود الشريم", "Saud Al-Shuraim", listOf("Saood_ash-Shuraym_128kbps")),
        Reciter("ea.husarymujawwad", "محمود خليل الحصري (مجود)", "Al-Husary (Mujawwad)", listOf("Husary_128kbps_Mujawwad")),
        Reciter("ea.husarymuallim", "محمود خليل الحصري (المعلم)", "Al-Husary (Mu'allim)", listOf("Husary_Muallim_128kbps")),
        Reciter("ea.abdulbasitmujawwad", "عبد الباسط عبد الصمد (مجود)", "Abdul Basit (Mujawwad)", listOf("Abdul_Basit_Mujawwad_128kbps")),
        Reciter("ea.minshawimujawwad", "محمد صديق المنشاوي (مجود)", "Al-Minshawi (Mujawwad)", listOf("Minshawy_Mujawwad_192kbps")),
        Reciter("ea.banna", "محمود علي البنا", "Mahmoud Ali Al-Banna", listOf("mahmoud_ali_al_banna_32kbps")),
    )

    fun reciter(id: String): Reciter = RECITERS.firstOrNull { it.id == id } ?: RECITERS.first()

    /**
     * What to play. The first round [firstRound] starts at [ayahs]`[`[startAt]`]`, the later ones at the first ayah: a
     * change made while listening carries on from the ayah playing now ([retune]).
     */
    data class Plan(
        val ayahs: List<AyahRef>, val reciter: String, val ayahRepeat: Int, val rangeRepeat: Int,
        val startAt: Int = 0, val firstRound: Int = 1,
    )

    /** The steps of [plan]: each ayah's playings, in order, round by round. */
    internal fun steps(plan: Plan): List<Triple<AyahRef, Int, Int>> {
        val rounds = plan.rangeRepeat.coerceAtLeast(1)
        val reps = plan.ayahRepeat.coerceAtLeast(1)
        val first = plan.firstRound.coerceIn(1, rounds)
        val start = plan.startAt.coerceIn(0, (plan.ayahs.size - 1).coerceAtLeast(0))
        return buildList {
            for (round in first..rounds) for ((k, ref) in plan.ayahs.withIndex()) {
                if (round == first && k < start) continue
                for (rep in 1..reps) add(Triple(ref, rep, round))
            }
        }
    }

    /** The ayahs last asked for, whatever the recitation, so a change of reciter while listening keeps the same passage. */
    private var asked: List<AyahRef> = emptyList()
    private var plan: Plan? = null
    /** The whole-surah recitation playing: its reciter and rounds. */
    private var wholeNow: Pair<String, Int>? = null

    /**
     * A change of reciter or repeats while listening: playback goes on with it from the ayah playing now (from the start of
     * the surah playing now, for a whole-surah recitation, which has no ayah timings), in the same round. Nothing happens
     * when nothing plays or nothing changed.
     */
    fun retune(context: Context, quran: Quran, reciter: String, ayahRepeat: Int, rangeRepeat: Int) {
        val st = _state.value as? State.Playing ?: return
        val list = asked.ifEmpty { return }
        val rounds = rangeRepeat.coerceAtLeast(1)
        val round = st.round.coerceAtMost(rounds)
        if (SurahAudio.isWhole(reciter)) {
            if (st.whole && wholeNow == reciter to rounds) return
            val surahs = list.map { it.surah }.distinct()
            playSurahs(context, reciter, surahs, rounds, asked = list, startAt = surahs.indexOf(st.ayah.surah).coerceAtLeast(0), firstRound = round)
        } else {
            val p = plan
            if (!st.whole && p != null && p.reciter == reciter && p.ayahRepeat == ayahRepeat && p.rangeRepeat == rounds) return
            val at = if (st.whole) list.indexOfFirst { it.surah == st.ayah.surah } else list.indexOf(st.ayah)
            play(context, quran, Plan(list, reciter, ayahRepeat, rounds, startAt = at.coerceAtLeast(0), firstRound = round))
        }
    }

    sealed interface State {
        data object Idle : State
        /**
         * [ayah] is playing (or loading, when [loading]): its [rep]th time of [reps], in round [round] of [rounds]. With
         * [whole], a whole-surah recitation plays [ayah]'s surah from its start, and [percent] tells how much of it has
         * downloaded while it loads.
         */
        data class Playing(
            val ayah: AyahRef, val rep: Int, val reps: Int, val round: Int, val rounds: Int, val loading: Boolean,
            val whole: Boolean = false, val percent: Int? = null,
        ) : State
        data class Failed(val message: String?) : State
    }

    private val _speed = MutableStateFlow(10)
    /** The listening speed in tenths (7 = ×0.7 … 15 = ×1.5); the pitch stays the reciter's own. */
    val speed: StateFlow<Int> = _speed.asStateFlow()

    /** Sets the speed, at once for the ayah playing now too. */
    fun setSpeed(tenths: Int) {
        _speed.value = tenths.coerceIn(com.hazem.itqan.data.AyahSpeed.MIN, com.hazem.itqan.data.AyahSpeed.MAX)
        for (p in players.toList()) applySpeed(p)
    }

    /** A playing player takes the speed now; one only prepared is left alone, since a speed would start it. */
    private fun applySpeed(mp: MediaPlayer) {
        runCatching {
            if (mp.isPlaying) {
                val want = _speed.value / 10f
                if (mp.playbackParams.speed != want) mp.playbackParams = mp.playbackParams.setSpeed(want)
            }
        }
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    private var job: Job? = null
    /** Every player made for the playback in progress (the one playing and the next one, ready). */
    private val players = ArrayList<MediaPlayer>()

    val playing: Boolean get() = _state.value is State.Playing

    /** One playing of one ayah: its [rep]th time in round [round]. */
    private data class Step(val ref: AyahRef, val rep: Int, val round: Int)

    /**
     * Plays the plan with no gap between one ayah and the next: while an ayah plays, the next one's player is made ready
     * and handed to it ([MediaPlayer.setNextMediaPlayer]), so the next starts the moment it ends, as one recitation. A
     * short pause is kept only before an ayah is repeated and between rounds of the whole range. Away from the normal
     * pace each ayah is started here and given the speed, since a player handed on would start at the normal pace.
     */
    fun play(context: Context, quran: Quran, plan: Plan) {
        stop()
        if (plan.ayahs.isEmpty()) return
        asked = plan.ayahs
        this.plan = plan
        val app = context.applicationContext
        job = scope.launch {
            try {
                // A download that fails is reported where it is awaited, without cancelling the rest first.
                supervisorScope {
                    val files = HashMap<AyahRef, Deferred<File>>()
                    fun fetch(ref: AyahRef) = files.getOrPut(ref) { async(Dispatchers.IO) { file(app, quran, plan.reciter, ref) } }
                    val rounds = plan.rangeRepeat.coerceAtLeast(1)
                    val reps = plan.ayahRepeat.coerceAtLeast(1)
                    val steps = steps(plan).map { (ref, rep, round) -> Step(ref, rep, round) }
                    fun state(st: Step, loading: Boolean) = State.Playing(st.ref, st.rep, reps, st.round, rounds, loading)
                    _state.value = state(steps[0], loading = true)
                    var cur = prepared(fetch(steps[0].ref).await())
                    var started = false
                    for ((i, st) in steps.withIndex()) {
                        val next = steps.getOrNull(i + 1)
                        // The file after next downloads meanwhile, so a slow network doesn't stop the flow.
                        steps.getOrNull(i + 2)?.let { fetch(it.ref) }
                        val done = CompletableDeferred<Unit>()
                        cur.setOnCompletionListener { done.complete(Unit) }
                        val failing = cur
                        cur.setOnErrorListener { _, what, _ ->
                            files.remove(st.ref)
                            done.completeExceptionally(IOException("playback error $what"))
                            true
                        }
                        _state.value = state(st, loading = false)
                        if (!started) cur.start()
                        applySpeed(cur)
                        started = false
                        // Straight on to the next ayah; a pause only before a repeat or a new round.
                        val gapless = next != null && next.ref != st.ref && next.round == st.round
                        // A player handed on starts by itself at the normal pace, so away from it the next is started here.
                        val handOn = gapless && _speed.value == 10
                        val nextPlayer = next?.let { n -> async { prepared(fetch(n.ref).await()) } }
                        var chained: MediaPlayer? = null
                        val chain = if (handOn && nextPlayer != null) launch {
                            val np = runCatching { nextPlayer.await() }.getOrNull() ?: return@launch
                            if (!done.isCompleted) {
                                runCatching { failing.setNextMediaPlayer(np) }.onSuccess { chained = np }
                            }
                        } else null
                        done.await()
                        chain?.cancel()
                        if (nextPlayer == null || next == null) break
                        val np = chained
                        if (np != null) {
                            // It started by itself; if the hand-over came a moment too late, start it now.
                            if (runCatching { np.isPlaying }.getOrDefault(true).not()) np.start()
                            started = true
                        } else {
                            if (!gapless) delay(GAP_MS)
                            if (!nextPlayer.isCompleted) _state.value = state(next, loading = true)
                        }
                        val old = cur
                        cur = nextPlayer.await()
                        players.remove(old)
                        runCatching { old.release() }
                    }
                    _state.value = State.Idle
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            } finally {
                release()
            }
        }
    }

    /**
     * Plays a whole-surah recitation ([SurahAudio]): each of [surahs] from its start to its end, the whole list [rounds]
     * times. A surah's file is downloaded the first time (from our repository, checked against its index) and kept.
     */
    fun playSurahs(
        context: Context, reciter: String, surahs: List<Int>, rounds: Int,
        asked: List<AyahRef> = surahs.map { AyahRef(it, 1) }, startAt: Int = 0, firstRound: Int = 1,
    ) {
        stop()
        if (surahs.isEmpty()) return
        this.asked = asked
        plan = null
        wholeNow = reciter to rounds.coerceAtLeast(1)
        val app = context.applicationContext
        job = scope.launch {
            try {
                val n = rounds.coerceAtLeast(1)
                val first = firstRound.coerceIn(1, n)
                val start = startAt.coerceIn(0, surahs.size - 1)
                fun state(surah: Int, round: Int, loading: Boolean, pct: Int? = null) =
                    State.Playing(AyahRef(surah, 1), 1, 1, round, n, loading, whole = true, percent = pct)
                var firstOne = true
                for (round in first..n) for ((i, surah) in surahs.withIndex()) {
                    if (round == first && i < start) continue
                    if (!firstOne) delay(GAP_MS)
                    firstOne = false
                    _state.value = state(surah, round, loading = true)
                    val f = withContext(Dispatchers.IO) {
                        val alive = this
                        SurahAudio.file(app, reciter, surah, progress = { pct -> if (alive.isActive) _state.value = state(surah, round, true, pct) }, cancelled = { !alive.isActive })
                    }
                    val mp = prepared(f)
                    val done = CompletableDeferred<Unit>()
                    mp.setOnCompletionListener { done.complete(Unit) }
                    mp.setOnErrorListener { _, what, _ ->
                        done.completeExceptionally(IOException("playback error $what"))
                        true
                    }
                    _state.value = state(surah, round, loading = false)
                    mp.start()
                    applySpeed(mp)
                    done.await()
                    players.remove(mp)
                    runCatching { mp.release() }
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
        wholeNow = null
        release()
        if (_state.value !is State.Failed) _state.value = State.Idle
    }

    fun clearError() {
        if (_state.value is State.Failed) _state.value = State.Idle
    }

    private fun release() {
        for (p in players.toList()) {
            runCatching { p.stop() }
            runCatching { p.release() }
        }
        players.clear()
    }

    /** A player for [f], prepared and ready to start. */
    private suspend fun prepared(f: File): MediaPlayer = suspendCancellableCoroutine { cont ->
        val mp = MediaPlayer()
        players += mp
        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        mp.setOnErrorListener { _, what, _ ->
            f.delete() // a broken file is fetched again next time
            if (cont.isActive) cont.resumeWith(Result.failure(IOException("playback error $what")))
            true
        }
        try {
            mp.setDataSource(f.path)
            mp.setOnPreparedListener { if (cont.isActive) cont.resume(it) }
            mp.prepareAsync()
        } catch (e: Throwable) {
            if (cont.isActive) cont.resumeWith(Result.failure(e))
        }
        cont.invokeOnCancellation { scope.launch { players.remove(mp); runCatching { mp.release() } } }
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

    internal suspend fun file(context: Context, quran: Quran, reciter: String, ref: AyahRef): File = withContext(Dispatchers.IO) {
        val dir = File(audioRoot(context), reciter).apply { mkdirs() }
        val n = globalNumber(quran, ref)
        val f = File(dir, "$n.mp3")
        if (f.isFile && f.length() > 1_000) return@withContext f
        var last: Throwable? = null
        try {
            val slice = AudioMirror.slice(dir, reciter, ref)
            if (slice != null) {
                AudioMirror.download(reciter, ref.surah, slice, f)
                return@withContext f
            }
        } catch (e: Throwable) {
            last = e
        }
        val r = RECITERS.firstOrNull { it.id == reciter }
        val urls = if (r != null && r.everyAyah.isNotEmpty()) {
            // EveryAyah names a file by surah and ayah, three digits each.
            val name = "%03d%03d.mp3".format(java.util.Locale.US, ref.surah, ref.ayah)
            r.everyAyah.map { "https://everyayah.com/data/$it/$name" }
        } else listOf(128, 64).map { "https://cdn.islamic.network/quran/audio/$it/$reciter/$n.mp3" }
        for (url in urls) {
            try {
                download(url, f)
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
