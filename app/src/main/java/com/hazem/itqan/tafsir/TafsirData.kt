package com.hazem.itqan.tafsir

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.hazem.itqan.data.PackDownload
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A book of tafsir or i'rab. Each is an optional download of its own, built by this repository's workflow "Tafsir data"
 * from the Tafsir Center for Quranic Studies' database (tafsir.net, CC BY 4.0) and kept in two places in our repository:
 * the prerelease "tafsir-v1" and the branch "resources".
 */
data class TafsirBook(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val shortAr: String,
    val shortEn: String,
    val authorAr: String,
    val authorEn: String,
    val irab: Boolean,
    val gzBytes: Long,
    val gzSha256: String,
    val bytes: Long,
    val sha256: String,
) {
    val downloadMb: Int get() = ((gzBytes + 999_999) / 1_000_000).toInt()
    val diskMb: Int get() = ((bytes + 999_999) / 1_000_000).toInt()
}

/**
 * What a book says on [first]..[last] (the same surah): most entries are one ayah, but some books explain a few ayahs
 * together. [text] has the book's marks (see [TafsirText]); [notes] are the editors' footnotes, in the order of their ⟦n⟧.
 */
data class TafsirEntry(val surah: Int, val first: Int, val last: Int, val text: String, val notes: List<String>)

object TafsirData {
    /** In the order of the chips: the books asked for first, then the rest. */
    val BOOKS = listOf(
        TafsirBook(
            "saadi", "تيسير الكريم الرحمن (تفسير السعدي)", "Taysir al-Karim al-Rahman (al-Sa'di)", "السعدي", "Al-Sa'di",
            "عبد الرحمن بن ناصر السعدي", "'Abd al-Rahman al-Sa'di", false,
            2_240_974, "b0d301ec664b8fe4a42c351a640ad715827615edd3515971574fc56788469d99",
            8_802_304, "bb0ee6f3a5810155fd701770d83d1cc500ef185ae8f484b67b75def975689442",
        ),
        TafsirBook(
            "ibnkathir", "تفسير القرآن العظيم (ابن كثير)", "Tafsir al-Quran al-'Azim (Ibn Kathir)", "ابن كثير", "Ibn Kathir",
            "إسماعيل بن عمر بن كثير", "Isma'il ibn 'Umar ibn Kathir", false,
            5_638_988, "f25ba2ff89b024e3d131bc0446229a8f89df5f0c98bdbb16b78951b28f879e68",
            27_185_152, "ccb4c120851a9e82c170429611aaa58904e11be63f4f077342ffce6f5742b60f",
        ),
        TafsirBook(
            "irab", "إعراب القرآن (مركز تفسير)", "I'rab al-Quran (Tafsir Center)", "الإعراب", "I'rab",
            "مركز تفسير للدراسات القرآنية", "Tafsir Center for Quranic Studies", true,
            2_008_280, "1c881d871eb879f97bab993d4a95e3ee7253ca82016975464c29063da3541fb0",
            17_088_512, "058f7a8721eeb5b1b56a94861c9464965ff0b54350ed2a62011638d84d15bbc8",
        ),
        TafsirBook(
            "muyassar", "التفسير الميسر", "Al-Tafsir al-Muyassar", "الميسر", "Muyassar",
            "مجمع الملك فهد لطباعة المصحف الشريف", "King Fahd Complex", false,
            630_485, "e49505ae856c4e8b8e38db696db95732f23de25517771ec88a1a376cae375b42",
            2_269_184, "18e0a381b31b106a0e9def99143b93ee5349108672795ca877ab663f7d2faaa0",
        ),
        TafsirBook(
            "mukhtasar", "المختصر في تفسير القرآن الكريم", "Al-Mukhtasar fi Tafsir al-Quran", "المختصر", "Mukhtasar",
            "مركز تفسير للدراسات القرآنية", "Tafsir Center for Quranic Studies", false,
            628_552, "1cc9ac11d85b00ffa8b387b1d327f9e29d73ca9304f16a9735407b34cea0b37b",
            2_154_496, "dbeb14dfa315e6e582cfe53250e5d98006b668e8543f602a9bb787c8dabf7466",
        ),
        TafsirBook(
            "baghawi", "معالم التنزيل (تفسير البغوي)", "Ma'alim al-Tanzil (al-Baghawi)", "البغوي", "Al-Baghawi",
            "الحسين بن مسعود البغوي", "Al-Husayn ibn Mas'ud al-Baghawi", false,
            3_598_121, "0938e5593c4b03605f8fb293a4198d6dfc968ef9dc4241117e3214f3dd02c95a",
            18_456_576, "bbcf77141217193117eec14d5e3ae3efe4d3f0092c693e16a557197897d315ff",
        ),
        TafsirBook(
            "tabari", "جامع البيان (تفسير الطبري)", "Jami' al-Bayan (al-Tabari)", "الطبري", "Al-Tabari",
            "محمد بن جرير الطبري", "Muhammad ibn Jarir al-Tabari", false,
            9_138_438, "bf3c427c02d42ad088920ac5fb3baac685901e4b98693c509dbe0c1bc8cf228f",
            45_154_304, "d682797c85151047b6f6833b0beaa1e45bc1d6b19515366913f8b0f9bc8092d2",
        ),
    )

    const val DEFAULT = "saadi"

