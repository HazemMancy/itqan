package com.hazem.itqan

import com.hazem.itqan.adhkar.Adhkar
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every passage of the Quran in the adhkar, held against the app's own Hafs text (the King Fahd Complex's), letter by
 * letter and mark by mark. The adhkar are in ordinary spelling and the Mushaf in the Uthmani rasm, so each word is read into
 * its consonants with their marks, and its long vowels; what differs in spelling alone is allowed by name ([noAlif]).
 * The passages are listed in tools/adhkar/quran-passages.tsv, and one that isn't listed fails the test too.
 */
class AdhkarQuranTest {
    private class Sound(val letter: Char, var haraka: String?, var shadda: Boolean) {
        override fun toString() = "$letter${haraka ?: ""}${if (shadda) "w" else ""}"
    }

    private val letter = Regex("[\u0621-\u063A\u0641-\u064A\u0671]")
    private val marks = mapOf(
        '\u064E' to "a", '\u064F' to "u", '\u0650' to "i", '\u0652' to "-", '\u06E1' to "-",
        '\u064B' to "an", '\u064C' to "un", '\u064D' to "in", '\u0657' to "an", '\u065E' to "un", '\u0656' to "in",
    )

    private fun words(text: String) = Regex("[\u0621-\u065F\u0670\u0671\u06D6-\u06ED]+")
        // «يا أيها» is one word in the Mushaf.
        .findAll(text.replace(Regex("(ي\u064Eا) (?=أ\u064Eي[\u0651\u064F]+ه)"), "$1"))
        .map { it.value }.filter { letter.containsMatchIn(it) }.toList()

    /** The word without what is only a way of writing: the madd sign, the line under a hamza, a mark typed on a long alif. */
    private fun plain(word: String) = word
        .replace(Regex("[\u0640~]([\u064B-\u0653]*)\u0654"), "ء$1").replace("\u0640", "").replace("أ\u0653", "آ").replace("\u0653", "")
        .replace(Regex("\u064Eآ(?=[ءأإئؤ]|$)"), "\u064Eا")
        .replace(Regex("ٱل(?=\u0651?\u064E\u0651?ي\u06E1ل)"), "ٱلل")
        .replace(Regex("أ\u064Fو[\u0652\u06E1](?=ل)"), "أ\u064Fو")
        .replace(Regex("وا\u0652?$"), "و")
        .replace(Regex("([\u0621-\u064A])([اى])([\u064B-\u064E\u0651]+)"), "$1$3$2")

    private fun sounds(word: String): List<Sound> {
        val out = ArrayList<Sound>()
        val w = plain(word)
        var i = 0
        while (i < w.length) {
            val c = w[i++]
            if (!letter.matches(c.toString())) continue
            var haraka: String? = null
            var shadda = false
            var dagger = false
            while (i < w.length && !letter.matches(w[i].toString())) {
                val m = w[i++]
                when {
                    m in marks -> haraka = if (haraka == null) marks[m] else haraka + "+" + marks[m]
                    m == '\u0651' -> shadda = true
                    m == '\u0670' -> dagger = true
                    m == '\u06E2' && haraka in setOf("a", "u", "i") -> haraka += "n"
                }
            }
            val before = out.lastOrNull()
            when {
                c in "أإؤئء" -> out += Sound('ء', haraka, shadda)
                c == 'آ' -> out += Sound('ء', "a", shadda)
                c in "اٱى" -> when {
                    haraka != null && haraka != "-" -> if (before != null) before.haraka = "${before.haraka}+$haraka" else out += Sound(c, haraka, shadda)
                    shadda && before != null -> before.shadda = true
                }
                c in "وي" && haraka == null && !shadda && before != null && (dagger || before.haraka == null || before.haraka == (if (c == 'و') "u" else "i")) -> {}
                else -> out += Sound(if (c == 'ة') 'ه' else c, haraka, shadda)
            }
        }
        return out
    }

    private fun letters(word: String) = sounds(word).joinToString("") { it.letter.toString() }

    /** The letters in ordinary spelling, long vowels too. */
    private fun spelled(word: String) = plain(word)
        .replace(Regex("[وى]\u0670"), "ا").replace('\u0670', 'ا').replace('ٱ', 'ا').replace("آ", "ءا")
        .replace(Regex("(?<=\u0650)ى"), "ي").replace('ى', 'ا')
        .filter { letter.matches(it.toString()) }.replace(Regex("[أإؤئ]"), "ء")

