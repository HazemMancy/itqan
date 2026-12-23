package com.hazem.itqan.hadith

import android.content.Context
import com.hazem.itqan.data.SinglePack

/**
 * One commentary (sharh) on one of the hadith books: an optional download of its own, built by the workflow
 * "Sharh and narrator packs" (or, for Ibn Rajab, "Sharh of al-Nawawi's Forty") and kept in our repository (the prereleases
 * "sharh-v4" and "sharh-v5" and the branch "resources").
 * [bookKey] is the hadith book it explains. The commentaries in [SharhData.MORE] (packs "sharh-v6") complete these for the
 * hadiths they leave out; several of them can share one [pack], each with its entries from [offset] on.
 */
class SharhBook(
    val key: String,
    val bookKey: String,
    val nameAr: String,
    val nameEn: String,
    val authorAr: String,
    val authorEn: String,
    val pack: SinglePack,
    val offset: Int = 0,
)

/** One download and the names it goes by in the lists of downloads. */
class SharhDownload(val key: String, val nameAr: String, val nameEn: String, val pack: SinglePack)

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
    private fun pack(
        key: String, gzBytes: Long, gzSha: String, bytes: Long, sha: String, downloadMb: Int, diskMb: Int, v: Int = 4,
    ) = SinglePack(
        folder = "sharh-$key",
        name = "sharh-$key-v$v.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/sharh-v$v/sharh-$key-v$v.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/sharh/v$v/sharh-$key-v$v.db.gz",
        ),
        gzBytes = gzBytes, gzSha256 = gzSha, bytes = bytes, sha256 = sha, downloadMb = downloadMb, diskMb = diskMb,
    )

    val BOOKS: List<SharhBook> = listOf(
        SharhBook(
            "fath", "bukhari", "فتح الباري", "Fath al-Bari", "ابن حجر العسقلاني", "Ibn Hajar al-'Asqalani",
            pack("fath", 6_994_257L, "b6833897b0aa4a8a7304eb872eee58c8b3465fb8956825726107c09c1b6d015c",
                30_224_384L, "97e146cddb1df5c12787941ae3344625ef715b242f43c7e7ca4a6aaf7000b89c", 7, 31),
        ),
        SharhBook(
            "nawawi", "muslim", "المنهاج شرح صحيح مسلم", "al-Minhaj (on Muslim)", "النووي", "al-Nawawi",
            pack("nawawi", 1_716_904L, "ec823a73db9d754ec0c8ec103395318de0a5bc42b7cb597ec5edd32f70957597",
                7_589_888L, "e2013761e0ae3f28208d44ade5ad5fdbebf15fabbc50f09e0615ea38724a1147", 2, 8),
        ),
        SharhBook(
            "awn", "abudawud", "عون المعبود", "'Awn al-Ma'bud", "شمس الحق العظيم آبادي", "al-'Azimabadi",
            pack("awn", 3_137_360L, "dab391a57f3ae6cb58a30932c6133ebe89d91a121bcb43d5456db2ef33a8b640",
                14_028_800L, "1ba7c0bf132c3162d52b032e4972bce317c2adb71d3a50c8d51526ca046fcb89", 3, 15),
        ),
        SharhBook(
            "tuhfa", "tirmidhi", "تحفة الأحوذي", "Tuhfat al-Ahwadhi", "المباركفوري", "al-Mubarakfuri",
            pack("tuhfa", 3_171_559L, "38aefdd682ef0309a1f42845f549bf5b407e336456e04f54ac2bee17dc80d105",
                14_049_280L, "80392ca2efb2c335dabd1a348a350bdea275252d5e0535be5cf22eef72033b35", 3, 15),
        ),
        SharhBook(
            "sindinasai", "nasai", "حاشية السندي على النسائي", "al-Sindi on al-Nasa'i", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindinasai", 422_170L, "e8c36a38e0b3663b9a860f64fe05d823d5506c110e77ff27ec961d06618727d7",
                1_712_128L, "da040b56480a81824cba0fc69f515ac0eae0bc9f96197cba9921fb9129725f92", 1, 2),
        ),
        SharhBook(
            "sindimajah", "ibnmajah", "حاشية السندي على ابن ماجه", "al-Sindi on Ibn Majah", "نور الدين السندي", "Nur al-Din al-Sindi",
            pack("sindimajah", 1_143_244L, "ccd3456aae7f633c7d66b21ff161c35f3c1ed249048eccb140c7b61a1c0b26c1",
                5_378_048L, "f707c9b1cf7d1c14362a0227c39e2a52892cf823eeeb3230c0b0ce82d532fdfc", 1, 6),
        ),
        SharhBook(
            "baji", "malik", "المنتقى شرح الموطأ", "al-Muntaqa (on the Muwatta)", "أبو الوليد الباجي", "Abu al-Walid al-Baji",
            pack("baji", 2_284_317L, "a528c1e8948f02719d1a606ade7c818ece477a1a98f4e3fe3e2c4635f21a4b0b",
                10_694_656L, "b04f132dd676ced50b3fe02582ee4f280d23960dbdce69b3024aaa5e3cd5f5cc", 2, 11),
        ),
        SharhBook(
            "ibnrajab", "nawawi", "جامع العلوم والحكم", "Jami' al-'Ulum wa-l-Hikam", "ابن رجب الحنبلي", "Ibn Rajab al-Hanbali",
            pack("ibnrajab", 392_239L, "5dbe6a7d89f91cd7f78f570bc34ab47426d357abcb5a4aa69c1a92c73b41b5e2",
                1_622_016L, "17302a8f4b424e5e7f1442bc05f312082dcd98d191445de380a3ed441dde25fe", 1, 2, v = 5),
        ),
    )

    private val IRSHAD = pack("irshad", 2_855_783L, "ab795a1ca2bb97be463115c1649afdaf420c9172dac8aafd84a62a908ae7eb5c",
        13_131_776L, "6f58c0002dad4a81562cdce0eba3172ac226ccc3bef4331210ed2805c58e16d5", 3, 14, v = 6)
    private val MINHAJ = pack("minhaj", 1_553_907L, "d660668df31295d3752d68d196d575f083b31322ac0b7ba163e0225e92c73942",
        6_742_016L, "97b65138e7ab4157f441c44feca842dce82c4a6460962fbbd97b26ddfead4e41", 2, 7, v = 6)
    private val SUNAN = pack("sunan", 1_848_218L, "e6e7f90edca867615cf60570e60937ee95ae5d86fab1807ca5eb52c555d7700e",
        8_192_000L, "471878db3d0cac464b5fb321af11f0da716de01cb674842a9e33f1185936464a", 2, 9, v = 6)
    private val ZURQANI = pack("zurqani", 549_233L, "032f78546ddc44a33169f867c9f2b9d1e2f9957f66bea86b7fbbb3d6609a345a",
        2_334_720L, "0f98ff968307f47ea7879625f4fa967d698a2a741778256db1361a18b1600e63", 1, 3, v = 6)
    private val MIRQAT = pack("mirqat", 2_283_822L, "ea9eb6b9753f4b6a6cff8d752d67c156ed93719d4b66c2ad183ff685288fde7d",
        9_625_600L, "53c87d6b666b538442b493c3b68db98ad72eb62a5b3c63632dea05ed4f6b822b", 2, 10, v = 6)
    private val FAYD = pack("fayd", 740_779L, "0690e0c0295b145694fd38be15469b58bc4ccefbe6861f460f3453dd7d785e90",
        3_059_712L, "3358e90487bb397016da610d1c683030c9fb1ce939da24881ba37e7b072eae59", 1, 4, v = 6)
    private val NAYL = pack("nayl", 1_015_614L, "e0499e35e60da24db20af52b5b6c025293d3b1ac251d5403cc38fc11ecbc656c",
        4_390_912L, "aaaa4a2de53c6df9fdb5ca6028fecbe3a6ee80b4183e5ba27e9f057e2f785889", 1, 5, v = 6)
    private val RABBANI = pack("rabbani", 2_492_544L, "b1548de81b986855e69b0031b9880ba4852866667735515afe02f4c43bd5e773",
        10_854_400L, "fcede9157880ac604d226b1c6c1b938f91bf66da08df002c6dcad3ebd8c7b16a", 2, 11, v = 6)

    /** The commentaries for the hadiths that [BOOKS] leave out, in the order of sharh6.py's PACKS (which [SharhIndex] follows). */
    val MORE: List<SharhBook> = listOf(
        SharhBook("irshad", "bukhari", "إرشاد الساري", "Irshad al-Sari", "القسطلاني", "al-Qastallani", IRSHAD),
        SharhBook("raslan", "abudawud", "شرح سنن أبي داود", "Sharh Sunan Abi Dawud", "ابن رسلان", "Ibn Raslan", SUNAN),
        SharhBook("badhl", "abudawud", "بذل المجهود", "Badhl al-Majhud", "خليل أحمد السهارنفوري", "Khalil Ahmad al-Saharanpuri", SUNAN, 10_000_000),
        SharhBook("zurqani", "malik", "شرح الزرقاني على الموطأ", "al-Zurqani on the Muwatta", "الزرقاني", "al-Zurqani", ZURQANI),
        SharhBook("tuhfa6", "tirmidhi", "تحفة الأحوذي", "Tuhfat al-Ahwadhi", "المباركفوري", "al-Mubarakfuri", SUNAN, 20_000_000),
        SharhBook("nawawi6", "muslim", "المنهاج شرح صحيح مسلم", "al-Minhaj (on Muslim)", "النووي", "al-Nawawi", MINHAJ),
        SharhBook("suyuti", "nasai", "حاشية السيوطي على النسائي", "al-Suyuti on al-Nasa'i", "السيوطي", "al-Suyuti", SUNAN, 30_000_000),
        SharhBook("sindimajah6", "ibnmajah", "حاشية السندي على ابن ماجه", "al-Sindi on Ibn Majah", "نور الدين السندي", "Nur al-Din al-Sindi", SUNAN, 40_000_000),
        SharhBook("mirqat", "", "مرقاة المفاتيح", "Mirqat al-Mafatih", "الملا علي القاري", "Mulla 'Ali al-Qari", MIRQAT),
        SharhBook("fayd", "", "فيض القدير", "Fayd al-Qadir", "المناوي", "al-Munawi", FAYD),
        SharhBook("nayl", "", "نيل الأوطار", "Nayl al-Awtar", "الشوكاني", "al-Shawkani", NAYL),
        SharhBook("rabbani", "ahmad", "الفتح الرباني", "al-Fath al-Rabbani", "أحمد البنا الساعاتي", "Ahmad al-Banna al-Sa'ati", RABBANI),
    )

    /** Every commentary, in the index's order: its rows name one by its place here. */
    val ALL: List<SharhBook> = BOOKS + MORE

    /** Every download, for the lists of what is on the phone. */
    val DOWNLOADS: List<SharhDownload> = BOOKS.map { SharhDownload(it.key, it.nameAr, it.nameEn, it.pack) } + listOf(
        SharhDownload("irshad", "إرشاد الساري (البخاري)", "Irshad al-Sari (al-Bukhari)", IRSHAD),
        SharhDownload("minhaj", "المنهاج: أبواب مسلم", "al-Minhaj: Muslim's chapters", MINHAJ),
        SharhDownload("sunan", "تتمة شروح السنن", "More on the Sunan", SUNAN),
        SharhDownload("zurqani", "شرح الزرقاني على الموطأ", "al-Zurqani on the Muwatta", ZURQANI),
        SharhDownload("mirqat", "مرقاة المفاتيح", "Mirqat al-Mafatih", MIRQAT),
        SharhDownload("fayd", "فيض القدير", "Fayd al-Qadir", FAYD),
        SharhDownload("nayl", "نيل الأوطار", "Nayl al-Awtar", NAYL),
        SharhDownload("rabbani", "الفتح الرباني (مسند أحمد)", "al-Fath al-Rabbani (Musnad Ahmad)", RABBANI),
    )

    /** The entry [key] of [book] as [SharhIndex] names it; null while the pack isn't on the phone. Off the main thread. */
    fun entry(context: Context, book: SharhBook, key: Int): SharhEntry? = book.pack.database(context)?.rawQuery(
        "SELECT $COLUMNS FROM entry WHERE hadith = ?", arrayOf((book.offset + key).toString()),
    )?.use { c -> if (c.moveToNext()) read(c) else null }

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
        // "0/0": the source gives no page.
        fun split(s: String) = s.split('/').takeIf { it.size == 2 && it.all { p -> p.isNotBlank() && p != "0" } }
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
