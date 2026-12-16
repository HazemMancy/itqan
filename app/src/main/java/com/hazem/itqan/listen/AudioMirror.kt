package com.hazem.itqan.listen

import com.hazem.itqan.BuildConfig
import com.hazem.itqan.recite.AyahRef
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Our own copy of each reciter's audio, kept in the Itqan repository by the workflow "Reciter audio mirror": for each
 * reciter a prerelease "audio-v1-<reciter id>" with 114 files (each surah's ayah files joined end to end, "001.mp3" ...)
 * and "index-v1.txt", one line per ayah: "surah ayah length sha256". The app downloads a reciter's index once (and checks
 * it against the SHA-256 below), then reads each ayah from its surah's file with a range request and checks it too.
 */
object AudioMirror {
    private const val BASE = "https://github.com/HazemMancy/itqan/releases/download/audio-v1-"

    /** The SHA-256 of each reciter's index-v1.txt; a reciter not listed has no copy yet and plays from the original. */
    val INDEX_SHA256: Map<String, String> = mapOf(
        // AUDIO_INDEX_SHA256 (filled from the mirror's releases)
        "ar.husary" to "c012634b06249276ffb0c1a2397242076e3d49ed3c061c92c8e05d2ccd1996d2",
        "ar.minshawi" to "792f5736322cc64727f68b468aef2a1579788f0ba9c465aaa9f7ebc57c0a2d57",
        "ar.alafasy" to "843cb0dc02579cfb378aa7bd669ee1c5850b0da35ac5a1c11e51963543c939eb",
        "ar.mahermuaiqly" to "5133f20f7eebe315979aa2795d6a9eb62131b56f00f6b4ed452b7d1c5f8b6acc",
        "ar.hudhaify" to "17e02e74641e4321ddbe4654e74b5fac1d0cc716abe0cfac511b70e61f617a59",
        "ar.muhammadayyoub" to "37f822712876c7e6f0eafc0ef973764e67470adaac09f98c1a9bd70bb8be59ec",
        "ar.shaatree" to "4493a39f2d07774e06720480a88a49a6f829a06760cace955d8564db09d9d757",
        "ea.alijaber" to "795d93560d65ed269c396475d787fadb5c22bd04c532424f8133a31837ec9894",
        "ea.yasserdossari" to "eb3286e879c8cc4d583e01d3d1c7a87225530acfdd99648b914acbb3d6acb895",
        "ea.nasserqatami" to "c4216e041691092c8d3f23e65d24e2dfb92ffeb50c7a973e837ae2ce0667ded6",
        "ea.saudshuraim" to "1181442729b59ec758da1b3724c4bb29fbe1947b6b3b825a954a7b74666d9826",
        "ar.abdulbasitmurattal" to "9331fbcc150db1facbee6a8ff171c779f3ca838ba02c91fab37b22b1aee483bf",
        "ar.abdurrahmaansudais" to "263be9801706b1209281f9ed109bf2ffdbeda0e87450d18ddcc641a1d3a98880",
        "ar.abdullahbasfar" to "7d8d4942989209b35cb8918fe7b3c3f9e0b1b13c73eb1e9dd1e73efafb57b935",
        "ea.husarymujawwad" to "985bf15beaba28969d3d5d895830ef4a5b7c770b14ac93067403f1a509a9cbec",
        "ea.husarymuallim" to "67fb212a0e778fca458860eda85d5032c6b6e2f1e0f5d9c868918b0eca5faecb",
        "ea.abdulbasitmujawwad" to "263a063a420dee9443a94fe3f268a3bc54fbc18ddfafe550de585a7c29d99445",
        "ea.minshawimujawwad" to "28fab904d903e9a74e864083f8f20ef5cdc360f60cb28184be89aa33e1037081",
        "ea.banna" to "6f52f14b40f4ab5a066668ea4a96c3329e25f7f15af2f1d620d79243fd8af247",
    )

    /** Where an ayah's audio sits in its surah's file. */
    data class Slice(val offset: Long, val length: Long, val sha256: String)

    /** One reciter's index: for each surah, its ayahs' lengths and hashes in order. */
    class Index(val lengths: Array<LongArray>, val hashes: Array<Array<String>>) {
        fun slice(ref: AyahRef): Slice? {
            val l = lengths.getOrNull(ref.surah - 1) ?: return null
            if (ref.ayah !in 1..l.size) return null
            var off = 0L
            for (i in 0 until ref.ayah - 1) off += l[i]
            return Slice(off, l[ref.ayah - 1], hashes[ref.surah - 1][ref.ayah - 1])
        }
    }

    private val loaded = HashMap<String, Index>()