    fun book(id: String): TafsirBook = BOOKS.firstOrNull { it.id == id } ?: BOOKS.first { it.id == DEFAULT }

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float, val unpacking: Boolean = false) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val _states = MutableStateFlow<Map<String, State>>(BOOKS.associate { it.id to State.Missing })
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()
    private val open = HashMap<String, SQLiteDatabase>()

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "tafsir")
    private fun name(b: TafsirBook) = "${b.id}-v1.db"
    private fun dbFile(context: Context, b: TafsirBook) = File(dir(context), name(b))
    private fun gzPart(context: Context, b: TafsirBook) = File(dir(context), name(b) + ".gz.part")

    private fun mirrors(b: TafsirBook) = listOf(
        "https://github.com/HazemMancy/itqan/releases/download/tafsir-v1/${b.id}-v1.db.gz",
        "https://raw.githubusercontent.com/HazemMancy/itqan/resources/tafsir/v1/${b.id}-v1.db.gz",
    )

    private fun set(id: String, s: State) = _states.update { it + (id to s) }

    fun state(id: String): State = _states.value[id] ?: State.Missing

    fun ready(id: String): Boolean = state(id) == State.Ready

    /** Looks at what is on the phone; anything that isn't a book of this version, or a download on its way, goes. */
    @Synchronized
    fun refresh(context: Context) {
        val keep = BOOKS.flatMap { listOf(name(it), name(it) + ".gz.part") }.toSet()
        dir(context).listFiles()?.forEach { if (it.name !in keep) it.delete() }
        for (b in BOOKS) {
            if (jobs[b.id]?.isActive == true) continue
            val f = dbFile(context, b)
            set(b.id, if (f.isFile && f.length() == b.bytes) State.Ready else if (state(b.id) is State.Failed) state(b.id) else State.Missing)
        }
    }

    /** Downloads a book (resuming a download cut off before) unless it's already here. */
    @Synchronized
    fun ensure(context: Context, id: String) {
        val b = book(id)
        if (jobs[b.id]?.isActive == true) return
        val f = dbFile(context, b)
        if (f.isFile && f.length() == b.bytes) { set(b.id, State.Ready); return }
        set(b.id, State.Downloading(0f))
        jobs[b.id] = scope.launch {
            try {
                dir(context).mkdirs()
                PackDownload(mirrors(b), b.gzBytes, b.gzSha256, b.bytes, b.sha256).run(
                    gzPart(context, b), f,
                    progress = { set(b.id, State.Downloading(it)) },
                    unpacking = { set(b.id, State.Downloading(1f, unpacking = true)) },
                )
                set(b.id, State.Ready)
            } catch (e: Throwable) {
                set(b.id, State.Failed(e.message ?: e.javaClass.simpleName))
            }
        }
    }

    fun delete(context: Context, id: String) {
        val b = book(id)
        synchronized(this) { jobs.remove(b.id)?.cancel() }
        scope.launch {
            synchronized(this@TafsirData) {
                open.remove(b.id)?.close()
                dbFile(context, b).delete()
                gzPart(context, b).delete()
            }
            set(b.id, State.Missing)
        }
    }

    @Synchronized
    private fun db(context: Context, b: TafsirBook): SQLiteDatabase? {
        open[b.id]?.let { if (it.isOpen) return it }
        val f = dbFile(context, b)
        if (!f.isFile || f.length() != b.bytes) return null
        return SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).also { open[b.id] = it }
    }

    /** The entry that explains [surah]:[ayah] in book [id], or null when the book isn't on the phone. Call off the main thread. */
    fun entry(context: Context, id: String, surah: Int, ayah: Int): TafsirEntry? {
        val db = db(context, book(id)) ?: return null
        val g = synchronized(this) {
            db.rawQuery("SELECT g FROM t WHERE k = ?", arrayOf((surah * 1000 + ayah).toString())).use { c ->
                if (c.moveToFirst()) c.getInt(0) else null
            }
        } ?: return null
        return group(db, g)
    }

    /**
     * The entries for a list of ayahs in reading order (the ayahs of a Mushaf page), each once: when a book explains a few
     * ayahs together, the entry is there once, with all its ayahs, even those on the page before.
     */
    fun entries(context: Context, id: String, ayahs: List<Pair<Int, Int>>): List<TafsirEntry>? {
        val db = db(context, book(id)) ?: return null
        val groups = LinkedHashSet<Int>()
        synchronized(this) {
            for ((s, a) in ayahs) {
                db.rawQuery("SELECT g FROM t WHERE k = ?", arrayOf((s * 1000 + a).toString())).use { c ->
                    if (c.moveToFirst()) groups.add(c.getInt(0))
                }
            }
        }
        return groups.mapNotNull { group(db, it) }
    }

    private fun group(db: SQLiteDatabase, g: Int): TafsirEntry? = synchronized(this) {
        db.rawQuery("SELECT k, text, notes FROM t WHERE g = ? ORDER BY k", arrayOf(g.toString())).use { c ->
            var text: String? = null
            var notes: String? = null
            var last = g
            while (c.moveToNext()) {
                val k = c.getInt(0)
                if (k == g) {
                    text = c.getString(1)
                    notes = c.getString(2)
                }
                if (k > last) last = k
            }
            text?.let { TafsirEntry(g / 1000, g % 1000, last % 1000, it, notes?.split('\u001f')?.filter { n -> n.isNotBlank() } ?: emptyList()) }
        }
    }
}
