package com.hazem.itqan.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The text of an ayah to copy or share: its words with their full tashkeel, as [Quran] has them, with the Mushaf's pause
 * marks (waqf signs and the sajda sign) put back after the words they follow. The marks come from
 * assets/quran/waqf.txt (built by .github/scripts/waqf.py, only for ayahs whose words match the app's exactly), so the
 * words themselves are never changed.
 */
object AyahText {
    @Volatile private var marks: Map<Long, Map<Int, String>>? = null

    private fun key(surah: Int, ayah: Int) = surah.toLong() * 1000 + ayah

    suspend fun load(context: Context): Map<Long, Map<Int, String>> = marks ?: withContext(Dispatchers.IO) {
        val m = HashMap<Long, HashMap<Int, String>>()
        runCatching {
            context.assets.open("quran/waqf.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val p = line.split('|')
                    if (p.size == 4) {
                        val at = m.getOrPut(key(p[0].toInt(), p[1].toInt())) { HashMap() }
                        at[p[2].toInt()] = (at[p[2].toInt()]?.plus(" ") ?: "") + p[3]
                    }
                }
            }
        }
        m.also { marks = it }
    }

    /** The pause marks of one ayah, by word number (from 1), or null when it has none. */
    fun marksOf(marks: Map<Long, Map<Int, String>>, surah: Int, ayah: Int): Map<Int, String>? = marks[key(surah, ayah)]

    /** The ayah's words, each followed by its pause mark if it has one. */
    fun text(ayah: Ayah, marks: Map<Long, Map<Int, String>>): String {
        val at = marks[key(ayah.surah, ayah.number)] ?: return ayah.text
        return buildString {
            ayah.words.forEachIndexed { i, w ->
                if (i > 0) append(' ')
                append(w)
                at[i + 1]?.let { append(' ').append(it) }
            }
        }
    }

    /** The ayah's number between the ayah-end brackets, in Arabic-Indic digits as in the Mushaf: ﴿١٢﴾. */
    fun number(n: Int): String = "﴿" + n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("") + "﴾"
}
