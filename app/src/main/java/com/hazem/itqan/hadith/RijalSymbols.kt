package com.hazem.itqan.hadith

/**
 * What the book symbols at the end of a narrator's entry stand for, each book by its own introduction, in its own
 * words as near as a short line allows:
 * - Taqrib al-Tahdhib: Ibn Hajar's introduction ("فالبخاري في صحيحه خ ... ومن ليست له عندهم رواية مرقوم عليه: تمييز").
 *   مق and سي are used in a few Taqrib entries but not listed there; Ibn Hajar lists them in the introduction of his
 *   Tahdhib al-Tahdhib, where he gives al-Mizzi's symbols ("وقد ذكر المؤلف الرقوم").
 * - Tahdhib al-Kamal: al-Mizzi's introduction ("فعلامة ما اتفق عليه الجماعة الستة ... (ع)").
 * - al-Kashif: al-Dhahabi's introduction ("والرموز فوق اسم الرجل: خ للبخاري ... فالرمز: 4"), and for the few he
 *   used beyond it (خت، مق، فق، سي، ص) the introduction of the edition's editors, Muhammad 'Awwama and Ahmad al-Khatib.
 * A symbol that none of these explains is shown as it is, with no meaning given.
 */
object RijalSymbols {
    enum class Book { TAQRIB, KAMAL, KASHIF }

    /** Where a meaning comes from: the book's own introduction, or the one named. */
    enum class From { OWN, TAHDHIB_TAHDHIB, KASHIF_EDITORS }

    data class Meaning(val ar: String, val en: String, val from: From)

    private fun m(ar: String, en: String, from: From = From.OWN) = Meaning(ar, en, from)

    val TAQRIB: Map<String, Meaning> = mapOf(
        "خ" to m("البخاري في صحيحه", "al-Bukhari, Sahih"),
        "خت" to m("البخاري في صحيحه معلَّقًا", "al-Bukhari, Sahih, without a full chain"),
        "بخ" to m("البخاري في الأدب المفرد", "al-Bukhari, al-Adab al-Mufrad"),
        "عخ" to m("البخاري في خلق أفعال العباد", "al-Bukhari, Khalq Af'al al-'Ibad"),
        "ر" to m("البخاري في جزء القراءة", "al-Bukhari, Juz' al-Qira'a"),
        "ي" to m("البخاري في رفع اليدين", "al-Bukhari, Raf' al-Yadayn"),
        "م" to m("مسلم", "Muslim"),
        "د" to m("أبو داود", "Abu Dawud"),
        "مد" to m("أبو داود في المراسيل", "Abu Dawud, al-Marasil"),
        "صد" to m("أبو داود في فضائل الأنصار", "Abu Dawud, Fada'il al-Ansar"),
        "خد" to m("أبو داود في الناسخ", "Abu Dawud, al-Nasikh"),
        "قد" to m("أبو داود في القدر", "Abu Dawud, al-Qadar"),
        "ف" to m("أبو داود في التفرد", "Abu Dawud, al-Tafarrud"),
        "ل" to m("أبو داود في المسائل", "Abu Dawud, al-Masa'il"),
        "كد" to m("أبو داود في مسند مالك", "Abu Dawud, Musnad Malik"),
        "ت" to m("الترمذي", "al-Tirmidhi"),
        "تم" to m("الترمذي في الشمائل", "al-Tirmidhi, al-Shama'il"),
        "س" to m("النسائي", "al-Nasa'i"),
        "عس" to m("النسائي في مسند علي", "al-Nasa'i, Musnad 'Ali"),
        "كن" to m("النسائي في مسند مالك", "al-Nasa'i, Musnad Malik"),
        "ق" to m("ابن ماجه", "Ibn Majah"),
        "فق" to m("ابن ماجه في التفسير", "Ibn Majah, al-Tafsir"),
        "ع" to m("الستة إذا اجتمعوا", "all six books"),
        "4" to m("الأربعة سوى الشيخين: أبو داود والترمذي والنسائي وابن ماجه", "the four besides al-Bukhari and Muslim"),
        "تمييز" to m("ليست له عندهم رواية، ذُكر ليتميز عن غيره", "no narration in these books, listed to tell him apart"),
        "مق" to m("مسلم في مقدمة كتابه", "Muslim, the introduction of his book", From.TAHDHIB_TAHDHIB),
        "سي" to m("النسائي في اليوم والليلة", "al-Nasa'i, al-Yawm wa al-Layla", From.TAHDHIB_TAHDHIB),
    )

