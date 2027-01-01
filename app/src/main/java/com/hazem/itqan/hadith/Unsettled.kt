package com.hazem.itqan.hadith

import android.content.Context

/**
 * Places where our hadith text and the printed edition differ and the difference is not settled yet (OPEN-ISSUES:
 * hadith-unsettled, hadith-dropped-fixes and hadith-print-diffs). The app shows our text as it is, with a mark under it
 * that gives our word and the print's word, until each place is decided from the printed page.
 * The file `assets/hadith/unsettled.tsv` is keyed by the hadith's id in hadith-v3.
 */
object Unsettled {
    /** [ours] and [print] are the words that differ; an empty one means that side has nothing there. */
    data class Place(val ours: String, val print: String)

    @Volatile private var all: Map<Int, List<Place>>? = null

    fun of(context: Context, id: Int): List<Place> = load(context)[id].orEmpty()

    private fun load(context: Context): Map<Int, List<Place>> = all ?: synchronized(this) {
        all ?: com.hazem.itqan.data.DataFiles.open(context, "hadith/unsettled.tsv").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val f = line.split('\t')
                    val id = f.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                    id to Place(f.getOrElse(4) { "" }, f.getOrElse(5) { "" })
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, v) -> v.distinct() }
        }.also { all = it }
    }
}
