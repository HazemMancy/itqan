package com.hazem.itqan

import com.hazem.itqan.harakat.AudioRing
import com.hazem.itqan.harakat.Harakat
import com.hazem.itqan.harakat.Harakat.DAMMA
import com.hazem.itqan.harakat.Harakat.FATHA
import com.hazem.itqan.harakat.Harakat.KASRA
import com.hazem.itqan.harakat.Harakat.Tok
import com.hazem.itqan.harakat.LogMel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HarakatTest {
    // Bismillah, as the Tanzil Uthmani text writes it.
    private val bismillah = listOf(
        "بِسْمِ",
        "ٱللَّهِ",
        "ٱلرَّحْمَـٰنِ",
        "ٱلرَّحِيمِ",
    )

    @Test fun melFiltersMatchLibrosa() {
        // librosa's Slaney filters for 16 kHz, n_fft 400, 80 bins add up to 1.999.
        val sum = LogMel.filters.sumOf { row -> row.sumOf { it.toDouble() } }
        assertEquals(1.999, sum, 0.002)
        assertEquals(201, LogMel.filters[0].size)
    }

    @Test fun logMelMatchesWhisper() {
        // Golden values from a numpy implementation of Whisper's features, checked against librosa's filters.
        val x = FloatArray(8000) { i ->
            val t = i / 16000.0
            (0.3 * sin(2 * PI * 440 * t) + 0.1 * sin(2 * PI * 1500 * t) + 0.05 * sin(2 * PI * 3700 * t * (1 + t))).toFloat()
        }
        val n = LogMel.frames(x.size)
        assertEquals(50, n)
        val mel = LogMel.compute(x)
        assertEquals(80 * 50, mel.size)
        fun at(m: Int, t: Int) = mel[m * n + t].toDouble()
        val golden = listOf(
            Triple(0, 0, 0.8949462006050495),
            Triple(10, 0, 1.2298101441127969),
            Triple(40, 30, -0.21346183105366534),
            Triple(79, 49, 0.0671895314564479),
            Triple(30, 49, -0.09842161042819808),
            Triple(5, 10, -0.6727198472705147),
            Triple(20, 25, -0.6727198472705147),
            Triple(60, 17, -0.6727198472705147),
        )
        for ((m, t, v) in golden) {
            assertTrue("mel[$m,$t] = ${at(m, t)}, expected $v", abs(at(m, t) - v) < 3e-3)
        }
    }

    @Test fun expectedLettersOfBismillah() {
        val toks = Harakat.expected(bismillah)
        val want = listOf(
            Tok('ب', KASRA, 0), Tok('س', null, 0), Tok('م', KASRA, 0),
            Tok('ل', FATHA, 1), Tok('ه', KASRA, 1),
            Tok('ر', FATHA, 2), Tok('ح', null, 2), Tok('م', FATHA, 2), Tok('ن', KASRA, 2),
            Tok('ر', FATHA, 3), Tok('ح', KASRA, 3), Tok('م', KASRA, 3),
        )
        assertEquals(want, toks)
    }

    @Test fun hamzaSeatsAndTaMarbuta() {
        // أَعُوذُ and ٱلْجِنَّةِ: the alif seat is a hamza, ta marbuta with a vowel is a ta.
        val toks = Harakat.expected(listOf("أَعُوذُ", "ٱلْجِنَّةِ"))
        assertEquals('ء', toks[0].c)
        assertEquals(FATHA, toks[0].v)
        assertEquals(Tok('ت', KASRA, 1), toks.last())
        assertEquals(Tok('ل', null, 1), toks[3])
    }

    @Test fun heardMergesDoubledLettersAndVowels() {
        // ر ر َ ح م َ ا ن ِ  →  رَ ح مَ نِ
        val s = listOf('ر', 'ر', FATHA, 'ح', 'م', FATHA, 'ا', 'ن', KASRA)
        val toks = Harakat.heard(s, List(s.size) { 0.9f })
        assertEquals(listOf('ر', 'ح', 'م', 'ن'), toks.map { it.c })
        assertEquals(listOf(FATHA, null, FATHA, KASRA), toks.map { it.v })
    }

    private fun asHeard(toks: List<Tok>) = toks.map { it.copy(word = -1, p = 0.95f) }

    @Test fun correctReadingHasNoMistake() {
        assertTrue(Harakat.compare(bismillah, asHeard(Harakat.expected(bismillah))).isEmpty())
    }

    @Test fun wrongVowelIsFoundOnItsWord() {
        val heard = asHeard(Harakat.expected(bismillah)).toMutableList()
        heard[5] = heard[5].copy(v = KASRA) // رَ of ٱلرَّحْمَـٰنِ read as رِ
        val wrong = Harakat.compare(bismillah, heard)
        assertEquals(listOf(Harakat.Wrong(2, FATHA, KASRA)), wrong)
    }

    @Test fun unsureVowelIsNotJudged() {
        val heard = asHeard(Harakat.expected(bismillah)).toMutableList()
        heard[5] = heard[5].copy(v = KASRA, p = 0.4f)
        assertTrue(Harakat.compare(bismillah, heard).isEmpty())
    }

    @Test fun stoppingOnTheLastLetterIsNotAMistake() {
        val heard = asHeard(Harakat.expected(bismillah)).toMutableList()
        heard[heard.size - 1] = heard.last().copy(v = null)
        assertTrue(Harakat.compare(bismillah, heard).isEmpty())
        heard[heard.size - 1] = heard.last().copy(v = DAMMA)
        assertTrue(Harakat.compare(bismillah, heard).isEmpty())
    }

    @Test fun extraSoundsAroundTheAyahDontBreakIt() {
        val core = asHeard(Harakat.expected(bismillah)).toMutableList()
        core[10] = core[10].copy(v = FATHA) // حِ of ٱلرَّحِيمِ read as حَ
        val heard = listOf(Tok('ء', FATHA, -1), Tok('ع', DAMMA, -1), Tok('ذ', DAMMA, -1)) + core +
            listOf(Tok('ق', FATHA, -1))
        assertEquals(listOf(Harakat.Wrong(3, KASRA, FATHA)), Harakat.compare(bismillah, heard))
    }

    @Test fun otherAudioIsNotJudged() {
        val other = List(12) { Tok('ق', DAMMA, -1, 0.99f) }
        assertTrue(Harakat.compare(bismillah, other).isEmpty())
    }

    @Test fun audioRingKeepsTheLatestSamples() {
        val ring = AudioRing(10)
        ring.append(FloatArray(6) { it.toFloat() })
        ring.append(FloatArray(6) { (it + 6).toFloat() })
        assertEquals(12L, ring.total)
        // Samples 0 and 1 are gone; 2..11 are kept.
        assertArrayEquals(floatArrayOf(2f, 3f, 4f), ring.slice(0, 5), 0f)
        assertArrayEquals(floatArrayOf(9f, 10f, 11f), ring.slice(9, 20), 0f)
        assertNull(ring.slice(12, 20))
        ring.clear()
        assertNull(ring.slice(0, 5))
    }

    /** What the model would hear for [words]: each letter at frame 10 × its place, with the vowel probabilities given. */
    private fun heardOf(words: List<String>, change: Map<Int, Pair<Char, FloatArray>> = emptyMap()): List<Tok> =
        Harakat.expected(words).mapIndexed { k, e ->
            val c = change[k]
            val v = c?.first ?: e.v
            val vp = c?.second ?: v?.let { FloatArray(3) { j -> if (j == Harakat.vowelIndex(it)) 0.9f else 0.05f } }
            Tok(e.c, v, -1, vp?.maxOrNull() ?: 1f, t = k * 10, vp = vp)
        }

    @Test fun openAlignmentFindsAPartFromTheMiddle() {
        val ref = Harakat.expected(bismillah)
        // The audio holds the end of something else, then the first three words, and stops there.
        val heard = listOf(Tok('ق', FATHA, -1), Tok('ك', null, -1)) + heardOf(bismillah).take(9)
        val pairs = Harakat.alignOpen(ref, heard)
        assertEquals((0 until 9).map { it to it + 2 }, pairs)
    }

    @Test fun openCheckFindsAWrongVowelBeforeTheAyahEnds() {
        val words = bismillah.take(3)
        // The ra of "ar-rahman" (letter 5) read with a kasra, clearly.
        val heard = heardOf(words, mapOf(5 to (KASRA to floatArrayOf(0.1f, 0.05f, 0.85f))))
        val open = Harakat.compareOpen(bismillah, heard, cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false)
        assertEquals(listOf(Harakat.Wrong(2, FATHA, KASRA)), open.wrong)
        assertEquals(2, open.doneWord)
        // Before that letter was heard to its end, only the first two words are judged, and nothing is wrong there.
        val early = Harakat.compareOpen(bismillah, heard, cutoff = 45, lastIsAyahEnd = true, skipFirst = false)
        assertTrue(early.wrong.isEmpty())
        assertEquals(1, early.doneWord)
    }

    @Test fun openCheckNeedsAClearMargin() {
        val words = bismillah.take(3)
        // Kasra only a little likelier than the fatha written: not counted.
        val heard = heardOf(words, mapOf(5 to (KASRA to floatArrayOf(0.42f, 0.03f, 0.55f))))
        assertTrue(Harakat.compareOpen(bismillah, heard, cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false).wrong.isEmpty())
        // The lead-in word is never judged again.
        val first = heardOf(words, mapOf(0 to (FATHA to floatArrayOf(0.9f, 0.05f, 0.05f))))
        assertTrue(Harakat.compareOpen(bismillah, first, cutoff = 1_000, lastIsAyahEnd = true, skipFirst = true).wrong.isEmpty())
    }

    @Test fun onlyWordsHeardClearlyCountAsReadRight() {
        val words = bismillah.take(3)
        val clean = Harakat.compareOpen(bismillah, heardOf(words), cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false)
        assertEquals(setOf(0, 1, 2), clean.right)
        // The ra read with a kasra: that word is wrong, not right.
        val wrong = Harakat.compareOpen(bismillah, heardOf(words, mapOf(5 to (KASRA to floatArrayOf(0.1f, 0.05f, 0.85f)))), cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false)
        assertEquals(setOf(0, 1), wrong.right)
        // Unclear (neither clearly kasra nor clearly the fatha written): neither wrong nor right.
        val unclear = Harakat.compareOpen(bismillah, heardOf(words, mapOf(5 to (KASRA to floatArrayOf(0.42f, 0.03f, 0.55f)))), cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false)
        assertTrue(unclear.wrong.isEmpty())
        assertEquals(setOf(0, 1), unclear.right)
        // A letter not heard at all (dropped from the audio): the word isn't counted as right either.
        val missing = Harakat.compareOpen(bismillah, heardOf(words).filterIndexed { k, _ -> k != 7 }, cutoff = 1_000, lastIsAyahEnd = true, skipFirst = false)
        assertTrue(2 !in missing.right)
        // The lead-in word is never judged, right or wrong.
        assertTrue(0 !in Harakat.compareOpen(bismillah, heardOf(words), cutoff = 1_000, lastIsAyahEnd = true, skipFirst = true).right)
    }

    @Test fun aSliceStartingInsideTheWordsIsJudgedFromWhereItStarts() {
        val ref = Harakat.expected(bismillah)
        val first = ref.indexOfFirst { it.word == 2 }
        // The slice starts at the third word: the first two were before it.
        val heard = heardOf(bismillah).drop(first)
        val open = Harakat.compareOpen(bismillah, heard, cutoff = 1_000, lastIsAyahEnd = true, skipFirst = true, fromFirstFound = true)
        assertEquals(3, open.doneWord)
        assertTrue(2 in open.right)
        assertTrue(1 !in open.right)
        // A wrong haraka on the third word is found there.
        val ra = ref.indexOfFirst { it.word == 2 && it.v == FATHA }
        val wrong = Harakat.compareOpen(
            bismillah, heardOf(bismillah, mapOf(ra to (KASRA to floatArrayOf(0.05f, 0.05f, 0.9f)))).drop(first),
            cutoff = 1_000, lastIsAyahEnd = true, skipFirst = true, fromFirstFound = true,
        )
        assertEquals(listOf(2), wrong.wrong.map { it.word })
        assertTrue(2 !in wrong.right)
    }

    @Test fun tooLittleHeardJudgesNothing() {
        val heard = heardOf(bismillah).take(3)
        assertEquals(-1, Harakat.compareOpen(bismillah, heard, cutoff = 1_000, lastIsAyahEnd = true).doneWord)
    }
}
