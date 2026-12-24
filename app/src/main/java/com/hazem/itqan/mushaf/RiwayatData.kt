package com.hazem.itqan.mushaf

import android.content.Context
import android.graphics.Typeface
import com.hazem.itqan.data.SinglePack
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A word of a riwaya Mushaf that the King Fahd Complex's riwaya Mushaf writes differently from its Hafs Mushaf, in a way
 * that is read differently: [kind] 'L' the letters differ, 'V' the vowels (or shadda, tanween), 'M' another reading
 * sign (madd, sila, imala, tasheel...). [hafs] is the Hafs word (or words) at that place, empty where Hafs has none;
 * [hafsSurah]:[hafsAyah] the Hafs ayah it is in (the riwaya may count ayahs differently).
 */
class RiwayaDiff(
    val kind: Char,
    val hafs: String,
    val hafsSurah: Int,
    val hafsAyah: Int,
    /**
     * For a difference the riwaya's Mushaf does not show in its writing (assets mushaf/riwayat_unwritten.tsv): what is
     * read differently, in Arabic and in English, and the Shatibiyya bayts that state it. Null for the pack's own rows.
     */
    val noteAr: String? = null,
    val noteEn: String? = null,
    val bayts: IntArray? = null,
    /**
     * The colour of each part of the word by al-Ma'sarawi's key (assets mushaf/riwayat_colours.tsv): triples of kind
     * ([RiwayaKind] ordinal), start and end (end excluded) in the word as the pack writes it, whose length is [length].
     * Null when the file has no row for the word; then the whole word takes the colour of usul and farsh.
     */
    val spans: IntArray? = null,
    val length: Int = -1,
) {
    fun withSpans(length: Int, spans: IntArray) = RiwayaDiff(kind, hafs, hafsSurah, hafsAyah, noteAr, noteEn, bayts, spans, length)

    /** The spans that fit [glyph], the word as drawn; null when they were made for another writing of it. */
    fun spansFor(glyph: String): IntArray? = spans?.takeIf { length == glyph.length }

    /** The kinds this word is coloured with, strongest first. */
    val kinds: List<RiwayaKind>
        get() = spans?.let { s -> (s.indices step 3).map { RiwayaKind.entries[s[it]] }.distinct().sortedBy { it.ordinal } }
            ?: listOf(RiwayaKind.USUL)
}

/**
 * The runs a word of [n] characters is drawn in: triples of start, end (excluded) and kind (-1 for the plain ink), one
 * after another from 0 to [n], so every character of the word is drawn once and only the colour comes from [spans].
 */
fun colourRuns(n: Int, spans: IntArray): IntArray {
    val col = IntArray(n) { -1 }
    var i = 0
    while (i + 2 < spans.size) {
        for (k in spans[i + 1].coerceAtLeast(0) until spans[i + 2].coerceAtMost(n)) col[k] = spans[i]
        i += 3
    }
    val out = ArrayList<Int>()
    var s = 0
    while (s < n) {
        var e = s + 1
        while (e < n && col[e] == col[s]) e++
        out += s; out += e; out += col[s]
        s = e
    }
    return out.toIntArray()
}

/**
 * The kinds of al-Ma'sarawi's colour key (al-Kamil al-Mufassal fi al-Qira'at al-Arba'at 'Ashar, p. 4), in the order of
 * the codes in assets mushaf/riwayat_colours.tsv, and [GREY] for words that differ only in silat al-mim or madd, which
 * the book leaves uncoloured. The two kinds of idgham at the waw and ya and in the lam and ra (gold and pistachio in the
 * book) never come up in these seven riwayat.
 */
enum class RiwayaKind(val code: Char) {
    USUL('R'), NAQL('B'), IMALA('G'), IBDAL('P'), IDGHAM('V'), GREY('N');

    companion object {
        fun of(code: Char) = entries.firstOrNull { it.code == code }
    }
}

