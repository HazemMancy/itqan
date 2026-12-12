package com.hazem.itqan.data

/**
 * The Madinah Mushaf of the King Fahd Complex (1421 H print, Hafs, 604 pages of 15 lines): the first ayah of every
 * page, and of every quarter hizb. Every page of this Mushaf ends at the end of an ayah. The page starts come from the
 * same line layout the Mushaf view draws (`assets/mushaf/layout.txt`); the quarters from fawazahmed0/quran-api
 * `info.json` (public domain, Unlicense).
 */
object Mushaf {
    const val PAGES = 604

    /** First ayah (surah to ayah) of each page, index 0 = page 1. */
    val PAGE_STARTS: List<Pair<Int, Int>> = listOf(
        1 to 1, 2 to 1, 2 to 6, 2 to 17, 2 to 25, 2 to 30, 2 to 38, 2 to 49, 2 to 58, 2 to 62,
        2 to 70, 2 to 77, 2 to 84, 2 to 89, 2 to 94, 2 to 102, 2 to 106, 2 to 113, 2 to 120, 2 to 127,
        2 to 135, 2 to 142, 2 to 146, 2 to 154, 2 to 164, 2 to 170, 2 to 177, 2 to 182, 2 to 187, 2 to 191,
        2 to 197, 2 to 203, 2 to 211, 2 to 216, 2 to 220, 2 to 225, 2 to 231, 2 to 234, 2 to 238, 2 to 246,
        2 to 249, 2 to 253, 2 to 257, 2 to 260, 2 to 265, 2 to 270, 2 to 275, 2 to 282, 2 to 283, 3 to 1,
        3 to 10, 3 to 16, 3 to 23, 3 to 30, 3 to 38, 3 to 46, 3 to 53, 3 to 62, 3 to 71, 3 to 78,
        3 to 84, 3 to 92, 3 to 101, 3 to 109, 3 to 116, 3 to 122, 3 to 133, 3 to 141, 3 to 149, 3 to 154,
        3 to 158, 3 to 166, 3 to 174, 3 to 181, 3 to 187, 3 to 195, 4 to 1, 4 to 7, 4 to 12, 4 to 15,
        4 to 20, 4 to 24, 4 to 27, 4 to 34, 4 to 38, 4 to 45, 4 to 52, 4 to 60, 4 to 66, 4 to 75,
        4 to 80, 4 to 87, 4 to 92, 4 to 95, 4 to 102, 4 to 106, 4 to 114, 4 to 122, 4 to 128, 4 to 135,
        4 to 141, 4 to 148, 4 to 155, 4 to 163, 4 to 171, 4 to 176, 5 to 3, 5 to 6, 5 to 10, 5 to 14,
        5 to 18, 5 to 24, 5 to 32, 5 to 37, 5 to 42, 5 to 46, 5 to 51, 5 to 58, 5 to 65, 5 to 71,
        5 to 78, 5 to 84, 5 to 91, 5 to 96, 5 to 104, 5 to 109, 5 to 114, 6 to 1, 6 to 9, 6 to 19,
        6 to 28, 6 to 36, 6 to 45, 6 to 53, 6 to 60, 6 to 69, 6 to 74, 6 to 82, 6 to 91, 6 to 95,
        6 to 102, 6 to 111, 6 to 119, 6 to 125, 6 to 131, 6 to 138, 6 to 143, 6 to 147, 6 to 152, 6 to 158,
        7 to 1, 7 to 12, 7 to 23, 7 to 31, 7 to 38, 7 to 44, 7 to 52, 7 to 58, 7 to 68, 7 to 74,
        7 to 82, 7 to 88, 7 to 96, 7 to 105, 7 to 121, 7 to 131, 7 to 138, 7 to 144, 7 to 150, 7 to 156,
        7 to 160, 7 to 164, 7 to 171, 7 to 179, 7 to 188, 7 to 196, 8 to 1, 8 to 9, 8 to 17, 8 to 26,
        8 to 34, 8 to 41, 8 to 46, 8 to 53, 8 to 62, 8 to 70, 9 to 1, 9 to 7, 9 to 14, 9 to 21,
        9 to 27, 9 to 32, 9 to 37, 9 to 41, 9 to 48, 9 to 55, 9 to 62, 9 to 69, 9 to 73, 9 to 80,
        9 to 87, 9 to 94, 9 to 100, 9 to 107, 9 to 112, 9 to 118, 9 to 123, 10 to 1, 10 to 7, 10 to 15,
        10 to 21, 10 to 26, 10 to 34, 10 to 43, 10 to 54, 10 to 62, 10 to 71, 10 to 79, 10 to 89, 10 to 98,
        10 to 107, 11 to 6, 11 to 13, 11 to 20, 11 to 29, 11 to 38, 11 to 46, 11 to 54, 11 to 63, 11 to 72,
        11 to 82, 11 to 89, 11 to 98, 11 to 109, 11 to 118, 12 to 5, 12 to 15, 12 to 23, 12 to 31, 12 to 38,
        12 to 44, 12 to 53, 12 to 64, 12 to 70, 12 to 79, 12 to 87, 12 to 96, 12 to 104, 13 to 1, 13 to 6,
        13 to 14, 13 to 19, 13 to 29, 13 to 35, 13 to 43, 14 to 6, 14 to 11, 14 to 19, 14 to 25, 14 to 34,
        14 to 43, 15 to 1, 15 to 16, 15 to 32, 15 to 52, 15 to 71, 15 to 91, 16 to 7, 16 to 15, 16 to 27,
        16 to 35, 16 to 43, 16 to 55, 16 to 65, 16 to 73, 16 to 80, 16 to 88, 16 to 94, 16 to 103, 16 to 111,
        16 to 119, 17 to 1, 17 to 8, 17 to 18, 17 to 28, 17 to 39, 17 to 50, 17 to 59, 17 to 67, 17 to 76,
        17 to 87, 17 to 97, 17 to 105, 18 to 5, 18 to 16, 18 to 21, 18 to 28, 18 to 35, 18 to 46, 18 to 54,
        18 to 62, 18 to 75, 18 to 84, 18 to 98, 19 to 1, 19 to 12, 19 to 26, 19 to 39, 19 to 52, 19 to 65,
        19 to 77, 19 to 96, 20 to 13, 20 to 38, 20 to 52, 20 to 65, 20 to 77, 20 to 88, 20 to 99, 20 to 114,
        20 to 126, 21 to 1, 21 to 11, 21 to 25, 21 to 36, 21 to 45, 21 to 58, 21 to 73, 21 to 82, 21 to 91,
        21 to 102, 22 to 1, 22 to 6, 22 to 16, 22 to 24, 22 to 31, 22 to 39, 22 to 47, 22 to 56, 22 to 65,
        22 to 73, 23 to 1, 23 to 18, 23 to 28, 23 to 43, 23 to 60, 23 to 75, 23 to 90, 23 to 105, 24 to 1,
        24 to 11, 24 to 21, 24 to 28, 24 to 32, 24 to 37, 24 to 44, 24 to 54, 24 to 59, 24 to 62, 25 to 3,
        25 to 12, 25 to 21, 25 to 33, 25 to 44, 25 to 56, 25 to 68, 26 to 1, 26 to 20, 26 to 40, 26 to 61,
        26 to 84, 26 to 112, 26 to 137, 26 to 160, 26 to 184, 26 to 207, 27 to 1, 27 to 14, 27 to 23, 27 to 36,
        27 to 45, 27 to 56, 27 to 64, 27 to 77, 27 to 89, 28 to 6, 28 to 14, 28 to 22, 28 to 29, 28 to 36,
        28 to 44, 28 to 51, 28 to 60, 28 to 71, 28 to 78, 28 to 85, 29 to 7, 29 to 15, 29 to 24, 29 to 31,
        29 to 39, 29 to 46, 29 to 53, 29 to 64, 30 to 6, 30 to 16, 30 to 25, 30 to 33, 30 to 42, 30 to 51,
        31 to 1, 31 to 12, 31 to 20, 31 to 29, 32 to 1, 32 to 12, 32 to 21, 33 to 1, 33 to 7, 33 to 16,
        33 to 23, 33 to 31, 33 to 36, 33 to 44, 33 to 51, 33 to 55, 33 to 63, 34 to 1, 34 to 8, 34 to 15,
        34 to 23, 34 to 32, 34 to 40, 34 to 49, 35 to 4, 35 to 12, 35 to 19, 35 to 31, 35 to 39, 35 to 45,
        36 to 13, 36 to 28, 36 to 41, 36 to 55, 36 to 71, 37 to 1, 37 to 25, 37 to 52, 37 to 77, 37 to 103,
        37 to 127, 37 to 154, 38 to 1, 38 to 17, 38 to 27, 38 to 43, 38 to 62, 38 to 84, 39 to 6, 39 to 11,
        39 to 22, 39 to 32, 39 to 41, 39 to 48, 39 to 57, 39 to 68, 39 to 75, 40 to 8, 40 to 17, 40 to 26,
        40 to 34, 40 to 41, 40 to 50, 40 to 59, 40 to 67, 40 to 78, 41 to 1, 41 to 12, 41 to 21, 41 to 30,
        41 to 39, 41 to 47, 42 to 1, 42 to 11, 42 to 16, 42 to 23, 42 to 32, 42 to 45, 42 to 52, 43 to 11,
        43 to 23, 43 to 34, 43 to 48, 43 to 61, 43 to 74, 44 to 1, 44 to 19, 44 to 40, 45 to 1, 45 to 14,
        45 to 23, 45 to 33, 46 to 6, 46 to 15, 46 to 21, 46 to 29, 47 to 1, 47 to 12, 47 to 20, 47 to 30,
        48 to 1, 48 to 10, 48 to 16, 48 to 24, 48 to 29, 49 to 5, 49 to 12, 50 to 1, 50 to 16, 50 to 36,
        51 to 7, 51 to 31, 51 to 52, 52 to 15, 52 to 32, 53 to 1, 53 to 27, 53 to 45, 54 to 7, 54 to 28,
        54 to 50, 55 to 19, 55 to 42, 55 to 70, 56 to 17, 56 to 51, 56 to 77, 57 to 4, 57 to 12, 57 to 19,
        57 to 25, 58 to 1, 58 to 7, 58 to 12, 58 to 22, 59 to 4, 59 to 10, 59 to 17, 60 to 1, 60 to 6,
        60 to 12, 61 to 6, 62 to 1, 62 to 9, 63 to 5, 64 to 1, 64 to 10, 65 to 1, 65 to 6, 66 to 1,
        66 to 8, 67 to 1, 67 to 13, 67 to 27, 68 to 17, 68 to 43, 69 to 9, 69 to 36, 70 to 11, 70 to 41,
        71 to 11, 72 to 1, 72 to 14, 73 to 1, 73 to 20, 74 to 19, 74 to 48, 75 to 20, 76 to 6, 76 to 26,
        77 to 20, 78 to 1, 78 to 31, 79 to 17, 80 to 1, 80 to 41, 82 to 1, 83 to 5, 83 to 34, 84 to 25,
        86 to 1, 87 to 11, 88 to 23, 89 to 23, 90 to 19, 92 to 10, 94 to 3, 96 to 13, 98 to 6, 100 to 6,
        103 to 1, 106 to 1, 109 to 1, 112 to 1
    )

