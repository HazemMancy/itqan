package com.hazem.itqan

import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.ui.allUnits
import com.hazem.itqan.ui.nextPortion
import com.hazem.itqan.ui.passageUnits
import com.hazem.itqan.ui.portionOn
import com.hazem.itqan.ui.unitOf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test

class RecitePagesTest {
    companion object {
        lateinit var quran: Quran

        @JvmStatic
        @BeforeClass
        fun load() {
            quran = File("src/main/assets/${Quran.ASSET}").bufferedReader().useLines { Quran.parse(it) }
        }
    }

    @Test fun everyPageCanBeTurnedTo() {
        assertEquals(604, allUnits(false).size)
        assertEquals(302, allUnits(true).size)
        assertEquals(listOf(603, 604), allUnits(true)[unitOf(604, true)])
        assertEquals(listOf(10), allUnits(false)[unitOf(10, false)])
    }

    @Test fun aSwipedPageRecitesItsFirstSurah() {
        assertEquals(Passage(1, 1, 7), portionOn(quran, listOf(1)))
        assertEquals(Passage(1, 1, 7), portionOn(quran, listOf(1, 2)))
        assertEquals(Passage(2, 1, 5), portionOn(quran, listOf(2)))
    }

    @Test fun aTakeGoesOnToTheNextPage() {
        assertEquals(Passage(2, 1, 5), nextPortion(quran, Passage(1, 1, 7), twoPages = false))
        val p3 = Mushaf.ayahsOn(quran, 3)
        assertEquals(Passage(2, 6, p3.last().number), nextPortion(quran, Passage(2, 1, 5), twoPages = false))
        // A passage ending mid-page goes on with the rest of that page.
        assertEquals(Passage(2, 4, 5), nextPortion(quran, Passage(2, 1, 3), twoPages = false))
        // Two pages: from the Fatiha to the rest of the spread.
        assertEquals(Passage(2, 1, 5), nextPortion(quran, Passage(1, 1, 7), twoPages = true))
        // A surah ending mid-page goes on with the next surah, on the same page.
        val next = nextPortion(quran, Passage(113, 1, 5), twoPages = false)!!
        assertEquals(114, next.surah)
        assertEquals(1, next.fromAyah)
        assertNull(nextPortion(quran, Passage(114, 1, 6), twoPages = false))
    }

    @Test fun onePageInPortrait() {
        assertEquals(listOf(listOf(2)), passageUnits(Passage(2, 1, 5), twoPages = false))
        assertEquals(listOf(listOf(1)), passageUnits(Passage(1, 1, 7), twoPages = false))
    }

    @Test fun facingPagesInTwoPageMode() {
        // Pages 1 and 2 face each other, the odd page on the right.
        assertEquals(listOf(listOf(1, 2)), passageUnits(Passage(2, 1, 5), twoPages = true))
        val last = Mushaf.pageOf(2, 286)
        val units = passageUnits(Passage(2, 1, 286), twoPages = true)
        assertEquals(listOf(1, 2), units.first())
        assertEquals((last - 1) / 2 * 2 + 1, units.last().first())
        assertEquals(units.size, (last - 1) / 2 + 1)
    }

    @Test fun passageAcrossPages() {
        val from = Mushaf.pageOf(2, 1)
        val to = Mushaf.pageOf(2, 286)
        assertEquals((from..to).map { listOf(it) }, passageUnits(Passage(2, 1, 286), twoPages = false))
        // The last page of the Mushaf has no facing page.
        assertEquals(listOf(listOf(603, 604)), passageUnits(Passage(114, 1, 6), twoPages = true))
    }
}
