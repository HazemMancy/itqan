package com.hazem.itqan.drive

import android.content.Context
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.adhkar.DhikrLog
import com.hazem.itqan.adhkar.DhikrStats
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.hadith.HadithPrefs
import com.hazem.itqan.salah.SalahAlarms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Everything of the reader's in one text, the same for the backup file and for Google Drive, and the way back from it.
 * What is on the phone is always kept first, so a restore can be undone.
 */
object Backups {
    private const val BEFORE = "before-restore.json"

    suspend fun text(context: Context): String {
        val dhikr = DhikrStats.toJson(DhikrLog.snapshot(context))
        return Store.backup(Store.get(context).current, BuildConfig.VERSION_NAME, HadithPrefs.export(context), dhikr)
    }

    fun summary(d: AppData, today: Long = Store.today()): BackupSummary = BackupSummary(
        memorized = d.portions.values.count { it.stage == Stage.REVIEW },
        khatma = d.awrad.reading?.takeIf { it.endDay != null }?.let { Reading.today(it, d.awrad.pages, today).totalRead } ?: 0,
        tasks = d.awrad.tasks.size,
        days = d.recitedDays.size,
    )

    /** Puts [text] in place of what is on the phone. False, with nothing changed, when it isn't a backup of Itqan. */
    suspend fun restore(context: Context, text: String, keepUndo: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val store = Store.get(context)
        val d = Store.restore(text, store.current) ?: return@withContext false
        if (keepUndo) {
            val now = text(context)
            val tmp = File(context.filesDir, "$BEFORE.tmp")
            tmp.writeText(now)
            if (!tmp.renameTo(File(context.filesDir, BEFORE))) return@withContext false
        }
        store.replaceAll(d)
        HadithPrefs.import(context, Store.hadithPart(text))
        // A file from before 1.9.8 has no dhikr part: the counts on this phone then stay as they are.
        DhikrStats.fromJson(Store.dhikrPart(text))?.let { DhikrLog.replaceAll(context, it) }
        SalahAlarms.schedule(context)
        true
    }

    /** When there is something to go back to after a restore: the time it was kept. */
    fun undoable(context: Context): Long? = File(context.filesDir, BEFORE).takeIf { it.exists() }?.lastModified()

    suspend fun undo(context: Context): Boolean {
        val f = File(context.filesDir, BEFORE)
        val ok = f.exists() && restore(context, withContext(Dispatchers.IO) { f.readText() }, keepUndo = false)
        if (ok) f.delete()
        return ok
    }
}
