package com.hazem.itqan.mutun

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * The three qira'at poems, read from the app's assets (assets/mutun/*.tsv). Those files are built by
 * .github/scripts/mutun.py from the sources kept whole on the resources branch (mutun/v1/): ash-Shatibiyya in
 * Dr. Ayman Suwaid's edition, and al-Durra and Tayyibat al-Nashr checked bayt by bayt against al-Zu'bi's print.
 */
object Mutun {
    enum class Book(val file: String) { SHATIBIYYA("shatibiyya"), DURRA("durra"), TAIBA("taiba") }

    sealed class Item {
        /** A chapter title (the Shatibiyya file carries them). */
        data class Heading(val text: String) : Item()

        /**
         * One bayt. [sadr] and [ajuz] keep the print's colour tags: {q}..{/q} for Quranic words (blue) and {r}..{/r}
         * for rumuz and readers' names (red). [open] is a spot the proofreader left unsettled; [note] is the print's
         * footnote on this bayt, if any.
         */
        data class Bayt(val n: Int, val sadr: String, val ajuz: String, val open: Boolean, val note: String) : Item()
    }

    private val cache = ConcurrentHashMap<Book, List<Item>>()

    fun load(context: Context, book: Book): List<Item> = cache.getOrPut(book) {
        context.assets.open("mutun/${book.file}.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.mapNotNull { line ->
                val f = line.split('\t')
                when (f[0]) {
                    "H" -> Item.Heading(f[1])
                    "B" -> Item.Bayt(f[1].toInt(), f[2], f[3], f[4] == "1", f.getOrElse(5) { "" })
                    else -> null
                }
            }.toList()
        }
    }

    /** The text without its colour tags, for copying. */
    fun plain(s: String): String = s.replace(TAGS, "")

    /** The runs of a half-bayt with their colour: 'q' blue, 'r' red, ' ' plain. */
    fun runs(s: String): List<Pair<Char, String>> {
        val out = ArrayList<Pair<Char, String>>()
        var i = 0
        var kind = ' '
        val buf = StringBuilder()
        while (i < s.length) {
            val tag = TAG_LIST.firstOrNull { s.startsWith(it, i) }
            if (tag != null) {
                if (buf.isNotEmpty()) { out += kind to buf.toString(); buf.clear() }
                kind = if (tag.startsWith("{/")) ' ' else tag[1]
                i += tag.length
            } else {
                buf.append(s[i]); i++
            }
        }
        if (buf.isNotEmpty()) out += kind to buf.toString()
        return out
    }

    private val TAGS = Regex("""\{/?[qr]\}""")
    private val TAG_LIST = listOf("{q}", "{/q}", "{r}", "{/r}")
}
