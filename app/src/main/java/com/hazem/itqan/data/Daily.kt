package com.hazem.itqan.data

import android.content.Context
import com.hazem.itqan.adhkar.Adhkar

/**
 * The ayah, hadith and du'a of the day on the Home screen. Each is picked from a fixed list by the day, so everyone sees
 * the same one on the same day and it changes at midnight. Nothing here is written by the app: every text comes from
 * a source the app already ships, and is shown with that source.
 *
 * - The ayah: any ayah of the Hafs text (assets/quran) of [MIN_AYAH_WORDS] words or more.
 * - The hadith: one of the hadiths of Sahih al-Bukhari and Sahih Muslim listed in assets/hadith/daily.tsv
 *   (tools/daily/build_daily_hadith.py): their letters were compared with the printed edition, and none of them is in
 *   assets/hadith/unsettled.tsv.
 * - The du'a: one of [DUAS]: ayahs that are a du'a from their first word ("رَبَّنَا", "رَبِّ"), and du'as of Hisn
 *   al-Muslim that the book refers to al-Bukhari or Muslim, each with the book's own reference.
 */
object Daily {
    const val MIN_AYAH_WORDS = 8

    /** A du'a of the day: from the Quran ([surah], [ayah]) or from Hisn al-Muslim ([chapter], [item]). */
    sealed interface Dua {
        data class Quran(val surah: Int, val ayah: Int) : Dua
        /** [starts] is the du'a's first words without tashkeel, so a change in the book's order can't show another text. */
        data class Hisn(val chapter: String, val item: Int, val starts: String) : Dua
    }

    val DUAS: List<Dua> = listOf(
        Dua.Quran(2, 128),
        Dua.Hisn("morning", 5, "اللهم انت ربي لا اله الا انت"),
        Dua.Quran(3, 8),
        Dua.Hisn("c24", 2, "اللهم اني ظلمت نفسي ظلما كثيرا"),
        Dua.Quran(3, 9),
        Dua.Hisn("c33", 1, "اللهم اني اعوذ بك من الهم والحزن"),
        Dua.Quran(3, 53),
        Dua.Hisn("c24", 3, "اللهم اغفر لي ما قدمت"),
        Dua.Quran(3, 192),
        Dua.Hisn("c34", 0, "لا اله الا الله العظيم الحليم"),
        Dua.Quran(3, 193),
        Dua.Hisn("c24", 0, "اللهم اني اعوذ بك من عذاب القبر"),
        Dua.Quran(3, 194),
        Dua.Hisn("c24", 5, "اللهم اني اعوذ بك من البخل"),
        Dua.Quran(12, 101),
        Dua.Hisn("c51", 0, "انا لله وانا اليه راجعون"),
        Dua.Quran(14, 40),
        Dua.Hisn("c16", 0, "اللهم باعد بيني وبين خطاياي"),
        Dua.Quran(14, 41),
        Dua.Hisn("c24", 1, "اللهم اني اعوذ بك من عذاب القبر"),
        Dua.Quran(26, 83),
        Dua.Quran(37, 100),
        Dua.Quran(60, 5),
        Dua.Quran(71, 28),
    )

    /** The same index for a whole day, spread over [size] so that days next to each other don't show neighbours. */
    fun pick(epochDay: Long, size: Int, salt: Long): Int =
        if (size <= 0) 0 else Math.floorMod(epochDay * 2_654_435_761L + salt * 40_503L, size.toLong()).toInt()

    fun ayah(quran: com.hazem.itqan.data.Quran, epochDay: Long): Ayah {
        val all = quran.surahs.flatMap { quran.ayahsOf(it.number) }.filter { it.words.size >= MIN_AYAH_WORDS }
        return all[pick(epochDay, all.size, 1)]
    }

    fun dua(epochDay: Long): Dua = DUAS[pick(epochDay, DUAS.size, 3)]

    /** The text and reference of a Hisn al-Muslim du'a, or null if the book's item isn't the du'a [Dua.Hisn.starts] names. */
    fun hisn(context: Context, d: Dua.Hisn): Pair<String, String>? {
        val item = Adhkar.chapter(context, d.chapter)?.items?.getOrNull(d.item) ?: return null
        return if (plain(item.text).trimStart('«', ' ').startsWith(d.starts)) item.text to item.ref else null
    }

    /** The hadith ids of assets/hadith/daily.tsv. */
    fun hadithIds(context: Context): List<Int> = com.hazem.itqan.data.DataFiles.open(context, "hadith/daily.tsv").bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { it.substringBefore('\t').toIntOrNull() }.toList()
    }

    fun hadithId(context: Context, epochDay: Long): Int? = hadithIds(context).let { if (it.isEmpty()) null else it[pick(epochDay, it.size, 2)] }

    private val MARKS = Regex("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")

    fun plain(s: String): String = MARKS.replace(s, "").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
}
