package com.hazem.itqan.hadith

import android.content.Context
import com.hazem.itqan.data.SinglePack

/**
 * A narrator's entry in a larger book than the Taqrib: Ibn Hajar's Tahdhib al-Tahdhib ([book] "tahdhib", with the
 * scholars' sayings on him) or al-Dhahabi's al-Kashif ("kashif"). [num] is the entry's number in the book when the copy
 * gives one; [firstPage] and [lastPage] "volume/page" (al-Kashif's copy has no page marks, so empty).
 */
data class RijalEntry(val book: String, val num: String, val firstPage: String, val lastPage: String, val text: String)

/**
 * Tahdhib al-Tahdhib and al-Kashif, linked to the Taqrib's narrators by the workflow "Sharh and narrator packs" from the
 * OpenITI corpus (CC BY-NC-SA 4.0); an optional download kept in our repository.
 */
object RijalMore {
    val PACK = SinglePack(
        folder = "rijal-more",
        name = "rijal-more-v2.db",
        mirrors = listOf(
            "https://github.com/HazemMancy/itqan/releases/download/rijal-more-v2/rijal-more-v2.db.gz",
            "https://raw.githubusercontent.com/HazemMancy/itqan/resources/rijal/more-v2/rijal-more-v2.db.gz",
        ),
        gzBytes = 2_426_848L,
        gzSha256 = "62a17178fe7ce0e3294e8381400fd7d47a4388dc34eb964cc61df23f316160cd",
        bytes = 11_653_120L,
        sha256 = "ecfff1b775dd19578449856ef50b52be96418af71a4959c475ffadda7e693791",
        downloadMb = 3,
        diskMb = 12,
    )

    /** The narrator's entries (Tahdhib first, then al-Kashif). Empty while the pack isn't on the phone. Off the main thread. */
    fun entries(context: Context, narratorId: Int): List<RijalEntry> = PACK.database(context)?.rawQuery(
        "SELECT book, num, first_page, last_page, text FROM entry WHERE narrator = ? ORDER BY book DESC",
        arrayOf(narratorId.toString()),
    )?.use { c -> buildList { while (c.moveToNext()) add(RijalEntry(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "")) } }
        ?: emptyList()
}

/** Reading a narrator's name and a Tahdhib entry into their parts, for the narrator card. */
object NarratorProfile {
    /** The parts of a name: the kunya ("أبو الوليد"), the lineage ("أحمد بن جناب بن المغيرة") and the attributions ("المصيصي"). */
    data class Parts(val kunya: String, val nasab: String, val nisbas: List<String>)

    private val VOWEL_NOTE = Regex("^(بفتح|بضم|بكسر|بسكون|بتشديد|بتخفيف|بالتصغير|مصغرا?|بالجيم|بالحاء|بالخاء|بالمهملة|بالمعجمة|بالنون|بالموحدة|بالتحتانية|بالفاء|بالقاف|بالزاي|بالراء|بالمثلثة|بالمثناة)$")
    private val NOTE_WORD = Regex("^و?(فتح|ضم|كسر|سكون|تشديد|تخفيف|المهملة|المعجمة|الموحدة|التحتانية|الفوقانية|المثناة|المثلثة|النون|الجيم|الحاء|الخاء|الراء|الزاي|السين|الشين|الصاد|الضاد|الطاء|الظاء|العين|الغين|الفاء|القاف|الكاف|اللام|الميم|الهاء|الواو|الياء|الدال|الذال|الباء|التاء|الثاء|أوله|ثانيه|ثالثه|بعدها|بينهما|آخره|مفتوحة|مضمومة|مكسورة|ساكنة|ثم|من|فوق|تحت|بعد|مشددة|مخففة|قبلها)$")

    /** The name's words without Ibn Hajar's notes on how to vowel it ("بفتح الجيم وتخفيف النون"). */
    fun words(name: String): List<String> {
        val out = ArrayList<String>()
        var inNote = false
        for (w in name.split(' ').filter { it.isNotEmpty() }) {
            if (VOWEL_NOTE.matches(w)) { inNote = true; continue }
            if (inNote && NOTE_WORD.matches(w)) continue
            inNote = false
            out.add(w)
        }
        return out
    }

    fun parts(name: String): Parts {
        val w = words(name)
        var kunya = ""
        val k = w.indexOfFirst { it == "أبو" || it == "أبي" || it == "أبا" || it == "أم" }
        if (k >= 0 && k + 1 < w.size) {
            val take = if (w[k + 1] in setOf("عبد", "عبيد") && k + 2 < w.size) 3 else 2
            kunya = w.subList(k, k + take).joinToString(" ").replaceFirst(Regex("^(أبي|أبا) "), "أبو ")
        }
        // The lineage: the first name, then "بن X" (X may be "عبد الله") as long as it goes on.
        val nasab = ArrayList<String>()
        if (w.isNotEmpty() && w[0] !in setOf("أبو", "أم", "أبي")) {
            var i = 0
            nasab.add(w[0])
            if (w[0] in setOf("عبد", "عبيد") && w.size > 1) { nasab.add(w[1]); i = 1 }
            i++
            while (i + 1 < w.size && (w[i] == "بن" || w[i] == "ابن" || w[i] == "بنت")) {
                nasab.add(w[i]); nasab.add(w[i + 1])
                i += 2
                if (nasab.last() in setOf("عبد", "عبيد") && i < w.size) { nasab.add(w[i]); i++ }
            }
        }
        val kunyaWords = kunya.split(' ').toSet()
        val nisbas = w.filterIndexed { i, it ->
            val after = i > 0 && w[i - 1] in setOf("بن", "ابن", "أبو", "أبي", "أم")
            !after && ((it.startsWith("ال") && (it.endsWith("ي") || it.endsWith("ى")) && it.length > 3 && it !in kunyaWords) || it == "مولاهم")
        }.filter { it !in nasab }.distinct()
        return Parts(kunya, nasab.joinToString(" "), nisbas)
    }

