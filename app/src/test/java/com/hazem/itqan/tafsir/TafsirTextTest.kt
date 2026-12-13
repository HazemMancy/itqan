package com.hazem.itqan.tafsir

import com.hazem.itqan.tafsir.TafsirText.Kind
import com.hazem.itqan.tafsir.TafsirText.Span
import org.junit.Assert.assertEquals
import org.junit.Test

class TafsirTextTest {
    @Test
    fun quranQuotesAyahNumbersAndNotes() {
        val p = TafsirText.spans("{3} {الذين يؤمنون بالغيب} حقيقة الإيمان ⟦12⟧ هو التصديق.")
        assertEquals(
            listOf(
                Span(Kind.AyahNumber, "3"),
                Span(Kind.Plain, " "),
                Span(Kind.Quran, "الذين يؤمنون بالغيب"),
                Span(Kind.Plain, " حقيقة الإيمان "),
                Span(Kind.Note, "12"),
                Span(Kind.Plain, " هو التصديق."),
            ),
            p,
        )
    }

    @Test
    fun emphasisAndParagraphs() {
        val ps = TafsirText.paragraphs("3 - 4 - الذين يؤمنون بالغيب وهو _كل ما لا يُدرك بالحواس_، مما أخبر الله عنه\n\n  ثم قال  ")
        assertEquals(2, ps.size)
        assertEquals(Span(Kind.Emphasis, "كل ما لا يُدرك بالحواس"), ps[0][1])
        assertEquals(listOf(Span(Kind.Plain, "ثم قال")), ps[1])
    }

    @Test
    fun unclosedMarksStayText() {
        assertEquals(listOf(Span(Kind.Plain, "قال { ولم يغلق _ هنا ⟦x⟧")), TafsirText.spans("قال { ولم يغلق _ هنا ⟦x⟧"))
        // A quotation doesn't run on into the next paragraph.
        val ps = TafsirText.paragraphs("{أول\nثاني}")
        assertEquals(listOf(listOf(Span(Kind.Plain, "{أول")), listOf(Span(Kind.Plain, "ثاني}"))), ps)
    }

    @Test
    fun plainForCopying() {
        assertEquals(
            "(1) ﴿الحمد لله﴾ أي الثناء.\nسطر",
            TafsirText.plain("{1} {الحمد لله} أي ⟦1⟧ الثناء.\nسطر").replace("أي  ", "أي "),
        )
    }
}
