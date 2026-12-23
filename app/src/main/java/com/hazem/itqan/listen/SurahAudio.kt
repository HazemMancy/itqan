package com.hazem.itqan.listen

import android.content.Context
import com.hazem.itqan.BuildConfig
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * A recitation recorded surah by surah (one file for the whole surah, with no ayah marks in it), so it can only be
 * played from the start of a surah to its end. Each comes from our own copy in the Itqan repository, the prereleases
 * "audio-surah-v1-<id>", copied unchanged from mp3quran.net; [indexSha256] pins that copy's index, and every surah file is
 * checked against the index (its length and SHA-256) before it is kept.
 */
data class SurahReciter(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    /** The riwaya, as "حفص عن عاصم". */
    val riwayaAr: String,
    val riwayaEn: String,
    /** The kind of recording, as "مرتل" or "المصحف المجود". */
    val kindAr: String,
    val kindEn: String,
    val indexSha256: String,
    /** The 114 surah files together, in megabytes. */
    val sizeMb: Int,
)

object SurahAudio {
    private const val BASE = "https://github.com/HazemMancy/itqan/releases/download/audio-surah-v1-"

    private const val SUFI_AR = "عبد الرشيد صوفي"
    private const val SUFI_EN = "Abdul Rashid Sufi"
    private const val HUSARY_AR = "محمود خليل الحصري"
    private const val HUSARY_EN = "Mahmoud Khalil Al-Husary"
    private const val BANNA_AR = "محمود علي البنا"
    private const val BANNA_EN = "Mahmoud Ali Al-Banna"
    private const val MINSHAWI_AR = "محمد صديق المنشاوي"
    private const val MINSHAWI_EN = "Mohamed Siddiq Al-Minshawi"
    private const val HAFS_AR = "حفص عن عاصم"
    /** The riwaya name of the Hafs recitations, as in [SurahReciter.riwayaAr]. */
    const val HAFS_RIWAYA_AR = HAFS_AR
    private const val HAFS_EN = "Hafs from 'Asim"
    private const val MURATTAL_AR = "مرتل"
    private const val MURATTAL_EN = "Murattal"
    private const val MUJAWWAD_AR = "المصحف المجود"
    private const val MUJAWWAD_EN = "Mujawwad"

