package com.hazem.itqan.salah

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * The reader's own adhans: audio files they add from the phone or from a link, copied into the app's own storage so
 * they keep playing if the original is moved or deleted. Nothing here is uploaded or shared; each stays on the phone.
 */
object MyAdhans {
    const val MAX_BYTES = 40L * 1024 * 1024

    class Failed(val reason: Reason) : Exception(reason.name)
    enum class Reason { NOT_HTTPS, NOT_AUDIO, TOO_BIG, NETWORK }

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "adhan/mine").apply { mkdirs() }

    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && !f.name.endsWith(".part") }.orEmpty().sortedBy { it.lastModified() }

    /** The setting value for [f]: a "file:" sound. */
    fun value(f: File) = "file:" + Uri.fromFile(f)

    /** The file behind a "file:" setting value, when it is one of these. */
    fun fileOf(context: Context, value: String): File? {
        if (!value.startsWith("file:")) return null
        val u = Uri.parse(value.removePrefix("file:"))
        if (u.scheme != "file") return null
        val f = File(u.path ?: return null)
        return f.takeIf { it.parentFile?.canonicalPath == dir(context).canonicalPath }
    }

    fun delete(f: File) = f.delete()

    /** Copies an audio file the reader picked into the app. */
    fun import(context: Context, uri: Uri): File {
        val cr = context.contentResolver
        val name = runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment ?: "adhan"
        val input = cr.openInputStream(uri) ?: throw Failed(Reason.NOT_AUDIO)
        return save(context, name, input)
    }

    /** Downloads an audio file from an https link into the app. Runs on the calling thread. */
    fun download(context: Context, link: String, progress: (Float) -> Unit = {}): File {
        val url = runCatching { URL(link.trim()) }.getOrNull()
        if (url == null || url.protocol != "https") throw Failed(Reason.NOT_HTTPS)
        val c = try {
            (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }.also { it.responseCode }
        } catch (e: Exception) {
            throw Failed(Reason.NETWORK)
        }
        // A redirect may only lead to another https address.
        if (c.url.protocol != "https") throw Failed(Reason.NOT_HTTPS)
        if (c.responseCode !in 200..299) throw Failed(Reason.NETWORK)
        val type = c.contentType.orEmpty().lowercase()
        if (type.startsWith("text/") || type.contains("html") || type.contains("json")) throw Failed(Reason.NOT_AUDIO)
        val length = c.contentLengthLong
        if (length > MAX_BYTES) throw Failed(Reason.TOO_BIG)
        val name = c.getHeaderField("Content-Disposition")?.let { Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(it)?.groupValues?.get(1) }
            ?: c.url.path.substringAfterLast('/').ifBlank { "adhan" }
        return try {
            c.inputStream.use { save(context, runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name), it, length, progress) }
        } catch (e: Failed) {
            throw e
        } catch (e: Exception) {
            throw Failed(Reason.NETWORK)
        }
    }

    private fun save(context: Context, rawName: String, input: InputStream, length: Long = -1, progress: (Float) -> Unit = {}): File {
        val base = rawName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(60).ifBlank { "adhan" }
        val ext = rawName.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{2,4}")) } ?: "mp3"
        val dir = dir(context)
        var f = File(dir, "$base.$ext")
        var n = 2
        while (f.exists()) f = File(dir, "$base ($n).$ext").also { n++ }
        val part = File(dir, f.name + ".part")
        try {
            input.use { inp ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var got = 0L
                    while (true) {
                        val r = inp.read(buf)
                        if (r < 0) break
                        got += r
                        if (got > MAX_BYTES) throw Failed(Reason.TOO_BIG)
                        out.write(buf, 0, r)
                        if (length > 0) progress(got.toFloat() / length)
                    }
                }
            }
            // Only a file Android can play as audio is kept.
            val ms = MediaMetadataRetriever().run {
                try {
                    setDataSource(part.path)
                    extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?.takeIf { extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes" }
                } catch (e: Exception) {
                    null
                } finally {
                    runCatching { release() }
                }
            }
            if (ms == null || ms <= 0) throw Failed(Reason.NOT_AUDIO)
            if (!part.renameTo(f)) throw Failed(Reason.NOT_AUDIO)
            return f
        } finally {
            part.delete()
        }
    }
}
