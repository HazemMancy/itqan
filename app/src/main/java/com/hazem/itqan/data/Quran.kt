package com.hazem.itqan.data

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One ayah. [words] is the reading text the listening engine and the tashkeel check follow (Tanzil's Uthmani text, the
 * word list Tilawa tracks); [shown] the same ayah as the King Fahd Complex's Mushaf writes it, word by word, which is
 * what the app shows. Both read the same, word for word (checked by .github/scripts/hafs_layout.py), but for three words
 * that the Complex writes as one and the reading text as two ([com.hazem.itqan.mushaf.MushafLayout.JOINED]). [shown]
 * is [words] where the Complex's text isn't loaded (tests).
 */
data class Ayah(val surah: Int, val number: Int, val words: List<String>, val shown: List<String> = words) {
    /** The ayah as the Complex's Mushaf writes it, with its pause, sajda and rub' marks. */
    val text: String get() = shown.joinToString(" ")

    private val joined: Int? get() = if (shown === words) null else com.hazem.itqan.mushaf.MushafLayout.JOINED[surah to number]

    /** The shown word (from 1) that reading word [n] (from 1) is part of. */
    fun shownOf(n: Int): Int = joined?.let { j -> if (n > j) n - 1 else n } ?: n

    /** The reading words (from 1) that shown word [k] (from 1) stands for. */
    fun readingOf(k: Int): IntRange = joined?.let { j -> if (k < j) k..k else if (k == j) k..k + 1 else (k + 1)..(k + 1) } ?: k..k
}

data class Surah(val number: Int, val nameAr: String, val nameEn: String, val ayahCount: Int)

/** A span of consecutive ayahs within one surah. */
data class Passage(val surah: Int, val fromAyah: Int, val toAyah: Int) {
    init {
        require(fromAyah in 1..toAyah) { "bad passage $surah:$fromAyah-$toAyah" }
    }

    val size: Int get() = toAyah - fromAyah + 1
    val id: String get() = "$surah:$fromAyah-$toAyah"
    fun contains(surah: Int, ayah: Int) = surah == this.surah && ayah in fromAyah..toAyah

    companion object {
        fun parse(id: String): Passage? {
            val m = Regex("""(\d+):(\d+)-(\d+)""").matchEntire(id) ?: return null
            val (s, f, t) = m.destructured
            return runCatching { Passage(s.toInt(), f.toInt(), t.toInt()) }.getOrNull()
        }
    }
}

/**
 * The Quran text, loaded from assets/quran/quran-kfgqpc.txt (what the app shows: the King Fahd Complex's Hafs text,
 * from its Word file "UthmanicHafs v22", see MushafLayout) and assets/quran/quran-uthmani.txt (what the engine reads:
 * Tanzil's Uthmani text, taken verbatim from Tilawa's ref-v3 reference so that word positions match the engine). Each
 * line is `surah|ayah|words`; in the Complex's text `~` joins ۞ to the word after it.
 */
class Quran(private val ayahs: List<List<Ayah>>) {
    val surahs: List<Surah> = SurahNames.list.mapIndexed { i, (ar, en) -> Surah(i + 1, ar, en, ayahs[i].size) }

    fun surah(n: Int): Surah = surahs[n - 1]
    fun ayah(surah: Int, ayah: Int): Ayah = ayahs[surah - 1][ayah - 1]
    fun ayahs(p: Passage): List<Ayah> = ayahs[p.surah - 1].subList(p.fromAyah - 1, p.toAyah)
    fun ayahsOf(surah: Int): List<Ayah> = ayahs[surah - 1]
    val totalAyahs: Int get() = ayahs.sumOf { it.size }

    /** The juz (1..30) an ayah is in. */
    fun juzOf(surah: Int, ayah: Int): Int {
        var juz = 1
        for ((i, start) in JUZ_STARTS.withIndex()) {
            if (surah > start.first || (surah == start.first && ayah >= start.second)) juz = i + 1 else break
        }
        return juz
    }

    /** Number of ayahs in each juz, index 0 = juz 1. */
    val juzSizes: IntArray by lazy {
        val sizes = IntArray(30)
        for (s in ayahs) for (a in s) sizes[juzOf(a.surah, a.number) - 1]++
        sizes
    }

    companion object {
        const val ASSET = "quran/quran-uthmani.txt"
        const val SHOWN_ASSET = "quran/quran-kfgqpc.txt"

        /** First ayah of each juz (Hafs, standard Madani division). */
        val JUZ_STARTS: List<Pair<Int, Int>> = listOf(
            1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
            9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56,
            29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1,
        )

        /** The Complex's words of each ayah, by `surah * 1000 + ayah`. */
        fun parseShown(lines: Sequence<String>): Map<Int, List<String>> = lines.filter { it.isNotBlank() }.associate { line ->
            val parts = line.split('|', limit = 3)
            (parts[0].toInt() * 1000 + parts[1].toInt()) to parts[2].split(' ').map { it.replace('~', ' ') }
        }

        fun parse(lines: Sequence<String>, shown: Map<Int, List<String>>? = null): Quran {
            val bySurah = List(114) { mutableListOf<Ayah>() }
            for (line in lines) {
                if (line.isBlank()) continue
                val parts = line.split('|', limit = 3)
                require(parts.size == 3) { "bad line: $line" }
                val s = parts[0].toInt()
                val a = parts[1].toInt()
                val list = bySurah[s - 1]
                require(a == list.size + 1) { "ayahs out of order at $s:$a" }
                val words = parts[2].split(' ')
                list += if (shown == null) Ayah(s, a, words) else Ayah(s, a, words, shown[s * 1000 + a] ?: error("no shown text for $s:$a"))
            }
            require(bySurah.sumOf { it.size } == 6236) { "expected 6236 ayahs" }
            return Quran(bySurah)
        }

        private val mutex = Mutex()
        @Volatile private var cached: Quran? = null

        suspend fun load(context: Context): Quran = cached ?: mutex.withLock {
            cached ?: withContext(Dispatchers.IO) {
                val assets = context.applicationContext.assets
                val shown = assets.open(SHOWN_ASSET).use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { parseShown(it) }
                }
                assets.open(ASSET).use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { parse(it, shown) }
                }
            }.also { cached = it }
        }
    }
}

