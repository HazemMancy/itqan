package com.hazem.itqan

import com.hazem.itqan.drive.BackupSummary
import com.hazem.itqan.drive.DriveApi
import com.hazem.itqan.drive.DriveError
import com.hazem.itqan.drive.DriveFile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import kotlin.concurrent.thread

/** The calls to Google Drive, against a small stand-in for it that keeps files as Drive's own documentation describes. */
class DriveApiTest {
    private class Kept(val id: String, val bytes: ByteArray, val meta: JSONObject)

    private val files = ArrayList<Kept>()
    private val asked = ArrayList<String>()
    private var status = 0
    private var spoil = false
    private var pageSize = 100
    private val server = ServerSocket(0)
    private val api = DriveApi("token-1", "http://127.0.0.1:${server.localPort}")

    init {
        thread(isDaemon = true) { while (!server.isClosed) runCatching { server.accept() }.getOrNull()?.let { s -> s.use { answer(it) } } }
    }

    @After fun close() = server.close()

    private fun line(i: InputStream): String {
        val b = StringBuilder()
        while (true) {
            val c = i.read()
            if (c < 0 || c == '\n'.code) return b.toString().trimEnd('\r')
            b.append(c.toChar())
        }
    }

    private fun answer(s: Socket) {
        val i = s.getInputStream().buffered()
        val (method, path) = line(i).split(' ')
        val head = generateSequence { line(i).ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val body = i.readNBytes(head["content-length"]?.toInt() ?: 0)
        asked += "$method $path"
        var code = 200
        var out = ByteArray(0)
        fun kept(k: Kept) = JSONObject(k.meta.toString()).put("id", k.id).put("size", "${k.bytes.size}").put("md5Checksum", DriveApi.md5(k.bytes))
        when {
            head["authorization"] != "Bearer token-1" -> code = 401
            status != 0 -> code = status
            method == "POST" -> {
                assertTrue(path.startsWith("/upload/drive/v3/files?uploadType=multipart"))
                val mark = "--" + head.getValue("content-type").substringAfter("boundary=")
                val text = String(body, Charsets.ISO_8859_1)
                val parts = text.split(mark).drop(1).dropLast(1).map { it.substringAfter("\r\n\r\n").removeSuffix("\r\n").toByteArray(Charsets.ISO_8859_1) }
                val k = Kept("f${files.size + 1}", if (spoil) parts[1].copyOf(3) else parts[1], JSONObject(String(parts[0])))
                assertEquals("appDataFolder", k.meta.getJSONArray("parents").getString(0))
                files += k
                out = kept(k).toString().toByteArray()
            }
            method == "DELETE" -> code = if (files.removeAll { it.id == path.substringAfterLast('/') }) 204 else 404
            path.contains("alt=media") -> files.firstOrNull { path.contains("/${it.id}?") }?.let { out = it.bytes } ?: run { code = 404 }
            path.contains("/about?") -> out = """{"user":{"emailAddress":"reader@example.com"}}""".toByteArray()
            else -> {
                assertTrue(path.contains("spaces=appDataFolder"))
                val from = path.substringAfter("pageToken=", "0").toInt()
                val some = files.drop(from).take(pageSize)
                val o = JSONObject().put("files", JSONArray(some.map(::kept)))
                if (from + some.size < files.size) o.put("nextPageToken", "${from + some.size}")
                out = o.toString().toByteArray()
            }
        }
        val r = ByteArrayOutputStream()
        r.write("HTTP/1.1 $code X\r\nConnection: close\r\nContent-Length: ${out.size}\r\n\r\n".toByteArray())
        r.write(out)
        s.getOutputStream().write(r.toByteArray())
        s.getOutputStream().flush()
    }

    private fun put(text: String, day: Long = 20000, at: Long = day * 1000) = api.create(text, "phone-a", "Galaxy M52", day, at, "1.13.0", BackupSummary(12, 146, 8, 7))

    @Test fun savedAndBroughtBackWhole() {
        val text = """{"app":"itqan","note":"ورد التلاوة ١٢"}""" + "\r\n--itqan\r\n" + "x".repeat(200_000)
        val f = put(text)
        val back = api.list().single()
        assertEquals(f, back)
        assertEquals(BackupSummary(12, 146, 8, 7), back.summary)
        assertEquals(text, api.download(back))
        assertEquals("reader@example.com", api.email())
    }

    @Test fun everyPageOfTheListIsRead() {
        pageSize = 2
        repeat(5) { put("t$it", 20000L + it) }
        assertEquals(listOf(20004L, 20003L, 20002L, 20001L, 20000L), api.list().map { it.day })
    }

    @Test fun aSpoiltUploadIsNotCountedAndLeavesNothing() {
        spoil = true
        assertThrows(java.io.IOException::class.java) { put("a whole backup") }
        assertTrue(files.isEmpty())
    }

    @Test fun aSpoiltDownloadIsRefused() {
        val f = put("a whole backup")
        assertThrows(java.io.IOException::class.java) { api.download(f.copy(md5 = "0")) }
    }

    @Test fun refusalsAreToldApart() {
        assertEquals(401, assertThrows(DriveError::class.java) { DriveApi("old", "http://127.0.0.1:${server.localPort}").list() }.code)
        status = 403
        assertEquals(403, assertThrows(DriveError::class.java) { api.list() }.code)
        status = 0
        api.delete("gone") // already deleted: nothing to say
    }

    @Test fun whatIsKept() {
        val first = LocalDate.of(2026, 9, 1).toEpochDay()
        // A backup every day for four months, two on the last day.
        val all = (0 until 115).map { DriveFile("d$it", "a", "", first + it, (first + it) * 10, 1, "", "", BackupSummary()) } +
            DriveFile("last", "a", "", first + 114, (first + 114) * 10 + 5, 1, "", "", BackupSummary())
        val extra = DriveApi.extra(all).map { it.id }.toSet()
        val kept = all.filter { it.id !in extra }
        assertEquals("last", kept.maxBy { it.savedAt }.id)
        assertTrue("d114" in extra)
        // Seven days, and the last of October and November (December's is among the days).
        assertEquals(9, kept.size)
        assertEquals(listOf(10, 11), kept.sortedBy { it.day }.take(2).map { LocalDate.ofEpochDay(it.day).monthValue })
        assertTrue(DriveApi.extra(kept).isEmpty())
        assertTrue(DriveApi.extra(emptyList()).isEmpty())
    }
}