/**
 * A riwaya Mushaf of the King Fahd Glorious Quran Printing Complex: its 604 pages of 15 lines as printed, in the
 * Complex's own font for that riwaya. [nameAr] and [nameEn] name the riwaya ("ورش عن نافع").
 */
class Riwaya(
    val id: String,
    /** The narrator's name alone ("ورش"), for the Mushaf's top bar. */
    val shortAr: String,
    val shortEn: String,
    val nameAr: String,
    val nameEn: String,
    val pack: SinglePack,
) {
    /** Held back from readers for now ([RiwayatData.ON_HOLD]): listed as under review, never opened or downloaded. */
    val onHold: Boolean get() = id in RiwayatData.ON_HOLD
}

/**
 * The seven riwayat Mushafs of the King Fahd Complex beside the default Hafs Mushaf: Shu'ba from 'Asim, Warsh and
 * Qalun from Nafi', al-Bazzi and Qunbul from Ibn Kathir, al-Duri and al-Susi from Abu 'Amr. Each is one optional
 * download (about 0.8 MB) built by .github/scripts/riwayat.py from the Complex's own Word files and fonts, which we keep
 * whole in our repository (branch "resources", sources/kfgqpc); the pack holds the riwaya's font and its 604 pages in
 * the layout of [MushafLayout] (`S <surah> <title>`, `B <basmala>`, words as `surah:ayah:w:text`, ayah-end markers as
 * `surah:ayah:m:<number>`, which the riwaya font draws as the ayah-end rosette). Every ayah starts on the page and line
 * the Complex's own data gives. Since pack v2 it also holds the Complex's Hafs font and, for every word read differently
 * from Hafs, the Hafs word (table diff, made by .github/scripts/riwayat_diff.py from the Complex's two texts).
 */
object RiwayatData {
    const val HAFS = "hafs"
    private const val BASE = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/riwayat/"

    /**
     * Shu'ba, Warsh and Qalun read pack version 4: the Complex's files with the 77 words where its printed Mushaf of
     * the riwaya writes the developer data's form instead of the Word file's, written as printed, on the reader's
     * decision of 23 Dec 2026 (riwayat/v4/RIWAYAT-PRINT.md). Al-Susi and al-Duri read version 5 (1.14.0): version 4 and
     * one more word each as its print has it, where both Complex files differ from it: al-Susi 32:27 «اَ۬لۡأَرۡضِ» (the
     * wasl alif's sign) and al-Duri 43:78 «لَقَد» (no sukun on the dal); riwayat/v5. Al-Bazzi and Qunbul read version 2, exactly as
     * the Complex's files have them (no printed Mushaf of theirs could be compared). Version 3 of Warsh and Qunbul
     * (1.9.3 to 1.10.x) is no longer used.
     */
    private fun pack(id: String, gzBytes: Long, gzSha256: String, bytes: Long, sha256: String, version: Int = 2) = SinglePack(
        folder = "riwayat/$id",
        name = "riwayat-$id-v$version.db",
        mirrors = listOf("${BASE}v$version/riwayat-$id-v$version.db.gz"),
        gzBytes = gzBytes,
        gzSha256 = gzSha256,
        bytes = bytes,
        sha256 = sha256,
        downloadMb = 1,
        diskMb = 4,
    )

