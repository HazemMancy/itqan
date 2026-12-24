package com.hazem.itqan

import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.listen.SurahAudio
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.HAFS_RECITATIONS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Listening: a change made while a passage plays carries on from the ayah playing now, in the same round. */
class ListenPlanTest {
    private val ayahs = (1..4).map { AyahRef(2, it) }

    @Test fun aPlanFromTheStartPlaysEveryAyahEveryRound() {
        val s = AyahPlayer.steps(AyahPlayer.Plan(ayahs, "ar.husary", ayahRepeat = 2, rangeRepeat = 2))
        assertEquals(16, s.size)
        assertEquals(Triple(AyahRef(2, 1), 1, 1), s.first())
        assertEquals(Triple(AyahRef(2, 4), 2, 2), s.last())
    }

    @Test fun aChangeCarriesOnFromTheAyahPlayingInTheSameRound() {
        // Ayah 3 was playing in round 2 of 3; the new plan plays ayahs 3 and 4 of round 2, then all of round 3.
        val s = AyahPlayer.steps(AyahPlayer.Plan(ayahs, "ar.minshawi", ayahRepeat = 1, rangeRepeat = 3, startAt = 2, firstRound = 2))
        assertEquals(listOf(AyahRef(2, 3) to 2, AyahRef(2, 4) to 2) + ayahs.map { it to 3 }, s.map { it.first to it.third })
    }

    @Test fun fewerRoundsThanTheOnePlayingEndsWithTheRestOfIt() {
        val s = AyahPlayer.steps(AyahPlayer.Plan(ayahs, "ar.husary", ayahRepeat = 1, rangeRepeat = 1, startAt = 1, firstRound = 3))
        assertEquals(listOf(2, 3, 4), s.map { it.first.ayah })
        assertTrue(s.all { it.third == 1 })
    }

    @Test fun theHafsMushafOffersOnlyHafsRecitations() {
        for (id in HAFS_RECITATIONS) {
            val whole = SurahAudio.reciter(id)
            if (whole != null) assertEquals(id, SurahAudio.HAFS_RIWAYA_AR, whole.riwayaAr)
        }
        assertTrue(AyahPlayer.RECITERS.all { it.id in HAFS_RECITATIONS })
    }
}