    val KAMAL: Map<String, Meaning> = mapOf(
        "ع" to m("ما اتفق عليه الجماعة الستة في الكتب الستة", "all six books"),
        "4" to m("ما اتفق عليه أصحاب السنن الأربعة في سننهم", "the four Sunan"),
        "خ" to m("البخاري في الصحيح", "al-Bukhari, Sahih"),
        "خت" to m("ما استشهد به البخاري في الصحيح تعليقًا", "al-Bukhari, Sahih, without a full chain"),
        "ز" to m("البخاري في كتاب القراءة خلف الإمام", "al-Bukhari, al-Qira'a Khalf al-Imam"),
        "ي" to m("البخاري في كتاب رفع اليدين في الصلاة", "al-Bukhari, Raf' al-Yadayn"),
        "بخ" to m("البخاري في كتاب الأدب", "al-Bukhari, al-Adab"),
        "عخ" to m("البخاري في كتاب أفعال العباد", "al-Bukhari, Af'al al-'Ibad"),
        "م" to m("مسلم في الصحيح", "Muslim, Sahih"),
        "مق" to m("مسلم في مقدمة كتابه", "Muslim, the introduction of his book"),
        "د" to m("أبو داود في كتاب السنن", "Abu Dawud, Sunan"),
        "مد" to m("أبو داود في كتاب المراسيل", "Abu Dawud, al-Marasil"),
        "قد" to m("أبو داود في كتاب الرد على أهل القدر", "Abu Dawud, al-Radd 'ala Ahl al-Qadar"),
        "خد" to m("أبو داود في كتاب الناسخ والمنسوخ", "Abu Dawud, al-Nasikh wa al-Mansukh"),
        "ف" to m("أبو داود في كتاب التفرد، وهو ما تفرد به أهل الأمصار من السنن", "Abu Dawud, al-Tafarrud"),
        "صد" to m("أبو داود في فضائل الأنصار", "Abu Dawud, Fada'il al-Ansar"),
        "ل" to m("أبو داود في كتاب المسائل التي سأل عنها أحمد بن حنبل", "Abu Dawud, al-Masa'il of Ahmad"),
        "كد" to m("أبو داود في مسند حديث مالك بن أنس", "Abu Dawud, Musnad Malik"),
        "ت" to m("الترمذي في الجامع", "al-Tirmidhi, al-Jami'"),
        "تم" to m("الترمذي في كتاب الشمائل", "al-Tirmidhi, al-Shama'il"),
        "س" to m("النسائي في كتاب السنن", "al-Nasa'i, Sunan"),
        "سي" to m("النسائي في كتاب عمل يوم وليلة", "al-Nasa'i, 'Amal Yawm wa Layla"),
        "ص" to m("النسائي في خصائص أمير المؤمنين علي بن أبي طالب", "al-Nasa'i, Khasa'is 'Ali"),
        "عس" to m("النسائي في مسند علي", "al-Nasa'i, Musnad 'Ali"),
        "كن" to m("النسائي في مسند حديث مالك بن أنس", "al-Nasa'i, Musnad Malik"),
        "ق" to m("ابن ماجه القزويني في كتاب السنن", "Ibn Majah, Sunan"),
        "فق" to m("ابن ماجه في كتاب التفسير", "Ibn Majah, al-Tafsir"),
    )

    val KASHIF: Map<String, Meaning> = mapOf(
        "خ" to m("البخاري", "al-Bukhari"),
        "م" to m("مسلم", "Muslim"),
        "د" to m("أبو داود", "Abu Dawud"),
        "ت" to m("الترمذي", "al-Tirmidhi"),
        "س" to m("النسائي", "al-Nasa'i"),
        "ق" to m("ابن ماجه", "Ibn Majah"),
        "ع" to m("الستة إذا اتفقوا", "all six books"),
        "4" to m("أرباب السنن الأربعة إذا اتفقوا", "the four Sunan"),
        "خت" to m("البخاري في معلقات صحيحه", "al-Bukhari, Sahih, without a full chain", From.KASHIF_EDITORS),
        "مق" to m("مسلم في مقدمة صحيحه", "Muslim, the introduction of his Sahih", From.KASHIF_EDITORS),
        "فق" to m("ابن ماجه في تفسيره", "Ibn Majah, his Tafsir", From.KASHIF_EDITORS),
        "سي" to m("النسائي في عمل اليوم والليلة", "al-Nasa'i, 'Amal al-Yawm wa al-Layla", From.KASHIF_EDITORS),
        "ص" to m("النسائي في خصائص أمير المؤمنين علي بن أبي طالب", "al-Nasa'i, Khasa'is 'Ali", From.KASHIF_EDITORS),
    )

    fun meaning(book: Book, symbol: String): Meaning? = when (book) {
        Book.TAQRIB -> TAQRIB[symbol]
        Book.KAMAL -> KAMAL[symbol]
        Book.KASHIF -> KASHIF[symbol]
    }

    /** The symbols an al-Kashif entry ends with (only those al-Kashif's key explains), in their order. */
    fun kashifTail(text: String): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        var i = words.size
        while (i > 0 && words[i - 1] in KASHIF) i--
        return words.subList(i, words.size)
    }
}
