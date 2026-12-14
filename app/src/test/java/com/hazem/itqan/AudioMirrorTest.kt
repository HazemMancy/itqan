package com.hazem.itqan

import com.hazem.itqan.listen.AudioMirror
import com.hazem.itqan.recite.AyahRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioMirrorTest {
    private val counts = listOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60,
        34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18,
        12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8,
        11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6,
    )

    private fun index(): String = buildString {
        counts.forEachIndexed { i, c -> for (a in 1..c) append("${i + 1} $a ${1000 + a} ${"a".repeat(63)}${a % 10}\n") }
    }

    @Test
    fun sliceAddsTheLengthsBeforeTheAyah() {
        assertEquals(6236, counts.sum())
        val idx = AudioMirror.parse(index())!!
        val s = idx.slice(AyahRef(1, 3))!!
        assertEquals(1001L + 1002L, s.offset)
        assertEquals(1003L, s.length)
        assertEquals(0L, idx.slice(AyahRef(114, 1))!!.offset)
        assertNull(idx.slice(AyahRef(1, 8)))
    }

    @Test
    fun aBrokenIndexIsRefused() {
        assertNull(AudioMirror.parse(index().lines().drop(1).joinToString("\n")))
        assertNull(AudioMirror.parse("1 1 2000 abc\n"))
    }
}
