package com.hazem.itqan

import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.Quran
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class QuranTest {
    companion object {
        lateinit var quran: Quran

        @JvmStatic
        @BeforeClass
        fun load() {
            val file = File("src/main/assets/${Quran.ASSET}")
            quran = file.bufferedReader().useLines { Quran.parse(it) }
        }
    }

    @Test fun hasTheWholeQuran() {
        assertEquals(114, quran.surahs.size)
        assertEquals(6236, quran.totalAyahs)
        assertEquals(7, quran.surah(1).ayahCount)
        assertEquals(286, quran.surah(2).ayahCount)
        assertEquals(6, quran.surah(114).ayahCount)
    }

    @Test fun firstAndLastAyahs() {
        // Tanzil order: shadda before the short vowel.
        assertEquals("\u0628\u0650\u0633\u0652\u0645\u0650 \u0671\u0644\u0644\u0651\u064E\u0647\u0650 \u0671\u0644\u0631\u0651\u064E\u062D\u0652\u0645\u064E\u0640\u0670\u0646\u0650 \u0671\u0644\u0631\u0651\u064E\u062D\u0650\u064A\u0645\u0650", quran.ayah(1, 1).text)
        assertEquals(4, quran.ayah(1, 1).words.size)
        assertEquals("\u0645\u0650\u0646\u064E \u0671\u0644\u0652\u062C\u0650\u0646\u0651\u064E\u0629\u0650 \u0648\u064E\u0671\u0644\u0646\u0651\u064E\u0627\u0633\u0650", quran.ayah(114, 6).text)
    }

    @Test fun juzSizesCoverEveryAyah() {
        assertEquals(6236, quran.juzSizes.sum())
        assertTrue(quran.juzSizes.all { it > 0 })
        assertEquals(1, quran.juzOf(2, 141))
        assertEquals(2, quran.juzOf(2, 142))
        assertEquals(30, quran.juzOf(114, 6))
    }

    @Test fun planCoversEveryAyahOnce() {
        val plan = Plan.build(quran)
        assertEquals(6236, plan.sumOf { it.size })
        assertEquals(Passage(1, 1, 7), plan.first())
        assertEquals(114, plan[1].surah)
        assertTrue(plan.all { it.size <= Plan.MAX_AYAHS })
        assertEquals(plan.size, plan.map { it.id }.toSet().size)
    }
}
