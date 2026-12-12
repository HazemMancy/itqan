package com.hazem.itqan.mushaf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The line-by-line layout of the 1421 H Madinah Mushaf (King Fahd Glorious Quran Printing Complex, Hafs, 15 lines on
 * each of 604 pages), as in the printed copy. Built from the KFGQPC/QUL layout exported by manaf/KFGQPC-Madinah-Mushaf
 * and kept in `assets/mushaf/layout.txt`, one page after another:
 *
 * - `P<n>` starts page n, then 15 lines follow;
 * - `S <surah>` is a surah title, `B` the basmala, `E` an empty line;
 * - `T` (justified) or `C` (centered) is a line of text: words as `surah:ayah:kind:glyph`, where kind `w` is a word and
 *   `m` an ayah-end marker, and glyph is the word's code in that page's KFGQPC QCF v2 font (`~` stands for a space).
 */
object MushafLayout {
    const val LINES = 15
    const val PAGE_COUNT = 604
    private const val ASSET = "mushaf/layout.txt"

    class Word(val surah: Int, val ayah: Int, val marker: Boolean, val glyph: String)

    sealed interface Line {
        data class SurahTitle(val surah: Int) : Line
        data object Basmala : Line
        data object Empty : Line
        class Text(val centered: Boolean, val words: List<Word>) : Line
    }

    class Page(val number: Int, val lines: List<Line>)

    /** Parses the whole layout file into its 604 pages. */
    fun parse(text: String): List<Page> {
        val pages = ArrayList<Page>(604)
        var number = 0
        var lines = ArrayList<Line>(LINES)
        fun close() {
            if (number > 0) {
                require(lines.size == LINES) { "Page $number has ${lines.size} lines" }
                pages += Page(number, lines)
            }
        }
        for (raw in text.lineSequence()) {
            if (raw.isEmpty()) continue
            when (raw[0]) {
                'P' -> {
                    close()
                    number = raw.substring(1).toInt()
                    lines = ArrayList(LINES)
                }
                'S' -> lines += Line.SurahTitle(raw.substring(2).trim().toInt())
                'B' -> lines += Line.Basmala
                'E' -> lines += Line.Empty
                'T', 'C' -> lines += Line.Text(
                    centered = raw[0] == 'C',
                    words = raw.substring(2).split(' ').filter { it.isNotEmpty() }.map { token ->
                        val parts = token.split(':', limit = 4)
                        Word(parts[0].toInt(), parts[1].toInt(), parts[2] == "m", parts[3].replace('~', ' '))
                    },
                )
                else -> error("Bad layout line: $raw")
            }
        }
        close()
        return pages
    }

    @Volatile private var cache: List<Page>? = null
    private val lock = Mutex()

    /** The 604 pages, read from the app's assets once. */
    suspend fun pages(context: Context): List<Page> {
        cache?.let { return it }
        return lock.withLock {
            cache ?: withContext(Dispatchers.IO) {
                parse(context.applicationContext.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
            }.also { cache = it }
        }
    }

    /** Already-read pages, or null before [pages] has run. */
    fun loaded(): List<Page>? = cache

    /** The code of a surah's name in the QCF2BSML font (KFGQPC): the names sit at 0x5D..0xF1 with three gaps. */
    fun surahNameGlyph(surah: Int): Char = when (surah) {
        in 1..35 -> (0x5D + surah - 1).toChar() // 0x5D..0x7F
        in 36..47 -> (0xA1 + surah - 36).toChar() // 0xA1..0xAC
        in 48..56 -> (0xAE + surah - 48).toChar() // 0xAE..0xB6
        in 57..114 -> (0xB8 + surah - 57).toChar() // 0xB8..0xF1
        else -> throw IllegalArgumentException("surah $surah")
    }

    /** The ornamented frame of a surah title in the QCF2BSML font. */
    const val TITLE_FRAME = 'ò'

    /** The basmala's four words in the QCF2BSML font, in reading order (right to left). */
    val BASMALA = charArrayOf('*', '+', ',', '-')
}
