package com.hazem.itqan.mushaf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The line-by-line layout of the King Fahd Glorious Quran Printing Complex's Hafs Mushaf (15 lines on each of 604
 * pages), as in the printed copy, built by .github/scripts/hafs_layout.py from the Complex's own Word file "UthmanicHafs
 * v22" (every page and line), checked against its developer data (the page and line where every ayah starts), and
 * kept in `assets/mushaf/layout.txt`, one page after another:
 *
 * - `P<n>` starts page n, then 15 lines follow;
 * - `S <surah>` is a surah title, `B` the basmala, `E` an empty line;
 * - `T` (justified) or `C` (centered) is a line of text: words as `surah:ayah:kind:text`, where kind `w` is a word and
 *   `m` an ayah-end marker (its number, which the Complex's Hafs font draws as the ayah-end rosette), and text is the
 *   Complex's own text of the word (`~` stands for a space, after ۞).
 *
 * Riwaya Mushafs ([RiwayatData]) use the same format, with the surah title and basmala written out.
 */
object MushafLayout {
    const val LINES = 15
    const val PAGE_COUNT = 604
    private const val ASSET = "mushaf/layout.txt"

    /**
     * A word of the page, in the Complex's text. [first]..[last] are the words of the app's reading text ([com.hazem.itqan
     * .data.Quran]'s words, numbered from 1 in the ayah) that it stands for: one word nearly always, two where the Mushaf
     * writes them as one ([JOINED]). Both are 0 on an ayah-end marker.
     */
    class Word(val surah: Int, val ayah: Int, val marker: Boolean, val glyph: String, val first: Int = 0, val last: Int = 0) {
        /** True when this word stands for text word [n] of its ayah. */
        fun covers(n: Int) = n in first..last && !marker
    }

    /**
     * Where one word of the Complex's Mushaf stands for two of the reading text, by its place in the ayah: 15:7 لَّوۡمَا
     * (لَّوْ مَا), 27:20 مَالِيَ (مَا لِىَ), 36:22 وَمَالِيَ (وَمَا لِىَ). Every other ayah has the same words in both.
     */
    val JOINED = mapOf((15 to 7) to 1, (27 to 20) to 4, (36 to 22) to 1)

    sealed interface Line {
        /** A surah title; [text] is its title as written in a riwaya Mushaf (null in the Hafs pages, drawn by glyph). */
        data class SurahTitle(val surah: Int, val text: String? = null) : Line
        data object Basmala : Line
        /** The basmala as written in a riwaya Mushaf, drawn in that Mushaf's own font. */
        class RiwayaBasmala(val text: String) : Line
        data object Empty : Line
        class Text(val centered: Boolean, val words: List<Word>) : Line
    }

    class Page(val number: Int, val lines: List<Line>)

    /** Parses the whole layout file into its 604 pages. */
    fun parse(text: String): List<Page> {
        val pages = ArrayList<Page>(604)
        var number = 0
        var lines = ArrayList<Line>(LINES)
        var ayahKey = 0
        var inAyah = 0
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
                'S' -> {
                    val rest = raw.substring(2).trim()
                    val cut = rest.indexOf(' ')
                    lines += if (cut < 0) Line.SurahTitle(rest.toInt())
                    else Line.SurahTitle(rest.substring(0, cut).toInt(), rest.substring(cut + 1).trim())
                }
                'B' -> lines += if (raw.length > 2 && raw.substring(2).isNotBlank()) Line.RiwayaBasmala(raw.substring(2).trim()) else Line.Basmala
                'E' -> lines += Line.Empty
                'T', 'C' -> lines += Line.Text(
                    centered = raw[0] == 'C',
                    words = raw.substring(2).split(' ').filter { it.isNotEmpty() }.map { token ->
                        val parts = token.split(':', limit = 4)
                        val surah = parts[0].toInt()
                        val ayah = parts[1].toInt()
                        val marker = parts[2] == "m"
                        if (surah * 1000 + ayah != ayahKey) {
                            ayahKey = surah * 1000 + ayah
                            inAyah = 0
                        }
                        if (marker) {
                            Word(surah, ayah, true, parts[3].replace('~', ' '))
                        } else {
                            inAyah++
                            val merged = JOINED[surah to ayah]
                            val first = if (merged != null && inAyah > merged) inAyah + 1 else inAyah
                            val last = if (merged == inAyah) first + 1 else first
                            Word(surah, ayah, false, parts[3].replace('~', ' '), first, last)
                        }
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