    val RECITERS: List<SurahReciter> = listOf(
        SurahReciter("mq.65", SUFI_AR, SUFI_EN, "السوسي عن أبي عمرو", "al-Susi from Abu 'Amr", MURATTAL_AR, MURATTAL_EN,
            "c52891c6067a29ce67a98f1bddfc2a362e8defeb2f557a8da8bedf3f874b881b", 1346),
        SurahReciter("mq.64", SUFI_AR, SUFI_EN, "خلف عن حمزة", "Khalaf from Hamza", MURATTAL_AR, MURATTAL_EN,
            "d3f48b84f96c717092c452344b3935024dcf32e14372d89beca7d33ea159568f", 1520),
        SurahReciter("mq.258", SUFI_AR, SUFI_EN, HAFS_AR, HAFS_EN, MURATTAL_AR, MURATTAL_EN,
            "2fe5061698dd657323c3fcea4ddfd75286bbf5ca4dfea3da701ba74b5fcad719", 1408),
        SurahReciter("mq.270", HUSARY_AR, HUSARY_EN, "قالون عن نافع", "Qalun from Nafi'", MURATTAL_AR, MURATTAL_EN,
            "ff6361a4e039eaf1703043597f0d2d9dcc51d4620a5f4943eefa77dccbc7cf83", 2243),
        SurahReciter("mq.269", HUSARY_AR, HUSARY_EN, "الدوري عن أبي عمرو", "al-Duri from Abu 'Amr", MURATTAL_AR, MURATTAL_EN,
            "0041b80f844957df9bc2c472c475ecb362e2d956ff79edba166d79b70ac4fae6", 2249),
        SurahReciter("mq.120", HUSARY_AR, HUSARY_EN, "ورش عن نافع", "Warsh from Nafi'", MURATTAL_AR, MURATTAL_EN,
            "009f355146cab57a859ac24029401020ea600409797991ab2839f5a8900c90f6", 1284),
        SurahReciter("mq.118", HUSARY_AR, HUSARY_EN, HAFS_AR, HAFS_EN, MURATTAL_AR, MURATTAL_EN,
            "7382779bbe51a8b0458b383e58244264ca0428dab7f0c09036950783e5493cae", 2470),
        SurahReciter("mq.119", HUSARY_AR, HUSARY_EN, HAFS_AR, HAFS_EN, MUJAWWAD_AR, MUJAWWAD_EN,
            "334216601b22873965faa8df4ecdaf5bcd4c2db3296b27dc6603fb596012c457", 2689),
        SurahReciter("mq.121", BANNA_AR, BANNA_EN, HAFS_AR, HAFS_EN, MURATTAL_AR, MURATTAL_EN,
            "a1fa68a196e9dd32359e2887393eb5e096301a18a5b52efc7fa78ca1d573ded7", 1559),
        SurahReciter("mq.122", BANNA_AR, BANNA_EN, HAFS_AR, HAFS_EN, MUJAWWAD_AR, MUJAWWAD_EN,
            "b45e25db5a5e3cd16602aaf9ca801721821d422185ae4ad58e43eb9d936351af", 2932),
        SurahReciter("mq.112", MINSHAWI_AR, MINSHAWI_EN, HAFS_AR, HAFS_EN, MURATTAL_AR, MURATTAL_EN,
            "b93539d5c0f34656e05bd6d0acf5461dd3d691a94bf1ada8a51fc16dd007db15", 1670),
        SurahReciter("mq.113", MINSHAWI_AR, MINSHAWI_EN, HAFS_AR, HAFS_EN, MUJAWWAD_AR, MUJAWWAD_EN,
            "5f0a0ed0e576454440b8ca2196d36254fe223514b52a61225ad95eafc8afb960", 4801),
        SurahReciter("mq.114", MINSHAWI_AR, MINSHAWI_EN, HAFS_AR, HAFS_EN, "المصحف المعلم", "Mu'allim (teaching)",
            "6d49732e70de8f0788b7784a386ee3d4de89c1f198ba7db23645dfeaad1836c3", 3000),
        SurahReciter("mq.10924", MINSHAWI_AR, MINSHAWI_EN, HAFS_AR, HAFS_EN, "تسجيل عام 1387 هـ (1967م)", "1967 recording",
            "75ed99ab7a5709ddf08332276cda275521cdfe3b86de41fc8b23017071352f79", 2360),
    )

    const val SURAHS = 114

    fun isWhole(id: String): Boolean = RECITERS.any { it.id == id }

    fun reciter(id: String): SurahReciter? = RECITERS.firstOrNull { it.id == id }

    /** One recitation's index: each surah file's length and SHA-256. */
    class Index(val lengths: LongArray, val hashes: Array<String>)

