package com.hazem.itqan

import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Passage
import com.hazem.itqan.ui.passageUnits
import org.junit.Assert.assertEquals
import org.junit.Test

class RecitePagesTest {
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