    /** Reads an index file's text: 6236 lines in Mushaf order. Null when it isn't one. */
    fun parse(text: String): Index? {
        val lengths = Array(114) { ArrayList<Long>() }
        val hashes = Array(114) { ArrayList<String>() }
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val p = line.trim().split(' ')
            if (p.size != 4) return null
            val s = p[0].toIntOrNull() ?: return null
            val a = p[1].toIntOrNull() ?: return null
            val len = p[2].toLongOrNull() ?: return null
            if (s !in 1..114 || a != lengths[s - 1].size + 1 || len < 1000 || p[3].length != 64) return null
            lengths[s - 1].add(len)
            hashes[s - 1].add(p[3])
        }
        if (lengths.sumOf { it.size } != 6236) return null
        return Index(Array(114) { lengths[it].toLongArray() }, Array(114) { hashes[it].toTypedArray() })
    }

    /** The reciter's index (downloaded into [dir] the first time), or null when our copy has no such reciter. */
    @Synchronized
    fun index(dir: File, reciter: String): Index? {
        loaded[reciter]?.let { return it }
        val want = INDEX_SHA256[reciter] ?: return null
        val f = File(dir, "index-v1.txt")
        if (!f.isFile || sha256(f) != want) {
            val part = File(dir, "index-v1.txt.part")
            fetch(URL("$BASE$reciter/index-v1.txt"), part, null)
            if (sha256(part) != want) {
                part.delete()
                throw IOException("index doesn't match")
            }
            if (!part.renameTo(f)) throw IOException("can't keep the index")
        }
        val idx = parse(f.readText()) ?: run { f.delete(); throw IOException("bad index") }
        loaded[reciter] = idx
        return idx
    }

    fun slice(dir: File, reciter: String, ref: AyahRef): Slice? = index(dir, reciter)?.slice(ref)

    /** Downloads one ayah from its surah's file in our copy into [target], checking its length and SHA-256. */
    fun download(reciter: String, surah: Int, slice: Slice, target: File) {
        val part = File(target.path + ".part")
        fetch(URL("$BASE$reciter/%03d.mp3".format(java.util.Locale.US, surah)), part, slice.offset until slice.offset + slice.length)
        if (part.length() != slice.length || sha256(part) != slice.sha256 || !part.renameTo(target)) {
            part.delete()
            throw IOException("audio doesn't match our index")
        }
    }

    /**
     * Downloads a whole surah from our copy and splits it into its ayahs' files ([target] names each ayah's file), each
     * checked against the index. Ayahs already on the phone are kept as they are.
     */
    fun downloadSurah(dir: File, reciter: String, surah: Int, target: (Int) -> File) {
        val idx = index(dir, reciter) ?: throw IOException("no copy of this reciter")
        val lengths = idx.lengths[surah - 1]
        val total = lengths.sum()
        val part = File(dir, "surah-%03d.part".format(java.util.Locale.US, surah))
        try {
            fetch(URL("$BASE$reciter/%03d.mp3".format(java.util.Locale.US, surah)), part, null, max = total)
            if (part.length() != total) throw IOException("surah file has the wrong length")
            java.io.DataInputStream(part.inputStream().buffered(256 * 1024)).use { input ->
                for (i in lengths.indices) {
                    val bytes = ByteArray(lengths[i].toInt())
                    input.readFully(bytes)
                    val f = target(i + 1)
                    if (f.isFile && f.length() > 1_000) continue
                    val md = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                    if (md != idx.hashes[surah - 1][i]) throw IOException("audio doesn't match our index")
                    val p = File(f.path + ".part")
                    p.writeBytes(bytes)
                    if (!p.renameTo(f)) { p.delete(); throw IOException("can't keep the audio") }
                }
            }
        } finally {
            part.delete()
        }
    }

    /** GET [url] into [out] (following https redirects, sending the range again on each), only [range] when given. */
    private fun fetch(url: URL, out: File, range: LongRange?, max: Long = 8L shl 20) {
        var u = url
        repeat(6) {
            val conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
                if (range != null) setRequestProperty("Range", "bytes=${range.first}-${range.last}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val next = URL(u, conn.getHeaderField("Location") ?: throw IOException("redirect without location"))
                    if (next.protocol != "https") throw IOException("insecure redirect")
                    u = next
                    return@repeat
                }
                if (range != null && code != 206) throw IOException("no range support (HTTP $code)")
                if (range == null && code !in 200..299) throw IOException("HTTP $code")
                val limit = range?.let { it.last - it.first + 1 } ?: max
                conn.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > limit) throw IOException("too long")
                            o.write(buf, 0, n)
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