    /** The words ordinary spelling writes without the long alif that is said in them. */
    private val noAlif = Regex("الرحمن|السموات|إله|هذا|ذلك|أولئك|لكن")

    private fun differs(ours: String, mushaf: String): String? {
        val a = sounds(ours)
        val q = sounds(mushaf)
        if (a.map { it.letter } != q.map { it.letter }) return "letters"
        for (i in a.indices) {
            val x = a[i]
            val y = q[i]
            // A bare letter in the Mushaf is for idgham or ikhfa, as is the shadda it puts on the letter after.
            if (x.haraka != y.haraka && !(y.haraka == null && x.haraka == "-")) return "$x for $y"
            if (x.shadda != y.shadda && i > 0 && !(y.shadda && q[i - 1].haraka == null && a[i - 1].haraka == "-")) return "$x for $y"
        }
        val x = spelled(ours)
        val y = spelled(mushaf)
        val known = noAlif.containsMatchIn(ours.filter { letter.matches(it.toString()) }) && x.replace("ا", "") == y.replace("ا", "")
        return if (x == y || known) null else "$x for $y"
    }

    private val quran: Map<Pair<Int, Int>, List<String>> = File("src/main/assets/quran/quran-kfgqpc.txt").readLines().filter { it.isNotBlank() }.associate { l ->
        val (s, a, t) = l.split("|", limit = 3)
        (s.toInt() to a.toInt()) to t.split(" ").filter { letter.containsMatchIn(it) }
    }
    private val items = Adhkar.parse(File("src/main/assets/adhkar/adhkar.json").readText()).flatMap { it.chapters }
        .flatMap { c -> c.items.mapIndexed { i, d -> (c.id to i) to d } }.toMap()

    private class Passage(val item: Pair<String, Int>, val surah: Int, val ayahs: IntRange, val words: Int)

    private val passages = File("../tools/adhkar/quran-passages.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { l ->
        val f = l.split("\t")
        val (s, a) = f[2].split(":")
        Passage(f[0] to f[1].toInt(), s.toInt(), a.split("-").let { it.first().toInt()..it.last().toInt() }, f[3].toIntOrNull() ?: 0)
    }

    /** Where each listed passage is in its dhikr: the places of its words, or null when its letters aren't there. */
    private fun place(p: Passage, from: Int): Triple<Int, List<String>, List<String>>? {
        val ours = words(items.getValue(p.item).text)
        val theirs = p.ayahs.flatMap { quran.getValue(p.surah to it) }
        val n = if (p.words > 0) p.words else theirs.size
        val a = ours.map(::letters)
        val q = theirs.map(::letters)
        for (h in theirs.size - n downTo 0) for (k in from..ours.size - n) {
            if (a.subList(k, k + n) == q.subList(h, h + n)) return Triple(k, ours.subList(k, k + n), theirs.subList(h, h + n))
        }
        return null
    }

    @Test fun everyPassageIsAsInTheMushaf() {
        val wrong = ArrayList<String>()
        val next = HashMap<Pair<String, Int>, Int>()
        var total = 0
        for (p in passages) {
            val (at, ours, theirs) = place(p, next[p.item] ?: 0) ?: run { wrong += "${p.item} ${p.surah}:${p.ayahs}: not there in these letters"; null } ?: continue
            next[p.item] = at + ours.size
            total += ours.size
            ours.zip(theirs).forEach { (o, t) -> differs(o, t)?.let { wrong += "${p.item} ${p.surah}:${p.ayahs}: $o, in the Mushaf $t ($it)" } }
        }
        assertEquals("", wrong.joinToString("\n"))
        assertEquals(1332, total)
    }

