package com.hazem.itqan

import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.Quran
import com.hazem.itqan.recite.WordPos
import com.hazem.itqan.recite.Words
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

    @Test fun wordSpansWalkAcrossAyahsAndSurahs() {
        val fatiha7 = quran.ayah(1, 7).words.size
        // Inside one ayah.
        assertEquals(listOf(WordPos(1, 1, 2), WordPos(1, 1, 3)), Words.between(quran, WordPos(1, 1, 2), WordPos(1, 1, 3)))
        // From the last word of an ayah into the next.
        val baqarah1 = quran.ayah(2, 1).words.size
        assertEquals(
            listOf(WordPos(2, 1, baqarah1), WordPos(2, 2, 1), WordPos(2, 2, 2)),
            Words.between(quran, WordPos(2, 1, baqarah1), WordPos(2, 2, 2)),
        )
        // From the end of al-Fatiha into al-Baqarah.
        assertEquals(listOf(WordPos(1, 7, fatiha7), WordPos(2, 1, 1)), Words.between(quran, WordPos(1, 7, fatiha7), WordPos(2, 1, 1)))
        // A span reported backwards gives only the word itself.
        assertEquals(listOf(WordPos(2, 2, 1)), Words.between(quran, WordPos(2, 3, 1), WordPos(2, 2, 1)))
        // A word index the text doesn't have is skipped, never invented.
        assertTrue(Words.between(quran, WordPos(1, 1, 50), WordPos(1, 1, 50)).isEmpty())
    }

    @Test fun skippedWordsAreTheUnheardRunBeforeTheReader() {
        val start = WordPos(2, 2, 1)
        val heard = setOf(WordPos(2, 2, 1), WordPos(2, 2, 2))
        // Heard words 1-2, now reciting from word 6: words 3, 4 and 5 were skipped.
        assertEquals(listOf(WordPos(2, 2, 3), WordPos(2, 2, 4), WordPos(2, 2, 5)), Words.skippedRun(quran, start, WordPos(2, 2, 6), heard, 2))
        // One word missing is below the bar.
        assertTrue(Words.skippedRun(quran, start, WordPos(2, 2, 4), heard, 2).isEmpty())
        // Reciting on from where the reader was: nothing skipped.
        assertTrue(Words.skippedRun(quran, start, WordPos(2, 2, 3), heard, 2).isEmpty())
        // Before the take's start never counts.
        assertTrue(Words.skippedRun(quran, start, start, emptySet(), 1).isEmpty())
        // A whole ayah jumped: every word of 2:3 is in the run.
        val baqarah2 = quran.ayah(2, 2).words.size
        val all2 = (1..baqarah2).map { WordPos(2, 2, it) }.toSet()
        assertEquals(quran.ayah(2, 3).words.size, Words.skippedRun(quran, start, WordPos(2, 4, 1), all2, 2).size)
    }
}
