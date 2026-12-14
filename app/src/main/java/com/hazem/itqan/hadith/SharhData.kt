package com.hazem.itqan.hadith

import android.content.Context
import com.hazem.itqan.data.SinglePack

/**
 * One commentary (sharh) on one of the hadith books: an optional download of its own, built by the workflow
 * "Sharh and narrator packs" and kept in our repository (the prerelease "sharh-v4" and the branch "resources").
 * [bookKey] is the hadith book it explains.
 */
class SharhBook(
    val key: String,
    val bookKey: String,
    val nameAr: String,
    val nameEn: String,
    val authorAr: String,
    val authorEn: String,
    val pack: SinglePack,
)

/**
 * The commentary on one hadith: [lead] is what the commentator wrote before it (chapter headings, notes on the chapter),
 * [body] his words on it, both as paragraphs one to a line, headings starting "## ". Only confirmed links are in the
 * pack: [how] is "n" where the edition's own number and the hadith's wording agree, "q" where al-Baji quotes the hadith
 * word for word, and, between two such entries, "i" where the commentator cites the start of this hadith's chain and
 * "w" where he quotes its wording (in this hadith alone between the two). [firstPage] and [lastPage] are "volume/page" in the printed edition.
 */
data class SharhEntry(
    val hadith: Int,
    val how: String,
    val num: String,
    val firstPage: String,
    val lastPage: String,
    val lead: String,
    val body: String,
)

/**
 * What the sharh tab shows for a hadith: the commentator's own entry on it. [variant] is true where the hadith is
 * another narration printed under the entry's number in the edition and the entry itself cites its chain or quotes its
 * wording (so the entry is shared, not the narration's own).
 */
data class SharhFound(val book: SharhBook, val entry: SharhEntry, val variant: Boolean = false)

