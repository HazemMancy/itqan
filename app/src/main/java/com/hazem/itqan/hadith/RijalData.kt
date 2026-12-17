package com.hazem.itqan.hadith

import android.content.Context
import android.database.Cursor
import com.hazem.itqan.data.SinglePack

/**
 * One entry of Ibn Hajar's Taqrib al-Tahdhib. [text] is the entry as he wrote it; [rank] his verdict in his own words;
 * [level] a coarse grouping of that verdict made by the pack's build, for colour only (1 companion, 2 trustworthy,
 * 3 truthful, 4 acceptable or unknown standing, 5 weak, 6 abandoned or accused, 0 none found); [tabaqa] his generation
 * (1-12, 0 when not given); [books] Ibn Hajar's symbols for the books that narrate from him; [xref] is a cross-reference
 * ("X هو Y") rather than an entry of its own.
 */
data class Narrator(
    val id: Int,
    val num: String,
    val section: String,
    val name: String,
    val text: String,
    val rank: String,
    val level: Int,
    val tabaqa: Int,
    val died: String,
    val books: List<String>,
    val xref: Boolean,
)

/**
 * Narrator biographies: Taqrib al-Tahdhib by Ibn Hajar al-'Asqalani (ed. Muhammad 'Awwama), an optional download built by
 * the workflow "Narrator pack (Taqrib)" (rijal.yml) from the OpenITI corpus (CC BY-NC-SA 4.0); v2 keeps every ruling whole
 * and corrects the slips of the copy listed in rijal_fixes.tsv.
 */
object RijalData {
    /** The pack's file name; the Taqrib's year list (TaqribYears) is made for this one. */
    const val PACK_NAME = "rijal-v2.db"

    val PACK = SinglePack(
        folder = "rijal",
        name = PACK_NAME,
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/rijal-v2/rijal-v2.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/rijal/v2/rijal-v2.db.gz",
        ),
        gzBytes = 913_507L,
        gzSha256 = "9e54d9678bbcf5c90917ace9d9b924664ab762278bbc2c14b5ef63ae8cc7d1d9",
        bytes = 4_603_904L,
        sha256 = "b35f282665912e85e50d1e2baabab3e882e34c226ed145db042fc7073cf8bdf4",
        downloadMb = 1,
        diskMb = 5,
    )

    private const val COLUMNS = "id, num, section, name, text, rank, level, tabaqa, died, books, xref"

    private fun read(c: Cursor) = Narrator(
        id = c.getInt(0), num = c.getString(1) ?: "", section = c.getString(2) ?: "", name = c.getString(3) ?: "",
        text = c.getString(4) ?: "", rank = c.getString(5) ?: "", level = c.getInt(6), tabaqa = c.getInt(7),
        died = c.getString(8) ?: "", books = (c.getString(9) ?: "").split(' ').filter { it.isNotEmpty() }, xref = c.getInt(10) == 1,
    )

    fun narrator(context: Context, id: Int): Narrator? = PACK.database(context)?.rawQuery(
        "SELECT $COLUMNS FROM narrator WHERE id = ?", arrayOf(id.toString()),
    )?.use { c -> if (c.moveToNext()) read(c) else null }

    private fun byMatch(context: Context, match: String): List<Narrator> = PACK.database(context)?.rawQuery(
        "SELECT $COLUMNS FROM narrator WHERE id IN (SELECT docid FROM narrator_fts WHERE narrator_fts MATCH ?) ORDER BY id",
        arrayOf(match),
    )?.use { c -> buildList { while (c.moveToNext()) add(read(c)) } } ?: emptyList()

    /**
     * Narrators whose name holds every word typed (the last may be the start of a word; "ابن" and "بن" are the same, and
     * a word matches with or without "ال"). Names that begin with what was typed come first, then entries before
     * cross-references.
     */
    fun search(context: Context, query: String, limit: Int = 200): Pair<List<Narrator>, Int> {
        val words = NarratorText.normalize(query).split(' ').filter { it.isNotEmpty() }
        val match = NarratorText.match(words) ?: return emptyList<Narrator>() to 0
        val found = byMatch(context, match)
        val sorted = found.sortedWith(compareBy({ !NarratorText.startsWith(it.name, words) }, { it.xref }, { it.id }))
        return sorted.take(limit) to found.size
    }
}

/** Name matching for the narrator pack: must agree with norm_name in .github/scripts/rijal.py. */
object NarratorText {

    /** The hadith normalisation, with "ابن" written "بن" when it is not the first word. */
    fun normalize(s: String): String = HadithText.normalize(s).split(' ').filter { it.isNotEmpty() }
        .mapIndexed { i, w -> if (w == "ابن" && i > 0) "بن" else w }.joinToString(" ")

    private fun bare(w: String) = if (w.startsWith("ال") && w.length > 3) w.substring(2) else w

    /** An FTS query for [words]: each word with or without "ال", the last one as the start of a word. Null if nothing to look for. */
    fun match(words: List<String>): String? {
        val w = words.mapIndexed { i, x -> if (x == "ابن" && i > 0) "بن" else x }
        val terms = w.mapIndexedNotNull { i, x ->
            if (x == "بن" || x.length < 2 || x.any { it == '"' || it == '*' }) return@mapIndexedNotNull null
            val b = bare(x)
            val forms = listOf(b, "ال$b").distinct()
            val star = if (i == w.lastIndex) "*" else ""
            if (forms.size == 1) forms[0] + star else forms.joinToString(" OR ", "(", ")") { it + star }
        }
        return terms.joinToString(" ").ifBlank { null }
    }

    /** Whether [name] begins with [words] (ignoring "ال"; the last word may be the start of his). */
    fun startsWith(name: String, words: List<String>): Boolean {
        val want = normalize(words.joinToString(" ")).split(' ').filter { it.isNotEmpty() }.map(::bare)
        val have = normalize(name).split(' ').filter { it.isNotEmpty() }.map(::bare)
        if (want.isEmpty() || have.size < want.size) return false
        for (i in want.indices) {
            if (i == want.lastIndex) { if (!have[i].startsWith(want[i])) return false }
            else if (have[i] != want[i]) return false
        }
        return true
    }
}