    /** The check itself sees a missing mark, a wrong one, a missing letter and a lost long vowel, and lets spelling be. */
    @Test fun theCheckSees() {
        for ((o, t) in listOf("شَاء" to "شَآءَۚ", "يولَدْ" to "يُولَدۡ", "وَعَلَىَ" to "وَعَلَىٰ", "حَنِيفَاً" to "حَنِيفٗاۖ", "الْعَلَمِينَ" to "ٱلۡعَٰلَمِينَ",
            "الأَرْضِ" to "ٱلۡأَرۡضِ", "رَبِّ" to "رَبُّ", "أَحَدٍ" to "أَحَدُۢ", "قُل" to "قُلۡ", "عَلِمُ" to "عَلِيمُ", "كَفَرُوا" to "كَفَرَ")) assertTrue("$o $t", differs(o, t) != null)
        for ((o, t) in listOf("شَاءَ" to "شَآءَۚ", "إِلاَّ" to "إِلَّا", "السَّمَوَاتِ" to "ٱلسَّمَٰوَٰتِ", "السَّمَاوَاتِ" to "ٱلسَّمَٰوَٰتِ", "مِنْ" to "مِن", "رَبِّهِ" to "رَّبِّهِۦ",
            "كُفُواً" to "كُفُوًا", "أَحَدٌ" to "أَحَدُۢ", "يَؤُودُهُ" to "يَـُٔودُهُۥ", "الصَّلَاةَ" to "ٱلصَّلَوٰةَ", "عَبَدْتُمْ" to "عَبَدتُّمۡ")) assertEquals("$o $t", null, differs(o, t))
    }

    /** Words of the adhkar of the hadith that are also, in the same order, in an ayah: they are the hadith's, as its copy has them. */
    private val hadith = listOf(
        "لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ", "يُحْيِي وَيُمِيتُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
        "رَبَّ السَّمَوَاتِ السَّبْعِ وَرَبَّ الْعَرْشِ الْعَظِيمِ", "شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ", "لَا إِلَهَ إِلَّا اللَّهُ",
        "لَا إِلَهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ وَأَتُوبُ إِلَيْهِ",
    ).map { words(it).map(::letters) }

    /** Six words or more as in the Mushaf that quran-passages.tsv doesn't list: a passage nobody has checked. */
    @Test fun noPassageIsLeftOut() {
        val all = quran.entries.flatMap { e -> e.value.map { letters(it) to e.key } }
        val at = HashMap<List<String>, MutableList<Int>>()
        for (i in 0..all.size - 6) at.getOrPut(all.subList(i, i + 6).map { it.first }) { ArrayList() } += i
        val covered = HashMap<Pair<String, Int>, MutableSet<Int>>()
        for (p in passages) {
            val set = covered.getOrPut(p.item) { HashSet() }
            place(p, (set.maxOrNull() ?: -1) + 1)?.let { (k, ours, _) -> set += k until k + ours.size }
        }
        val missing = ArrayList<String>()
        for ((id, d) in items) {
            val w = words(d.text)
            val l = w.map(::letters)
            val skip = (covered[id] ?: emptySet<Int>()).toMutableSet()
            for (h in hadith) for (k in 0..l.size - h.size) if (l.subList(k, k + h.size) == h) skip += k until k + h.size
            for (k in 0..l.size - 6) if (at.containsKey(l.subList(k, k + 6)) && (k until k + 6).count { it !in skip } > 1) {
                missing += "$id: ${w.subList(k, k + 6).joinToString(" ")} (${all[at.getValue(l.subList(k, k + 6)).first()].second})"
            }
        }
        assertEquals("", missing.joinToString("\n"))
    }

    /** No number of a reference runs into the word before or after it, and no stop into the next word. */
    @Test fun referencesAreSpaced() {
        val joined = Regex("\\d[ء-ي]|(?<=[ء-ي])(?<!ص)(?<! و)\\d|[،؛:.][ء-ي«]")
        assertEquals("", items.filter { joined.containsMatchIn(it.value.ref) }.map { "${it.key}: ${it.value.ref}" }.joinToString("\n"))
    }

    /** The slips of typing put right outside the Quran (tools/adhkar/text-corrections.tsv) are in, and none came back. */
    @Test fun slipsStayRight() {
        val rows = File("../tools/adhkar/text-corrections.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("\t") }
        assertEquals(39, rows.size)
        for ((chapter, i, field, before, after) in rows) {
            val d = items.getValue(chapter to i.toInt())
            val t = if (field == "text") d.text else d.ref
            assertTrue("$chapter $i: $after", after in t)
            assertTrue("$chapter $i: $before", before !in t.replace(after, ""))
        }
    }
}