/** Surah names in Arabic and their common English transliterations. */
object SurahNames {
    val list: List<Pair<String, String>> = listOf(
        "الفاتحة" to "Al-Fatihah", "البقرة" to "Al-Baqarah", "آل عمران" to "Ali 'Imran", "النساء" to "An-Nisa",
        "المائدة" to "Al-Ma'idah", "الأنعام" to "Al-An'am", "الأعراف" to "Al-A'raf", "الأنفال" to "Al-Anfal",
        "التوبة" to "At-Tawbah", "يونس" to "Yunus", "هود" to "Hud", "يوسف" to "Yusuf", "الرعد" to "Ar-Ra'd",
        "إبراهيم" to "Ibrahim", "الحجر" to "Al-Hijr", "النحل" to "An-Nahl", "الإسراء" to "Al-Isra", "الكهف" to "Al-Kahf",
        "مريم" to "Maryam", "طه" to "Taha", "الأنبياء" to "Al-Anbiya", "الحج" to "Al-Hajj", "المؤمنون" to "Al-Mu'minun",
        "النور" to "An-Nur", "الفرقان" to "Al-Furqan", "الشعراء" to "Ash-Shu'ara", "النمل" to "An-Naml",
        "القصص" to "Al-Qasas", "العنكبوت" to "Al-'Ankabut", "الروم" to "Ar-Rum", "لقمان" to "Luqman",
        "السجدة" to "As-Sajdah", "الأحزاب" to "Al-Ahzab", "سبأ" to "Saba", "فاطر" to "Fatir", "يس" to "Ya-Sin",
        "الصافات" to "As-Saffat", "ص" to "Sad", "الزمر" to "Az-Zumar", "غافر" to "Ghafir", "فصلت" to "Fussilat",
        "الشورى" to "Ash-Shura", "الزخرف" to "Az-Zukhruf", "الدخان" to "Ad-Dukhan", "الجاثية" to "Al-Jathiyah",
        "الأحقاف" to "Al-Ahqaf", "محمد" to "Muhammad", "الفتح" to "Al-Fath", "الحجرات" to "Al-Hujurat", "ق" to "Qaf",
        "الذاريات" to "Adh-Dhariyat", "الطور" to "At-Tur", "النجم" to "An-Najm", "القمر" to "Al-Qamar",
        "الرحمن" to "Ar-Rahman", "الواقعة" to "Al-Waqi'ah", "الحديد" to "Al-Hadid", "المجادلة" to "Al-Mujadilah",
        "الحشر" to "Al-Hashr", "الممتحنة" to "Al-Mumtahanah", "الصف" to "As-Saff", "الجمعة" to "Al-Jumu'ah",
        "المنافقون" to "Al-Munafiqun", "التغابن" to "At-Taghabun", "الطلاق" to "At-Talaq", "التحريم" to "At-Tahrim",
        "الملك" to "Al-Mulk", "القلم" to "Al-Qalam", "الحاقة" to "Al-Haqqah", "المعارج" to "Al-Ma'arij", "نوح" to "Nuh",
        "الجن" to "Al-Jinn", "المزمل" to "Al-Muzzammil", "المدثر" to "Al-Muddaththir", "القيامة" to "Al-Qiyamah",
        "الإنسان" to "Al-Insan", "المرسلات" to "Al-Mursalat", "النبأ" to "An-Naba", "النازعات" to "An-Nazi'at",
        "عبس" to "'Abasa", "التكوير" to "At-Takwir", "الانفطار" to "Al-Infitar", "المطففين" to "Al-Mutaffifin",
        "الانشقاق" to "Al-Inshiqaq", "البروج" to "Al-Buruj", "الطارق" to "At-Tariq", "الأعلى" to "Al-A'la",
        "الغاشية" to "Al-Ghashiyah", "الفجر" to "Al-Fajr", "البلد" to "Al-Balad", "الشمس" to "Ash-Shams",
        "الليل" to "Al-Layl", "الضحى" to "Ad-Duha", "الشرح" to "Ash-Sharh", "التين" to "At-Tin", "العلق" to "Al-'Alaq",
        "القدر" to "Al-Qadr", "البينة" to "Al-Bayyinah", "الزلزلة" to "Az-Zalzalah", "العاديات" to "Al-'Adiyat",
        "القارعة" to "Al-Qari'ah", "التكاثر" to "At-Takathur", "العصر" to "Al-'Asr", "الهمزة" to "Al-Humazah",
        "الفيل" to "Al-Fil", "قريش" to "Quraysh", "الماعون" to "Al-Ma'un", "الكوثر" to "Al-Kawthar",
        "الكافرون" to "Al-Kafirun", "النصر" to "An-Nasr", "المسد" to "Al-Masad", "الإخلاص" to "Al-Ikhlas",
        "الفلق" to "Al-Falaq", "الناس" to "An-Nas",
    )

    init {
        check(list.size == 114)
    }
}
