package com.hazem.itqan.recite

/**
 * Words left out, as itqan-aio tells them (about a second after the reader goes on), beside the recognition engine's own
 * report of them, which comes later: one place where words were left out has one mark.
 */
object LeftOut {
    const val ID = "itqan-left-"
    private val LIGHT = setOf(HARAKA, TAJWEED)

    /** A mark of words left out, those words, and with them the one before and the one after them (either report may be a word off). */
    data class Place(val mistake: Mistake, val words: Set<WordPos>, val zone: Set<WordPos>)

    /** The place of the words [from]..[to] (numbers in [words], the words the model follows); [ayahWords]: how many words an ayah has. */
    fun place(words: List<WordPos>, from: Int, to: Int, ayahWords: (AyahRef) -> Int): Place? {
        if (from !in words.indices || to !in from until words.size) return null
        val at = words[from]
        val whole = at.word == 1 && to - from + 1 >= ayahWords(at.ayahRef)
        val m = Mistake("$ID${at.surah}:${at.ayah}:${at.word}", at, if (whole) "skipped_passage" else "omitted_word")
        return Place(m, words.subList(from, to + 1).toSet(), words.subList(maxOf(0, from - 1), minOf(words.size, to + 2)).toSet())
    }

    /**
     * [mistakes] with [p] added, or null when the place has a word mistake already. The tashkeel and tajweed marks on the words left out go:
     * they are on words that weren't said. [spans]: how many words an engine's mark of words left out covers, by its id.
     */
    fun add(mistakes: List<Mistake>, p: Place, spans: Map<String, Int> = emptyMap()): List<Mistake>? {
        if (mistakes.any { it.errorClass !in LIGHT && meets(p, it.at, spans[it.id] ?: 1) }) return null
        return mistakes.filterNot { it.at in p.words } + p.mistake
    }

    /** The marks of [shown] that [span] words left out from [at] on, reported by the engine, stand for. */
    fun covered(shown: Collection<Place>, at: WordPos, span: Int = 1): Set<String> = shown.filter { meets(it, at, span) }.map { it.mistake.id }.toSet()

    private fun meets(p: Place, at: WordPos, span: Int) = p.zone.any { it.ayahRef == at.ayahRef && it.word in at.word until at.word + span }
}
