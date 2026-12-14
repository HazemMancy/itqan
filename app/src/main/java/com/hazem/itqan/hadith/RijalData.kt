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

/** One name in a chain and the Taqrib entries that may be him, best first; [sure] when one stands out. */
data class IsnadLink(val name: String, val candidates: List<Narrator>, val total: Int, val sure: Boolean)

/**
 * Narrator biographies: Taqrib al-Tahdhib by Ibn Hajar al-'Asqalani (ed. Muhammad 'Awwama), an optional download built by
 * the workflow "Hadith and narrator packs" from the OpenITI corpus (CC BY-NC-SA 4.0).
 */
object RijalData {
    val PACK = SinglePack(
        folder = "rijal",
        name = "rijal-v1.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/rijal-v1/rijal-v1.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/rijal/v1/rijal-v1.db.gz",
        ),
        gzBytes = 917_661L,
        gzSha256 = "9d5fe4626ac88813b1a62502191acba56670296de027a82d60fd58e4d3b4a6cd",
        bytes = 4_603_904L,
        sha256 = "2e66c2bb8807946a27d84cdda7b2713b6082107d96c0da65a1e1608f0fda127b",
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

    /**
     * The Taqrib entries that may be the narrators named in [hadith]'s chain, in the chain's order. Each name is looked up
     * by its words; names that begin with them count, those that the hadith's book narrates from (by Ibn Hajar's symbols)
     * come first, and along the chain the generations should go down (a narrator is of an older or the same generation
     * as the one who narrates from him). This is a suggestion made by the app, never a ruling.
     */
    fun chain(context: Context, hadith: Hadith, bookKey: String): List<IsnadLink> {
        val names = NarratorText.isnad(hadith.text)
        val symbol = NarratorText.BOOK_SYMBOL[bookKey]
        val out = ArrayList<IsnadLink>()
        var prev = 99
        names.forEachIndexed { i, words ->
            val last = i == names.lastIndex
            var scored = candidates(context, words, symbol, last, prev, null)
            // "الحميدي عبد الله بن الزبير": a nisba before the name only finds the cross-reference, so look up the
            // name without it too, preferring entries that carry the nisba.
            if (scored.all { it.first.xref } && words.size >= 3 && words[0].startsWith("ال")) {
                val again = candidates(context, words.drop(1), symbol, last, prev, words[0])
                if (again.isNotEmpty()) scored = again
            }
            if (scored.isEmpty()) return@forEachIndexed
            val top = scored.first().second
            val best = scored.filter { it.second == top }.map { it.first }
            val sure = best.size == 1
            if (sure && best[0].tabaqa > 0) prev = best[0].tabaqa
            out.add(IsnadLink(words.joinToString(" "), best.take(4), best.size, sure))
        }
        return out
    }

    private fun candidates(
        context: Context, words: List<String>, symbol: String?, last: Boolean, prev: Int, nisba: String?,
    ): List<Pair<Narrator, Int>> {
        val match = NarratorText.match(words) ?: return emptyList()
        val tag = nisba?.let { NarratorText.normalize(it).removePrefix("ال") }
        return byMatch(context, match)
            .filter { NarratorText.follows(it.name, words) }
            .map { n ->
                var s = 0
                if (NarratorText.startsWith(n.name, words)) s += 1
                if (tag != null && NarratorText.normalize(n.name).contains(tag)) s += 1
                if (symbol != null && NarratorText.narratesIn(n.books, symbol)) s += 2
                if (n.xref) s -= 4
                if (last && (n.level == 1 || (n.tabaqa == 0 && n.rank.isEmpty()))) s += 2
                if (n.tabaqa > 0 && prev != 99 && n.tabaqa > prev) s -= 3
                n to s
            }
            .sortedWith(compareBy({ -it.second }, { it.first.id }))
    }
}

/** Name matching for the narrator pack: must agree with norm_name in .github/scripts/rijal.py. */
object NarratorText {
    /** Ibn Hajar's symbol for each book of the first pack, as he uses them in the Taqrib. */
    val BOOK_SYMBOL = mapOf("bukhari" to "خ", "muslim" to "م", "abudawud" to "د", "tirmidhi" to "ت", "nasai" to "س", "ibnmajah" to "ق")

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

    /**
     * Whether [name] has [words] in order: the first word first, the others later in the name with anything between
     * them ("يحيى بن سعيد الأنصاري" is "يحيى بن سعيد بن قيس الأنصاري"), ignoring "ال"; the last may be the start of a word.
     */
    fun follows(name: String, words: List<String>): Boolean {
        val want = normalize(words.joinToString(" ")).split(' ').filter { it.isNotEmpty() }.map(::bare)
        val have = normalize(name).split(' ').filter { it.isNotEmpty() }.map(::bare)
        if (want.isEmpty() || have.isEmpty()) return false
        if (want.size == 1) return have[0].startsWith(want[0])
        if (have[0] != want[0]) return false
        var j = 1
        for (k in 1 until want.size) {
            val lastWord = k == want.lastIndex
            while (j < have.size && !(if (lastWord) have[j].startsWith(want[k]) else have[j] == want[k])) j++
            if (j >= have.size) return false
            j++
        }
        return true
    }

    /** Whether a narrator with Ibn Hajar's [books] symbols narrates in the book with [symbol]. */
    fun narratesIn(books: List<String>, symbol: String): Boolean =
        symbol in books || "ع" in books || ("4" in books && symbol in setOf("د", "ت", "س", "ق"))

    private val LINKS = ("حدثنا حدثني حدثناه حدثنيه اخبرنا اخبرني اخبرناه انبانا انباني نبانا ثنا نا انا عن سمعت سمع سمعا " +
        "قال قالت قالا قالوا يقول تقول يحدث انه انها ان حدثه اخبره اخبرهم حدثهم ح يذكر يخبر يرفعه رفعه").split(' ').toSet()
    private val CUT = setOf("رضي", "جميعا", "يعني", "المعني", "بهذا", "مثله", "نحوه", "كلاهما", "كلهم", "واللفظ", "وهذا")
    private val PROPHET = Regex("رسول الله|النبي|نبي الله")

    /**
     * The names in a hadith's chain, in order (each a list of normalised words): the text before the first mention of
     * the Prophet ﷺ (or its first forty words), cut at the words of transmission.
     */
    fun isnad(text: String): List<List<String>> {
        var t = HadithText.normalize(text)
        val m = PROPHET.find(t)
        t = if (m != null) t.substring(0, m.range.first) else t.split(' ').take(40).joinToString(" ")
        val chunks = ArrayList<List<String>>()
        var cur = ArrayList<String>()
        for (w in t.split(' ')) {
            if (w.isEmpty()) continue
            if (w in LINKS || (w.startsWith("و") && w.substring(1) in LINKS)) {
                if (cur.isNotEmpty()) chunks.add(cur)
                cur = ArrayList()
            } else {
                cur.add(w)
            }
        }
        if (cur.isNotEmpty()) chunks.add(cur)
        return chunks.mapNotNull { c ->
            val cut = c.indexOfFirst { it in CUT }
            val w = if (cut >= 0) c.subList(0, cut) else c
            w.takeIf { it.isNotEmpty() && it.size <= 7 }
        }
    }
}
