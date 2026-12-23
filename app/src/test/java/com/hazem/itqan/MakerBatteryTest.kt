package com.hazem.itqan

import com.hazem.itqan.salah.MakerBattery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MakerBatteryTest {
    @Test fun makersWithTheirOwnBatteryManager() {
        assertEquals(R.string.maker_xiaomi, MakerBattery.of("Xiaomi", "Redmi")!!.ar)
        assertEquals(R.string.maker_xiaomi, MakerBattery.of("Xiaomi", "POCO")!!.ar)
        assertEquals(R.string.maker_realme, MakerBattery.of("realme", "realme")!!.ar)
        assertEquals(R.string.maker_oneplus, MakerBattery.of("OnePlus", "OnePlus")!!.ar)
        assertEquals(R.string.maker_oppo, MakerBattery.of("OPPO", "OPPO")!!.ar)
        assertEquals(R.string.maker_honor, MakerBattery.of("HONOR", "HONOR")!!.ar)
        assertEquals(R.string.maker_huawei, MakerBattery.of("HUAWEI", "HUAWEI")!!.ar)
        assertEquals(R.string.maker_vivo, MakerBattery.of("vivo", "iQOO")!!.ar)
        assertNotNull(MakerBattery.of("TECNO MOBILE LIMITED", "TECNO"))
        for (m in listOf("Xiaomi", "OPPO", "vivo", "HUAWEI", "HONOR", "asus", "meizu", "INFINIX"))
            assertTrue(m, MakerBattery.of(m)!!.screens.isNotEmpty())
    }

    @Test fun samsungOpensItsNeverSleepingList() {
        val m = MakerBattery.of("samsung", "samsung")!!
        assertEquals(R.string.maker_samsung, m.ar)
        assertTrue(m.neverSleeping)
        assertEquals(R.string.maker_how_xiaomi, MakerBattery.of("Xiaomi", "Redmi")!!.how)
        assertEquals(R.string.maker_how_huawei, MakerBattery.of("HUAWEI", "HUAWEI")!!.how)
        assertEquals(R.string.maker_how_honor, MakerBattery.of("HONOR", "HONOR")!!.how)
    }

    @Test fun androidsOwnSettingIsEnoughElsewhere() {
        assertNull(MakerBattery.of("Google", "google"))
        assertNull(MakerBattery.of("motorola", "motorola"))
        assertNull(MakerBattery.of("HMD Global", "Nokia"))
    }
}
