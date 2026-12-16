package com.hazem.itqan.listen

import android.content.Context
import com.hazem.itqan.data.Quran
import com.hazem.itqan.recite.AyahRef
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A whole reciter on the phone, from the Downloads page: every ayah's file in the same place the player keeps the ayahs
 * it has played, so the player finds them there. A reciter that our repository has a copy of comes surah by surah from
 * it (one file per surah, split into ayahs and each checked against the reciter's index); the others come ayah by ayah
 * from where the player gets them. One reciter downloads at a time; the others wait their turn.
 */
object ReciterDownload {
    const val AYAHS = 6236

    /** The size of each reciter in our copy, in megabytes (the 114 surah files). Others aren't known before. */
    val SIZE_MB: Map<String, Int> = mapOf(
        "ar.husary" to 2472, "ar.minshawi" to 1657, "ar.alafasy" to 1707, "ar.mahermuaiqly" to 613,
        "ar.hudhaify" to 1722, "ar.muhammadayyoub" to 929, "ar.shaatree" to 1415, "ea.alijaber" to 728,
        "ea.yasserdossari" to 1496, "ea.nasserqatami" to 1176, "ea.saudshuraim" to 1047,
        "ar.abdulbasitmurattal" to 907, "ar.abdurrahmaansudais" to 610, "ar.abdullahbasfar" to 863,
        "ea.husarymujawwad" to 3466, "ea.husarymuallim" to 2753, "ea.abdulbasitmujawwad" to 3377,
        "ea.minshawimujawwad" to 4910, "ea.banna" to 384,
    )

    sealed interface State {
        /** [have] ayahs of [AYAHS] are on the phone. */
        data class Idle(val have: Int) : State
        data class Waiting(val have: Int) : State
        data class Running(val have: Int) : State
        data class Failed(val have: Int, val message: String?) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val turn = Mutex()
    private val jobs = HashMap<String, Job>()
    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    private fun dir(context: Context, id: String) = File(AyahPlayer.audioRoot(context), id)
    private val AYAH_FILE = Regex("""\d+\.mp3""")

    private fun count(context: Context, id: String): Int =
        dir(context, id).list()?.count { AYAH_FILE.matches(it) } ?: 0

    private fun set(id: String, s: State) = _states.update { it + (id to s) }

    fun state(id: String): State = _states.value[id] ?: State.Idle(0)

    /** Counts what is on the phone for each reciter that isn't downloading. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch {
            for (r in AyahPlayer.RECITERS) {
                if (synchronized(this@ReciterDownload) { jobs[r.id]?.isActive } == true) continue
                val have = count(app, r.id)
                val now = _states.value[r.id]
                set(r.id, if (now is State.Failed) now.copy(have = have) else State.Idle(have))
            }
        }
    }

    @Synchronized
    fun start(context: Context, quran: Quran, id: String) {
        if (jobs[id]?.isActive == true) return
        val app = context.applicationContext
        set(id, State.Waiting(count(app, id)))
        jobs[id] = scope.launch {
            turn.withLock {
                val dir = dir(app, id).apply { mkdirs() }
                set(id, State.Running(count(app, id)))
                var first = 1
                try {
                    for (surah in 1..114) {
                        ensureActive()
                        val n = quran.surah(surah).ayahCount
                        val start = first
                        first += n
                        fun target(ayah: Int) = File(dir, "${start + ayah - 1}.mp3")
                        if ((1..n).all { target(it).let { f -> f.isFile && f.length() > 1_000 } }) continue
                        var done = false
                        if (AudioMirror.INDEX_SHA256.containsKey(id)) {
                            for (attempt in 1..3) {
                                try {
                                    AudioMirror.downloadSurah(dir, id, surah, ::target)
                                    done = true
                                    break
                                } catch (e: java.io.IOException) {
                                    delay(2_000L * attempt)
                                }
                            }
                        }
                        if (!done) for (ayah in 1..n) {
                            ensureActive()
                            AyahPlayer.file(app, quran, id, AyahRef(surah, ayah))
                        }
                        set(id, State.Running(count(app, id)))
                    }
                    set(id, State.Idle(count(app, id)))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    set(id, State.Idle(count(app, id)))
                    throw e
                } catch (e: Throwable) {
                    set(id, State.Failed(count(app, id), e.message ?: e.javaClass.simpleName))
                }
            }
        }
    }

    @Synchronized
    fun pause(context: Context, id: String) {
        val app = context.applicationContext
        jobs.remove(id)?.cancel()
        set(id, State.Idle(count(app, id)))
    }

    /** Removes the reciter's audio from the phone, the ayahs the player kept included; the player downloads again as it plays. */
    fun delete(context: Context, id: String) {
        val app = context.applicationContext
        synchronized(this) { jobs.remove(id)?.cancel() }
        scope.launch {
            dir(app, id).deleteRecursively()
            set(id, State.Idle(0))
        }
    }
}
