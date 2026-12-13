package com.hazem.itqan.hadith

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the reader stopped in a book. */
data class LastRead(val book: Int, val section: Int, val id: Int)

/** The reader's hadith bookmarks (newest first) and where they last read; kept on the phone apart from the hadith data. */
object HadithPrefs {
    private const val FILE = "hadith"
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
}
