package com.hazem.itqan.data

/** Turns the weak ayahs of the mistake history into short passages to review, the most missed first. */
object MistakeReview {
    const val MAX_AYAHS = 5
    const val MAX_PASSAGES = 10

    /** [weak] maps (surah, ayah) to its mistake count. Neighbouring weak ayahs of a surah share a passage. */
    fun passages(weak: Map<Pair<Int, Int>, Int>, maxAyahs: Int = MAX_AYAHS, limit: Int = MAX_PASSAGES): List<Passage> {
        val sorted = weak.keys.sortedWith(compareBy({ it.first }, { it.second }))
        val groups = ArrayList<List<Pair<Int, Int>>>()
        var run = ArrayList<Pair<Int, Int>>()
        for (ref in sorted) {
            val last = run.lastOrNull()
            if (last != null && (last.first != ref.first || last.second + 1 != ref.second || run.size >= maxAyahs)) {
                groups += run
                run = ArrayList()
            }
            run += ref
        }
        if (run.isNotEmpty()) groups += run
        return groups
            .sortedWith(compareByDescending<List<Pair<Int, Int>>> { g -> g.sumOf { weak[it] ?: 0 } }.thenBy { it.first().first }.thenBy { it.first().second })
            .take(limit)
            .map { g -> Passage(g.first().first, g.first().second, g.last().second) }
    }
}
