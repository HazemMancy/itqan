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
 * Adhan recordings kept in our own repository (the resources branch, folders adhan/v1 and adhan/v2) and downloaded from
 * there, checked by size and SHA-256. Each set has a Fajr adhan for Fajr and one adhan for the other four prayers, both
 * supplied by Hazem; no muezzin's name is shown. v2 (Dec 23) is the default from 1.12.0: its Fajr file is the first 5:22
 * of his file, cut at his request without re-encoding, and the other is his file unchanged (adhan/v2/README.md). v1
 * (Dec 18) stays as a choice: its Fajr file is his with its volume lowered by 8 dB, because it was encoded too loud and
 * clipped (adhan/v1/README.md). The reader can also add any adhan of their own from a file or a link ([MyAdhans]), or
 * pick a phone sound, vibration or silence.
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
    ) {
        fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    }

    private const val BASE = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/adhan/v1"
    private const val BASE2 = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/adhan/v2"

    /** The new adhans first: they are the default from 1.12.0, and the list in the sound picker follows this order. */
    val ALL: List<Adhan> = listOf(
        Adhan(
            "fajr-v2", "أذان الفجر", "Fajr adhan", fajr = true,
            url = "$BASE2/adhan-fajr.mp3", bytes = 3_974_421,
            sha256 = "e383fd6b6edf7fc6abea0a43818f0584f7d0e8ac1d0b5b7f76fc532f9e210b5b",
        ),
        Adhan(
            "salawat-v2", "أذان الصلوات", "Adhan for the other prayers", fajr = false,
            url = "$BASE2/adhan-salawat.mp3", bytes = 3_694_046,
            sha256 = "cfdfc89c07ce9bfecde27e971040934f29dabfc30df566626b42713c197d4d48",
        ),
        Adhan(
            "fajr-v1", "أذان الفجر (السابق)", "Fajr adhan (earlier)", fajr = true,
            url = "$BASE/adhan-fajr.mp3", bytes = 4_046_637,
            sha256 = "7b80930fa52861fafe56d6920eacd979b86e427eece250f236369f4bae3a428e",
        ),
        Adhan(
            "salawat-v1", "أذان الصلوات (السابق)", "Adhan for the other prayers (earlier)", fajr = false,
            url = "$BASE/adhan-salawat.mp3", bytes = 1_735_365,
            sha256 = "b6c08603b69b27eb821b7e0350da73d6c6c22c773a5dbd3a09683d6e5085fbcb",
        ),
    )

    fun byId(id: String): Adhan? = ALL.firstOrNull { it.id == id }

    /** The adhans offered for one prayer: the Fajr adhan for Fajr, the other one for the other four. */
    fun forPrayer(fajr: Boolean): List<Adhan> = ALL.filter { it.fajr == fajr }

    /**
     * A sound setting made fit for one prayer: a built-in adhan meant for the other kind of prayer becomes the one meant
     * for this prayer (used when "All prayers" is picked with an adhan). Anything else is kept as it is.
     */
    fun fitFor(value: String, fajr: Boolean): String {
        val a = if (value.startsWith("adhan:")) byId(value.removePrefix("adhan:")) else null
        if (a == null || a.fajr == fajr) return value
        // The other adhan of the same set (fajr-v1 goes with salawat-v1, fajr-v2 with salawat-v2).
        val set = a.id.substringAfterLast('-')
        val match = forPrayer(fajr).firstOrNull { it.id.substringAfterLast('-') == set } ?: forPrayer(fajr).firstOrNull()
        return match?.let { "adhan:${it.id}" } ?: value
    }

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
            val f = file(context, a)
            MutableStateFlow(if (f.isFile && f.length() == a.bytes) State.Ready else State.Missing)
        }
    }

    fun state(context: Context, a: Adhan): StateFlow<State> = flow(context, a).asStateFlow()

    /** The file to play for "adhan:<id>", or null when it isn't on the phone whole. */
    fun uri(context: Context, id: String): Uri? {
        val a = byId(id) ?: return null
        val f = file(context, a)
        return if (f.isFile && f.length() == a.bytes) Uri.fromFile(f) else null
    }

    fun download(context: Context, a: Adhan) {
        val flow = flow(context, a)
        if (flow.value is State.Downloading || flow.value == State.Ready) return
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
