package com.hazem.itqan.hadith

import android.content.Context

/**
 * The texts in other books with the same wording, split by the companion who narrates each: the same companion as this
 * hadith (mutaba'at) or another companion (shawahid). The companion of a chain is its last name, and only when al-Mizzi's
 * Tahdhib al-Kamal settles who he is ([IsnadData]); a text whose companion isn't settled, or this hadith's when its own
 * isn't, goes under "unknown" rather than being guessed.
 */
object Takhrij {
    class Split(val same: List<SimilarHadith>, val other: List<SimilarHadith>, val unknown: List<SimilarHadith>)

    /** Off the main thread. Everything is "unknown" while the narrator-links pack isn't on the phone. */
    fun split(context: Context, h: Hadith, similar: List<SimilarHadith>): Split {
        val mine = IsnadData.last(context, h.id)
        val same = ArrayList<SimilarHadith>()
        val other = ArrayList<SimilarHadith>()
        val unknown = ArrayList<SimilarHadith>()
        for (s in similar) {
            val theirs = if (mine == null) null else IsnadData.last(context, s.hadith.id)
            when {
                mine == null || theirs == null -> unknown.add(s)
                mine == theirs -> same.add(s)
                else -> other.add(s)
            }
        }
        return Split(same, other, unknown)
    }
}
