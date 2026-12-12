package com.hazem.itqan.mushaf

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import com.hazem.itqan.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipException
import kotlin.coroutines.coroutineContext

/**
 * The KFGQPC QCF v2 page fonts of the Madinah Mushaf: one font per page (604 in all, about 200 MB together), kept on
 * the phone once downloaded. The surah-title and basmala font (QCF2BSML) ships inside the app.
 *
 * The files are the King Fahd Complex fonts as mirrored by nuqayah/qpc-fonts, pinned to one commit. `assets/mushaf/
 * fonts.txt` holds each page's exact size and SHA-256, so a file is only kept when it is exactly that font. Each font is
 * tried from three places in turn, so one blocked or slow address doesn't stop the Mushaf: this app's own GitHub
 * release (the same place the updater downloads from), GitHub's raw file server, and the jsDelivr CDN.
 *
 * The whole-Mushaf download doesn't fetch 604 files: it fetches the eight zip packs of [MushafPacks] from the release,
 * resuming a pack where it stopped, and only falls back to single pages for what the packs didn't bring.
 */
object MushafFonts {
    private const val COMMIT = "8a4f39d563ea69c994416a1692827e38156c548d"
    const val RELEASE_TAG = "mushaf-fonts-v2"
    private val MIRRORS = listOf(
        "https://github.com/HazemMancy/itqan/releases/download/$RELEASE_TAG/",
        "https://raw.githubusercontent.com/nuqayah/qpc-fonts/$COMMIT/mushaf-v2/",
        "https://cdn.jsdelivr.net/gh/nuqayah/qpc-fonts@$COMMIT/mushaf-v2/",
    )
    private const val MAX_BYTES = 3_000_000L
    private const val MAX_PACK_BYTES = 60_000_000L
    private const val PACK_BASE = "https://github.com/HazemMancy/itqan/releases/download/$RELEASE_TAG/"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val faces = LruCache<Int, Typeface>(16)
    @Volatile private var titles: Typeface? = null
    @Volatile private var manifest: Manifest? = null

    /** The mirror that answered last, tried first next time. */
    @Volatile private var preferred = 0

    /** Why the last download failed, as a short code for mushafErrorText() ("offline", "http:404"...), or null. */
    @Volatile var lastError: String? = null
        private set

    /** Every byte received from the network, for the download speed shown on screen. */
    val received = AtomicLong()
    @Volatile private var packs: List<MushafPacks.Pack>? = null

    class Manifest(val sizes: LongArray, val hashes: Array<String>) {
        val totalBytes: Long get() = sizes.sum()
    }