    /** First ayah of each quarter hizb (rub'), index 0 = the first quarter of hizb 1. */
    val QUARTER_STARTS: List<Pair<Int, Int>> = listOf(
        1 to 1, 2 to 26, 2 to 44, 2 to 60, 2 to 75, 2 to 92, 2 to 106, 2 to 124, 2 to 142, 2 to 158,
        2 to 177, 2 to 189, 2 to 203, 2 to 219, 2 to 233, 2 to 243, 2 to 253, 2 to 263, 2 to 272, 2 to 283,
        3 to 15, 3 to 33, 3 to 52, 3 to 75, 3 to 93, 3 to 113, 3 to 133, 3 to 153, 3 to 171, 3 to 186,
        4 to 1, 4 to 12, 4 to 24, 4 to 36, 4 to 58, 4 to 74, 4 to 88, 4 to 100, 4 to 114, 4 to 135,
        4 to 148, 4 to 163, 5 to 1, 5 to 12, 5 to 27, 5 to 41, 5 to 51, 5 to 67, 5 to 82, 5 to 97,
        5 to 109, 6 to 13, 6 to 36, 6 to 59, 6 to 74, 6 to 95, 6 to 111, 6 to 127, 6 to 141, 6 to 151,
        7 to 1, 7 to 31, 7 to 47, 7 to 65, 7 to 88, 7 to 117, 7 to 142, 7 to 156, 7 to 171, 7 to 189,
        8 to 1, 8 to 22, 8 to 41, 8 to 61, 9 to 1, 9 to 19, 9 to 34, 9 to 46, 9 to 60, 9 to 75,
        9 to 93, 9 to 111, 9 to 122, 10 to 11, 10 to 26, 10 to 53, 10 to 71, 10 to 90, 11 to 6, 11 to 24,
        11 to 41, 11 to 61, 11 to 84, 11 to 108, 12 to 7, 12 to 30, 12 to 53, 12 to 77, 12 to 101, 13 to 5,
        13 to 19, 13 to 35, 14 to 10, 14 to 28, 15 to 1, 15 to 50, 16 to 1, 16 to 30, 16 to 51, 16 to 75,
        16 to 90, 16 to 111, 17 to 1, 17 to 23, 17 to 50, 17 to 70, 17 to 99, 18 to 17, 18 to 32, 18 to 51,
        18 to 75, 18 to 99, 19 to 22, 19 to 59, 20 to 1, 20 to 55, 20 to 83, 20 to 111, 21 to 1, 21 to 29,
        21 to 51, 21 to 83, 22 to 1, 22 to 19, 22 to 38, 22 to 60, 23 to 1, 23 to 36, 23 to 75, 24 to 1,
        24 to 21, 24 to 35, 24 to 53, 25 to 1, 25 to 21, 25 to 53, 26 to 1, 26 to 52, 26 to 111, 26 to 181,
        27 to 1, 27 to 27, 27 to 56, 27 to 82, 28 to 12, 28 to 29, 28 to 51, 28 to 76, 29 to 1, 29 to 26,
        29 to 46, 30 to 1, 30 to 31, 30 to 54, 31 to 22, 32 to 11, 33 to 1, 33 to 18, 33 to 31, 33 to 51,
        33 to 60, 34 to 10, 34 to 24, 34 to 46, 35 to 15, 35 to 41, 36 to 28, 36 to 60, 37 to 22, 37 to 83,
        37 to 145, 38 to 21, 38 to 52, 39 to 8, 39 to 32, 39 to 53, 40 to 1, 40 to 21, 40 to 41, 40 to 66,
        41 to 9, 41 to 25, 41 to 47, 42 to 13, 42 to 27, 42 to 51, 43 to 24, 43 to 57, 44 to 17, 45 to 12,
        46 to 1, 46 to 21, 47 to 10, 47 to 33, 48 to 18, 49 to 1, 49 to 14, 50 to 27, 51 to 31, 52 to 24,
        53 to 26, 54 to 9, 55 to 1, 56 to 1, 56 to 75, 57 to 16, 58 to 1, 58 to 14, 59 to 11, 60 to 7,
        62 to 1, 63 to 4, 65 to 1, 66 to 1, 67 to 1, 68 to 1, 69 to 1, 70 to 19, 72 to 1, 73 to 20,
        75 to 1, 76 to 19, 78 to 1, 80 to 1, 82 to 1, 84 to 1, 87 to 1, 90 to 1, 94 to 1, 100 to 9,
    )

