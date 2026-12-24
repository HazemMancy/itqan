package com.hazem.itqan

import com.hazem.itqan.mushaf.RiwayatData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.14.1: every riwaya Mushaf is held back until its full review; only Hafs opens. */
class RiwayaHoldTest {
    private val seven = listOf("shuba", "warsh", "qalun", "bazzi", "qunbul", "duri", "susi")

    @Test fun allSevenAreHeld() {
        assertEquals(seven.toSet(), RiwayatData.RIWAYAT.map { it.id }.toSet())
        assertEquals(seven.toSet(), RiwayatData.ON_HOLD)
        assertTrue(RiwayatData.RIWAYAT.all { it.onHold })
    }

    @Test fun theListsSaySo() = assertTrue(RiwayatData.allHeld)

    @Test fun aReaderWhoChoseOneGetsHafsWithTheReason() {
        for (id in seven) {
            assertNull("$id must not open", RiwayatData.of(id))
            assertEquals(id, RiwayatData.held(id)?.id)
        }
        assertNull(RiwayatData.of(RiwayatData.HAFS))
        assertNull(RiwayatData.held(RiwayatData.HAFS))
        assertNull(RiwayatData.held("unknown"))
    }
}
