package com.hazem.itqan

import com.hazem.itqan.hadith.HijriYears
import com.hazem.itqan.hadith.RijalData
import com.hazem.itqan.hadith.RijalSymbols
import com.hazem.itqan.hadith.TaqribYears
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The year reader and the symbol keys of the narrator pages. */
class RijalYearsTest {
    /** The Kotlin reader gives the same answers as tools/rijal-years/arnum.py, on lines from the books and hard cases. */
    @Test fun sameAsThePythonReader() {
        val lines = javaClass.classLoader!!.getResource("hijri_years_golden.jsonl")!!.readText().lines().filter { it.isNotBlank() }
        assertTrue(lines.size > 50)
        for (line in lines) {
            val a = JSONArray(line)
            val text = a.getString(0)
            val want = a.getJSONArray(1)
            val got = HijriYears.phrases(text)
            assertEquals(text, want.length(), got.size)
            for (i in got.indices) {
                val w = want.getJSONArray(i)
                val g = got[i]
                assertEquals(text, listOf(w.getInt(0), w.getInt(1), w.getInt(2), w.getInt(3), w.getInt(4)),
                    listOf(g.start, g.end, g.value, if (g.hundreds) 1 else 0, if (g.certain) 1 else 0))
            }
        }
    }

    @Test fun onlyCertainYearsAreShown() {
        assertEquals(listOf(101), HijriYears.explicit("مات سنة إحدى ومائة").map { it.value })
        assertTrue(HijriYears.explicit("مات سنة ست وثلاثين").isEmpty())
        assertTrue(HijriYears.explicit("مات سنة ثلاث أو أربع ومائة").isEmpty())
        assertEquals(listOf(213), HijriYears.explicit("مات سنة ثلاث عشرة ومئتين أو نحوها").map { it.value })
        assertEquals(listOf(227), HijriYears.explicit("قال البخاري: \"مات سنة سبع وعشرين ومائتين\". قلت").map { it.value })
        assertTrue(HijriYears.explicit("مات سنة بضع وعشرين ومائة").isEmpty())
        assertEquals(listOf(160, 218), HijriYears.explicit("ولد سنة ستين ومائة ومات سنة ثمان عشرة ومائتين").map { it.value })
    }

    @Test fun taqribListFitsThePack() {
        val years = TaqribYears.parse(File("src/main/assets/rijal/taqrib_years.json").readText(), RijalData.PACK_NAME)
        assertTrue(years.size > 1500)
        assertEquals(listOf(236), years.getValue(1).map { it.value })
        assertEquals(listOf(236), TaqribYears.check(years.getValue(1), "مات سنة ست وثلاثين").map { it.value })
        assertTrue(TaqribYears.check(years.getValue(1), "مات").isEmpty())
        // Sa'id ibn Jubayr, 3rd generation, killed 95: al-Kashif's whole year, not the generation rule's 195.
        assertEquals(listOf(95), years.getValue(2547).map { it.value })
        // "مات سنة خمس وثمانين وقيل سنة ست": the second year keeps the first one's tens (186, not 206).
        assertEquals(listOf(185, 186), years.getValue(7659).map { it.value })
        // Ahmad ibn Hanbal, no generation in the pack: al-Kashif and Tahdhib al-Tahdhib give 241.
        assertEquals(listOf(241), years.getValue(110).map { it.value })
        assertTrue(TaqribYears.parse(File("src/main/assets/rijal/taqrib_years.json").readText(), "rijal-v3.db").isEmpty())
    }

    @Test fun symbolKeys() {
        assertEquals(listOf("س", "ق"), RijalSymbols.kashifTail("صدوق قاله أبو حاتم وجزرة مات 261 س ق"))
        assertEquals(listOf("ت"), RijalSymbols.kashifTail("وعنه أبو سعيد وثق حب ت"))
        assertEquals(listOf("خت", "سي"), RijalSymbols.kashifTail("لين توفي 218 خت سي"))
        assertEquals("مسلم في مقدمة كتابه", RijalSymbols.meaning(RijalSymbols.Book.KAMAL, "مق")!!.ar)
        assertEquals(RijalSymbols.From.TAHDHIB_TAHDHIB, RijalSymbols.meaning(RijalSymbols.Book.TAQRIB, "سي")!!.from)
        assertEquals(null, RijalSymbols.meaning(RijalSymbols.Book.KAMAL, "ر"))
        assertEquals(null, RijalSymbols.meaning(RijalSymbols.Book.TAQRIB, "ز"))
        for (s in listOf("خ", "م", "د", "ت", "س", "ق", "ع", "4")) {
            assertEquals(RijalSymbols.From.OWN, RijalSymbols.meaning(RijalSymbols.Book.KASHIF, s)!!.from)
        }
    }
}
