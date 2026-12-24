package com.hazem.itqan

import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Store
import com.hazem.itqan.mushaf.RiwayatData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** After 1.14.1 the riwayat Mushafs are out of the app; their data stays in the code for when they come back. */
class RiwayaHoldTest {
    private val seven = listOf("shuba", "warsh", "qalun", "bazzi", "qunbul", "duri", "susi")

    @Test fun outOfTheApp() {
        assertFalse(RiwayatData.IN_APP)
        assertTrue(RiwayatData.shown.isEmpty())
    }

    @Test fun keptInTheCode() {
        assertEquals(seven.toSet(), RiwayatData.RIWAYAT.map { it.id }.toSet())
    }

    @Test fun aReaderWhoChoseOneGetsHafsWithNoLine() {
        for (id in seven) {
            assertNull("$id must not open", RiwayatData.of(id))
            assertNull("$id must not show the on-hold line", RiwayatData.held(id))
        }
        assertNull(RiwayatData.of(RiwayatData.HAFS))
    }

    /** A backup made by a Warsh reader (Drive or file: the same text) still restores whole; the Mushaf then shows Hafs. */
    @Test fun aBackupFromAWarshReaderRestores() {
        val made = AppData(settings = Settings(mushafRiwaya = "warsh", lastMushafPage = 250, riwayaDiffs = false), recitedDays = setOf(20_000L, 20_001L))
        val text = Store.backup(made, "1.14.0")
        val back = Store.restore(text, AppData())!!
        assertEquals("warsh", back.settings.mushafRiwaya)
        assertEquals(250, back.settings.lastMushafPage)
        assertEquals(made.recitedDays, back.recitedDays)
        assertNull(RiwayatData.of(back.settings.mushafRiwaya))
        assertNull(RiwayatData.held(back.settings.mushafRiwaya))
    }
}
