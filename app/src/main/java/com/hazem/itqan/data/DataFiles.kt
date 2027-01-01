package com.hazem.itqan.data

import android.content.Context
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.hadith.SharhIndex
import com.hazem.itqan.salah.Cities
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import org.json.JSONObject

/**
 * The texts that come inside the app and can also be replaced by a newer copy from our repository ([DataRefresh]): the
 * adhkar, the poems, the hadith lists, the cities. They are read through [open], which gives the newer copy when there is
 * one. The Quran's text, the Mushaf's pages and font and the listening models' files aren't among them: they change only
 * with the app itself.
 */
object DataFiles {
    /**
     * [version] must go up whenever the file in the app changes, or a phone with a newer copy from the repository would
     * keep that one; DataRefreshTest holds [sha256] against the file so that it isn't forgotten.
     */
    class DataFile(val path: String, val version: Int, val sha256: String, private val holds: (ByteArray, ByteArray) -> Boolean) : DataPart {
        override val key = "file:$path"
        override val schema = 1

        internal fun file(context: Context, item: DataItem) = File(context.applicationContext.filesDir, "data/files/v${item.version}-${item.name}")

        /** The newer copy in use, or null for the app's own. */
        internal fun newer(context: Context): File? =
            DataRefresh.inUse(context, key, schema, version)?.let { i -> file(context, i).takeIf { it.length() == i.bytes } }

        override fun version(context: Context): Int =
            if (newer(context) != null) DataRefresh.inUse(context, key, schema, version)!!.version else version

        override fun opens(context: Context, item: DataItem, file: File) = holds(open(context, path).use { it.readBytes() }, file.readBytes())

        override fun put(context: Context, item: DataItem, file: File) {
            val old = newer(context)
            val to = file(context, item)
            to.parentFile?.mkdirs()
            if (!file.renameTo(to)) throw java.io.IOException("rename")
            DataRefresh.setInUse(context, key, item)
            if (old != to) old?.delete()
        }
    }

    private fun lines(b: ByteArray) = b.decodeToString().lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }

    /** Every chapter the app knows by name must still be there. */
    private val adhkar = { old: ByteArray, new: ByteArray ->
        fun ids(b: ByteArray) = Adhkar.parse(b.decodeToString()).flatMap { it.chapters }.filter { it.items.isNotEmpty() }.map { it.id }.toSet()
        ids(new).containsAll(ids(old))
    }

    /** As many bayts as before, in the same numbers. */
    private val poem = { old: ByteArray, new: ByteArray ->
        fun bayts(b: ByteArray) = lines(b).map { it.split('\t') }.filter { it[0] == "B" && it.size >= 5 }.map { it[1].toInt() }.toList()
        bayts(new) == bayts(old)
    }

    val ALL: List<DataFile> = listOf(
        DataFile("adhkar/adhkar.json", 1, "cc5f3b78834f5dde453e9c1bad0c7d01457828600dce0568b3bcb1768fba34ca", adhkar),
        DataFile("mutun/shatibiyya.tsv", 1, "a16e413be02162f3a75293b89d21352e6176880d58eefe8fe17f9b175299a513", poem),
        DataFile("mutun/durra.tsv", 1, "567013f092dec76ad13c504e737ac365bc3824ad15391d14ff072cbd423545d6", poem),
        DataFile("mutun/taiba.tsv", 1, "e76a7581c7b24e05fe806669667b50cfed45418adceb69700657e867e9abb8bd", poem),
        DataFile("hadith/daily.tsv", 1, "cbeb9f1c19b24464b5e87cf307c5bdb950e6c9cefa21cc4c66ec8cf76e74d92e") { _, new -> lines(new).count { it.substringBefore('\t').toInt() > 0 } >= 100 },
        DataFile("hadith/unsettled.tsv", 1, "7ecbaaa8ae0e9c923d0c81b7ecebb30a81254c38ac439245b1226b386a44ca87") { _, new -> lines(new).all { it.substringBefore('\t').toIntOrNull() != null } },
        DataFile("hadith/sharh-index.bin", 1, "09f28e4668d5d4b2669a8a27e552644f5e744ad6e2612909f6d6696eec2d0fc1") { _, new -> SharhIndex(ByteBuffer.wrap(new)).rows > 0 },
        DataFile("rijal/taqrib_years.json", 1, "78a941d9eef26362b9d8f8f091623cf9322d72aeeefe77da7b152e96b8413fb0") { _, new -> JSONObject(new.decodeToString()).let { it.getInt("format") == 1 && it.getJSONObject("years").length() > 0 } },
        DataFile("salah/cities.tsv", 1, "ad72a55703580f92903be32c8499ef048326f8f78552f3dcf00a3c558704fba3") { old, new -> lines(new).count { Cities.parse(it) != null } >= lines(old).count() / 2 },
    )

    private val byPath = ALL.associateBy { it.path }

    /** The newest copy of the app's file [path] on the phone. */
    fun open(context: Context, path: String): InputStream =
        byPath[path]?.newer(context)?.inputStream() ?: context.assets.open(path)
}
