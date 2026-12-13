package com.hazem.itqan

import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.AyahText
import org.junit.Assert.assertEquals
import org.junit.Test

class AyahTextTest {
    private val ayah = Ayah(2, 2, "ذَٰلِكَ ٱلْكِتَـٰبُ لَا رَيْبَ فِيهِ هُدًۭى لِّلْمُتَّقِينَ".split(" "))

    @Test fun pauseMarksFollowTheirWords() {
        val marks = mapOf(2_002L to mapOf(4 to "ۛ", 5 to "ۛ"))
        assertEquals("ذَٰلِكَ ٱلْكِتَـٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًۭى لِّلْمُتَّقِينَ", AyahText.text(ayah, marks))
    }

    @Test fun withoutMarksTheWordsAreUnchanged() {
        assertEquals(ayah.text, AyahText.text(ayah, emptyMap()))
    }

    @Test fun theNumberIsInArabicIndicDigitsBetweenAyahEndBrackets() {
        assertEquals("﴿٢٥٥﴾", AyahText.number(255))
    }
}
