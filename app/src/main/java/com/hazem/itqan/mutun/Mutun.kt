package com.hazem.itqan.mutun

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * The three qira'at poems, read from the app's assets (one .tsv per poem in assets/mutun). Those files are built by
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
        com.hazem.itqan.data.DataFiles.open(context, "mutun/${book.file}.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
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

    private val links = ConcurrentHashMap<String, Map<Long, IntArray>>()

    /**
     * The Shatibiyya bayts that mention a coloured word of riwaya [riwaya], keyed by [RiwayatData.diffKey]. Read from
     * assets/mutun/shatibiyya_links.tsv, which lists only links that Ibn al-Qasih's commentary Siraj al-Qari settles
     * (the commentary cites the ayah and the word and names this reader, and the bayt quotes the word), each checked by
     * hand; the commentary is kept whole on the resources branch (sources/openiti) with the review (mutun/v1/links).
     */
    fun bayts(context: Context, riwaya: String): Map<Long, IntArray> = links.getOrPut(riwaya) {
        val out = HashMap<Long, IntArray>()
        context.assets.open("mutun/shatibiyya_links.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.startsWith("#")) continue
                val f = line.split('\t')
                if (f.size < 3 || f[0] != riwaya) continue
                val k = f[1].split(':').map { it.toInt() }
                out[com.hazem.itqan.mushaf.RiwayatData.diffKey(k[0], k[1], k[2])] = f[2].split(',').map { it.toInt() }.toIntArray()
            }
        }
        out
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

    /**
     * The bayts of [items] whose text holds every word of [query], as written without vowels: harakat, shadda, sukun,
     * tanween, small letters and tatweel are left out on both sides, and the forms of alif (أ إ آ ٱ), of ya (ى), of
     * ta marbuta (ة) and the seats of hamza are read as one, so "ابدلا" finds "أَبْدَلَا".
     */
    fun search(items: List<Item>, query: String): List<Item.Bayt> {
        val words = searchForm(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return items.filterIsInstance<Item.Bayt>().filter { b ->
            val t = searchForm(plain(b.sadr) + " " + plain(b.ajuz))
            words.all { t.contains(it) }
        }
    }

    /** [s] in the bare form that [search] compares. */
    fun searchForm(s: String): String {
        val out = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                in '\u064B'..'\u065F', '\u0670', in '\u06D6'..'\u06ED', '\u0640', '\u200C', '\u200D', '\u200F' -> {}
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> out.append('ا')
                'ى', 'ے', 'ئ' -> out.append('ي')
                'ؤ' -> out.append('و')
                'ة' -> out.append('ه')
                'ء' -> {}
                ' ', '\t', '\n', '\u00A0', '.', '،', ':', '(', ')', '«', '»', '-', '؛', '!', '؟' -> if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
                else -> out.append(c)
            }
        }
        return out.toString().trim()
    }

    private val TAGS = Regex("""\{/?[qr]\}""")
    private val TAG_LIST = listOf("{q}", "{/q}", "{r}", "{/r}")
}
