package com.hazem.itqan.hadith

import android.content.Context
import com.hazem.itqan.data.SinglePack

/**
 * One name of a hadith's chain whose narrator is settled by al-Mizzi's Tahdhib al-Kamal: [pos] its place in the chain
 * (from 0), [at] and [len] its words in the hadith's text (as [HadithText.words] counts them), [lead] when its first word
 * carries the "و" of "and" ("وعفان"), [kamal] al-Mizzi's entry, [name] the name as al-Mizzi heads it, [narrator] the
 * Taqrib entry of the same narrator when the two books are matched (null otherwise).
 */
data class ChainName(
    val pos: Int,
    val at: Int,
    val len: Int,
    val lead: Boolean,
    val kamal: Int,
    val name: String,
    val narrator: Int?,
)

/** A narrator's entry in al-Mizzi's Tahdhib al-Kamal: [num] its number in the edition (0 when none), [syms] the books. */
data class KamalEntry(val id: Int, val num: Int, val name: String, val syms: List<String>, val narrator: Int?, val text: String)

/**
 * The narrators of each chain, as al-Mizzi's Tahdhib al-Kamal settles them: a name is linked only when he and the
 * narrator next to him in the chain list each other among their teachers and students, in this book, and no other
 * narrator of that name does. Every other name stays plain. An optional download built by the workflow "Narrator links
 * pack" (.github/scripts/isnad.py) and kept in our repository.
 */
object IsnadData {
    val PACK = SinglePack(
        folder = "isnad",
        name = "isnad-v7.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/isnad-v7/isnad-v7.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/isnad/v7/isnad-v7.db.gz",
        ),
        gzBytes = 7_612_091L,
        gzSha256 = "2eac26b655cdace2840951df6b64fe450c55653a8bbf8d3a55578577427af5e9",
        bytes = 31_518_720L,
        sha256 = "b6b20b8246011286511157220d47a4737010b0ed926e84ca262155898f54381b",
        downloadMb = 8,
        diskMb = 31,
    )

    /** The settled names of [hadithId]'s chain, in order. Empty while the pack isn't on the phone. Off the main thread. */
    fun chain(context: Context, hadithId: Int): List<ChainName> = PACK.database(context)?.rawQuery(
        "SELECT l.pos, l.at, l.len, l.lead, l.kamal, k.name, k.narrator FROM link l JOIN kamal k ON k.id = l.kamal " +
            "WHERE l.hadith = ? ORDER BY l.pos",
        arrayOf(hadithId.toString()),
    )?.use { c ->
        buildList {
            while (c.moveToNext()) add(
                ChainName(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3) == 1, c.getInt(4), c.getString(5) ?: "",
                    if (c.isNull(6)) null else c.getInt(6)),
            )
        }
    } ?: emptyList()

    /** How many names were read in [hadithId]'s chain (0 when none, or while the pack isn't on the phone). */
    fun names(context: Context, hadithId: Int): Int = PACK.database(context)?.rawQuery(
        "SELECT names FROM chain WHERE hadith = ?", arrayOf(hadithId.toString()),
    )?.use { c -> if (c.moveToNext()) c.getInt(0) else 0 } ?: 0

    /**
     * The companion (or whoever the chain ends with) of [hadithId]: al-Mizzi's entry of its last name, when that name is
     * settled; null otherwise.
     */
    fun last(context: Context, hadithId: Int): Int? {
        val n = names(context, hadithId)
        if (n == 0) return null
        return chain(context, hadithId).lastOrNull()?.takeIf { it.pos == n - 1 }?.kamal
    }

    fun entry(context: Context, id: Int): KamalEntry? = PACK.database(context)?.rawQuery(
        "SELECT id, num, name, syms, narrator, text FROM kamal WHERE id = ?", arrayOf(id.toString()),
    )?.use { c -> if (c.moveToNext()) read(c) else null }

    /** al-Mizzi's entry for the Taqrib narrator [narratorId], when the two books are matched. */
    fun forNarrator(context: Context, narratorId: Int): KamalEntry? = PACK.database(context)?.rawQuery(
        "SELECT id, num, name, syms, narrator, text FROM kamal WHERE narrator = ? LIMIT 1", arrayOf(narratorId.toString()),
    )?.use { c -> if (c.moveToNext()) read(c) else null }

    private fun read(c: android.database.Cursor) = KamalEntry(
        c.getInt(0), c.getInt(1), c.getString(2) ?: "", (c.getString(3) ?: "").split(' ').filter { it.isNotEmpty() },
        if (c.isNull(4)) null else c.getInt(4), c.getString(5) ?: "",
    )

    /**
     * Where each settled name stands in [text] (with its tashkeel), as a range for colouring, in the chain's order. A
     * name whose words don't fit the text is left out.
     */
    fun spans(text: String, names: List<ChainName>): List<Pair<IntRange, ChainName>> {
        val words = HadithText.words(text)
        return names.mapNotNull { n ->
            if (n.len < 1 || n.at < 0 || n.at + n.len > words.size) return@mapNotNull null
            var start = words[n.at].start
            if (n.lead && text.getOrNull(start) == 'و') {
                start++
                while (start < text.length && HadithText.isMark(text[start])) start++
            }
            val end = words[n.at + n.len - 1].end
            if (start >= end) null else (start until end) to n
        }
    }
}
