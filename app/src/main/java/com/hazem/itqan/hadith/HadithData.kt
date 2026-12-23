package com.hazem.itqan.hadith

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.data.SinglePack
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

data class HadithBook(val id: Int, val key: String, val nameAr: String, val nameEn: String, val count: Int)

/** A chapter of a book: [first] and [last] are the database ids of its hadiths, [firstNum] and [lastNum] their numbers as cited. */
data class HadithSection(
    val book: Int, val num: Int, val nameAr: String, val nameEn: String, val first: Int, val last: Int, val count: Int,
    val firstNum: String = "", val lastNum: String = "",
)

/**
 * One hadith: [id] is its place in the database, [num] its number in its book (as the book's printed editions number it;
 * "5051.2" is the second text under 5051) and [arabicNum] the number in the Arabic edition when the book has another.
 * [text] keeps its tashkeel. [grades] are the gradings the source gives (scholar, grade); [HadithGrades] picks the ones shown.
 */
data class Hadith(
    val id: Int,
    val book: Int,
    val section: Int,
    val num: String,
    val arabicNum: String,
    val text: String,
    val grades: List<Pair<String, String>>,
)

/** A text in another book that shares long runs of the same wording ([score] 0..100: how much of the shorter it covers). */
data class SimilarHadith(val hadith: Hadith, val score: Int)

/**
 * The hadith books: an optional download (about 12 MB, 57 MB once unpacked) of a SQLite database built by this
 * repository's workflow "Hadith data" from the Hadith API by fawazahmed0 (public domain, Unlicense), its texts then
 * corrected against the printed edition of each book by the workflow "Hadith texts v2" (.github/scripts/hadith_fixes.tsv).
 * The same file is kept in two places in our repository, the prerelease "hadith-v3" and the branch "resources"; the app tries them in turn
 * and checks the SHA-256 of what it gets.
 */
object HadithData {
    private val MIRRORS = listOf(
        "https://github.com/HazemMancy/itqan/releases/download/hadith-v3/hadith-v3.db.gz",
        "https://raw.githubusercontent.com/HazemMancy/itqan/resources/hadith/v3/hadith-v3.db.gz",
    )
    const val GZ_SHA256 = "7d4ddd7c13724e32ad63fbddeae16f19239e9e833dc7ab990076bc7182c92000"
    const val GZ_BYTES = 12_169_331L
    const val DB_SHA256 = "baf8bde93ca02b0384fae9b1172d50821e37a9e915a84f9a07e4793f4454d2a1"
    const val DB_BYTES = 56_774_656L
    /** Sizes shown before the download: the download and the space it takes on the phone, in megabytes. */
    const val DOWNLOAD_MB = 12
    const val DISK_MB = 57
    private const val NAME = "hadith-v3.db"
    private const val TRIES = 4

