package com.hazem.itqan.data

import android.content.Context
import android.util.Log
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.IsnadData
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.hadith.RijalMore
import com.hazem.itqan.hadith.SharhData
import com.hazem.itqan.salah.Adhans
import com.hazem.itqan.tafsir.TafsirData
import java.io.File
import org.json.JSONObject

/** One part of the app's data that can be replaced by a newer copy. */
interface DataPart {
    val key: String
    val schema: Int

    /** The version in use, or null while the part isn't on the phone: what the reader doesn't have isn't fetched for them. */
    fun version(context: Context): Int?

    /** Whether [file], whole and with the right checksum, also opens and holds what this part must hold. */
    fun opens(context: Context, item: DataItem, file: File): Boolean

    /** Puts [file] in use in place of the copy before it. The old copy goes only once the new one is in. */
    fun put(context: Context, item: DataItem, file: File)
}

/**
 * Newer copies of the books, texts and adhans, from our repository, without a new version of the app.
 *
 * A copy is fetched in the background (see AutoUpdate) into a folder of its own, checked by size and SHA-256, opened and
 * looked over. Nothing in use changes then: the copies that passed go in when the app next starts ([applyReady]), before
 * anything is read, so a page never changes under a reader and no open book is pulled away. Until then, and whenever
 * anything fails, the copy in use stays. The reader's own data (progress, marks, settings) is kept elsewhere and never
 * touched. Only data comes this way, never code.
 */
object DataRefresh {
    private const val PREFS = "itqan_data"
    private const val TAG = "ItqanData"

    /** Every book the reader can download. */
    val packs: List<SinglePack> by lazy {
        listOf(HadithData.MAIN, HadithData.MORE, RijalData.PACK, RijalMore.PACK, IsnadData.PACK) +
            SharhData.DOWNLOADS.map { it.pack } + TafsirData.packs.values
    }

    private val parts: Map<String, DataPart> by lazy {
        (packs + DataFiles.ALL + Adhans.ALL.map { Adhans.Part(it) }).associateBy { it.key }
    }

    /** The parts a catalogue can name, for the tests. */
    internal val keys: Set<String> get() = parts.keys

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun dir(context: Context) = File(context.applicationContext.filesDir, "data/ready")
    private fun log(s: String) { if (BuildConfig.DEBUG) Log.i(TAG, s) }

    private fun items(context: Context, slot: String): Map<String, DataItem> = runCatching {
        val o = JSONObject(prefs(context).getString(slot, null) ?: return emptyMap())
        // Written by this app from checked items, so the addresses aren't judged again.
        o.keys().asSequence().associateWith { DataItem.parse(it, o.getJSONObject(it), listOf("")) }
    }.getOrDefault(emptyMap())

    private fun save(context: Context, slot: String, items: Map<String, DataItem>) {
        val o = JSONObject()
        items.forEach { (k, v) -> o.put(k, v.toJson()) }
        prefs(context).edit().putString(slot, o.toString()).commit()
    }

    // ---- the copies in use ----

    @Volatile private var inUse: Map<String, DataItem>? = null

    private fun used(context: Context): Map<String, DataItem> = inUse ?: synchronized(this) { inUse ?: items(context, "inUse").also { inUse = it } }

    /**
     * The newer copy of [key] in use in place of the one this version of the app names (version [builtIn]); null when the
     * app's own is the one in use, which it is again once a new app version brings one at least as new.
     */
    fun inUse(context: Context, key: String, schema: Int, builtIn: Int): DataItem? =
        used(context)[key]?.takeIf { it.schema == schema && it.version > builtIn }

    fun setInUse(context: Context, key: String, item: DataItem?) = synchronized(this) {
        val m = used(context).toMutableMap()
        if (item == null) { if (m.remove(key) == null) return@synchronized } else m[key] = item
        save(context, "inUse", m)
        inUse = m
    }

    /**
     * The copy to fetch when the reader downloads [key] for the first time: the catalogue's when it is newer than the app's
     * own and goes with the parts already on the phone; else null, for the app's own.
     */
    fun newest(context: Context, key: String, schema: Int, builtIn: Int): DataItem? {
        val item = DataCatalog.saved(context)?.items?.get(key) ?: return null
        if (item.version <= builtIn || !DataCatalog.fits(item, schema)) return null
        return item.takeIf { goes(it) { k -> parts[k]?.version(context) } }
    }

    /** Whether the parts [item] goes with are at least as new as it asks; a part not on the phone is no hindrance. */
    internal fun goes(item: DataItem, version: (String) -> Int?): Boolean = item.with.all { (k, v) -> (version(k) ?: Int.MAX_VALUE) >= v }

    /** Of the copies that are [ready], those that can go in together with what is on the phone ([version]). */
    internal fun together(ready: Map<String, DataItem>, version: (String) -> Int?): Set<String> {
        var go = ready.keys
        while (true) {
            val next = go.filter { k -> goes(ready.getValue(k)) { p -> if (p in go) ready.getValue(p).version else version(p) } }.toSet()
            if (next.size == go.size) return next
            go = next
        }
    }

    // ---- in the background: fetch and check ----

    /** Fetches every newer copy [catalog] has of what is on the phone. False when one failed and is worth another try. */
    fun fetch(context: Context, catalog: DataCatalog.Catalog, mayGoOn: () -> Boolean = { true }): Boolean {
        var whole = true
        for (item in catalog.items.values) {
            val part = parts[item.key] ?: continue
            val now = part.version(context)
            if (now == null || item.version <= now || !DataCatalog.fits(item, part.schema)) continue
            val f = File(dir(context), item.sha256.take(16))
            val ready = items(context, "ready")
            if (ready[item.key]?.sha256 == item.sha256 && f.length() == item.bytes) continue
            try {
                dir(context).mkdirs()
                val got = File(f.path + ".new")
                item.download(mayGoOn).run(File(f.path + ".part"), got, progress = {}, unpacking = {})
                if (!runCatching { part.opens(context, item, got) }.onFailure { log("${item.key}: $it") }.getOrDefault(false)) {
                    got.delete()
                    log("${item.key} v${item.version}: refused, it doesn't open as it should")
                    continue
                }
                if (!got.renameTo(f)) throw java.io.IOException("rename")
                synchronized(this) { save(context, "ready", items(context, "ready") + (item.key to item)) }
                log("${item.key} v${item.version}: ready, v$now still in use")
            } catch (e: Exception) {
                whole = false
                log("${item.key} v${item.version}: $e")
            }
        }
        return whole
    }

    // ---- when the app starts: put in ----

    /** Puts in the copies that are ready. Called as the app starts, before anything reads its data. */
    fun applyReady(context: Context) {
        val ready = items(context, "ready")
        if (ready.isEmpty()) return
        val left = ready.toMutableMap()
        val good = ready.filter { (k, item) ->
            val part = parts[k]
            val now = part?.version(context)
            val ok = part != null && now != null && item.version > now && DataCatalog.fits(item, part.schema) &&
                File(dir(context), item.sha256.take(16)).length() == item.bytes
            if (!ok) left.remove(k)
            ok
        }
        for (k in together(good) { parts[it]?.version(context) }) {
            val item = good.getValue(k)
            runCatching { parts.getValue(k).put(context, item, File(dir(context), item.sha256.take(16))) }
                .onSuccess { left.remove(k); log("$k v${item.version}: in use") }
                .onFailure { log("$k v${item.version}: not put in: $it") }
        }
        save(context, "ready", left)
        val keep = left.values.map { it.sha256.take(16) }
        dir(context).listFiles()?.forEach { f -> if (keep.none { f.name.startsWith(it) }) f.delete() }
    }
}
