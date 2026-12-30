package com.hazem.itqan

import com.hazem.itqan.recite.HARAKA
import com.hazem.itqan.recite.LeftOut
import com.hazem.itqan.recite.Mistake
import com.hazem.itqan.recite.ReciteUi
import com.hazem.itqan.recite.TAJWEED
import com.hazem.itqan.recite.WordPos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One place where words were left out has one mark, whoever tells it first; a tajweed mistake doesn't count. */
class LeftOutTest {
    // 112:1 has 4 words, 112:2 has 2, 112:3 has 4.
    private val words = listOf(1 to 4, 2 to 2, 3 to 4).flatMap { (a, n) -> List(n) { WordPos(112, a, it + 1) } }
    private fun place(from: Int, to: Int) = LeftOut.place(words, from, to) { r -> listOf(4, 2, 4)[r.ayah - 1] }
    private fun m(id: String, a: Int, w: Int, kind: String) = Mistake(id, WordPos(112, a, w), kind)

    @Test fun oneWordAndAWholeAyah() {
        assertEquals("omitted_word", place(1, 1)!!.mistake.errorClass)
        assertEquals(WordPos(112, 1, 2), place(1, 1)!!.mistake.at)
        assertEquals("skipped_passage", place(4, 5)!!.mistake.errorClass)
        assertNull(place(-1, 0))
        assertNull(place(3, 2))
        assertNull(place(8, 10))
    }

    @Test fun theEnginesMarkStandsForTheSamePlace() {
        val p = place(4, 5)!!
        for (at in listOf(WordPos(112, 1, 4), WordPos(112, 2, 1), WordPos(112, 2, 2), WordPos(112, 3, 1))) {
            assertNull(LeftOut.add(listOf(Mistake("e", at, "omitted_word")), p))
            assertEquals(setOf(p.mistake.id), LeftOut.covered(listOf(p), at))
        }
        assertTrue(LeftOut.covered(listOf(p), WordPos(112, 3, 2)).isEmpty())
        assertNotNull(LeftOut.add(listOf(m("e", 3, 3, "wrong_word")), p))
    }

    @Test fun theEnginesMarkOfSeveralWordsCoversThemAll() {
        val p = place(3, 3)!!                          // 112:1 word 4, its zone from word 3
        val e = Mistake("e", WordPos(112, 1, 1), "omitted_word")
        assertTrue(LeftOut.covered(listOf(p), e.at).isEmpty())
        assertEquals(setOf(p.mistake.id), LeftOut.covered(listOf(p), e.at, 4))
        assertNotNull(LeftOut.add(listOf(e), p))
        assertNull(LeftOut.add(listOf(e), p, mapOf("e" to 4)))
    }

    @Test fun lightMarksOfTheSamePlaceGo() {
        val far = m("h", 3, 4, HARAKA)
        val left = LeftOut.add(listOf(m("t", 1, 4, TAJWEED), m("x", 2, 2, HARAKA), far), place(4, 5)!!)
        assertEquals(listOf(m("t", 1, 4, TAJWEED), far, place(4, 5)!!.mistake), left)
    }

    @Test fun tajweedIsLightAndNotCounted() {
        val u = ReciteUi(mistakes = listOf(m("t", 1, 1, TAJWEED), m("h", 1, 2, HARAKA), m("w", 2, 1, "wrong_word"), m("t2", 2, 1, TAJWEED)))
        assertEquals(setOf(WordPos(112, 1, 1), WordPos(112, 1, 2)), u.harakaWords)
        assertEquals(setOf(WordPos(112, 1, 2), WordPos(112, 2, 1)), u.wrongWords)
        assertTrue(ReciteUi(mistakes = listOf(m("t", 1, 1, TAJWEED))).flaggedAyahs.isEmpty())
    }
}