    /**
     * The second pack: Musnad Ahmad (Mu'assasat al-Risala edition, books id 11) and Sunan al-Darimi (Dar al-Ta'sil
     * edition, id 12), from the OpenITI corpus (CC BY-NC-SA 4.0), built by the workflow "Hadith and narrator packs" (v1), with
 * Itqan's checked vowel marks added by the workflow "Hadith tashkeel" (v2; the letters are v1's exactly).
     * Same tables as the first pack; its hadith ids start at [MORE_FIRST_ID] so they never meet the first pack's, and its
     * table "similar" holds its links both ways (with the first pack's texts and within itself). Kept in its own folder,
     * so either pack can be deleted alone.
     */
    val MORE = SinglePack(
        folder = "hadith-more",
        name = "hadith-more-v2.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/hadith-more-v2/hadith-more-v2.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/hadith/more-v2/hadith-more-v2.db.gz",
        ),
        gzBytes = MORE_GZ_BYTES, gzSha256 = MORE_GZ_SHA256, bytes = MORE_DB_BYTES, sha256 = MORE_DB_SHA256,
        downloadMb = MORE_DOWNLOAD_MB, diskMb = MORE_DISK_MB,
    )
    private const val MORE_GZ_SHA256 = "acd9fd200e8f36a5f9546d38a74c642eaaf491dc76c86bd456540ac7561d242a"
    private const val MORE_GZ_BYTES = 9_393_648L
    private const val MORE_DB_SHA256 = "373276a44798cdcf4928fab1eb047af58af50dd4bb66b2314cd1211a6ce022cf"
    private const val MORE_DB_BYTES = 40_742_912L
    private const val MORE_DOWNLOAD_MB = 9
    private const val MORE_DISK_MB = 41
    const val MORE_FIRST_ID = 100_001
    /** The first book of the second pack; books from here on are read from it. */
    const val MORE_FIRST_BOOK = 11

    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float, val unpacking: Boolean = false) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var db: SQLiteDatabase? = null
    @Volatile private var booksCache: List<HadithBook>? = null

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "hadith")
    private fun dbFile(context: Context) = File(dir(context), NAME)
    private fun gzPart(context: Context) = File(dir(context), "$NAME.gz.part")

    /** Looks at what is on the phone: Ready when the database is there whole. */
    fun refresh(context: Context) {
        if (job?.isActive == true || _state.value == State.Ready) return
        val f = dbFile(context)
        // Anything from another version goes; a download on its way (.part) stays, to be resumed.
        dir(context).listFiles()?.forEach {
            if (it.name != NAME && it.name != gzPart(context).name) {
                if (it.name.endsWith(".db")) replacedOld = true
                it.delete()
            }
        }
        _state.value = if (f.isFile && f.length() == DB_BYTES) State.Ready else State.Missing
    }

    val ready: Boolean get() = _state.value == State.Ready

    /**
     * An older version of the books was on the phone and [refresh] took it away: the reader had them, so the new version
     * is fetched without asking again ([ensureIfReplaced]).
     */
    @Volatile var replacedOld = false
        private set

    /** Downloads the new version of the books when the reader had the older one ([replacedOld]). */
    fun ensureIfReplaced(context: Context) {
        refresh(context)
        if (replacedOld && _state.value == State.Missing) ensure(context)
    }

    /** Downloads the database (resuming a download cut off before) unless it's already here. */
    fun ensure(context: Context) {
        refresh(context)
        if (_state.value == State.Ready || job?.isActive == true) return
        _state.value = State.Downloading(0f)
        job = scope.launch {
            try {
                dir(context).mkdirs()
                val part = gzPart(context)
                var last: IOException? = null
                var got = false
                for (url in MIRRORS) {
                    try {
                        download(url, part) { _state.value = State.Downloading(it) }
                        got = true
                        break
                    } catch (e: IOException) {
                        last = e
                        // A damaged file isn't resumed from the next mirror.
                        if (e is Damaged) part.delete()
                    }
                }
                if (!got) throw last ?: IOException("download failed")
                _state.value = State.Downloading(1f, unpacking = true)
                unpack(part, dbFile(context))
                part.delete()
                _state.value = State.Ready
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun delete(context: Context) {
        replacedOld = false
        job?.cancel()
        scope.launch {
            synchronized(this@HadithData) {
                db?.close()
                db = null
                booksCache = null
            }
            dir(context).listFiles()?.forEach { it.delete() }
            _state.value = State.Missing
        }
    }

    private fun database(context: Context): SQLiteDatabase = db ?: synchronized(this) {
        db ?: SQLiteDatabase.openDatabase(dbFile(context).path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
            .also { db = it }
    }

    private fun readBooks(db: SQLiteDatabase): List<HadithBook> = db.rawQuery(
        "SELECT id, key, name_ar, name_en, count FROM book ORDER BY id", null,
    ).use { c ->
        buildList { while (c.moveToNext()) add(HadithBook(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4))) }
    }

    /** The books on the phone: the first pack's, then the second pack's when it is here too. */
    fun books(context: Context): List<HadithBook> {
        val first = booksCache ?: readBooks(database(context)).also { booksCache = it }
        val more = MORE.database(context)?.let { readBooks(it) } ?: emptyList()
        return first + more
    }

    /** The books of the second pack, by key, before it is downloaded (shown on the home page with its download card). */
    val MORE_KEYS = listOf("ahmad", "darimi")

    private fun dbForBook(context: Context, book: Int): SQLiteDatabase? =
        if (book >= MORE_FIRST_BOOK) MORE.database(context) else database(context)

    private fun dbForId(context: Context, id: Int): SQLiteDatabase? =
        if (id >= MORE_FIRST_ID) MORE.database(context) else database(context)

    fun book(context: Context, id: Int): HadithBook? = books(context).firstOrNull { it.id == id }

    fun sections(context: Context, book: Int): List<HadithSection> {
        val muslim = books(context).firstOrNull { it.id == book }?.key == "muslim"
        // The numbers as the book cites them (Muslim by its Arabic numbering, as on the hadith cards).
        val numCol = if (muslim) "COALESCE(NULLIF(arabic_num, ''), num)" else "num"
        return dbForBook(context, book)?.rawQuery(
            "SELECT s.book, s.num, s.name_ar, s.name_en, s.first, s.last, s.count, " +
                "(SELECT $numCol FROM hadith WHERE id = s.first), (SELECT $numCol FROM hadith WHERE id = s.last) " +
                "FROM section s WHERE s.book = ? AND s.count > 0 ORDER BY s.num",
            arrayOf(book.toString()),
        )?.use { c ->
            buildList {
                while (c.moveToNext()) add(
                    HadithSection(
                        c.getInt(0), c.getInt(1), c.getString(2), c.getString(3), c.getInt(4), c.getInt(5), c.getInt(6),
                        (c.getString(7) ?: "").substringBefore('.'), (c.getString(8) ?: "").substringBefore('.'),
                    ),
                )
            }
        } ?: emptyList()
    }

    fun section(context: Context, book: Int, num: Int): HadithSection? = sections(context, book).firstOrNull { it.num == num }

    private const val COLUMNS = "id, book, section, num, arabic_num, text, grades"
    private val BR = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    private fun read(c: android.database.Cursor): Hadith = Hadith(
        id = c.getInt(0), book = c.getInt(1), section = c.getInt(2), num = c.getString(3), arabicNum = c.getString(4) ?: "",
        // The Hadith API's forties (al-Nawawi's and the Qudsi) break a line with "<br>" before "رواه ..." (42 times in 31 hadiths, in
        // the pack as the source gives it); shown and copied as the line break it stands for (1.12.2).
        text = c.getString(5).replace(BR, "\n"),
        grades = c.getString(6)?.let { g ->
            runCatching { JSONArray(g).let { a -> List(a.length()) { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } } } }.getOrNull()
        } ?: emptyList(),
    )

    fun hadiths(context: Context, book: Int, section: Int): List<Hadith> = dbForBook(context, book)?.rawQuery(
        "SELECT $COLUMNS FROM hadith WHERE book = ? AND section = ? ORDER BY id", arrayOf(book.toString(), section.toString()),
    )?.use { c -> buildList { while (c.moveToNext()) add(read(c)) } } ?: emptyList()

    fun hadith(context: Context, id: Int): Hadith? = dbForId(context, id)?.rawQuery(
        "SELECT $COLUMNS FROM hadith WHERE id = ?", arrayOf(id.toString()),
    )?.use { c -> if (c.moveToNext()) read(c) else null }

    fun hadithsById(context: Context, ids: List<Int>): List<Hadith> {
        if (ids.isEmpty()) return emptyList()
        val byId = HashMap<Int, Hadith>()
        for ((more, part) in ids.groupBy { it >= MORE_FIRST_ID }) {
            val db = (if (more) MORE.database(context) else database(context)) ?: continue
            db.rawQuery("SELECT $COLUMNS FROM hadith WHERE id IN (${part.joinToString(",")})", null)
                .use { c -> while (c.moveToNext()) read(c).let { byId[it.id] = it } }
        }
        return ids.mapNotNull { byId[it] }
    }

    /** Both packs that are on the phone (the second one only when downloaded). */
    private fun allDbs(context: Context): List<SQLiteDatabase> = listOfNotNull(database(context), MORE.database(context))

    /** The texts in other books with the same wording, best first (one per book at most). */
    fun similar(context: Context, id: Int): List<SimilarHadith> {
        val best = HashMap<Int, Int>()
        for (db in allDbs(context)) {
            db.rawQuery("SELECT b, score FROM similar WHERE a = ?", arrayOf(id.toString())).use { c ->
                while (c.moveToNext()) {
                    val b = c.getInt(0)
                    val s = c.getInt(1)
                    if (s > (best[b] ?: -1)) best[b] = s
                }
            }
        }
        val pairs = best.entries.sortedByDescending { it.value }.map { it.key to it.value }
        val found = hadithsById(context, pairs.map { it.first }).associateBy { it.id }
        return pairs.mapNotNull { (b, s) -> found[b]?.let { SimilarHadith(it, s) } }.sortedBy { it.hadith.book }
    }

    /** How many texts in other books share this one's wording, for the ids given. */
    fun similarCounts(context: Context, ids: List<Int>): Map<Int, Int> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<Int, Int>()
        for (db in allDbs(context)) {
            db.rawQuery("SELECT a, COUNT(*) FROM similar WHERE a IN (${ids.joinToString(",")}) GROUP BY a", null)
                .use { c -> while (c.moveToNext()) out[c.getInt(0)] = (out[c.getInt(0)] ?: 0) + c.getInt(1) }
        }
        return out
    }

    data class SearchResult(val hadiths: List<Hadith>, val total: Int, val limited: Boolean)

    /**
     * Full-text search. Every word must appear (the last one may be the start of a word). Without tashkeel in [query]
     * any tashkeel matches; with tashkeel, a word matches only where the text's tashkeel agrees with what was typed (see
     * [HadithText.matchesWithTashkeel]). [book] limits it to one book.
     */
    fun search(context: Context, query: String, book: Int? = null, limit: Int = 300): SearchResult {
        val words = HadithText.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return SearchResult(emptyList(), 0, false)
        val match = words.mapIndexed { i, w -> if (i == words.lastIndex) "$w*" else w }.joinToString(" ")
        val withTashkeel = HadithText.hasTashkeel(query)
        val sql = buildString {
            append("SELECT $COLUMNS FROM hadith WHERE id IN (SELECT docid FROM hadith_fts WHERE hadith_fts MATCH ?)")
            if (book != null) append(" AND book = ").append(book)
            append(" ORDER BY id")
        }
        val out = ArrayList<Hadith>()
        var total = 0
        val dbs = if (book != null) listOfNotNull(dbForBook(context, book)) else allDbs(context)
        for (db in dbs) {
            db.rawQuery(sql, arrayOf(match)).use { c ->
                while (c.moveToNext()) {
                    val h = read(c)
                    if (withTashkeel && !HadithText.matchesWithTashkeel(h.text, query)) continue
                    total++
                    if (out.size < limit) out.add(h)
                }
            }
        }
        return SearchResult(out, total, total > out.size)
    }

    // ---- download ----

    private class Damaged(message: String) : IOException(message)

    private fun download(url: String, part: File, progress: (Float) -> Unit) {
        var tries = 0
        while (true) {
            try {
                fetch(url, part, progress)
                break
            } catch (e: IOException) {
                if (++tries >= TRIES || e is Damaged) throw e
                Thread.sleep(2_000L * tries)
            }
        }
        if (part.length() != GZ_BYTES || sha256(part) != GZ_SHA256) {
            part.delete()
            throw Damaged("the download is damaged")
        }
    }

    private fun unpack(gz: File, target: File) {
        val tmp = File(target.path + ".tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        GZIPInputStream(gz.inputStream().buffered(256 * 1024)).use { input ->
            tmp.outputStream().buffered(256 * 1024).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        }
        val got = digest.digest().joinToString("") { "%02x".format(it) }
        if (got != DB_SHA256 || tmp.length() != DB_BYTES) {
            tmp.delete()
            gz.delete()
            throw IOException("the unpacked file is damaged")
        }
        target.delete()
        if (!tmp.renameTo(target)) throw IOException("could not save the file")
    }

    private fun sha256(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fetch(url: String, part: File, progress: (Float) -> Unit) {
        val have = if (part.isFile) part.length() else 0L
        if (have > GZ_BYTES) part.delete()
        val from = if (have in 1 until GZ_BYTES) have else 0L
        if (have == GZ_BYTES) return // already whole; the checksum decides
        val conn = open(url, from.takeIf { it > 0 })
        try {
            if (conn.responseCode == 416) return
            val resumed = conn.responseCode == 206
            val total = if (resumed) from + conn.contentLengthLong else conn.contentLengthLong
            if (total > GZ_BYTES) throw Damaged("unexpected size $total")
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, resumed).use { out ->
                    val buf = ByteArray(128 * 1024)
                    var done = if (resumed) from else 0L
                    var shown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > GZ_BYTES) throw Damaged("too large")
                        val pct = (done * 100 / GZ_BYTES).toInt()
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

    private fun open(url: String, from: Long?): HttpURLConnection {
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
}