    val RIWAYAT: List<Riwaya> = listOf(
        Riwaya("shuba", "شعبة", "Shu'ba", "شعبة عن عاصم", "Shu'ba from 'Asim", pack("shuba", 786267L, "91cedd9e63a1868cb89a9fe7fb145433df6a2c63dbaf0eb79c630b0eb0341768", 3092480L, "49651e559abaca3728d9977d3482380431c4e0fef37efd03b0201c409faf0078", version = 4)),
        Riwaya("warsh", "ورش", "Warsh", "ورش عن نافع", "Warsh from Nafi'", pack("warsh", 977210L, "4b7a9bd5be96416c7ade14152f78f3398420c9e9fac25773d12e0c60d6e44d98", 3563520L, "0de4ad54c22fc1aa866b01bb658680afda890d796279ce1ec8cfa9652bc2e765", version = 4)),
        Riwaya("qalun", "قالون", "Qalun", "قالون عن نافع", "Qalun from Nafi'", pack("qalun", 875933L, "11e4bef868d799905eb2a14408b673db8ba3ab0193866ad8a901c9f52dc1a5da", 3325952L, "0c841068d7855db94228dd10c4e1d8e7c1fc0be2b2a5e81f2cf7d7667f0673db", version = 4)),
        Riwaya("bazzi", "البزي", "al-Bazzi", "البزي عن ابن كثير", "al-Bazzi from Ibn Kathir", pack("bazzi", 1_026_858L, "b1b32f7f91b31098cd0b2d88d68874a310b38e1a31bd2f19764058cb4ac460bf", 3_710_976L, "9bfca16951cd3bd85ead545329ff0540e51efedde4d9c88f4f24b43d121397a2")),
        Riwaya("qunbul", "قنبل", "Qunbul", "قنبل عن ابن كثير", "Qunbul from Ibn Kathir", pack("qunbul", 1_026_235L, "328ee2d68364fe1dc469b39f6e91fce67c55b99da5f9c2796ed7e3c88e2703fb", 3_710_976L, "a5a0a2ec53f4efe340c1da4638babbc01c21d373ec2849e349e327875d4eff8d")),
        Riwaya("duri", "الدوري", "al-Duri", "الدوري عن أبي عمرو", "al-Duri from Abu 'Amr", pack("duri", 855837L, "165a893cba3b4d61a73de733f6e4a393fc7a2fd185483ebc7906e745300048e2", 3239936L, "5f6f5261cf507139d2b00f76c27b25d0ecbbb40a01208ec65d47c0b7cf993861", version = 5)),
        Riwaya("susi", "السوسي", "al-Susi", "السوسي عن أبي عمرو", "al-Susi from Abu 'Amr", pack("susi", 978760L, "8c081d984ac20172ee5fcf6c991ad16358cb2cc3b2fe40599319fd1aae4b3960", 3547136L, "50d35744b0accd9f1cc4ffcb3dd9422479048455e753c7c74bb268f9e63cf9c2", version = 5)),
    )

    /**
     * Mushafs held back from readers until their full review is done. Qunbul from 1.14.0 (Hazem, 23 Dec 2026: the
     * Complex's own Qunbul files have wrong words, 4:135 and 10:16 among them); all seven from 1.14.1 (Hazem, 24 Dec
     * 2026: only the Hafs Mushaf stays open until every riwaya has had its full review). A held Mushaf stays in the list
     * as "coming soon, under review" and can't be opened or downloaded; a reader who had it chosen sees the Hafs Mushaf
     * with one line saying why, and their download, choice and progress are kept. Take an id out of this set to bring
     * that Mushaf back.
     */
    val ON_HOLD: Set<String> = setOf("shuba", "warsh", "qalun", "bazzi", "qunbul", "duri", "susi")

    /**
     * Whether the riwayat Mushafs are part of the app at all. Off from the update after 1.14.1 (Hazem, 24 Dec 2026: take
     * them out of the app entirely and keep them in the repository until each is reviewed and final). While off, the app
     * shows only Hafs, with no row, button, download or line about them, and the riwaya downloads already on a phone are
     * removed ([removeFromPhone]); the reader's choice stays in the settings for when they come back. Everything else is
     * kept as it was (this code, the packs on the resources branch, their assets in src/main/assets, which the build
     * leaves out of the app while this is off: see androidResources in app/build.gradle.kts). Turning it on again brings
     * back the riwayat not in [ON_HOLD], and the assets must then be put back into the build.
     */
    const val IN_APP = false

    /** The riwayat the app offers: none while [IN_APP] is off. */
    val shown: List<Riwaya> get() = if (IN_APP) RIWAYAT else emptyList()

