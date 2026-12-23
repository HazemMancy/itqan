package com.hazem.itqan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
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
 * app's files, its own download state, and a read-only database once it is on the phone. Deleting it touches nothing else.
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
) {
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

    private fun dir(context: Context) = File(context.applicationContext.filesDir, folder)
    private fun dbFile(context: Context) = File(dir(context), name)
    private fun gzPart(context: Context) = File(dir(context), "$name.gz.part")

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
        val f = dbFile(context)
        val here = f.isFile && f.length() == bytes
        clearOthers(context, keepOlder = !here)
        _state.value = if (here) State.Ready
        else if (_state.value is State.Failed) _state.value else State.Missing
    }

    /** Removes the files that aren't this version's; [keepOlder] leaves an older database, the sign that the reader had one. */
    private fun clearOthers(context: Context, keepOlder: Boolean) {
        val others = dir(context).listFiles()?.filter { it.name != name && it.name != gzPart(context).name }.orEmpty()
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
                PackDownload(mirrors, gzBytes, gzSha256, bytes, sha256).run(
                    gzPart(context), dbFile(context),
                    progress = { _state.value = State.Downloading(it) },
                    unpacking = { _state.value = State.Downloading(1f, unpacking = true) },
                )
                clearOthers(context, keepOlder = false)
                _state.value = State.Ready
            } catch (e: Throwable) {
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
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
                dir(context).listFiles()?.forEach { it.delete() }
            }
            _state.value = State.Missing
        }
    }

    /** The database, or null while the pack isn't on the phone. Call off the main thread. */
    fun database(context: Context): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        return synchronized(this) {
            db?.takeIf { it.isOpen } ?: run {
                val f = dbFile(context)
                if (!f.isFile || f.length() != bytes) null
                else SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
                    .also { db = it }
            }
        }
    }
}
