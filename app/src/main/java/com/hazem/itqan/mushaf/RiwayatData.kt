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
)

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
)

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
     * Every riwaya reads pack version 2, exactly as the Complex's files have it. Version 3 of Warsh and Qunbul (1.9.3 to
     * 1.10.x) corrected twelve words from the Shatibiyya and al-Nashr (riwayat/v3/RIWAYAT-FIXES.md); from 1.11.0 the
     * Mushafs follow the Complex's files exactly, on the reader's decision of 19 Dec 2026.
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
        Riwaya("shuba", "شعبة", "Shu'ba", "شعبة عن عاصم", "Shu'ba from 'Asim", pack("shuba", 786_371L, "198bf14c8c2e4ac7dd9d3e1cc0e4a261f3f78b49a7c855d34a0c614bc06a094d", 3_092_480L, "701441945ddfe61525bac288408ca01d34318caa513851ea5b0f8139aafe1760")),
        Riwaya("warsh", "ورش", "Warsh", "ورش عن نافع", "Warsh from Nafi'", pack("warsh", 978_236L, "ee150c450d39f278b59d65243b81118acfa4f7c6fbbb4318674c511c469565d7", 3_563_520L, "cdf54b83100cae991e787908dbd3d2a75ce5d12df5cf3e07816c5f7c13c9599e")),
        Riwaya("qalun", "قالون", "Qalun", "قالون عن نافع", "Qalun from Nafi'", pack("qalun", 876_506L, "a1a4abee1578866aa7aa74a8eb77d2b3a4d373aabe130f6ce2f61188f1e23132", 3_325_952L, "4f74f400c9b428c8c76d8079b8fdba9a78ba67ad726036f2b46ea85b137e8f78")),
        Riwaya("bazzi", "البزي", "al-Bazzi", "البزي عن ابن كثير", "al-Bazzi from Ibn Kathir", pack("bazzi", 1_026_858L, "b1b32f7f91b31098cd0b2d88d68874a310b38e1a31bd2f19764058cb4ac460bf", 3_710_976L, "9bfca16951cd3bd85ead545329ff0540e51efedde4d9c88f4f24b43d121397a2")),
        Riwaya("qunbul", "قنبل", "Qunbul", "قنبل عن ابن كثير", "Qunbul from Ibn Kathir", pack("qunbul", 1_026_235L, "328ee2d68364fe1dc469b39f6e91fce67c55b99da5f9c2796ed7e3c88e2703fb", 3_710_976L, "a5a0a2ec53f4efe340c1da4638babbc01c21d373ec2849e349e327875d4eff8d")),
        Riwaya("duri", "الدوري", "al-Duri", "الدوري عن أبي عمرو", "al-Duri from Abu 'Amr", pack("duri", 855_250L, "caced2c958c7381020e16d527cabae4bc7f0f495df9258a5fe433e2fe9bc5ff5", 3_239_936L, "723a0f7ffda6ebb42f5a2833a225fed4dac8c603f7c7dce5a6d602cca1922687")),
        Riwaya("susi", "السوسي", "al-Susi", "السوسي عن أبي عمرو", "al-Susi from Abu 'Amr", pack("susi", 978_813L, "f1800128c9238f958bffaa42fb7ff773d7d7b4895a9b36c5037ceea452e0b803", 3_547_136L, "1eef473cc0e9715e6de8787e7d40d01b4d09d417f17d7ba3a30926b24e44c5ef")),
    )

    /** The riwaya of [id], or null for Hafs (or an id this version doesn't know). */
    fun of(id: String): Riwaya? = RIWAYAT.firstOrNull { it.id == id }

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
