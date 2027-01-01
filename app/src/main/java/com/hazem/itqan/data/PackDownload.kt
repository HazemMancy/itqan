package com.hazem.itqan.data

import com.hazem.itqan.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Downloads a file (a gzip, or with [plain] as it is) of known size and SHA-256 from the first of [mirrors] that gives it whole (resuming a download
 * cut off before), then unpacks it and checks what comes out. Used for the optional data packs kept in our repository.
 */
class PackDownload(
    private val mirrors: List<String>,
    private val gzBytes: Long,
    private val gzSha256: String,
    private val bytes: Long,
    private val sha256: String,
    /** The address gives the file itself, not a gzip of it: nothing to unpack. */
    private val plain: Boolean = false,
    /** Asked before each connection and as the bytes come: false stops it (work in the background must not go on over mobile data). */
    private val mayGoOn: () -> Boolean = { true },
) {
    /** A file that came whole but wrong: it is not resumed, here or from the next mirror. */
    class Damaged(message: String) : IOException(message)

    /** [mayGoOn] said no; what came so far is kept for the next time. */
    class Stopped : IOException("stopped")

    /** Fetches into [part] and unpacks to [target]; [progress] gets 0..1 while downloading. */
    fun run(part: File, target: File, progress: (Float) -> Unit, unpacking: () -> Unit) {
        var last: IOException? = null
        var got = false
        for (url in mirrors) {
            try {
                download(url, part, progress)
                got = true
                break
            } catch (e: IOException) {
                last = e
                if (e is Damaged) part.delete()
            }
        }
        if (!got) throw last ?: IOException("download failed")
        unpacking()
        if (plain) {
            target.delete()
            if (!part.renameTo(target)) throw IOException("could not save the file")
            return
        }
        unpack(part, target)
        part.delete()
    }

    private fun download(url: String, part: File, progress: (Float) -> Unit) {
        var tries = 0
        while (true) {
            try {
                fetch(url, part, progress)
                break
            } catch (e: IOException) {
                if (++tries >= TRIES || e is Damaged || e is Stopped) throw e
                Thread.sleep(2_000L * tries)
            }
        }
        if (part.length() != gzBytes || sha256(part) != gzSha256) {
            part.delete()
            throw Damaged("the download is damaged")
        }
    }

    private fun unpack(gz: File, target: File) {
        val tmp = File(target.path + ".tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        GZIPInputStream(gz.inputStream().buffered(256 * 1024)).use { input ->
            tmp.outputStream().buffered(256 * 1024).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            }
        }
        val got = hex(digest.digest())
        if (got != sha256 || tmp.length() != bytes) {
            tmp.delete()
            gz.delete()
            throw IOException("the unpacked file is damaged")
        }
        target.delete()
        if (!tmp.renameTo(target)) throw IOException("could not save the file")
    }

    private fun fetch(url: String, part: File, progress: (Float) -> Unit) {
        val have = if (part.isFile) part.length() else 0L
        if (have > gzBytes) part.delete()
        if (have == gzBytes) return // already whole; the checksum decides
        val from = if (have in 1 until gzBytes) have else 0L
        if (!mayGoOn()) throw Stopped()
        val conn = open(url, from.takeIf { it > 0 })
        try {
            if (conn.responseCode == 416) return
            val resumed = conn.responseCode == 206
            val total = if (resumed) from + conn.contentLengthLong else conn.contentLengthLong
            if (total > gzBytes) throw Damaged("unexpected size $total")
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, resumed).use { out ->
                    val buf = ByteArray(128 * 1024)
                    var done = if (resumed) from else 0L
                    var shown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > gzBytes) throw Damaged("too large")
                        val pct = (done * 100 / gzBytes).toInt()
                        if (pct != shown) {
                            if (!mayGoOn()) throw Stopped()
                            shown = pct
                            progress((pct / 100f).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, from: Long?): HttpURLConnection {
        var target = URL(url)
        repeat(6) {
            val conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
                if (from != null) setRequestProperty("Range", "bytes=$from-")
            }
            val code = conn.responseCode
            if (code == 416) return conn
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                conn.disconnect()
                val next = URL(target, location)
                if (next.protocol != "https") throw IOException("insecure redirect")
                target = next
            } else if (code !in 200..299) {
                conn.disconnect()
                throw IOException("HTTP $code")
            } else {
                return conn
            }
        }
        throw IOException("too many redirects")
    }

    companion object {
        private const val TRIES = 4

        fun sha256(f: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                }
            }
            return hex(digest.digest())
        }

        private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }
}
