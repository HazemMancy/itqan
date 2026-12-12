package com.hazem.itqan.mushaf

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * The Mushaf page fonts packed in a few zip files ("packs"), so the whole Mushaf downloads in eight requests instead of
 * 604. `assets/mushaf/packs.txt` lists each pack's file name and the pages it holds; the "Mushaf fonts" workflow builds
 * the packs from the same list and publishes them on this app's GitHub release. A font from a pack is only kept when its
 * size and SHA-256 match `fonts.txt`, exactly as for a single page.
 *
 * Nothing here touches Android, so the unit tests run it as is.
 */
object MushafPacks {
    data class Pack(val name: String, val pages: IntRange)

    data class Installed(val pages: List<Int>, val bad: Int)

    private val ENTRY = Regex("""(?:.*/)?QCF2(\d{3})\.ttf""")

    /** Reads `packs.txt`: one pack per line, "name first last". */
    fun parse(text: String): List<Pack> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line ->
            val (name, first, last) = line.split(Regex("\\s+"))
            Pack(name, first.toInt()..last.toInt())
        }
        .toList()

    /** The full length from a Content-Range header such as "bytes 100-199/1000", or null when it gives none. */
    fun totalFromContentRange(header: String?): Long? =
        header?.substringAfterLast('/', "")?.trim()?.toLongOrNull()

    /**
     * Unpacks the fonts in [zip] that belong to [pack] into [dir] as QCF2NNN.ttf. Pages for which [skip] is true (already
     * on the phone) are left alone. Each font goes to a temporary file first and is renamed into place only when its size
     * and SHA-256 match [sizes] and [hashes]. Throws when the zip itself can't be read (a broken or cut-off download).
     */
    fun install(zip: File, dir: File, pack: Pack, sizes: LongArray, hashes: Array<String>, skip: (Int) -> Boolean): Installed {
        dir.mkdirs()
        val installed = mutableListOf<Int>()
        var bad = 0
        ZipFile(zip).use { z ->
            val entries = z.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val page = ENTRY.matchEntire(entry.name)?.groupValues?.get(1)?.toInt() ?: continue
                if (page !in pack.pages || page >= sizes.size || skip(page)) continue
                // The file name is built here, never taken from the zip, so an entry can't write outside [dir].
                val name = "QCF2%03d.ttf".format(page)
                val tmp = File(dir, "$name.zpart")
                val md = MessageDigest.getInstance("SHA-256")
                var total = 0L
                try {
                    z.getInputStream(entry).use { input ->
                        tmp.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > sizes[page]) throw IOException("too large")
                                md.update(buf, 0, n)
                                output.write(buf, 0, n)
                            }
                        }
                    }
                    val sha = md.digest().joinToString("") { "%02x".format(it) }
                    if (total == sizes[page] && sha == hashes[page] && tmp.renameTo(File(dir, name))) installed += page else bad++
                } catch (e: IOException) {
                    bad++
                } finally {
                    tmp.delete()
                }
            }
        }
        return Installed(installed.sorted(), bad)
    }
}