    /**
     * Removes the riwaya Mushafs downloaded before they left the app: the folders riwayat/ (the packs) and riwayat-fonts/
     * (their fonts and the Complex's Hafs font used for the colour key) in the app's own files, and nothing else. Does
     * nothing while [IN_APP] is on.
     */
    fun removeFromPhone(context: Context) {
        if (IN_APP) return
        synchronized(cache) { cache.clear() }
        val files = context.applicationContext.filesDir
        for (name in listOf("riwayat", "riwayat-fonts")) File(files, name).takeIf { it.isDirectory }?.deleteRecursively()
    }

    /** True while every riwaya Mushaf is on hold, so the lists say so in place of what a riwaya offers. */
    val allHeld: Boolean get() = RIWAYAT.all { it.onHold }

    /** The riwaya Mushaf to show for [id]; null for Hafs, an unknown id or a Mushaf on hold. */
    fun of(id: String): Riwaya? = shown.firstOrNull { it.id == id && !it.onHold }

    /** The held Mushaf [id] names, if it names one. */
    fun held(id: String): Riwaya? = shown.firstOrNull { it.id == id && it.onHold }

    /** A riwaya's pages and font, read from its pack. */
    class Loaded(
        val riwaya: Riwaya,
        val pages: List<MushafLayout.Page>,
        val face: Typeface,
        val ayahs: Int,
        /** The words read differently from Hafs, by [diffKey]. */
        val diffs: Map<Long, RiwayaDiff>,
        /** The Complex's Hafs font, for showing a Hafs word. */
        val hafsFace: Typeface?,
    ) {
        /** The kinds of the colour key that this Mushaf's words are coloured with, in the key's order. */
        val kinds: List<RiwayaKind> by lazy { diffs.values.flatMap { it.kinds }.distinct().sortedBy { it.ordinal } }

        /** The difference from Hafs of [word] of this Mushaf's pages, if any. */
        fun diffOf(word: MushafLayout.Word): RiwayaDiff? = if (word.marker) null else diffs[diffKey(word)]

        /** The first page of each surah (index 0 = surah 1). */
        val surahPages: IntArray = IntArray(114).also { a ->
            for (p in pages) for (l in p.lines) if (l is MushafLayout.Line.SurahTitle && a[l.surah - 1] == 0) a[l.surah - 1] = p.number
            for (i in a.indices) if (a[i] == 0) a[i] = if (i == 0) 1 else a[i - 1]
        }

        /** The surah being read on [page]: its first word's surah. */
        fun surahOn(page: Int): Int {
            val p = pages.getOrNull(page - 1) ?: return 1
            for (l in p.lines) {
                when (l) {
                    is MushafLayout.Line.SurahTitle -> return l.surah
                    is MushafLayout.Line.Text -> l.words.firstOrNull()?.let { return it.surah }
                    else -> Unit
                }
            }
            return 1
        }

        /** Every ayah as this Mushaf writes it, with the page it starts on: (surah, ayah, text) in order. */
        val ayahList: List<Triple<Int, Int, String>> by lazy {
            val out = LinkedHashMap<Long, StringBuilder>()
            for (p in pages) for (l in p.lines) {
                if (l !is MushafLayout.Line.Text) continue
                for (w in l.words) {
                    if (w.marker) continue
                    val key = w.surah * 1000L + w.ayah
                    val b = out.getOrPut(key) { firstPage[key] = p.number; StringBuilder() }
                    if (b.isNotEmpty()) b.append(' ')
                    b.append(w.glyph)
                }
            }
            out.map { (k, b) -> Triple((k / 1000).toInt(), (k % 1000).toInt(), b.toString()) }
        }
        private val firstPage = HashMap<Long, Int>()

        /** The page of this Mushaf where [surah]:[ayah] starts. */
        fun pageOf(surah: Int, ayah: Int): Int {
            ayahList
            return firstPage[surah * 1000L + ayah] ?: surahPages[(surah - 1).coerceIn(0, 113)]
        }

        /** This Mushaf's ayahs, ready for [com.hazem.itqan.data.QuranSearch]. */
        val searchIndex by lazy { com.hazem.itqan.data.QuranSearch.index(ayahList) }

        /**
         * The text of ayah [surah]:[ayah] as this Mushaf writes it, its words joined by spaces (the ayah may run over
         * two pages); empty when the ayah isn't in it.
         */
        fun ayahText(surah: Int, ayah: Int): String {
            val start = surahPages[surah - 1]
            val words = ArrayList<String>()
            var seen = false
            for (p in pages.subList(start - 1, pages.size)) {
                for (l in p.lines) {
                    if (l !is MushafLayout.Line.Text) continue
                    for (w in l.words) {
                        if (w.surah == surah && w.ayah == ayah) {
                            seen = true
                            if (!w.marker) words += w.glyph
                        } else if (seen) return words.joinToString(" ")
                    }
                }
            }
            return words.joinToString(" ")
        }
    }

