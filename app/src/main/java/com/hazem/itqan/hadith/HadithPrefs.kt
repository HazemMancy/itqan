package com.hazem.itqan.hadith

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Where the reader stopped in a book. */
data class LastRead(val book: Int, val section: Int, val id: Int)

/**
 * The reader's hadith bookmarks (newest first), where they last read, and their own notes on hadiths and narrators;
 * kept on the phone apart from the hadith data, and saved in the backup file.
 */
object HadithPrefs {
    private const val FILE = "hadith"
    private const val NOTES = "hadith_notes"
    private val _bookmarks = MutableStateFlow<List<Int>>(emptyList())
    val bookmarks: StateFlow<List<Int>> = _bookmarks.asStateFlow()
    private val _lastRead = MutableStateFlow<LastRead?>(null)
    val lastRead: StateFlow<LastRead?> = _lastRead.asStateFlow()
    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _bookmarks.value = p.getString("bookmarks", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        _lastRead.value = p.getString("last", null)?.split(',')?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 3 }?.let { LastRead(it[0], it[1], it[2]) }
        loaded = true
    }

    fun toggle(context: Context, id: Int) {
        load(context)
        val now = _bookmarks.value
        _bookmarks.value = if (id in now) now - id else listOf(id) + now
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("bookmarks", _bookmarks.value.joinToString(",")).apply()
    }

    fun read(context: Context, at: LastRead) {
        if (_lastRead.value == at) return
        _lastRead.value = at
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("last", "${at.book},${at.section},${at.id}").apply()
    }

    /** The reader's note on a hadith ("h<id>") or a narrator ("n<id>"), "" when none. */
    fun note(context: Context, key: String): String =
        context.applicationContext.getSharedPreferences(NOTES, Context.MODE_PRIVATE).getString(key, "").orEmpty()

    fun setNote(context: Context, key: String, text: String) {
        val e = context.applicationContext.getSharedPreferences(NOTES, Context.MODE_PRIVATE).edit()
        if (text.isBlank()) e.remove(key) else e.putString(key, text)
        e.apply()
    }

    /** Bookmarks and notes, for the backup file. */
    fun export(context: Context): JSONObject {
        load(context)
        val notes = JSONObject()
        context.applicationContext.getSharedPreferences(NOTES, Context.MODE_PRIVATE).all.forEach { (k, v) -> if (v is String) notes.put(k, v) }
        return JSONObject().put("bookmarks", _bookmarks.value.joinToString(",")).put("notes", notes)
    }

    /** Puts back what [export] saved (from a backup file), replacing the bookmarks and notes on the phone. */
    fun import(context: Context, o: JSONObject?) {
        if (o == null) return
        val app = context.applicationContext
        val marks = o.optString("bookmarks", "").split(',').mapNotNull { it.toIntOrNull() }
        _bookmarks.value = marks
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("bookmarks", marks.joinToString(",")).apply()
        val e = app.getSharedPreferences(NOTES, Context.MODE_PRIVATE).edit().clear()
        o.optJSONObject("notes")?.let { n -> n.keys().forEach { k -> n.optString(k).takeIf { it.isNotBlank() }?.let { e.putString(k, it) } } }
        e.apply()
    }
}
