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
     * they are on words that weren't said.
     */
    fun add(mistakes: List<Mistake>, p: Place): List<Mistake>? {
        if (mistakes.any { it.at in p.zone && it.errorClass !in LIGHT }) return null
        return mistakes.filterNot { it.at in p.words } + p.mistake
    }

    /** The marks of [shown] that words left out at [at], reported by the engine, stands for. */
    fun covered(shown: Collection<Place>, at: WordPos): Set<String> = shown.filter { at in it.zone }.map { it.mistake.id }.toSet()
}
