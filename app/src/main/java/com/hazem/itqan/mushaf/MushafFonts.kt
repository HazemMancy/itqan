package com.hazem.itqan.mushaf

import android.content.Context
import android.graphics.Typeface
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * The KFGQPC QCF v2 page fonts of the Madinah Mushaf: one font per page (about 340 KB each, 604 in all), downloaded
 * the first time a page is opened and kept on the phone. They come from the nuqayah/qpc-fonts mirror of the King Fahd
 * Complex fonts, pinned to one commit so the files never change under the app. The surah-title and basmala font
 * (QCF2BSML) ships inside the app.
 */
object MushafFonts {
    private const val COMMIT = "8a4f39d563ea69c994416a1692827e38156c548d"
    private const val BASE = "https://raw.githubusercontent.com/nuqayah/qpc-fonts/$COMMIT/mushaf-v2/"
    private const val MIN_BYTES = 20_000L
    private const val MAX_BYTES = 3_000_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val faces = LruCache<Int, Typeface>(16)
    @Volatile private var titles: Typeface? = null

    fun fileName(page: Int) = "QCF2%03d.ttf".format(page)

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "mushaf/qcf2").apply { mkdirs() }

    fun file(context: Context, page: Int) = File(dir(context), fileName(page))

    /** True when the page's font is on the phone already. */
    fun isCached(context: Context, page: Int) = file(context, page).length() >= MIN_BYTES

    /** The page's font, from memory, the phone or the internet; null when it can't be had now. */
    suspend fun page(context: Context, page: Int): Typeface? {
        faces.get(page)?.let { return it }
        val mutex = locks.getOrPut(page) { Mutex() }
        return mutex.withLock {
            faces.get(page) ?: withContext(Dispatchers.IO) {
                val f = file(context, page)
                if (!valid(f)) download(page, f)
                if (valid(f)) runCatching { Typeface.createFromFile(f) }.getOrNull()?.also { faces.put(page, it) } else null
            }
        }
    }

    /** Fetches the fonts of the pages around [page] in the background, so turning pages doesn't wait. */
    fun prefetch(context: Context, page: Int) {
        val app = context.applicationContext
        scope.launch {
            for (p in listOf(page + 1, page - 1, page + 2, page + 3)) {
                if (p !in 1..MushafLayout.PAGE_COUNT || isCached(app, p)) continue
                val mutex = locks.getOrPut(p) { Mutex() }
                mutex.withLock { val f = file(app, p); if (!valid(f)) download(p, f) }
            }
        }
    }

    /** The surah-title and basmala font, from the app's assets. */
    fun titles(context: Context): Typeface =
        titles ?: Typeface.createFromAsset(context.applicationContext.assets, "mushaf/QCF2BSML.ttf").also { titles = it }

    /** A TrueType file of a sensible size: starts with the TrueType version 1.0 tag. */
    private fun valid(f: File): Boolean {
        if (f.length() !in MIN_BYTES..MAX_BYTES) return false
        return runCatching {
            f.inputStream().use { val b = ByteArray(4); it.read(b) == 4 && b[0] == 0.toByte() && b[1] == 1.toByte() && b[2] == 0.toByte() && b[3] == 0.toByte() }
        }.getOrDefault(false)
    }

    private fun download(page: Int, target: File) {
        val part = File(target.parentFile, target.name + ".part")
        try {
            val conn = URL(BASE + fileName(page)).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            try {
                if (conn.responseCode != 200) return
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) return
                            out.write(buf, 0, n)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (valid(part)) part.renameTo(target)
        } catch (_: Exception) {
            // No internet or a broken transfer: the page shows the app's own text and offers to try again.
        } finally {
            part.delete()
        }
    }
}
