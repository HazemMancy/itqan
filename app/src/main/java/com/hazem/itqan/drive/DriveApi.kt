package com.hazem.itqan.drive

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth

/** What a backup holds, in a few numbers: enough to tell two of them apart before one takes the other's place. */
data class BackupSummary(
    /** Portions memorized, pages read in the running khatma, tasks on the list, days with a recitation. */
    val memorized: Int = 0,
    val khatma: Int = 0,
    val tasks: Int = 0,
    val days: Int = 0,
) {
    val empty: Boolean get() = memorized == 0 && khatma == 0 && tasks == 0 && days == 0
}

/** One backup in the account's own Itqan folder. [device] is a random id of the phone that wrote it, [phone] its model. */
data class DriveFile(
    val id: String, val device: String, val phone: String, val day: Long, val savedAt: Long, val size: Long, val md5: String, val app: String, val summary: BackupSummary,
)

/** An answer of Drive other than success. 401: the permission has ended, 403: refused, 404: no longer there. */
class DriveError(val code: Int, message: String) : IOException(message)

/**
 * The few calls Itqan makes to Google Drive, all inside the app's own hidden folder ("appDataFolder"): it can't see any
 * other file of the account. Nothing is ever changed in place: a new backup is written and checked, and only then are
 * older ones removed.
 */
class DriveApi(private val token: String, private val base: String = "https://www.googleapis.com") {

    /** The account's email, to show which account the backups are in. */
    fun email(): String = JSONObject(text("GET", "/drive/v3/about?fields=" + enc("user(emailAddress)"))).optJSONObject("user")?.optString("emailAddress").orEmpty()

    /** Every backup in the folder, newest first. */
    fun list(): List<DriveFile> {
        val out = ArrayList<DriveFile>()
        var page: String? = null
        do {
            val o = JSONObject(
                text(
                    "GET", "/drive/v3/files?spaces=appDataFolder&pageSize=100&fields=" + enc("nextPageToken,files(id,name,size,md5Checksum,appProperties)") +
                        (page?.let { "&pageToken=" + enc(it) } ?: ""),
                ),
            )
            val files = o.optJSONArray("files")
            for (i in 0 until (files?.length() ?: 0)) read(files!!.getJSONObject(i))?.let { out += it }
            page = o.optString("nextPageToken").ifBlank { null }
        } while (page != null)
        return out.sortedByDescending { it.savedAt }
    }

    private fun read(f: JSONObject): DriveFile? {
        val p = f.optJSONObject("appProperties") ?: return null
        val device = p.optString("device").ifBlank { return null }
        fun n(k: String) = p.optString(k).toIntOrNull() ?: 0
        return DriveFile(
            f.optString("id"), device, p.optString("phone"), p.optString("day").toLongOrNull() ?: return null, p.optString("savedAt").toLongOrNull() ?: return null,
            f.optString("size").toLongOrNull() ?: 0, f.optString("md5Checksum"), p.optString("app"), BackupSummary(n("memorized"), n("khatma"), n("tasks"), n("days")),
        )
    }

    /** Writes a new backup and checks that what Drive holds is what was sent; throws when it isn't. */
    fun create(content: String, device: String, phone: String, day: Long, savedAt: Long, app: String, s: BackupSummary): DriveFile {
        val bytes = content.toByteArray()
        val props = JSONObject()
        mapOf(
            "device" to device, "phone" to short(phone), "day" to "$day", "savedAt" to "$savedAt", "app" to app,
            "memorized" to "${s.memorized}", "khatma" to "${s.khatma}", "tasks" to "${s.tasks}", "days" to "${s.days}",
        ).forEach { (k, v) -> props.put(k, v) }
        val meta = JSONObject().put("name", "itqan-${LocalDate.ofEpochDay(day)}.json").put("parents", org.json.JSONArray(listOf("appDataFolder"))).put("appProperties", props)
        val b = "itqan" + md5(bytes)
        val body = ByteArrayOutputStream()
        body.write("--$b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$b\r\nContent-Type: application/json\r\n\r\n".toByteArray())
        body.write(bytes)
        body.write("\r\n--$b--\r\n".toByteArray())
        val o = JSONObject(text("POST", "/upload/drive/v3/files?uploadType=multipart&fields=" + enc("id,size,md5Checksum"), body.toByteArray(), "multipart/related; boundary=$b"))
        val id = o.optString("id")
        if (id.isBlank() || o.optString("md5Checksum") != md5(bytes)) {
            if (id.isNotBlank()) runCatching { delete(id) }
            throw IOException("the backup on Drive is not what was sent")
        }
        return DriveFile(id, device, short(phone), day, savedAt, bytes.size.toLong(), md5(bytes), app, s)
    }

    /** A backup's text, checked against the sum Drive keeps for it. */
    fun download(f: DriveFile): String {
        val bytes = call("GET", "/drive/v3/files/${enc(f.id)}?alt=media", null, null)
        if (f.md5.isNotBlank() && md5(bytes) != f.md5) throw IOException("the backup did not arrive whole")
        return String(bytes)
    }

    fun delete(id: String) {
        try {
            call("DELETE", "/drive/v3/files/${enc(id)}", null, null)
        } catch (e: DriveError) {
            if (e.code != 404) throw e
        }
    }

    private fun text(method: String, path: String, body: ByteArray? = null, type: String? = null) = String(call(method, path, body, type))

    private fun call(method: String, path: String, body: ByteArray?, type: String?): ByteArray {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type)
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            if (code !in 200..299) throw DriveError(code, "Drive answered $code: " + (c.errorStream?.use { String(it.readBytes()) } ?: "").take(300))
            return if (code == 204) ByteArray(0) else c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun md5(b: ByteArray): String = MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }

        /** Drive keeps at most 124 bytes for a property's name and value together. */
        fun short(s: String): String {
            var t = s
            while (t.toByteArray().size > 100) t = t.dropLast(1)
            return t
        }

        /**
         * Which of one phone's backups to remove: all but the newest of each of the last 7 days it has, and the newest of
         * each of the last 3 months. The newest of all always stays.
         */
        fun extra(mine: List<DriveFile>): List<DriveFile> {
            val sorted = mine.sortedByDescending { it.savedAt }
            val days = sorted.distinctBy { it.day }.take(7)
            val months = sorted.distinctBy { YearMonth.from(LocalDate.ofEpochDay(it.day)) }.take(3)
            val keep = (days + months).map { it.id }.toSet()
            return sorted.filter { it.id !in keep }
        }
    }
}
