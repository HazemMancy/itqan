package com.hazem.itqan.salah

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The adhan recordings Itqan offers: built into the app ([Adhan.raw]), or kept whole in our own repository with its
 * licence and downloaded from there when the reader picks it, checked by size and SHA-256. A recording goes in this list only once its file and its
 * licence have been checked; until then the list is empty and the settings offer only the phone's sounds and the
 * reader's own files.
 */
object Adhans {
    data class Adhan(
        val id: String,
        val nameAr: String,
        val nameEn: String,
        /** Whether this is a Fajr adhan (with "الصلاة خير من النوم"). */
        val fajr: Boolean,
        val url: String = "",
        val bytes: Long = 0,
        val sha256: String = "",
        /** A recording built into the app (res/raw), ready without a download. */
        val raw: Int = 0,
    ) {
        fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    }

    val ALL: List<Adhan> = emptyList()

    fun byId(id: String): Adhan? = ALL.firstOrNull { it.id == id }

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val states = HashMap<String, MutableStateFlow<State>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "adhan")
    fun file(context: Context, a: Adhan) = File(dir(context), "${a.id}.mp3")

    private fun flow(context: Context, a: Adhan): MutableStateFlow<State> = synchronized(states) {
        states.getOrPut(a.id) {
            if (a.raw != 0) return@getOrPut MutableStateFlow(State.Ready)
            val f = file(context, a)
            MutableStateFlow(if (f.isFile && f.length() == a.bytes) State.Ready else State.Missing)
        }
    }

    fun state(context: Context, a: Adhan): StateFlow<State> = flow(context, a).asStateFlow()

    /** The file to play for "adhan:<id>", or null when it isn't on the phone whole. */
    fun uri(context: Context, id: String): Uri? {
        val a = byId(id) ?: return null
        if (a.raw != 0) return Uri.parse("android.resource://${context.packageName}/${a.raw}")
        val f = file(context, a)
        return if (f.isFile && f.length() == a.bytes) Uri.fromFile(f) else null
    }

    fun download(context: Context, a: Adhan) {
        val flow = flow(context, a)
        if (a.raw != 0 || flow.value is State.Downloading || flow.value == State.Ready) return
        flow.value = State.Downloading(0f)
        scope.launch {
            val part = File(dir(context), "${a.id}.part")
            try {
                dir(context).mkdirs()
                val c = URL(a.url).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = true
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                val md = MessageDigest.getInstance("SHA-256")
                var got = 0L
                c.inputStream.use { inp ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            got += n
                            if (got > a.bytes) error("size")
                            flow.value = State.Downloading(got.toFloat() / a.bytes)
                        }
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                if (got != a.bytes || sha != a.sha256) error("checksum")
                if (!part.renameTo(file(context, a))) error("rename")
                flow.value = State.Ready
            } catch (e: Throwable) {
                part.delete()
                flow.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun delete(context: Context, a: Adhan) {
        file(context, a).delete()
        synchronized(states) { states[a.id]?.value = State.Missing }
    }
}
