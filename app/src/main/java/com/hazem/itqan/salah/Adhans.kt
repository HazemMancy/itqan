package com.hazem.itqan.salah

import android.content.Context
import android.net.Uri
import com.hazem.itqan.data.DataItem
import com.hazem.itqan.data.DataPart
import com.hazem.itqan.data.DataRefresh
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Adhan recordings kept in our own repository (the resources branch, folders adhan/v1 and adhan/v2) and downloaded from
 * there, checked by size and SHA-256. Each set has a Fajr adhan for Fajr and one adhan for the other four prayers, both
 * supplied by Hazem; no muezzin's name is shown. v2 (Dec 23): its Fajr file is the first 5:22 of his file, cut at his
 * request without re-encoding, and the other is his file unchanged (adhan/v2/README.md). v1 (Dec 18): its Fajr file is
 * his with its volume lowered by 8 dB, because it was encoded too loud and clipped (adhan/v1/README.md). The defaults are
 * v1's Fajr adhan (again from 1.15.0, Hazem, Dec 24: "رجع اذان الفجر السابق هو الافتراضي") and v2's adhan for the other
 * prayers ([com.hazem.itqan.data.ADHAN_SOUNDS]). The reader can also add any adhan of their own from a file or a link ([MyAdhans]), or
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

    /**
     * The defaults first, and the list in the sound picker follows this order. The muezzins, as Hazem named them (Dec 27):
     * the earlier adhans (v1) are Sheikh Mohamed Omran's, the newer ones (v2) Sheikh Mohamed Gazy's.
     */
    val ALL: List<Adhan> = listOf(
        Adhan(
            "fajr-v1", "أذان الفجر · الشيخ محمد عمران", "Fajr adhan · Sheikh Mohamed Omran", fajr = true,
            url = "$BASE/adhan-fajr.mp3", bytes = 4_046_637,
            sha256 = "7b80930fa52861fafe56d6920eacd979b86e427eece250f236369f4bae3a428e",
        ),
        Adhan(
            "salawat-v2", "أذان الصلوات · الشيخ محمد جازي", "Adhan for the other prayers · Sheikh Mohamed Gazy", fajr = false,
            url = "$BASE2/adhan-salawat.mp3", bytes = 3_694_046,
            sha256 = "cfdfc89c07ce9bfecde27e971040934f29dabfc30df566626b42713c197d4d48",
        ),
        Adhan(
            "fajr-v2", "أذان الفجر · الشيخ محمد جازي", "Fajr adhan · Sheikh Mohamed Gazy", fajr = true,
            url = "$BASE2/adhan-fajr.mp3", bytes = 3_974_421,
            sha256 = "e383fd6b6edf7fc6abea0a43818f0584f7d0e8ac1d0b5b7f76fc532f9e210b5b",
        ),
        Adhan(
            "salawat-v1", "أذان الصلوات · الشيخ محمد عمران", "Adhan for the other prayers · Sheikh Mohamed Omran", fajr = false,
            url = "$BASE/adhan-salawat.mp3", bytes = 1_735_365,
            sha256 = "b6c08603b69b27eb821b7e0350da73d6c6c22c773a5dbd3a09683d6e5085fbcb",
        ),
    )

    fun byId(id: String): Adhan? = ALL.firstOrNull { it.id == id }

    /** The adhans offered for one prayer: the Fajr adhan for Fajr, the other one for the other four. */
    fun forPrayer(fajr: Boolean): List<Adhan> = ALL.filter { it.fajr == fajr }

    /**
     * A sound setting made fit for one prayer: a built-in adhan meant for the other kind of prayer becomes this kind's
     * default (used when "All prayers" is picked with an adhan): any Fajr adhan gives the other prayers their default
     * adhan, and any other adhan gives Fajr its default. Anything else is kept as it is.
     */
    fun fitFor(value: String, fajr: Boolean): String {
        val a = if (value.startsWith("adhan:")) byId(value.removePrefix("adhan:")) else null
        if (a == null || a.fajr == fajr) return value
        return com.hazem.itqan.data.ADHAN_SOUNDS[if (fajr) 0 else 1]
    }

    /**
     * The file to play for "adhan:<id>": that adhan, or while it isn't on the phone yet (it downloads by itself) another
     * of Itqan's adhans for the same kind of prayer that is, so a prayer never goes without its adhan. Null when none is.
     */
    fun playable(context: Context, id: String): Uri? {
        uri(context, id)?.let { return it }
        val a = byId(id) ?: return null
        return forPrayer(a.fajr).firstNotNullOfOrNull { uri(context, it.id) }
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

    /** The recording in use for [a]: the newer copy from our repository when there is one ([DataRefresh]), else the app's. */
    private fun now(context: Context, a: Adhan): Adhan =
        DataRefresh.inUse(context, "adhan:${a.id}", 1, 1)?.let { a.copy(url = it.urls.first(), bytes = it.bytes, sha256 = it.sha256) } ?: a

    fun file(context: Context, a: Adhan): File {
        val v = DataRefresh.inUse(context, "adhan:${a.id}", 1, 1)?.version
        return File(dir(context), if (v == null) "${a.id}.mp3" else "${a.id}-r$v.mp3")
    }

    /** An adhan as a part whose recording can be replaced by a newer copy. */
    class Part(private val a: Adhan) : DataPart {
        override val key = "adhan:${a.id}"
        override val schema = 1

        override fun version(context: Context): Int? = if (uri(context, a.id) == null) null else DataRefresh.inUse(context, key, 1, 1)?.version ?: 1

        /** Android must be able to read it, and it must be as long as an adhan. */
        override fun opens(context: Context, item: DataItem, file: File): Boolean {
            val m = android.media.MediaMetadataRetriever()
            return try {
                m.setDataSource(file.path)
                (m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) >= 30_000
            } finally {
                m.release()
            }
        }

        override fun put(context: Context, item: DataItem, file: File) {
            val old = file(context, a)
            val to = File(dir(context), "${a.id}-r${item.version}.mp3")
            if (!file.renameTo(to)) throw java.io.IOException("rename")
            DataRefresh.setInUse(context, key, item)
            if (old != to) old.delete()
        }
    }

    /** Whether one is being downloaded now. */
    val downloading: Boolean get() = synchronized(states) { states.values.any { it.value is State.Downloading } }

    private fun flow(context: Context, a: Adhan): MutableStateFlow<State> = synchronized(states) {
        states.getOrPut(a.id) {
            val f = file(context, a)
            MutableStateFlow(if (f.isFile && f.length() == now(context, a).bytes) State.Ready else State.Missing)
        }
    }

    fun state(context: Context, a: Adhan): StateFlow<State> = flow(context, a).asStateFlow()

    /** The file to play for "adhan:<id>", or null when it isn't on the phone whole. */
    fun uri(context: Context, id: String): Uri? {
        val a = byId(id) ?: return null
        val f = file(context, a)
        return if (f.isFile && f.length() == now(context, a).bytes) Uri.fromFile(f) else null
    }

    fun download(context: Context, a: Adhan) {
        val flow = flow(context, a)
        if (flow.value is State.Downloading || flow.value == State.Ready) return
        flow.value = State.Downloading(0f)
        scope.launch {
            // A dropped connection shouldn't leave a prayer without its adhan until the next launch: try three times.
            for (attempt in 1..TRIES) {
                if (fetch(context, a, flow)) return@launch
                if (attempt < TRIES) {
                    flow.value = State.Downloading(0f) // still on it: no second download starts meanwhile
                    delay(attempt * 10_000L)
                }
            }
        }
    }

    private const val TRIES = 3

    /** One try at downloading [a]; true when it is on the phone whole. The last failure stays in [flow]. */
    private fun fetch(context: Context, adhan: Adhan, flow: MutableStateFlow<State>): Boolean {
        val a = now(context, adhan)
        flow.value = State.Downloading(0f)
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
            return true
        } catch (e: Throwable) {
            part.delete()
            flow.value = State.Failed(e.message ?: e.javaClass.simpleName)
            return false
        }
    }

    fun delete(context: Context, a: Adhan) {
        file(context, a).delete()
        synchronized(states) { states[a.id]?.value = State.Missing }
    }
}
