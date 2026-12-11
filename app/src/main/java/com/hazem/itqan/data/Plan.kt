package com.hazem.itqan.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The memorization plan: the Quran split into short portions, in the order a learner usually takes them. Al-Fatihah
 * first, then from An-Nas back towards Al-Baqarah, so Juz 'Amma comes early.
 */
object Plan {
    const val MAX_AYAHS = 10
    const val MAX_WORDS = 80

    /** Splits a surah into portions of at most [MAX_AYAHS] ayahs and about [MAX_WORDS] words (an ayah is never split). */
    fun split(surah: Int, wordCounts: List<Int>): List<Passage> {
        val out = mutableListOf<Passage>()
        var start = 1
        var words = 0
        for ((i, count) in wordCounts.withIndex()) {
            val ayah = i + 1
            val size = ayah - start
            if (size > 0 && (size >= MAX_AYAHS || words + count > MAX_WORDS)) {
                out += Passage(surah, start, ayah - 1)
                start = ayah
                words = 0
            }
            words += count
        }
        if (wordCounts.isNotEmpty()) out += Passage(surah, start, wordCounts.size)
        return out
    }

    /** The default surah order: 1, then 114 down to 2. */
    val surahOrder: List<Int> = listOf(1) + (114 downTo 2)

    fun build(quran: Quran): List<Passage> =
        surahOrder.flatMap { s -> split(s, quran.ayahsOf(s).map { it.words.size }) }
}

enum class Stage { NEW, LEARNING, REVIEW }

enum class Rating { EASY, OKAY, HARD }

/** What the learner has done with one portion. Days are epoch days (LocalDate.toEpochDay). */
data class PortionState(
    val passage: Passage,
    val stage: Stage = Stage.NEW,
    val solid: Set<Int> = emptySet(),
    val intervalDays: Int = 0,
    val ease: Double = 2.3,
    val reps: Int = 0,
    val dueDay: Long = 0,
    val lastDay: Long = 0,
    val lastRating: Rating? = null,
) {
    val isSolid: Boolean get() = solid.size >= passage.size
}

/** A small spaced-repetition scheduler (SM-2 style). First reviews: hard tomorrow, okay in 3 days, easy in 7. */
object Srs {
    const val MAX_INTERVAL = 120
    const val MIN_EASE = 1.3
    const val MAX_EASE = 3.0

    fun rate(state: PortionState, rating: Rating, today: Long): PortionState {
        val first = state.reps == 0
        val (interval, ease) = when (rating) {
            Rating.HARD -> 1 to max(MIN_EASE, state.ease - 0.2)
            Rating.OKAY -> (if (first) 3 else max(state.intervalDays + 1, (state.intervalDays * 1.5).roundToInt())) to state.ease
            Rating.EASY -> (if (first) 7 else max(state.intervalDays + 2, (state.intervalDays * state.ease).roundToInt())) to
                min(MAX_EASE, state.ease + 0.1)
        }
        val capped = min(MAX_INTERVAL, max(1, interval))
        return state.copy(
            stage = Stage.REVIEW,
            intervalDays = capped,
            ease = ease,
            reps = state.reps + 1,
            dueDay = today + capped,
            lastDay = today,
            lastRating = rating,
        )
    }

    /** A portion whose every ayah is solid moves to review, first due tomorrow. */
    fun graduate(state: PortionState, today: Long): PortionState =
        state.copy(stage = Stage.REVIEW, intervalDays = 1, dueDay = today + 1, lastDay = today, solid = (state.passage.fromAyah..state.passage.toAyah).toSet())

    /**
     * Applies one recitation take: ayahs reached without a mistake become solid, ayahs with a mistake stop being solid.
     * A NEW portion starts LEARNING; a LEARNING portion that becomes fully solid graduates to REVIEW.
     */
    fun applyTake(state: PortionState, reached: Set<Int>, mistaken: Set<Int>, today: Long): PortionState {
        val solid = (state.solid + (reached - mistaken)) - mistaken
        val next = state.copy(solid = solid.filter { state.passage.contains(state.passage.surah, it) }.toSet(), lastDay = today)
        return when {
            next.stage == Stage.REVIEW -> next
            next.isSolid -> graduate(next, today)
            else -> next.copy(stage = Stage.LEARNING)
        }
    }
}