    /** The exact size and SHA-256 of every page font, from the app's assets. */
    fun manifest(context: Context): Manifest = manifest ?: synchronized(this) {
        manifest ?: run {
            val sizes = LongArray(MushafLayout.PAGE_COUNT + 1)
            val hashes = Array(MushafLayout.PAGE_COUNT + 1) { "" }
            context.applicationContext.assets.open("mushaf/fonts.txt").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.forEach { line ->
                    val (page, size, sha) = line.trim().split(' ')
                    sizes[page.toInt()] = size.toLong()
                    hashes[page.toInt()] = sha
                }
            }
            Manifest(sizes, hashes).also { manifest = it }
        }
    }

    /** The zip packs that hold all the page fonts, from the app's assets. */
    fun packs(context: Context): List<MushafPacks.Pack> = packs ?: synchronized(this) {
        packs ?: MushafPacks.parse(context.applicationContext.assets.open("mushaf/packs.txt").bufferedReader().readText()).also { packs = it }
    }

    fun fileName(page: Int) = "QCF2%03d.ttf".format(page)

    /** Where the font folder lives, for the free-space check before the whole-Mushaf download. */
    fun folder(context: Context): File = dir(context)

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "mushaf/qcf2").apply { mkdirs() }

    fun file(context: Context, page: Int) = File(dir(context), fileName(page))

    /** True when the page's font is on the phone already, at its exact size. */
    fun isCached(context: Context, page: Int) = file(context, page).length() == manifest(context).sizes[page]

    /** How many page fonts are on the phone, and their bytes. Reads the disk: call it off the main thread. */
    fun cachedCount(context: Context): Pair<Int, Long> {
        val m = manifest(context)
        var n = 0
        var bytes = 0L
        for (p in 1..MushafLayout.PAGE_COUNT) if (isCached(context, p)) { n++; bytes += m.sizes[p] }
        return n to bytes
    }

    /** The page's font, from memory, the phone or the internet; null when it can't be had now. */
    suspend fun page(context: Context, page: Int): Typeface? {
        faces.get(page)?.let { return it }
        return withContext(Dispatchers.IO) {
            if (ensure(context, page)) {
                faces.get(page) ?: runCatching { Typeface.createFromFile(file(context, page)) }.getOrNull()?.also { faces.put(page, it) }
            } else null
        }
    }

    /** Makes sure the page's font is on the phone, downloading it when it isn't. True when it is there. */
    suspend fun ensure(context: Context, page: Int): Boolean {
        if (isCached(context, page)) return true
        val mutex = locks.getOrPut(page) { Mutex() }
        return mutex.withLock {
            isCached(context, page) || withContext(Dispatchers.IO) { download(context, page) }
        }
    }

    /** Fetches the fonts of the pages around [page] in the background, so turning pages doesn't wait. */
    fun prefetch(context: Context, page: Int) {
        val app = context.applicationContext
        scope.launch {
            for (p in listOf(page + 1, page - 1, page + 2, page + 3)) {
                if (p in 1..MushafLayout.PAGE_COUNT) ensure(app, p)
            }
        }
    }

    /** The surah-title and basmala font, from the app's assets. */
    fun titles(context: Context): Typeface =
        titles ?: Typeface.createFromAsset(context.applicationContext.assets, "mushaf/QCF2BSML.ttf").also { titles = it }

    /** Tries each mirror, the one that worked last first, and keeps the file only when its size and SHA-256 match. */
    private suspend fun download(context: Context, page: Int): Boolean {
        val m = manifest(context)
        val target = file(context, page)
        val part = File(target.parentFile, target.name + ".part")
        val start = preferred
        var error: String? = null
        for (k in MIRRORS.indices) {
            coroutineContext.ensureActive()
            val i = (start + k) % MIRRORS.size
            try {
                fetch(MIRRORS[i] + fileName(page), part, m.sizes[page])
                if (part.length() != m.sizes[page]) throw IOException("size")
                if (sha256(part) != m.hashes[page]) throw IOException("checksum")
                if (!part.renameTo(target)) throw IOException("rename")
                preferred = i
                lastError = null
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = code(e)
            } finally {
                part.delete()
            }
        }
        lastError = error
        return false
    }

    /** Records why a pack failed, so the screen can say it. */
    fun noteError(e: Throwable) {
        lastError = code(e)
    }

    /** A short, stable code for an error, which mushafErrorText() turns into words on screen. */
    fun code(e: Throwable): String = when (e) {
        is HttpError -> "http:${e.status}"
        is UnknownHostException -> "offline"
        is SocketTimeoutException -> "timeout"
        is ZipException -> "broken"
        is java.net.ConnectException, is java.net.NoRouteToHostException -> "offline"
        is javax.net.ssl.SSLException -> "secure"
        is IOException -> when (e.message) {
            "checksum", "size", "broken" -> "broken"
            "storage" -> "storage"
            else -> "lost"
        }
        else -> (e.message ?: e.javaClass.simpleName).take(60)
    }

    private class HttpError(val status: Int) : IOException("HTTP $status")

    /** Thrown when the server says a resumed pack has nothing left to send: the file on the phone may be complete. */
    private class RangeDone : IOException("range done")

    private suspend fun fetch(url: String, out: File, expected: Long) {
        val conn = open(url, null)
        try {
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        received.addAndGet(n.toLong())
                        if (total > expected || total > MAX_BYTES) throw IOException("size")
                        output.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun packDir(context: Context) = File(context.applicationContext.filesDir, "mushaf/packs").apply { mkdirs() }

    /**
     * Downloads [pack] from the release into a file on the phone, picking up where an earlier try stopped (an HTTP Range
     * request), and returns that file. [progress] gets the bytes on the phone and the pack's full length (0 while it is
     * unknown). A dropped connection throws, and the part already downloaded stays for the next try.
     */
    suspend fun downloadPack(context: Context, pack: MushafPacks.Pack, progress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val part = File(packDir(context), pack.name + ".part")
        val have = part.length()
        val conn = try {
            open(PACK_BASE + pack.name, if (have > 0) have else null)
        } catch (e: RangeDone) {
            return@withContext part // nothing left to fetch: the unpacking checks every font
        }
        try {
            val resumed = conn.responseCode == 206
            val length = if (resumed) MushafPacks.totalFromContentRange(conn.getHeaderField("Content-Range")) ?: -1L
            else conn.contentLengthLong
            if (length > MAX_PACK_BYTES) throw IOException("size")
            var got = if (resumed) have else 0L
            progress(got, length.coerceAtLeast(0))
            conn.inputStream.use { input ->
                FileOutputStream(part, resumed).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        got += n
                        received.addAndGet(n.toLong())
                        if (got > MAX_PACK_BYTES) throw IOException("size")
                        output.write(buf, 0, n)
                        if (got - lastReport > 256 * 1024) {
                            lastReport = got
                            progress(got, length.coerceAtLeast(0))
                        }
                    }
                }
            }
            if (length > 0 && got != length) throw IOException("lost")
            progress(got, length.coerceAtLeast(got))
            part
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Unpacks a downloaded pack: every font that isn't on the phone yet and matches its size and SHA-256 is kept. A pack
     * that can't be read is deleted, so the next try downloads it afresh.
     */
    suspend fun installPack(context: Context, pack: MushafPacks.Pack, zip: File): MushafPacks.Installed = withContext(Dispatchers.IO) {
        val m = manifest(context)
        try {
            MushafPacks.install(zip, dir(context), pack, m.sizes, m.hashes) { isCached(context, it) }
        } catch (e: IOException) {
            zip.delete()
            throw ZipException("broken")
        }
    }

    /** Removes downloaded packs once their fonts are all unpacked. */
    fun clearPacks(context: Context) {
        packDir(context).listFiles()?.forEach { it.delete() }
    }

    /**
     * Opens [url], following up to five HTTPS redirects (GitHub release files redirect to their storage host). With
     * [from], asks for the file from that byte on; the answer is then 206 (the rest) or 200 (the whole file again).
     */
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
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                conn.disconnect()
                val next = URL(target, location)
                if (next.protocol != "https") throw IOException("insecure redirect")
                target = next
            } else if (code == 416 && from != null) {
                conn.disconnect()
                throw RangeDone()
            } else if (code !in 200..299) {
                conn.disconnect()
                throw HttpError(code)
            } else {
                return conn
            }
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
