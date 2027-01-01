package com.hazem.itqan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * One optional SQLite pack kept in our repository (a prerelease and the branch "resources"): its own folder under the
 * app's files (or, with [prefix], its own names in a folder it shares), its own download state, and a read-only database
 * once it is on the phone. Deleting it touches nothing else.
 *
 * [name] and the sizes and checksums are this app version's copy; a newer one of the same [schema] can take its place
 * from our repository's catalogue ([DataRefresh]), so what is in use is asked for by [file] and [database].
 */
class SinglePack(
    private val folder: String,
    private val name: String,
    private val mirrors: List<String>,
    private val gzBytes: Long,
    private val gzSha256: String,
    val bytes: Long,
    private val sha256: String,
    /** Sizes shown before the download: the download and the space it takes on the phone, in megabytes. */
    val downloadMb: Int,
    val diskMb: Int,
    override val key: String = folder,
    private val prefix: String = "",
    override val schema: Int = 1,
) : DataPart {
    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float, val unpacking: Boolean = false) : State
        data object Ready : State
        data class Failed(val message: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()
    val ready: Boolean get() = _state.value == State.Ready

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var db: SQLiteDatabase? = null

    /** The version of this app's own copy: the number its name ends with ("hadith-more-v2.db"). */
    private val builtIn: Int = Regex("-v(\\d+)\\.db$").find(name)?.groupValues?.get(1)?.toInt() ?: 1

    /** The newer copy in use in place of the app's own, if any. */
    private fun newer(context: Context): DataItem? = DataRefresh.inUse(context, key, schema, builtIn)

    /** The name of the copy in use, which files made for one copy of the pack are held against. */
    fun fileName(context: Context): String = newer(context)?.name ?: name

    private fun dir(context: Context) = File(context.applicationContext.filesDir, folder)
    private fun part(context: Context, name: String) = File(dir(context), "$name.gz.part")

    /** The file in use, when it is on the phone whole. */
    private fun file(context: Context): File? {
        val n = newer(context)
        return File(dir(context), n?.name ?: name).takeIf { it.isFile && it.length() == (n?.bytes ?: bytes) }
    }

    /**
     * An older version of this pack is on the phone: the reader had it, so the new one can be fetched without asking again
     * ([ensureIfReplaced]). The older file stays until the new one is here, so this holds after a start with no network too.
     */
    @Volatile var replacedOld = false
        private set

    /** Looks at what is on the phone: Ready when the database is there whole. Files of another version go once it is. */
    @Synchronized
    fun refresh(context: Context) {
        if (job?.isActive == true || _state.value == State.Ready) return
        val here = file(context) != null
        clearOthers(context, keepOlder = !here)
        _state.value = if (here) State.Ready
        else if (_state.value is State.Failed) _state.value else State.Missing
    }

    /** Removes the files that aren't this version's; [keepOlder] leaves an older database, the sign that the reader had one. */
    private fun clearOthers(context: Context, keepOlder: Boolean) {
        val mine = fileName(context)
        val parts = setOfNotNull(part(context, mine).name, part(context, name).name, DataRefresh.newest(context, key, schema, builtIn)?.let { part(context, it.name).name })
        val others = dir(context).listFiles()?.filter { it.name.startsWith(prefix) && it.name != mine && !(keepOlder && it.name in parts) }.orEmpty()
        val (older, rest) = others.partition { it.name.endsWith(".db") }
        rest.forEach { it.delete() }
        if (!keepOlder) older.forEach { it.delete() }
        replacedOld = keepOlder && older.isNotEmpty()
    }

    /** Downloads the pack (resuming a download cut off before) unless it's already here. */
    @Synchronized
    fun ensure(context: Context) {
        refresh(context)
        if (_state.value == State.Ready || job?.isActive == true) return
        _state.value = State.Downloading(0f)
        job = scope.launch {
            try {
                dir(context).mkdirs()
                // The newest copy our repository has, when the catalogue read last names one; the app's own otherwise, and
                // when that one can't be had.
                val newest = DataRefresh.newest(context, key, schema, builtIn)
                if (newest == null || !fetchNewest(context, newest)) {
                    fetch(PackDownload(mirrors, gzBytes, gzSha256, bytes, sha256), part(context, name), File(dir(context), name))
                    DataRefresh.setInUse(context, key, null)
                }
                clearOthers(context, keepOlder = false)
                _state.value = State.Ready
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun fetch(d: PackDownload, part: File, to: File) = d.run(
        part, to,
        progress = { _state.value = State.Downloading(it) },
        unpacking = { _state.value = State.Downloading(1f, unpacking = true) },
    )

    private fun fetchNewest(context: Context, item: DataItem): Boolean = try {
        val to = File(dir(context), item.name)
        fetch(item.download(), part(context, item.name), to)
        if (tables(to).isEmpty()) throw IOException("empty")
        DataRefresh.setInUse(context, key, item)
        true
    } catch (e: IOException) {
        false
    } catch (e: android.database.SQLException) {
        File(dir(context), item.name).delete()
        false
    }

    /** Downloads the new version of a pack whose older version the reader had ([replacedOld]). */
    fun ensureIfReplaced(context: Context) {
        refresh(context)
        if (replacedOld) ensure(context)
    }

    fun delete(context: Context) {
        replacedOld = false
        synchronized(this) { job?.cancel() }
        scope.launch {
            synchronized(this@SinglePack) {
                db?.close()
                db = null
                dir(context).listFiles()?.forEach { if (it.name.startsWith(prefix)) it.delete() }
                DataRefresh.setInUse(context, key, null)
            }
            _state.value = State.Missing
        }
    }

    /** The database, or null while the pack isn't on the phone. Call off the main thread. */
    fun database(context: Context): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        return synchronized(this) {
            db?.takeIf { it.isOpen } ?: file(context)?.let { f ->
                SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
                    .also { db = it }
            }
        }
    }

    // ---- a newer copy from the repository ----

    override fun version(context: Context): Int? = if (file(context) == null) null else newer(context)?.version ?: builtIn

    /** A table's columns and how many rows it has. */
    private class Table(val columns: Set<String>, val rows: Long)

    private fun tables(f: File): Map<String, Table> =
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { d ->
            val names = d.rawQuery("SELECT name, sql FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'", null)
                .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), (c.getString(1) ?: "").contains("VIRTUAL", ignoreCase = true)) } }
            // The tables the full-text search keeps for itself ("hadith_fts_segments") stand or fall with its own.
            names.filterKeys { n -> names.none { (v, virtual) -> virtual && n.startsWith("${v}_") } }.mapValues { (n, virtual) ->
                val columns = d.rawQuery("SELECT * FROM \"$n\" LIMIT 0", null).use { it.columnNames.toSet() }
                Table(columns, if (virtual) 1 else d.rawQuery("SELECT COUNT(*) FROM \"$n\"", null).use { c -> c.moveToNext(); c.getLong(0) })
            }
        }

    /** The new copy must open and have every table and column of the one in use, none of them emptied or cut short by half. */
    override fun opens(context: Context, item: DataItem, file: File): Boolean {
        val now = tables(file(context) ?: return false)
        val new = tables(file)
        return now.isNotEmpty() && now.all { (n, t) -> new[n]?.let { it.columns.containsAll(t.columns) && it.rows >= (t.rows + 1) / 2 } == true }
    }

    override fun put(context: Context, item: DataItem, file: File) = synchronized(this) {
        check(db?.isOpen != true && job?.isActive != true) { "in use" }
        val to = File(dir(context), item.name)
        dir(context).mkdirs()
        if (!file.renameTo(to)) throw IOException("rename")
        DataRefresh.setInUse(context, key, item)
        clearOthers(context, keepOlder = false)
    }
}