    private fun before(a: Pair<Int, Int>, b: Pair<Int, Int>) = a.first < b.first || (a.first == b.first && a.second < b.second)

    /** The page (1..604) an ayah is on. */
    fun pageOf(surah: Int, ayah: Int): Int {
        val key = surah to ayah
        var lo = 0
        var hi = PAGE_STARTS.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (before(key, PAGE_STARTS[mid])) hi = mid - 1 else lo = mid
        }
        return lo + 1
    }

    /** The quarter hizb (1..240) an ayah is in. */
    fun quarterOf(surah: Int, ayah: Int): Int {
        val key = surah to ayah
        var q = 1
        for ((i, start) in QUARTER_STARTS.withIndex()) if (!before(key, start)) q = i + 1 else break
        return q
    }

    /** The ayahs on [page], in order. */
    fun ayahsOn(quran: Quran, page: Int): List<Ayah> {
        val (s0, a0) = PAGE_STARTS[page - 1]
        val end = if (page < PAGES) PAGE_STARTS[page] else 115 to 1
        val out = ArrayList<Ayah>()
        var s = s0
        var a = a0
        while (s < end.first || (s == end.first && a < end.second)) {
            out += quran.ayah(s, a)
            if (a < quran.surah(s).ayahCount) a++ else { s++; a = 1 }
        }
        return out
    }
}