    /** Reads an index's text: 114 lines "surah length sha256" in order. Null when it isn't one. */
    fun parse(text: String): Index? {
        val lengths = ArrayList<Long>()
        val hashes = ArrayList<String>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val p = line.trim().split(' ')
            if (p.size != 3) return null
            val s = p[0].toIntOrNull() ?: return null
            val len = p[1].toLongOrNull() ?: return null
            if (s != lengths.size + 1 || len < 1000 || p[2].length != 64) return null
            lengths.add(len)
            hashes.add(p[2])
        }
        if (lengths.size != SURAHS) return null
        return Index(lengths.toLongArray(), hashes.toTypedArray())
    }

    private val loaded = HashMap<String, Index>()

    fun dir(context: Context, id: String): File = File(AyahPlayer.audioRoot(context), id)

    fun surahFile(context: Context, id: String, surah: Int): File =
        File(dir(context, id), "%03d.mp3".format(java.util.Locale.US, surah))

    /** The recitation's index, downloaded into its folder the first time and checked against [SurahReciter.indexSha256]. */
    @Synchronized
    fun index(context: Context, id: String): Index {
        loaded[id]?.let { return it }
        val want = reciter(id)?.indexSha256 ?: throw IOException("unknown recitation")
        val d = dir(context, id).apply { mkdirs() }
        val f = File(d, "index-v1.txt")
        if (!f.isFile || sha256(f) != want) {
            val part = File(d, "index-v1.txt.part")
            part.delete()
            fetchOrRetry(URL("$BASE$id/index-v1.txt"), part, max = 64 * 1024, progress = null, cancelled = { false })
            if (sha256(part) != want) {
                part.delete()
                throw IOException("index doesn't match")
            }
            if (!part.renameTo(f)) throw IOException("can't keep the index")
        }
        val idx = parse(f.readText()) ?: run { f.delete(); throw IOException("bad index") }
        loaded[id] = idx
        return idx
    }

    /** True when the surah's file is on the phone (it was checked when it was kept). */
    fun has(context: Context, id: String, surah: Int): Boolean = surahFile(context, id, surah).let { it.isFile && it.length() > 1_000 }

    /** How many of the 114 surahs are on the phone. */
    fun count(context: Context, id: String): Int = (1..SURAHS).count { has(context, id, it) }

    /**
     * The surah's file, downloaded the first time (going on from where an earlier download stopped) and checked against
     * the index. [progress] gets 0..100 as it downloads; [cancelled] stops it, keeping what came so far.
     */
    fun file(context: Context, id: String, surah: Int, progress: ((Int) -> Unit)?, cancelled: () -> Boolean): File {
        val f = surahFile(context, id, surah)
        if (f.isFile && f.length() > 1_000) return f
        val idx = index(context, id)
        val len = idx.lengths[surah - 1]
        val part = File(f.path + ".part")
        fetchOrRetry(URL("$BASE$id/%03d.mp3".format(java.util.Locale.US, surah)), part, max = len, progress = progress, cancelled = cancelled, resume = true)
        if (part.length() != len || sha256(part) != idx.hashes[surah - 1]) {
            part.delete()
            throw IOException("audio doesn't match our index")
        }
        if (!part.renameTo(f)) { part.delete(); throw IOException("can't keep the audio") }
        return f
    }

    /**
     * [fetch], tried a second time after 2 s when the connection drops or times out (mobile networks often do for a
     * moment); a resumable download goes on from where the first try stopped. A stop the user asked for is not retried.
     */
    private fun fetchOrRetry(url: URL, out: File, max: Long, progress: ((Int) -> Unit)?, cancelled: () -> Boolean, resume: Boolean = false) {
        try {
            fetch(url, out, max, progress, cancelled, resume)
        } catch (e: IOException) {
            if (cancelled()) throw e
            Thread.sleep(2_000)
            if (cancelled()) throw kotlinx.coroutines.CancellationException("stopped")
            fetch(url, out, max, progress, cancelled, resume)
        }
    }

    /**
     * GET [url] into [out] (following https redirects), at most [max] bytes. With [resume], a partial [out] is continued
     * with a range request, or started again when the server sends the whole file.
     */
    private fun fetch(url: URL, out: File, max: Long, progress: ((Int) -> Unit)?, cancelled: () -> Boolean, resume: Boolean = false) {
        var u = url
        repeat(6) {
            val from = if (resume && out.isFile && out.length() in 1 until max) out.length() else 0L
            if (from == 0L) out.delete()
            val conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
                if (from > 0) setRequestProperty("Range", "bytes=$from-")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val next = URL(u, conn.getHeaderField("Location") ?: throw IOException("redirect without location"))
                    if (next.protocol != "https") throw IOException("insecure redirect")
                    u = next
                    return@repeat
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                val start = if (from > 0 && code == 206) from else 0L
                RandomAccessFile(out, "rw").use { raf ->
                    raf.setLength(start)
                    raf.seek(start)
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var total = start
                        var shown = -1
                        while (true) {
                            if (cancelled()) throw kotlinx.coroutines.CancellationException("stopped")
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > max) throw IOException("too long")
                            raf.write(buf, 0, n)
                            val pct = (total * 100 / max).toInt()
                            if (progress != null && pct != shown) { shown = pct; progress(pct) }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            return
        }
        throw IOException("too many redirects")
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
