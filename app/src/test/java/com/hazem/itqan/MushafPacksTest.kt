package com.hazem.itqan

import com.hazem.itqan.mushaf.MushafPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MushafPacksTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun packsCoverEveryPageOnce() {
        val packs = MushafPacks.parse(File("src/main/assets/mushaf/packs.txt").readText())
        assertEquals(8, packs.size)
        val pages = packs.flatMap { it.pages.toList() }
        assertEquals((1..604).toList(), pages)
        packs.forEach { assertEquals("qcf2-%03d-%03d.zip".format(it.pages.first, it.pages.last), it.name) }
    }

    @Test fun contentRangeTotal() {
        assertEquals(1000L, MushafPacks.totalFromContentRange("bytes 100-999/1000"))
        assertEquals(null, MushafPacks.totalFromContentRange("bytes 100-999/*"))
        assertEquals(null, MushafPacks.totalFromContentRange(null))
    }

    @Test fun installKeepsOnlyMatchingFonts() {
        val good = ByteArray(300) { it.toByte() }
        val other = ByteArray(200) { (it * 7).toByte() }
        val sizes = LongArray(605)
        val hashes = Array(605) { "" }
        sizes[1] = good.size.toLong(); hashes[1] = sha(good)
        sizes[2] = other.size.toLong(); hashes[2] = "0".repeat(64) // the zip's copy won't match
        sizes[3] = good.size.toLong(); hashes[3] = sha(good)
        sizes[4] = good.size.toLong(); hashes[4] = sha(good)
        val zip = tmp.newFile("p.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            for ((name, bytes) in listOf("QCF2001.ttf" to good, "QCF2002.ttf" to other, "dir/QCF2003.ttf" to good, "QCF2004.ttf" to good, "../QCF2005.ttf" to good, "readme.txt" to other)) {
                z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry()
            }
        }
        val dir = tmp.newFolder("fonts")
        val result = MushafPacks.install(zip, dir, MushafPacks.Pack("p.zip", 1..4), sizes, hashes) { it == 4 }
        assertEquals(listOf(1, 3), result.pages)
        assertEquals(1, result.bad)
        assertTrue(File(dir, "QCF2001.ttf").readBytes().contentEquals(good))
        assertFalse(File(dir, "QCF2002.ttf").exists())
        assertFalse(File(dir, "QCF2004.ttf").exists()) // skipped: already on the phone
        assertFalse(File(dir.parentFile, "QCF2005.ttf").exists())
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".zpart") })
    }

    @Test(expected = java.io.IOException::class)
    fun aCutOffPackThrows() {
        val zip = tmp.newFile("cut.zip")
        zip.writeBytes(ByteArray(100) { 1 })
        MushafPacks.install(zip, tmp.newFolder("f"), MushafPacks.Pack("cut.zip", 1..4), LongArray(605), Array(605) { "" }) { false }
    }
}
