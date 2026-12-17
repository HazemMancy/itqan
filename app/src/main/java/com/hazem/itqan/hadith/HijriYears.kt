package com.hazem.itqan.hadith

/**
 * Year phrases written in words in the narrator books ("سنة إحدى ومائة"), read into numbers so the page can show
 * "(١٠١ هـ)" beside them. The book's own words are never changed.
 *
 * A number is only shown where the reading is certain: here that means a phrase whose hundreds are written out, and
 * that isn't a bare unit whose tens come after "or" ("سنة سبع أو ثمان وثلاثين"). A year written without its hundreds ("سنة ست وثلاثين") is
 * left as written, except the Taqrib's, which the build checks against al-Kashif, Tahdhib al-Tahdhib and Tahdhib
 * al-Kamal ([TaqribYears]). The same reader in Python is tools/rijal-years/arnum.py; the unit test holds both to the
 * same answers.
 */
object HijriYears {
    /** One "سنة <number>": [start] at the word سنة, [end] after the number, both in characters of the text. */
    data class Phrase(val start: Int, val end: Int, val value: Int, val hundreds: Boolean, val certain: Boolean)

    private val UNITS = mapOf(
        "واحدة" to 1, "واحد" to 1, "إحدى" to 1, "احدى" to 1, "أحد" to 1,
        "اثنتين" to 2, "اثنين" to 2, "اثنتي" to 2, "اثني" to 2, "اثنتا" to 2, "اثنا" to 2, "ثنتين" to 2,
        "ثلاث" to 3, "ثلاثة" to 3, "أربع" to 4, "أربعة" to 4, "اربع" to 4, "خمس" to 5, "خمسة" to 5,
        "ست" to 6, "ستة" to 6, "سبع" to 7, "سبعة" to 7, "ثمان" to 8, "ثماني" to 8, "ثمانية" to 8, "تسع" to 9, "تسعة" to 9,
    )
    private val TENS = mapOf(
        "عشرين" to 20, "عشرون" to 20, "ثلاثين" to 30, "ثلاثون" to 30, "أربعين" to 40, "أربعون" to 40, "اربعين" to 40,
        "خمسين" to 50, "خمسون" to 50, "ستين" to 60, "ستون" to 60, "سبعين" to 70, "سبعون" to 70,
        "ثمانين" to 80, "ثمانون" to 80, "تسعين" to 90, "تسعون" to 90,
    )
    private val TEN = mapOf("عشر" to 10, "عشرة" to 10)
    private val HUNDREDS = mapOf(
        "مائة" to 100, "مئة" to 100, "ومائة" to 100, "المائة" to 100, "مائتين" to 200, "مائتان" to 200, "المائتين" to 200, "مئتين" to 200,
        "ثلاثمائة" to 300, "ثلاثمئة" to 300, "أربعمائة" to 400, "أربعمئة" to 400, "خمسمائة" to 500, "خمسمئة" to 500,
    )
    /** "ثلاث مائة" written as two words. */
    private val MULT_HUNDRED = mapOf("ثلاث" to 300, "أربع" to 400, "خمس" to 500)
    private val HUNDRED_WORD = setOf("مائة", "مئة")
    private val DOUBT_BEFORE = setOf("بضع", "نيف", "نيفا", "بضعا")
    private val OR = setOf("أو", "او")
    private val SAID = setOf("ويقال", "وقيل")

    private val YEAR = Regex("""(?<!\S)(?:سنة|سنه)\s+""")
    private val TOKEN = Regex("""\S+""")
    private val TRAIL = Regex("""[,،.:؛)("»”]+$""")

    private class Read(val value: Int, val next: Int, val hundreds: Boolean, val parts: List<String>)

    private fun read(words: List<String>, i: Int): Read? {
        var j = i
        var value: Int
        val parts = ArrayList<String>()
        val w = words.getOrElse(j) { "" }
        HUNDREDS[w]?.let { return Read(it, j + 1, true, listOf("h")) }
        if (w in MULT_HUNDRED && j + 1 < words.size && words[j + 1] in HUNDRED_WORD) return Read(MULT_HUNDRED.getValue(w), j + 2, true, listOf("h"))
        when {
            w in UNITS -> {
                val u = UNITS.getValue(w)
                j++
                if (j < words.size && words[j] in TEN) {
                    value = 10 + u; parts += "teen"; j++
                } else {
                    value = u; parts += "u"
                    if (j < words.size && words[j].startsWith("و") && words[j].substring(1) in TENS) {
                        value += TENS.getValue(words[j].substring(1)); parts += "t"; j++
                    }
                }
            }
            w in TENS -> { value = TENS.getValue(w); parts += "t"; j++ }
            w in TEN -> { value = 10; parts += "t"; j++ }
            else -> return null
        }
        var hundreds = false
        if (j < words.size && words[j].startsWith("و")) {
            val rest = words[j].substring(1)
            if (rest in HUNDREDS) {
                value += HUNDREDS.getValue(rest); hundreds = true; parts += "h"; j++
            } else if (rest in MULT_HUNDRED && j + 1 < words.size && words[j + 1] in HUNDRED_WORD) {
                value += MULT_HUNDRED.getValue(rest); hundreds = true; parts += "h"; j += 2
            }
        }
        return Read(value, j, hundreds, parts)
    }

    /** Every "سنة <number>" in [text]. */
    fun phrases(text: String): List<Phrase> {
        val out = ArrayList<Phrase>()
        for (m in YEAR.findAll(text)) {
            val from = m.range.last + 1
            val rest = text.substring(from)
            val toks = TOKEN.findAll(rest).take(6).toList()
            val words = toks.map { it.value.replace(TRAIL, "") }
            if (words.isEmpty() || words[0] in DOUBT_BEFORE) continue
            val r = read(words, 0) ?: continue
            val end = from + toks[r.next - 1].range.first + words[r.next - 1].length
            val after = words.getOrElse(r.next) { "" }
            // A bare unit before "or" / "it is said" ("سنة سبع أو ثمان وثلاثين") is half of a range whose tens come later.
            val certain = !(r.parts == listOf("u") && (after in OR || after in SAID))
            out += Phrase(m.range.first, end, r.value, r.hundreds, certain)
        }
        return out
    }

    /** The phrases of [text] whose number can be shown as certain: hundreds written out, and not half of a range. */
    fun explicit(text: String): List<Phrase> = phrases(text).filter { it.hundreds && it.certain }
}