    /** A Tahdhib entry in three parts: those he narrates from, those who narrate from him, and what was said of him. */
    data class Tahdhib(val teachers: String, val students: String, val sayings: String)

    private val SAYING = Regex("(^|[\\s,.،:])(قال|وقال|ذكره|وذكره|وثقه|ووثقه|ضعفه|وضعفه|قلت|كان|مات|توفي)[\\s:]")

    fun tahdhib(text: String): Tahdhib {
        val t = text.indexOf("روى عن").takeIf { it >= 0 }
        val s = Regex("(^|[\\s,.،])وعنه[\\s:]").find(text, t ?: 0)?.range?.first
        if (t == null || s == null || s < t) return Tahdhib("", "", text.trim())
        val sayingsAt = SAYING.find(text, s + 5)?.let { it.range.first + it.groupValues[1].length } ?: text.length
        val teachers = text.substring(t + "روى عن".length, s).trim(' ', ',', '.', '،', '\n')
        val students = text.substring(s, sayingsAt).trim().removePrefix("وعنه").trim(' ', ',', '.', '،', ':', '\n')
        return Tahdhib(teachers, students, text.substring(sayingsAt).trim())
    }

    /** Scholars whose sayings on narrators fill the Tahdhib, so their names can stand out in it. */
    val CRITICS = listOf(
        "يحيى بن معين", "ابن معين", "بن معين", "أحمد بن حنبل", "الإمام أحمد", "أبو حاتم", "ابن أبي حاتم", "بن أبي حاتم", "أبو زرعة",
        "النسائي", "ابن حبان", "بن حبان", "ابن سعد", "بن سعد", "العجلي", "الدارقطني", "ابن عدي", "بن عدي", "البخاري", "الترمذي",
        "علي بن المديني", "ابن المديني", "بن المديني", "يعقوب بن شيبة", "ابن خراش", "بن خراش", "الساجي", "العقيلي", "الحاكم",
        "ابن عبد البر", "بن عبد البر", "الذهبي", "أبو داود", "ابن خزيمة", "بن خزيمة", "الخطيب", "ابن شاهين", "بن شاهين",
        "الجوزجاني", "ابن نمير", "بن نمير", "الآجري", "مسلمة", "صالح جزرة", "الفلاس", "عمرو بن علي", "يحيى القطان",
        "يحيى بن سعيد", "شعبة", "ابن مهدي", "بن مهدي", "الأزدي", "البزار", "الطحاوي", "ابن عيينة", "ابن المبارك", "الدوري", "الحميدي",
    )

    /** Words that come before a critic's name written "بن …" (the texts often drop the alif of ابن); after any other
     *  word, "بن سعد" is part of someone's name (إبراهيم بن سعد), not the critic. */
    private val BEFORE_BIN = setOf(
        "قال", "وقال", "عن", "وعن", "ذكره", "وذكره", "وثقه", "ووثقه", "ضعفه", "وضعفه", "قاله", "وقاله", "حكى", "وحكى",
        "نقل", "ونقل", "عند", "وعند", "وكذا", "كذا", "وكان", "وزعم", "زعم", "وسئل", "سئل", "وسأل", "سأل", "وذكر", "ذكر",
    )

    /**
     * Where the critics' names stand in [text], for emphasis (longest names first, never overlapping). A critic whose
     * name is part of [own] (the narrator the text is about, such as al-Humaydi's own entry) is left plain.
     */
    fun critics(text: String, own: String = ""): List<IntRange> {
        val taken = BooleanArray(text.length)
        val out = ArrayList<IntRange>()
        val ownWords = own.split(' ').filter { it.isNotBlank() }.toSet()
        for (name in CRITICS.sortedByDescending { it.length }) {
            val nameWords = name.split(' ')
            if (nameWords.size == 1 && name in ownWords) continue
            var i = text.indexOf(name)
            while (i >= 0) {
                val end = i + name.length
                val before = i == 0 || !text[i - 1].isLetter() || (text[i - 1] == 'و' && (i < 2 || !text[i - 2].isLetter()))
                val boundary = before && (end == text.length || !text[end].isLetter())
                val binOk = !name.startsWith("بن ") || previousWord(text, i) in BEFORE_BIN
                if (boundary && binOk && (i until end).none { taken[it] }) {
                    (i until end).forEach { taken[it] = true }
                    out.add(i until end)
                }
                i = text.indexOf(name, end)
            }
        }
        return out.sortedBy { it.first }
    }

    private fun previousWord(text: String, at: Int): String {
        var e = at
        while (e > 0 && !text[e - 1].isLetter()) e--
        var b = e
        while (b > 0 && text[b - 1].isLetter()) b--
        return text.substring(b, e)
    }
}
