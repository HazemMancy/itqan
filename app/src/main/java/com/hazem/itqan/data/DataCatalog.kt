package com.hazem.itqan.data

import android.content.Context
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.update.Versions
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/**
 * A newer copy of one of the app's data parts, as our repository's catalogue lists it. [key] names the part ("hadith",
 * "tafsir/saadi", "file:adhkar/adhkar.json", "adhan:fajr-v1"), [name] the file it is kept under. With [gzBytes] the
 * download is a gzip of the file; without, the file itself. [schema] is the shape of the data: a part only takes a copy of
 * the shape this version of the app reads. [with] names the parts this copy goes with and the lowest version of each (the
 * narrator links count words in the hadith texts, say): they go in together or not at all.
 */
data class DataItem(
    val key: String,
    val schema: Int,
    val version: Int,
    val name: String,
    val urls: List<String>,
    val gzBytes: Long,
    val gzSha256: String,
    val bytes: Long,
    val sha256: String,
    val with: Map<String, Int> = emptyMap(),
    val minApp: String? = null,
) {
    val plain: Boolean get() = gzBytes == 0L

    fun download(mayGoOn: () -> Boolean = { true }) =
        if (plain) PackDownload(urls, bytes, sha256, bytes, sha256, plain = true, mayGoOn = mayGoOn)
        else PackDownload(urls, gzBytes, gzSha256, bytes, sha256, mayGoOn = mayGoOn)

    fun toJson(): JSONObject = JSONObject().apply {
        put("schema", schema); put("version", version); put("name", name); put("urls", JSONArray(urls))
        if (!plain) { put("gzBytes", gzBytes); put("gzSha256", gzSha256) }
        put("bytes", bytes); put("sha256", sha256)
        if (with.isNotEmpty()) put("with", JSONObject().also { o -> with.forEach { (k, v) -> o.put(k, v) } })
        minApp?.let { put("minApp", it) }
    }

    companion object {
        private val SHA = Regex("[0-9a-f]{64}")
        private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,80}")
        private const val LARGEST = 400_000_000L

        /** Reads an item and refuses one that can't be right, or whose file isn't in one of the [allowed] places. */
        fun parse(key: String, o: JSONObject, allowed: List<String>): DataItem {
            val urls = o.getJSONArray("urls").let { a -> List(a.length()) { a.getString(it) } }
            val gz = o.optLong("gzBytes", 0)
            val item = DataItem(
                key, o.optInt("schema", 1), o.getInt("version"), o.getString("name"), urls, gz, o.optString("gzSha256", ""),
                o.getLong("bytes"), o.getString("sha256"),
                o.optJSONObject("with")?.let { w -> w.keys().asSequence().associateWith { w.getInt(it) } } ?: emptyMap(),
                if (o.has("minApp")) o.getString("minApp") else null,
            )
            require(item.version > 0 && item.name.matches(NAME) && !item.name.contains("..")) { "$key: name" }
            require(item.sha256.matches(SHA) && (item.plain || item.gzSha256.matches(SHA))) { "$key: checksum" }
            require(item.bytes in 1..LARGEST && item.gzBytes in 0..LARGEST) { "$key: size" }
            require(urls.isNotEmpty() && urls.all { u -> ".." !in u && allowed.any { u.startsWith(it) } }) { "$key: address" }
            return item
        }
    }
}

/**
 * data/catalog.json on our repository's main branch: the newest copy of each data part, and what the app's own updates
 * wait for. It is how books, texts and adhans reach phones without a new version of the app ([DataRefresh]), and how a
 * release that went wrong is stopped before phones install it ([Catalog.stop]).
 */
object DataCatalog {
    /**
     * [waitHours]: how long after its publishing a release reaches phones by itself (the button in Settings doesn't wait).
     * [stop]: versions that must not be installed.
     */
    class Catalog(val waitHours: Int, val stop: Set<String>, val items: Map<String, DataItem>)

    private const val REPO = "HazemMancy/itqan"
    const val WAIT_HOURS = 24

    /** Where a data file may come from: our own repository and nowhere else (a test build adds its test place). */
    val ALLOWED: List<String> = listOf(
        "https://raw.githubusercontent.com/$REPO/", "https://github.com/$REPO/releases/download/",
    ) + listOfNotNull(BuildConfig.TEST_FEED.takeIf { it.isNotEmpty() }?.let { "$it/" })

    private val address: String
        get() = BuildConfig.TEST_FEED.takeIf { it.isNotEmpty() }?.let { "$it/catalog.json" }
            ?: "https://raw.githubusercontent.com/$REPO/main/data/catalog.json"

    @Volatile private var loaded: Catalog? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, "data/catalog.json")

    /** The catalogue as last read from the repository; null when it never was. */
    fun saved(context: Context): Catalog? = loaded ?: runCatching { parse(file(context).readText()) }.getOrNull()?.also { loaded = it }

    /** Reads the catalogue from the repository and keeps it. Throws when it can't be read. Off the main thread. */
    fun fetch(context: Context): Catalog {
        val conn = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
        }
        val text = try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            conn.disconnect()
        }
        val c = parse(text)
        val f = file(context)
        f.parentFile?.mkdirs()
        val part = File(f.path + ".part")
        part.writeText(text)
        if (!part.renameTo(f)) throw IOException("could not save the catalogue")
        loaded = c
        return c
    }

    /** An item this version can't read is left out; the rest still counts. */
    fun parse(json: String, allowed: List<String> = ALLOWED): Catalog {
        val o = JSONObject(json)
        require(o.optInt("format") == 1) { "format" }
        val app = o.optJSONObject("app") ?: JSONObject()
        val stop = app.optJSONArray("stop")?.let { a -> List(a.length()) { a.getString(it).removePrefix("v") } }.orEmpty().toSet()
        val list = o.optJSONObject("items") ?: JSONObject()
        val items = list.keys().asSequence().mapNotNull { k -> runCatching { DataItem.parse(k, list.getJSONObject(k), allowed) }.getOrNull() }
            .associateBy { it.key }
        return Catalog(app.optInt("waitHours", WAIT_HOURS).coerceIn(0, 24 * 14), stop, items)
    }

    /** Whether this version of the app may take [item]. */
    fun fits(item: DataItem, schema: Int): Boolean =
        item.schema == schema && (item.minApp == null || Versions.compare(BuildConfig.VERSION_NAME, item.minApp) >= 0)
}
