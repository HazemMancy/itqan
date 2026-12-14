package com.hazem.itqan.hadith

import android.content.Context

/**
 * The texts in other books with the same wording, split by the companion who narrates each: the same companion as this
 * hadith (mutaba'at) or another companion (shawahid). The companion of a chain is its last name, and only when al-Mizzi's
 * Tahdhib al-Kamal settles who he is ([IsnadData]); a text whose companion isn't settled, or this hadith's when its own
 * isn't, goes under "unknown" rather than being guessed.
 *
 * For each text, [Related.meet] is where its chain joins this hadith's: the first narrator of this chain, counted from
 * the author, whom al-Mizzi's book settles in both chains as the same man (the narrator on whom both routes turn). A
 * text whose chains share no settled narrator has none. Within a group the texts whose chains join nearest the author
 * come first.
 */
object Takhrij {
    class Related(val similar: SimilarHadith, val meet: ChainName?)

    class Split(val same: List<Related>, val other: List<Related>, val unknown: List<Related>)

    /** Off the main thread. Everything is "unknown", with no meeting point, while the narrator-links pack isn't on the phone. */
    fun split(context: Context, h: Hadith, similar: List<SimilarHadith>): Split {
        val myChain = IsnadData.chain(context, h.id)
        val mine = IsnadData.last(context, h.id)
        val same = ArrayList<Related>()
        val other = ArrayList<Related>()
        val unknown = ArrayList<Related>()
        for (s in similar) {
            val theirChain = if (myChain.isEmpty()) emptyList() else IsnadData.chain(context, s.hadith.id)
            val r = Related(s, meet(myChain, theirChain))
            val theirs = if (mine == null) null else last(context, s.hadith.id, theirChain)
            when {
                mine == null || theirs == null -> unknown.add(r)
                mine == theirs -> same.add(r)
                else -> other.add(r)
            }
        }
        return Split(order(same), order(other), order(unknown))
    }

    /** The first settled narrator of [mine] (counted from the author) who is also settled in [theirs]. */
    fun meet(mine: List<ChainName>, theirs: List<ChainName>): ChainName? {
        if (mine.isEmpty() || theirs.isEmpty()) return null
        val ids = theirs.mapTo(HashSet()) { it.kamal }
        return mine.firstOrNull { it.kamal in ids }
    }

    /** Joined nearest the author first, then no meeting point; ties by book, as before. */
    fun order(list: List<Related>): List<Related> =
        list.sortedWith(compareBy<Related> { it.meet?.pos ?: Int.MAX_VALUE }.thenBy { it.similar.hadith.book })

    private fun last(context: Context, id: Int, chain: List<ChainName>): Int? {
        val n = IsnadData.names(context, id)
        if (n == 0) return null
        return chain.lastOrNull()?.takeIf { it.pos == n - 1 }?.kamal
    }
}
