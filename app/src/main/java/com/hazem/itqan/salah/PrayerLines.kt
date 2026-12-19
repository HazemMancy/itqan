package com.hazem.itqan.salah

import java.time.LocalDate

/**
 * One short line under each prayer's alert, to encourage the prayer (Hazem's ask, 1.10.0). Only exact texts: a verse,
 * or part of one that stands alone, from the King Fahd Complex's Hafs text (UthmanicHafs v22, in our repository); or the
 * Prophet's own words, quoted whole as a sentence, from Sahih al-Bukhari or Sahih Muslim as our hadith file has them
 * (hadith-v3, numbers as printed: al-Bukhari by Fath al-Bari, Muslim by Muhammad Fu'ad Abd al-Baqi). No paraphrase, no
 * saying without a book and number. The source goes under the line, so it shows when the alert is opened.
 *
 * Each prayer has its own list, and the line changes from day to day.
 */
object PrayerLines {
    data class Line(val text: String, val sourceAr: String, val sourceEn: String)

    private val Q2_238 = Line("حَٰفِظُواْ عَلَى ٱلصَّلَوَٰتِ وَٱلصَّلَوٰةِ ٱلۡوُسۡطَىٰ", "سورة البقرة، الآية ٢٣٨", "Al-Baqarah 2:238")
    private val Q4_103 = Line(
        "إِنَّ ٱلصَّلَوٰةَ كَانَتۡ عَلَى ٱلۡمُؤۡمِنِينَ كِتَٰبٗا مَّوۡقُوتٗا", "سورة النساء، الآية ١٠٣", "An-Nisa' 4:103",
    )
    private val Q17_78 = Line("إِنَّ قُرۡءَانَ ٱلۡفَجۡرِ كَانَ مَشۡهُودٗا", "سورة الإسراء، الآية ٧٨", "Al-Isra' 17:78")
    private val Q20_14 = Line("وَأَقِمِ ٱلصَّلَوٰةَ لِذِكۡرِيٓ", "سورة طه، الآية ١٤", "Ta-Ha 20:14")
    private val Q23_1 = Line(
        "قَدۡ أَفۡلَحَ ٱلۡمُؤۡمِنُونَ ١ ٱلَّذِينَ هُمۡ فِي صَلَاتِهِمۡ خَٰشِعُونَ", "سورة المؤمنون، الآيتان ١ و٢", "Al-Mu'minun 23:1-2",
    )
    private val Q29_45 = Line(
        "إِنَّ ٱلصَّلَوٰةَ تَنۡهَىٰ عَنِ ٱلۡفَحۡشَآءِ وَٱلۡمُنكَرِ", "سورة العنكبوت، الآية ٤٥", "Al-'Ankabut 29:45",
    )
    private val Q2_45 = Line("وَٱسۡتَعِينُواْ بِٱلصَّبۡرِ وَٱلصَّلَوٰةِ", "سورة البقرة، الآية ٤٥", "Al-Baqarah 2:45")

    // Ibn Mas'ud's question as al-Bukhari has it, then the Prophet's answer.
    private val B527 = Line(
        "أَىُّ الْعَمَلِ أَحَبُّ إِلَى اللَّهِ؟ «الصَّلاَةُ عَلَى وَقْتِهَا»", "صحيح البخاري ٥٢٧", "Sahih al-Bukhari 527",
    )
    private val B574 = Line("«مَنْ صَلَّى الْبَرْدَيْنِ دَخَلَ الْجَنَّةَ»", "صحيح البخاري ٥٧٤", "Sahih al-Bukhari 574")
    private val M657 = Line("«مَنْ صَلَّى الصُّبْحَ فَهُوَ فِي ذِمَّةِ اللَّهِ»", "صحيح مسلم ٦٥٧", "Sahih Muslim 657")
    private val M634 = Line(
        "«لَنْ يَلِجَ النَّارَ أَحَدٌ صَلَّى قَبْلَ طُلُوعِ الشَّمْسِ وَقَبْلَ غُرُوبِهَا»", "صحيح مسلم ٦٣٤", "Sahih Muslim 634",
    )
    private val M656 = Line(
        "«مَنْ صَلَّى الْعِشَاءَ فِي جَمَاعَةٍ فَكَأَنَّمَا قَامَ نِصْفَ اللَّيْلِ»", "صحيح مسلم ٦٥٦", "Sahih Muslim 656",
    )

    /** Indexed as Salah's times: Fajr 0, sunrise 1 (none), Dhuhr 2, Asr 3, Maghrib 4, Isha 5. */
    val BY_PRAYER: List<List<Line>> = listOf(
        listOf(M657, Q17_78, B574, M634, B527),
        emptyList(),
        listOf(B527, Q2_238, Q20_14, Q23_1, Q29_45),
        listOf(M634, B574, Q2_238, B527, Q4_103),
        listOf(Q29_45, B527, Q4_103, Q23_1, Q2_45),
        listOf(M656, Q2_45, Q20_14, Q4_103, Q2_238),
    )

    /** The line for [prayer] on [day], or null where there is none (sunrise). */
    fun of(prayer: Int, day: LocalDate): Line? {
        val list = BY_PRAYER.getOrNull(prayer).orEmpty()
        if (list.isEmpty()) return null
        return list[Math.floorMod(day.toEpochDay(), list.size.toLong()).toInt()]
    }
}
