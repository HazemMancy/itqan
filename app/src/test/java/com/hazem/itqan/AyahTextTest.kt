package com.hazem.itqan

import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.AyahText
import org.junit.Assert.assertEquals
import org.junit.Test

class AyahTextTest {
    // 2:2: the reading text (Tanzil) and the Complex's text, which carries the Mushaf's pause marks on its words.
    private val ayah = Ayah(
        2, 2, "ذَٰلِكَ ٱلْكِتَـٰبُ لَا رَيْبَ فِيهِ هُدًۭى لِّلْمُتَّقِينَ".split(" "),
        "ذَٰلِكَ ٱلۡكِتَٰبُ لَا رَيۡبَۛ فِيهِۛ هُدٗى لِّلۡمُتَّقِينَ".split(" "),
    )

    @Test fun theTextIsTheComplexsWithItsPauseMarks() {
        assertEquals("ذَٰلِكَ ٱلۡكِتَٰبُ لَا رَيۡبَۛ فِيهِۛ هُدٗى لِّلۡمُتَّقِينَ", AyahText.text(ayah))
    }

    @Test fun oneShownWordForTwoReadingWords() {
        val a = Ayah(15, 7, "لَّوْ مَا تَأْتِينَا".split(" "), "لَّوۡمَا تَأۡتِينَا".split(" "))
        assertEquals(1..2, a.readingOf(1))
        assertEquals(3..3, a.readingOf(2))
        assertEquals(listOf(1, 1, 2), (1..3).map { a.shownOf(it) })
    }

    @Test fun theNumberIsInArabicIndicDigitsBetweenAyahEndBrackets() {
        assertEquals("﴿٢٥٥﴾", AyahText.number(255))
    }
}
