package com.hazem.itqan.tafsir

/**
 * Reads the marks the tafsir packs keep in their text (see .github/scripts/tafsir.py):
 *  - {…} a quotation of the Quran; {3} alone (digits only) is al-Sa'di's mark for where his words on ayah 3 begin,
 *  - _…_ words a book marks out (al-Mukhtasar marks the words it explains),
 *  - ⟦n⟧ the place of the editors' footnote n.
 * A mark that isn't closed in its paragraph is left as plain text.
 */
object TafsirText {
    enum class Kind { Plain, Quran, AyahNumber, Emphasis, Note }

    data class Span(val kind: Kind, val text: String)

    /** The text's paragraphs (one per line, blank lines left out), each as its spans in order. */
    fun paragraphs(text: String): List<List<Span>> =
        text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.map { spans(it) }

    fun spans(p: String): List<Span> {
        val out = ArrayList<Span>()
        val plain = StringBuilder()
        fun flush() {
            if (plain.isNotEmpty()) {
                out.add(Span(Kind.Plain, plain.toString()))
                plain.setLength(0)
            }
        }
        fun add(kind: Kind, s: String) {
            flush()
            out.add(Span(kind, s))
        }
        var i = 0
        while (i < p.length) {
            val c = p[i]
            when (c) {
                '{' -> {
                    val end = p.indexOf('}', i + 1)
                    val inner = if (end > i) p.substring(i + 1, end) else null
                    if (inner != null && '{' !in inner && inner.isNotBlank()) {
                        val t = inner.trim()
                        if (t.all { it.isDigit() }) add(Kind.AyahNumber, t) else add(Kind.Quran, t)
                        i = end + 1
                        continue
                    }
                }
                '⟦' -> {
                    val end = p.indexOf('⟧', i + 1)
                    val inner = if (end > i) p.substring(i + 1, end) else null
                    if (inner != null && inner.isNotEmpty() && inner.all { it.isDigit() }) {
                        add(Kind.Note, inner)
                        i = end + 1
                        continue
                    }
                }
                '_' -> {
                    val end = p.indexOf('_', i + 1)
                    val inner = if (end > i) p.substring(i + 1, end) else null
                    if (inner != null && inner.isNotBlank()) {
                        add(Kind.Emphasis, inner)
                        i = end + 1
                        continue
                    }
                }
            }
            plain.append(c)
            i++
        }
        flush()
        return out
    }

    /** The text with its marks taken out, for copying: Quran quotations between ﴿ ﴾, footnote marks dropped. */
    fun plain(text: String): String = paragraphs(text).joinToString("\n") { spans ->
        spans.joinToString("") { s ->
            when (s.kind) {
                Kind.Plain, Kind.Emphasis -> s.text
                Kind.Quran -> "﴿" + s.text + "﴾"
                Kind.AyahNumber -> "(" + s.text + ")"
                Kind.Note -> ""
            }
        }
    }
}