object SharhData {
    private fun pack(key: String, gzBytes: Long, gzSha: String, bytes: Long, sha: String, downloadMb: Int, diskMb: Int) = SinglePack(
        folder = "sharh-$key",
        name = "sharh-$key-v4.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/sharh-v4/sharh-$key-v4.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/sharh/v4/sharh-$key-v4.db.gz",
        ),
        gzBytes = gzBytes, gzSha256 = gzSha, bytes = bytes, sha256 = sha, downloadMb = downloadMb, diskMb = diskMb,
    )

    val BOOKS: List<SharhBook> = listOf(
        SharhBook(
            "fath", "bukhari", "فتح الباري", "Fath al-Bari", "ابن حجر العسقلاني", "Ibn Hajar al-'Asqalani",
            pack("fath", 6_848_252L, "f6f920728d3678736f17a907848a51d44be865c81c734505ff15f7fc428c73fb",
                29_593_600L, "49035d15bf1a88acfa8a158aba60d10d7f825607789ec1491cffc7017796e4a0", 7, 30),
        ),
        SharhBook(
            "nawawi", "muslim", "المنهاج شرح صحيح مسلم", "al-Minhaj (on Muslim)", "النووي", "al-Nawawi",
            pack("nawawi", 1_682_687L, "a24aaa6e27e8b0cbf274be9ac1036fc22edb98e6e66e578e80e39714887a5ec4",
                7_450_624L, "6f112fdd4d6ff8e190b2ae13372cc8701bc116c34e717d98a538a6093aadab4e", 2, 8),
        ),
        SharhBook(
            "awn", "abudawud", "عون المعبود", "'Awn al-Ma'bud", "شمس الحق العظيم آبادي", "al-'Azimabadi",
            pack("awn", 2_931_311L, "1592318292d0a82e1404b31d8bd00eaf271b3265ac6dbe068b6be6b7081707f6",
                13_156_352L, "3b174330eb0b674011edff7705dd87d7b8f5eb1e8f2d9b6771c41da100af1cc7", 3, 14),
        ),
        SharhBook(
            "tuhfa", "tirmidhi", "تحفة الأحوذي", "Tuhfat al-Ahwadhi", "المباركفوري", "al-Mubarakfuri",
            pack("tuhfa", 3_121_494L, "9bed144881e9a6b6d7508ba651eab0125183ece9b489be9d1cc9d2e377396dc4",
                13_713_408L, "4cb722bfe869a4c9ce8238c03f68dac45df2315721de5c189356786e6737242a", 3, 14),
        ),
        SharhBook(
            "sindinasai", "nasai", "حاشية السندي على النسائي", "al-Sindi on al-Nasa'i", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindinasai", 420_746L, "42c71d11b9ceb4acc9911991144bab5db5137948b0bd4226f992af4322ec82a8",
                1_699_840L, "271a0af42e03c9117e93f6697f6e8ad98b829f653c285390f1f2ed67c878e0a8", 1, 2),
        ),
        SharhBook(
            "sindimajah", "ibnmajah", "حاشية السندي على ابن ماجه", "al-Sindi on Ibn Majah", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindimajah", 1_118_175L, "57319ff6829f449395247228bcf7ff523020e5e35493e11f4aa73fcbdfa321ff",
                5_550_080L, "19db3dfde896bc5d7c6698b83d6ab5434f8608a83cb481740f13efd47f11cf06", 1, 6),
        ),
        SharhBook(
            "baji", "malik", "المنتقى شرح الموطأ", "al-Muntaqa (on the Muwatta)", "أبو الوليد الباجي", "Abu al-Walid al-Baji",
            pack("baji", 1_654_854L, "d17e24eff4a319bd505c56075974d17ce86d7cad6e1ebbfca01c8c77984d9f73",
                7_741_440L, "9f1285e55ac13e79f033b77a073888afa4524741ed391a11ccb1755dcb536710", 2, 8),
        ),
    )

    /** The commentary on the hadith book with [bookKey], or null when none is in the app. */
    fun forBook(bookKey: String): SharhBook? = BOOKS.firstOrNull { it.bookKey == bookKey }

    private const val COLUMNS = "hadith, how, num, first_page, last_page, lead, body"

    private fun read(c: android.database.Cursor) = SharhEntry(
        c.getInt(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "",
        c.getString(5) ?: "", c.getString(6) ?: "",
    )

    /** The commentator's own entry on [hadithId] in [book]; null when he has none linked to it for certain, or while the pack isn't on the phone. Off the main thread. */
    fun find(context: Context, book: SharhBook, hadithId: Int): SharhFound? {
        val db = book.pack.database(context) ?: return null
        db.rawQuery("SELECT $COLUMNS FROM entry WHERE hadith = ?", arrayOf(hadithId.toString())).use { c ->
            if (c.moveToNext()) return SharhFound(book, read(c))
        }
        db.rawQuery(
            "SELECT ${COLUMNS.split(", ").joinToString(", ") { "e.$it" }} FROM variant v JOIN entry e ON e.hadith = v.entry WHERE v.hadith = ?",
            arrayOf(hadithId.toString()),
        ).use { c ->
            if (c.moveToNext()) return SharhFound(book, read(c), variant = true)
        }
        return null
    }

    /** The citation: "فتح الباري لابن حجر، ج ١ ص ٢٠-٢٢". */
    fun citation(book: SharhBook, e: SharhEntry, arabic: Boolean): String {
        val pages = pages(e.firstPage, e.lastPage, arabic)
        return if (arabic) "${book.nameAr}، ${book.authorAr}" + (if (pages.isEmpty()) "" else "، $pages")
        else "${book.nameEn}, ${book.authorEn}" + (if (pages.isEmpty()) "" else ", $pages")
    }

    /** "ج ١ ص ٢٠-٢٢" from "1/20" and "1/22" (or across volumes, "ج ١ ص ٥٠٠ - ج ٢ ص ٣"). */
    fun pages(first: String, last: String, arabic: Boolean): String {
        fun split(s: String) = s.split('/').takeIf { it.size == 2 && it.all { p -> p.isNotBlank() } }
        val a = split(first) ?: return ""
        val b = split(last) ?: a
        val d = { s: String -> if (arabic) HadithText.arabicDigits(s) else s }
        val v = if (arabic) "ج" else "vol."
        val p = if (arabic) "ص" else "p."
        return when {
            a == b -> "$v ${d(a[0])} $p ${d(a[1])}"
            a[0] == b[0] -> "$v ${d(a[0])} $p ${d(a[1])}-${d(b[1])}"
            else -> "$v ${d(a[0])} $p ${d(a[1])} - $v ${d(b[0])} $p ${d(b[1])}"
        }
    }
}
