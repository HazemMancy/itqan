package com.hazem.itqan

import com.hazem.itqan.recite.Preamble
import com.hazem.itqan.recite.WordPos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreambleTest {
    // What Tilawa writes for what it heard: Arabic consonants with the vowels a i u (short) and A I U (long).
    private val basmala = "بiسمiلAهiرaحمAنiرaحIم"
    private val istiadha = "ءaعUذuبiلAهiمiنaشaيطAنiرaجIم"

    @Test
    fun theBasmalaAndTheIstiadhaAreRecognised() {
        assertTrue(Preamble.matches(basmala, basmala = true, istiadha = true))
        assertTrue(Preamble.matches(istiadha, basmala = true, istiadha = true))
        assertTrue(Preamble.matches(istiadha + basmala, basmala = true, istiadha = true))
        assertTrue(Preamble.matches("بiسمiلAهi", basmala = true, istiadha = false)) // a part of it, as the engine may split it
        assertTrue(Preamble.matches("بiسمiلAهiرaهمAنiرaحIم", basmala = true, istiadha = false)) // one consonant misheard
    }

    @Test
    fun theLongIstiadha() {
        val long = "ءaعUذuبiلAهiسaمIعiلعaلIمiمiنaشaيطAنiرaجIم"
        assertTrue(Preamble.matches(long, basmala = true, istiadha = true))
        assertTrue(Preamble.matches("سaمIعiلعaلIم", basmala = false, istiadha = true))
        assertTrue(Preamble.begins("عUذuبiAهiءaءa", basmala = true, istiadha = true)) // what the engine gave as the first word of 2:255 after it
        assertTrue(Preamble.begins("ذuبiAهiءaءa", basmala = true, istiadha = true)) // and of 67:1
        assertFalse(Preamble.begins("قuلهuوa", basmala = true, istiadha = true))
        assertTrue(Preamble.begins(long, basmala = false, istiadha = true))
        assertFalse(Preamble.begins(long, basmala = true, istiadha = false))
        assertTrue(Preamble.begins("بiسمiلa", basmala = true, istiadha = true))
        assertFalse(Preamble.begins("بiسمiلa", basmala = false, istiadha = true)) // at-Tawba
        assertFalse(Preamble.begins("ءaلAهu", basmala = true, istiadha = true))
        assertFalse(Preamble.begins("تaبAرaك", basmala = true, istiadha = true))
        assertFalse(Preamble.begins(null, basmala = true, istiadha = true))
    }

    @Test
    fun otherWordsAreNot() {
        assertFalse(Preamble.matches("قuل", basmala = true, istiadha = true))
        assertFalse(Preamble.matches("تaبAرaك", basmala = true, istiadha = true))
        assertFalse(Preamble.matches("لaهuم", basmala = true, istiadha = true)) // three consonants: too short to tell
        assertFalse(Preamble.matches("بiكuم", basmala = true, istiadha = true))
        assertFalse(Preamble.matches(basmala, basmala = false, istiadha = true)) // where the basmala isn't accepted
        assertFalse(Preamble.matches(null, basmala = true, istiadha = true))
    }

    @Test
    fun theLongIstiadhaByItsOpening() {
        // Husary's «أعوذ بالله السميع العليم من الشيطان الرجيم» before 2:255, heard as its first word (Dec 30).
        assertTrue(Preamble.opensWithIstiadha("عUذuبiAهiءaءa"))
        assertTrue(Preamble.opensWithIstiadha("ءaعUذuبiللAهiسsaمIعi"))
        assertTrue(Preamble.opensWithIstiadha("ذuبiAهiءaءa")) // its first sounds cut off
        assertFalse(Preamble.opensWithIstiadha("عUذuب")) // too short to tell
        assertFalse(Preamble.opensWithIstiadha("ذaلiكa"))
        assertFalse(Preamble.opensWithIstiadha("ءaللAهu"))
        assertFalse(Preamble.opensWithIstiadha("بiسمiلAهi"))
        assertFalse(Preamble.opensWithIstiadha(null))
    }

    @Test
    fun whereTheyAreAccepted() {
        assertEquals(true to true, Preamble.accepted(67, 1, 1, null)) // a surah's start, free recitation
        assertEquals(false to true, Preamble.accepted(9, 1, 1, WordPos(9, 1, 1))) // at-Tawba: no basmala
        assertEquals(false to true, Preamble.accepted(1, 1, 1, WordPos(1, 1, 1))) // al-Fatiha 1:1 is the basmala itself
        assertEquals(true to true, Preamble.accepted(2, 255, 1, WordPos(2, 255, 1))) // a take started mid-surah
        assertEquals(false to false, Preamble.accepted(2, 256, 1, WordPos(2, 255, 1))) // not the take's first ayah
        assertEquals(false to false, Preamble.accepted(67, 1, 2, null)) // not the first word
        assertEquals(false to false, Preamble.accepted(2, 255, 1, null)) // mid-surah in free recitation
    }
}
