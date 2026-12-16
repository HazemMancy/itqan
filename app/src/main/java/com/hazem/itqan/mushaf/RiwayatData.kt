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
 * download (about 0.6 MB) built by .github/scripts/riwayat.py from the Complex's own Word files and fonts, which we keep
 * whole in our repository (branch "resources", sources/kfgqpc); the pack holds the riwaya's font and its 604 pages in
 * the layout of [MushafLayout] (`S <surah> <title>`, `B <basmala>`, words as `surah:ayah:w:text`, ayah-end markers as
 * `surah:ayah:m:<number>`, which the riwaya font draws as the ayah-end rosette). Every ayah starts on the page and line
 * the Complex's own data gives.
 */
object RiwayatData {
    const val HAFS = "hafs"
    private const val BASE = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/riwayat/v1/"

    private fun pack(id: String, gzBytes: Long, gzSha256: String, bytes: Long, sha256: String) = SinglePack(
        folder = "riwayat/$id",
        name = "riwayat-$id-v1.db",
        mirrors = listOf("${BASE}riwayat-$id-v1.db.gz"),
        gzBytes = gzBytes,
        gzSha256 = gzSha256,
        bytes = bytes,
        sha256 = sha256,
        downloadMb = 1,
        diskMb = 3,
    )

    val RIWAYAT: List<Riwaya> = listOf(
        Riwaya("shuba", "شعبة", "Shu'ba", "شعبة عن عاصم", "Shu'ba from 'Asim", pack("shuba", 621_986L, "f5b1c5190c93e8e6fdcd42a9d302e2235be91f181a55d69bfa7c71ef7869a566", 2_744_320L, "1daaf9f756be2074973c4729c1153644bf8b88f2084249dca77c83d2e8bab287")),
        Riwaya("warsh", "ورش", "Warsh", "ورش عن نافع", "Warsh from Nafi'", pack("warsh", 632_254L, "05ec78ae8db5bd383796ff7992a1fbecd696eb43fbf685aeb0a7809d60b47a63", 2_760_704L, "18883bfb1378c080f738e2fbd23f810af40b6ed6185464055a2c0880cd42f10c")),
        Riwaya("qalun", "قالون", "Qalun", "قالون عن نافع", "Qalun from Nafi'", pack("qalun", 626_231L, "56cb63d2faa62403940bcaabea9ecb6e9d79dcddc0418aa32ad0af5559d24a75", 2_764_800L, "506073182dc50e34968e9c6ad52104361fd7bc2f58c5cc4e01566024efa13c4b")),
        Riwaya("bazzi", "البزي", "al-Bazzi", "البزي عن ابن كثير", "al-Bazzi from Ibn Kathir", pack("bazzi", 621_039L, "1ed7d451070e1843deb6c5c21c7358882716104206c7dbeab8f856294b09d370", 2_748_416L, "16d9e64fe7130346060e8a5c2014cdc34415f8818bcd4e6cfa75063a6ea11972")),
        Riwaya("qunbul", "قنبل", "Qunbul", "قنبل عن ابن كثير", "Qunbul from Ibn Kathir", pack("qunbul", 621_112L, "0417c04753605fff64e4b5ac99fa72048621393e5b4fc5174d8dd265131b8b57", 2_748_416L, "c7544e8a115e097c51d84f0418260ef251b066bc350ffbc97b37098c5cdddebd")),
        Riwaya("duri", "الدوري", "al-Duri", "الدوري عن أبي عمرو", "al-Duri from Abu 'Amr", pack("duri", 638_634L, "f8eaf423467908d14b3ddb64977c570a24c17c05d7c4aaf2a2363c93f1042b09", 2_768_896L, "7c2607e0d2f0f1adedff5a3323a18fdb1f8e8f16259a23624a8ace8d1bc33e87")),
        Riwaya("susi", "السوسي", "al-Susi", "السوسي عن أبي عمرو", "al-Susi from Abu 'Amr", pack("susi", 635_368L, "0bfdcf9ecfea1f68c3744904123b81f33e7b232b1cde0e892ec71bc588a30eda", 2_764_800L, "7b6a849a3f20afb34c8626cd728b39c478c53e4a2141b96cf2ffee4814cf86de")),
    )

    /** The riwaya of [id], or null for Hafs (or an id this version doesn't know). */
    fun of(id: String): Riwaya? = RIWAYAT.firstOrNull { it.id == id }

    /** A riwaya's pages and font, read from its pack. */
    class Loaded(val riwaya: Riwaya, val pages: List<MushafLayout.Page>, val face: Typeface, val ayahs: Int) {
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

    private fun read(context: Context, riwaya: Riwaya): Loaded? {
        val db = riwaya.pack.database(context) ?: return null
        val meta = HashMap<String, String>()
        db.rawQuery("SELECT key, value FROM meta", null).use { c -> while (c.moveToNext()) meta[c.getString(0)] = c.getString(1) }
        val fontSha = meta["font_sha256"] ?: return null
        val font = fontFile(context, riwaya)
        if (!font.isFile || sha256(font) != fontSha) {
            font.parentFile?.mkdirs()
            val bytes = db.rawQuery("SELECT data FROM font LIMIT 1", null).use { c -> if (c.moveToNext()) c.getBlob(0) else null } ?: return null
            val part = File(font.parentFile, font.name + ".part")
            part.writeBytes(bytes)
            if (sha256(part) != fontSha) {
                part.delete()
                return null
            }
            font.delete()
            if (!part.renameTo(font)) return null
        }
        val text = StringBuilder(1 shl 20)
        db.rawQuery("SELECT layout FROM page ORDER BY n", null).use { c ->
            while (c.moveToNext()) text.append(c.getString(0)).append('\n')
        }
        val pages = MushafLayout.parse(text.toString())
        if (pages.size != MushafLayout.PAGE_COUNT) return null
        return Loaded(riwaya, pages, Typeface.createFromFile(font), meta["ayahs"]?.toIntOrNull() ?: 0)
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