    private val cache = HashMap<String, Loaded>()
    private val lock = Mutex()

    /** The riwaya's pages and font, or null while its pack isn't on the phone (or is damaged). */
    suspend fun load(context: Context, riwaya: Riwaya): Loaded? {
        synchronized(cache) { cache[riwaya.id] }?.let { return it }
        return lock.withLock {
            synchronized(cache) { cache[riwaya.id] }?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                runCatching { read(context.applicationContext, riwaya) }.getOrNull()
            }?.also { synchronized(cache) { cache[riwaya.id] = it } }
        }
    }

    private fun fontFile(context: Context, riwaya: Riwaya) = File(File(context.filesDir, "riwayat-fonts"), "${riwaya.id}-v1.ttf")
    private fun hafsFontFile(context: Context) = File(File(context.filesDir, "riwayat-fonts"), "hafs-kfgqpc-v22.ttf")

    /**
     * The key of a page word in [Loaded.diffs]: its surah, ayah and place in the ayah counted from 1, as the pack counts
     * it. [MushafLayout] numbers the words of 37:130 after its third one place on (for the app's Hafs text, where
     * "إل ياسين" is two words); the pack counts the Mushaf's own words, so that shift is taken back here.
     */
    fun diffKey(word: MushafLayout.Word): Long {
        val n = if (word.surah == 37 && word.ayah == 130 && word.first > 3) word.first - 1 else word.first
        return diffKey(word.surah, word.ayah, n)
    }

    fun diffKey(surah: Int, ayah: Int, word: Int) = surah * 1_000_000L + ayah * 1_000L + word

    /** Copies the font [name] of the pack to [file] unless it's there whole already; false when it can't. */
    private fun font(db: android.database.sqlite.SQLiteDatabase, name: String, sha: String, file: File): Boolean {
        if (file.isFile && sha256(file) == sha) return true
        file.parentFile?.mkdirs()
        val bytes = db.rawQuery("SELECT data FROM font WHERE name = ?", arrayOf(name)).use { c -> if (c.moveToNext()) c.getBlob(0) else null } ?: return false
        val part = File(file.parentFile, file.name + ".part")
        part.writeBytes(bytes)
        if (sha256(part) != sha) {
            part.delete()
            return false
        }
        file.delete()
        return part.renameTo(file)
    }

    private fun read(context: Context, riwaya: Riwaya): Loaded? {
        val db = riwaya.pack.database(context) ?: return null
        val meta = HashMap<String, String>()
        db.rawQuery("SELECT key, value FROM meta", null).use { c -> while (c.moveToNext()) meta[c.getString(0)] = c.getString(1) }
        val font = fontFile(context, riwaya)
        if (!font(db, "page", meta["font_sha256"] ?: return null, font)) return null
        val hafsFont = hafsFontFile(context)
        val hafsFace = meta["hafs_font_sha256"]?.takeIf { font(db, "hafs", it, hafsFont) }?.let { Typeface.createFromFile(hafsFont) }
        val diffs = HashMap<Long, RiwayaDiff>(16_384)
        db.rawQuery("SELECT surah, ayah, word, kind, hafs, hafs_ref FROM diff", null).use { c ->
            while (c.moveToNext()) {
                val ref = c.getString(5).split(':')
                diffs[diffKey(c.getInt(0), c.getInt(1), c.getInt(2))] = RiwayaDiff(
                    c.getString(3).firstOrNull() ?: 'L',
                    c.getString(4).replace("\u06DE~", "").replace('~', ' '),
                    ref.getOrNull(0)?.toIntOrNull() ?: c.getInt(0),
                    ref.getOrNull(1)?.toIntOrNull() ?: c.getInt(1),
                )
            }
        }
        for ((k, d) in unwritten(context, riwaya.id)) diffs[k] = d
        colours(context, riwaya.id, diffs)
        val text = StringBuilder(1 shl 20)
        db.rawQuery("SELECT layout FROM page ORDER BY n", null).use { c ->
            while (c.moveToNext()) text.append(c.getString(0)).append('\n')
        }
        val pages = MushafLayout.parse(text.toString())
        if (pages.size != MushafLayout.PAGE_COUNT) return null
        return Loaded(riwaya, pages, Typeface.createFromFile(font), meta["ayahs"]?.toIntOrNull() ?: 0, diffs, hafsFace)
    }

    /**
     * The differences from Hafs of [riwaya] that its Mushaf writes like the Hafs Mushaf (the idgham of the nun of يس and
     * ن into the waw after it, for Shu'ba and Warsh), from assets mushaf/riwayat_unwritten.tsv, by [diffKey].
     */
    private fun unwritten(context: Context, riwaya: String): Map<Long, RiwayaDiff> {
        val out = HashMap<Long, RiwayaDiff>()
        context.assets.open("mushaf/riwayat_unwritten.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.startsWith("#")) continue
                val f = line.split('\t')
                if (f.size < 7 || f[0] != riwaya) continue
                val k = f[1].split(':').map { it.toInt() }
                val h = f[3].split(':').map { it.toInt() }
                out[diffKey(k[0], k[1], k[2])] = RiwayaDiff(
                    'M', f[2], h[0], h[1], f[5], f[6], f[4].split(',').map { it.trim().toInt() }.toIntArray(),
                )
            }
        }
        return out
    }

    /**
     * Gives each difference its colours from assets mushaf/riwayat_colours.tsv, and takes out the words that differ from
     * Hafs only in how they are written (the same reading), which the file marks with "-".
     */
    private fun colours(context: Context, riwaya: String, diffs: HashMap<Long, RiwayaDiff>) {
        context.assets.open("mushaf/riwayat_colours.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.startsWith("#") || !line.startsWith(riwaya) || line.getOrNull(riwaya.length) != '\t') continue
                val f = line.split('\t')
                if (f.size < 4) continue
                val k = f[1].split(':').map { it.toInt() }
                val key = diffKey(k[0], k[1], k[2])
                if (f[3] == "-") {
                    diffs.remove(key)
                    continue
                }
                val d = diffs[key] ?: continue
                val parts = f[3].split(' ')
                val spans = IntArray(parts.size * 3)
                var ok = true
                parts.forEachIndexed { i, p ->
                    val kind = RiwayaKind.of(p[0])
                    val se = p.substring(1).split('-')
                    if (kind == null || se.size != 2) ok = false else {
                        spans[3 * i] = kind.ordinal
                        spans[3 * i + 1] = se[0].toInt()
                        spans[3 * i + 2] = se[1].toInt()
                    }
                }
                if (ok) diffs[key] = d.withSpans(f[2].toInt(), spans)
            }
        }
    }

    /** Deletes the riwaya's pack and its font from the phone. */
    fun delete(context: Context, riwaya: Riwaya) {
        synchronized(cache) { cache.remove(riwaya.id) }
        fontFile(context.applicationContext, riwaya).delete()
        riwaya.pack.delete(context)
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
