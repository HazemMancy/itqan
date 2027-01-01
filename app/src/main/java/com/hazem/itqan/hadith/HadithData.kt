package com.hazem.itqan.hadith

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.hazem.itqan.data.SinglePack
import kotlinx.coroutines.flow.StateFlow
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
    /** Sizes shown before the download: the download and the space it takes on the phone, in megabytes. */
    const val DOWNLOAD_MB = 12
    const val DISK_MB = 57

    /** The first pack: the nine books and the forties. */
    val MAIN = SinglePack(
        folder = "hadith",
        name = "hadith-v3.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/hadith-v3/hadith-v3.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/hadith/v3/hadith-v3.db.gz",
        ),
        gzBytes = 12_169_331L, gzSha256 = "7d4ddd7c13724e32ad63fbddeae16f19239e9e833dc7ab990076bc7182c92000",
        bytes = 56_774_656L, sha256 = "baf8bde93ca02b0384fae9b1172d50821e37a9e915a84f9a07e4793f4454d2a1",
        downloadMb = DOWNLOAD_MB, diskMb = DISK_MB,
    )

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

    val state: StateFlow<SinglePack.State> get() = MAIN.state
    val ready: Boolean get() = MAIN.ready

    /** The first pack's books, with the database they were read from. */
    @Volatile private var booksCache: Pair<SQLiteDatabase, List<HadithBook>>? = null

    /** Looks at what is on the phone: Ready when the database is there whole. */
    fun refresh(context: Context) = MAIN.refresh(context)

    /** Downloads the new version of the books when the reader had the older one. */
    fun ensureIfReplaced(context: Context) = MAIN.ensureIfReplaced(context)

    /** Downloads the database (resuming a download cut off before) unless it's already here. */
    fun ensure(context: Context) = MAIN.ensure(context)

    fun delete(context: Context) = MAIN.delete(context)

    private fun database(context: Context): SQLiteDatabase =
        MAIN.database(context) ?: throw android.database.sqlite.SQLiteCantOpenDatabaseException("the hadith books aren't on the phone")

    private fun readBooks(db: SQLiteDatabase): List<HadithBook> = db.rawQuery(
        "SELECT id, key, name_ar, name_en, count FROM book ORDER BY id", null,
    ).use { c ->
        buildList { while (c.moveToNext()) add(HadithBook(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4))) }
    }

    /** The books on the phone: the first pack's, then the second pack's when it is here too. */
    fun books(context: Context): List<HadithBook> {
        val db = database(context)
        val first = booksCache?.takeIf { it.first === db }?.second ?: readBooks(db).also { booksCache = db to it }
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
}
