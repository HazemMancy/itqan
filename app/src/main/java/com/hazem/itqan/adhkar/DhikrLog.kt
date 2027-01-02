package com.hazem.itqan.adhkar

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.Executors

/**
 * Every dhikr counted in Itqan, kept on the phone only: how many times each dhikr was said on each day, from the tasbih
 * and from the adhkar pages; the reader's own adhkar; and the tasbih's count for each dhikr. It lives in dhikr.db, which
 * Android's own backup carries, and which the backup file carries too (see [DhikrStats.Snapshot]).
 *
 * All reading and writing runs on one thread in order, so a count is never lost and a page always sees the last tap.
 */
object DhikrLog {
    const val DB = "dhikr.db"

    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "dhikr-log").apply { isDaemon = true } }
    private val io = thread.asCoroutineDispatcher()
    @Volatile private var helper: Helper? = null

    /** Goes up after each change, so an open page can read again. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB, null, 1) {
        // Each count is written into dhikr.db itself (no side -wal file), so Android's backup, which copies that one
        // file, carries the last tap too.
        init { setWriteAheadLoggingEnabled(false) }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE counts (day TEXT NOT NULL, k TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, k))")
            db.execSQL("CREATE TABLE texts (k TEXT PRIMARY KEY, t TEXT NOT NULL)")
            db.execSQL("CREATE TABLE own (k TEXT PRIMARY KEY, t TEXT NOT NULL, added INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE running (k TEXT PRIMARY KEY, n INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE meta (name TEXT PRIMARY KEY, v TEXT NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    private fun db(context: Context): SQLiteDatabase = (helper ?: synchronized(this) {
        helper ?: Helper(context.applicationContext).also { helper = it }
    }).writableDatabase

    private fun changed() { _changes.value = _changes.value + 1 }

    /** Counts [n] more of [text] today. Returns at once; the writing happens in order on the log's thread. */
    fun add(context: Context, text: String, n: Int = 1, day: LocalDate = LocalDate.now()) {
        val k = DhikrStats.key(text)
        if (k.isEmpty() || n <= 0) return
        val app = context.applicationContext
        thread.execute {
            runCatching {
                val db = db(app)
                db.beginTransaction()
                try {
                    db.execSQL("INSERT OR IGNORE INTO counts (day, k, n) VALUES (?, ?, 0)", arrayOf(day.toString(), k))
                    db.execSQL("UPDATE counts SET n = n + ? WHERE day = ? AND k = ?", arrayOf<Any>(n, day.toString(), k))
                    db.execSQL("INSERT OR IGNORE INTO texts (k, t) VALUES (?, ?)", arrayOf(k, text.trim()))
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
                changed()
            }
        }
    }

    /** Keeps the tasbih's count for [text] (0 clears it). */
    fun setRunning(context: Context, text: String, n: Int) {
        val k = DhikrStats.key(text)
        if (k.isEmpty()) return
        val app = context.applicationContext
        thread.execute {
            runCatching {
                if (n <= 0) db(app).delete("running", "k = ?", arrayOf(k))
                else db(app).insertWithOnConflict("running", null, ContentValues().apply { put("k", k); put("n", n) }, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    /** Keeps the dhikr picked in the tasbih. */
    fun select(context: Context, text: String) {
        val app = context.applicationContext
        thread.execute {
            runCatching { db(app).insertWithOnConflict("meta", null, ContentValues().apply { put("name", "selected"); put("v", text) }, SQLiteDatabase.CONFLICT_REPLACE) }
        }
    }

    /** Adds one of the reader's own adhkar (as [DhikrStats.cleanOwn] cleans it) and returns it as kept; null when it is empty. */
    fun addOwn(context: Context, text: String): String? {
        val t = DhikrStats.cleanOwn(text) ?: return null
        val app = context.applicationContext
        thread.execute {
            runCatching {
                db(app).insertWithOnConflict(
                    "own", null,
                    ContentValues().apply { put("k", DhikrStats.key(t)); put("t", t); put("added", System.currentTimeMillis()) },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
                changed()
            }
        }
        return t
    }

    /** Takes one of the reader's own adhkar off the list; what was counted of it stays in the statistics. */
    fun removeOwn(context: Context, text: String) {
        val app = context.applicationContext
        thread.execute { runCatching { db(app).delete("own", "k = ?", arrayOf(DhikrStats.key(text))); changed() } }
    }

    /** Everything kept, read in order after any taps still being written. */
    suspend fun snapshot(context: Context): DhikrStats.Snapshot = withContext(io) {
        runCatching { read(db(context)) }.getOrDefault(DhikrStats.Snapshot()).let { s ->
            runCatching { DhikrStats.renewed(s, writings(context)) }.getOrDefault(s)
        }
    }

    /** How the app writes each dhikr of its pages now, by key. */
    private fun writings(context: Context): Map<String, List<String>> = written ?: Adhkar.groups(context)
        .flatMap { it.chapters }.flatMap { it.items }.map { it.text.trim() }.distinct().groupBy { DhikrStats.key(it) }.also { written = it }

    @Volatile private var written: Map<String, List<String>>? = null

    private fun read(db: SQLiteDatabase): DhikrStats.Snapshot {
        val counts = ArrayList<DhikrStats.Count>()
        db.rawQuery("SELECT day, k, n FROM counts WHERE n > 0", null).use { c ->
            while (c.moveToNext()) runCatching { counts += DhikrStats.Count(LocalDate.parse(c.getString(0)), c.getString(1), c.getInt(2)) }
        }
        val texts = HashMap<String, String>()
        db.rawQuery("SELECT k, t FROM texts", null).use { c -> while (c.moveToNext()) texts[c.getString(0)] = c.getString(1) }
        val own = ArrayList<String>()
        db.rawQuery("SELECT t FROM own ORDER BY added", null).use { c -> while (c.moveToNext()) own += c.getString(0) }
        val running = HashMap<String, Int>()
        db.rawQuery("SELECT k, n FROM running", null).use { c -> while (c.moveToNext()) running[c.getString(0)] = c.getInt(1) }
        val selected = db.rawQuery("SELECT v FROM meta WHERE name = 'selected'", null).use { c -> if (c.moveToFirst()) c.getString(0) else null }
        return DhikrStats.Snapshot(counts, texts, own, running, selected)
    }

    /** Puts back what a backup file held, replacing what is on the phone now. */
    suspend fun replaceAll(context: Context, s: DhikrStats.Snapshot) = withContext(io) {
        val db = db(context)
        db.beginTransaction()
        try {
            listOf("counts", "texts", "own", "running", "meta").forEach { db.delete(it, null, null) }
            s.counts.groupBy { it.day to it.key }.forEach { (dk, list) ->
                db.insert("counts", null, ContentValues().apply { put("day", dk.first.toString()); put("k", dk.second); put("n", list.sumOf { it.n }) })
            }
            s.texts.forEach { (k, t) -> db.insert("texts", null, ContentValues().apply { put("k", k); put("t", t) }) }
            s.own.forEachIndexed { i, t ->
                db.insertWithOnConflict("own", null, ContentValues().apply { put("k", DhikrStats.key(t)); put("t", t); put("added", i.toLong()) }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            s.running.forEach { (k, n) -> db.insert("running", null, ContentValues().apply { put("k", k); put("n", n) }) }
            s.selected?.let { db.insert("meta", null, ContentValues().apply { put("name", "selected"); put("v", it) }) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed()
    }

    /**
     * The words to show for a key: the tasbih list's tashkeel first, then the reader's own writing, then the words as
     * first said (from Hisn al-Muslim).
     */
    fun label(s: DhikrStats.Snapshot, key: String): String =
        DhikrStats.CHOICES.firstOrNull { DhikrStats.key(it) == key }
            ?: s.own.firstOrNull { DhikrStats.key(it) == key }
            ?: s.texts[key]
            ?: key
}
