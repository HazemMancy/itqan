package com.hazem.itqan.hadith

import android.content.Context
import com.hazem.itqan.data.SinglePack

/**
 * One commentary (sharh) on one of the hadith books: an optional download of its own, built by the workflow
 * "Sharh and narrator packs" from the OpenITI corpus (CC BY-NC-SA 4.0), kept in our repository (the prerelease
 * "sharh-v1" and the branch "resources"). [bookKey] is the hadith book it explains.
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
 * [body] his words on it, both as paragraphs one to a line, headings starting "## ". [how] says how the app linked it:
 * "n" by the hadith's number and its wording, "t" by its wording alone, "a" by the number alone (the wording differs
 * enough that the link may be off by a hadith or two). [firstPage] and [lastPage] are "volume/page" in the printed edition.
 */
data class SharhEntry(
    val hadith: Int,
    val how: String,
    val num: String,
    val firstPage: String,
    val lastPage: String,
    val lead: String,
    val body: String,
) {
    /** Whether the link was made by the wording or the number alone, so the page says it may be approximate. */
    val approximate: Boolean get() = how != "n"
}

/** What the sharh tab shows for a hadith: its own entry, or the nearest one before it ([own] false). */
data class SharhFound(val book: SharhBook, val entry: SharhEntry, val own: Boolean)

object SharhData {
    private fun pack(key: String, gzBytes: Long, gzSha: String, bytes: Long, sha: String, downloadMb: Int, diskMb: Int) = SinglePack(
        folder = "sharh-$key",
        name = "sharh-$key-v1.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/sharh-v1/sharh-$key-v1.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/sharh/v1/sharh-$key-v1.db.gz",
        ),
        gzBytes = gzBytes, gzSha256 = gzSha, bytes = bytes, sha256 = sha, downloadMb = downloadMb, diskMb = diskMb,
    )

    val BOOKS: List<SharhBook> = listOf(
        SharhBook(
            "fath", "bukhari", "فتح الباري", "Fath al-Bari", "ابن حجر العسقلاني", "Ibn Hajar al-'Asqalani",
            pack("fath", 7_693_174L, "72c23ee7e5f7dfe69f4e9a3b4e340e7514fc25b557b20e4a43ded403bb9837e6",
                33_243_136L, "86ff96fdd6fb71b703bd4e7e420e9e432ee920bd73df32fbfe1a284aa65fff06", 8, 33),
        ),
        SharhBook(
            "nawawi", "muslim", "المنهاج شرح صحيح مسلم", "al-Minhaj (on Muslim)", "النووي", "al-Nawawi",
            pack("nawawi", 1_798_785L, "4b2bea8566d87cc6bfb39469726a79ef72fbfc4e66c21d220a586b3e8efc6131",
                7_946_240L, "d4f542836907b1585aedc0583e83b2215d8ed65d4cbc2b7d3cd81d343e09cf1f", 2, 8),
        ),
        SharhBook(
            "awn", "abudawud", "عون المعبود", "'Awn al-Ma'bud", "شمس الحق العظيم آبادي", "al-'Azimabadi",
            pack("awn", 3_225_630L, "599d85268ca4331c2047d00ee85b5c11b9b8c8577c8d2f8e564a8473791d55b3",
                14_413_824L, "58c7d82593f42eea573fec879fd69241fce5f8ae70889594c30ec80816df84c0", 4, 15),
        ),
        SharhBook(
            "tuhfa", "tirmidhi", "تحفة الأحوذي", "Tuhfat al-Ahwadhi", "المباركفوري", "al-Mubarakfuri",
            pack("tuhfa", 3_214_357L, "a97cf7560f11cb6b8670389862ca4e78a99eaf71b401bb28990825736e1bc917",
                14_147_584L, "8407842b430e526c76dbca7f162fbd3e7bac4c000fa32900c53d7328d0b02f2c", 4, 15),
        ),
        SharhBook(
            "sindinasai", "nasai", "حاشية السندي على النسائي", "al-Sindi on al-Nasa'i", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindinasai", 501_365L, "095706293cb8f6a3a2bbe263786784733660255501cd114b6aedf4650efb10c0",
                2_043_904L, "b4d55470ce03513a12c734d8bc930ba6320238f6d7d53a671d858f9e4e68da1d", 1, 3),
        ),
        SharhBook(
            "sindimajah", "ibnmajah", "حاشية السندي على ابن ماجه", "al-Sindi on Ibn Majah", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindimajah", 1_118_175L, "57319ff6829f449395247228bcf7ff523020e5e35493e11f4aa73fcbdfa321ff",
                5_550_080L, "19db3dfde896bc5d7c6698b83d6ab5434f8608a83cb481740f13efd47f11cf06", 2, 6),
        ),
        SharhBook(
            "baji", "malik", "المنتقى شرح الموطأ", "al-Muntaqa (on the Muwatta)", "أبو الوليد الباجي", "Abu al-Walid al-Baji",
            pack("baji", 2_736_803L, "805fbc755dd0478192fa19b3fcf0898cc7d9c8478692e8242185786d8aede2d4",
                12_902_400L, "76290adb791e906fca9564821008a756a0edd1e4e3ac7917d24774cafe823311", 3, 13),
        ),
    )

    /** The commentary on the hadith book with [bookKey], or null when none is in the app. */
    fun forBook(bookKey: String): SharhBook? = BOOKS.firstOrNull { it.bookKey == bookKey }

    private const val COLUMNS = "hadith, how, num, first_page, last_page, lead, body"

    private fun read(c: android.database.Cursor) = SharhEntry(
        c.getInt(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "",
        c.getString(5) ?: "", c.getString(6) ?: "",
    )

    /**
     * The entry on [hadithId] in [book], or (when the commentator wrote nothing under that hadith, as when he explains a
     * chapter's hadiths together) the nearest entry before it. Null while the pack isn't on the phone. Off the main thread.
     */
    fun find(context: Context, book: SharhBook, hadithId: Int): SharhFound? {
        val db = book.pack.database(context) ?: return null
        db.rawQuery("SELECT $COLUMNS FROM entry WHERE hadith = ?", arrayOf(hadithId.toString())).use { c ->
            if (c.moveToNext()) return SharhFound(book, read(c), own = true)
        }
        db.rawQuery("SELECT $COLUMNS FROM entry WHERE hadith < ? ORDER BY hadith DESC LIMIT 1", arrayOf(hadithId.toString())).use { c ->
            if (c.moveToNext()) return SharhFound(book, read(c), own = false)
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
