package com.hazem.itqan.hadith

/**
 * The gradings that come with the hadith texts: a scholar's name and his ruling, in English in the source.
 *
 * Only the scholars whose own work is behind the ruling are shown:
 * - al-Albani (his rulings on the four Sunans; sunnah.com shows the same rulings),
 * - Shu'ayb al-Arna'ut (his editions of Abu Dawud and Ibn Majah),
 * - Bashar 'Awwad Ma'ruf (his edition of at-Tirmidhi),
 * - Salim al-Hilali (his edition of the Muwatta),
 * - Zubair 'Ali Za'i (the Darussalam editions).
 * Four more names in the source are the editors of printed editions (Ahmad Shakir, Muhammad Fu'ad 'Abd al-Baqi,
 * Muhammad Muhyi ad-Din 'Abd al-Hamid, 'Abd al-Fattah Abu Ghuddah). Their "rulings" match al-Albani's in 95-97
 * percent of hadiths, and Ahmad Shakir's edition of at-Tirmidhi stops in its first volumes while the source credits
 * him to the last hadith, so these are most likely al-Albani's rulings printed in those editions under the editor's
 * name. They are not shown.
 */
object HadithGrades {
    data class Scholar(val ar: String, val en: String)

    /** Source name -> how the app names him, in the order shown. */
    val SCHOLARS: Map<String, Scholar> = linkedMapOf(
        "Al-Albani" to Scholar("الألباني", "al-Albani"),
        "Shuaib Al Arnaut" to Scholar("شعيب الأرناؤوط", "Shu'ayb al-Arna'ut"),
        "Bashar Awad Maarouf" to Scholar("بشار عواد معروف", "Bashar 'Awwad Ma'ruf"),
        "Salim al-Hilali" to Scholar("سليم الهلالي", "Salim al-Hilali"),
        "Zubair Ali Zai" to Scholar("زبير علي زئي", "Zubair 'Ali Za'i"),
    )

    enum class Kind { SOUND, WEAK, OTHER }

    data class Grade(val scholar: Scholar, val source: String, val arabic: String?, val kind: Kind) {
        /** The ruling as shown: in Arabic when it is known, else the source's own words. */
        fun text(arabicUi: Boolean): String = if (arabicUi) arabic ?: source else source
        fun name(arabicUi: Boolean): String = if (arabicUi) scholar.ar else scholar.en
    }

    /** The shown gradings of a hadith, in [SCHOLARS] order. "-" (no ruling) is dropped. */
    fun of(grades: List<Pair<String, String>>): List<Grade> {
        val by = grades.associate { it.first to it.second }
        return SCHOLARS.mapNotNull { (key, scholar) ->
            val g = by[key]?.trim()?.takeIf { it.isNotEmpty() && it != "-" } ?: return@mapNotNull null
            Grade(scholar, g, arabic(g), kind(g))
        }
    }

    private fun norm(s: String): String = s.trim().replace(Regex("\\s+"), " ").lowercase()
        .replace("isnad ", "isnaad ").replace("muquf", "mauquf")

    private val REFS = Regex("^(.*?)((?:sahih (?:bukhari|muslim) \\([^)]*\\)\\s*)+)$")
    private val REF = Regex("sahih (bukhari|muslim) \\(([^)]*)\\)")

    /** The ruling in Arabic, or null when it is not one the app knows (then the source's words are shown). */
    fun arabic(grade: String): String? {
        val k = norm(grade)
        TABLE[k]?.let { return it }
        val m = REFS.matchEntire(k) ?: return null
        val head = m.groupValues[1].trim()
        if (head.isNotEmpty() && head !in TABLE) return null
        val refs = REF.findAll(m.groupValues[2]).map { r ->
            (if (r.groupValues[1] == "bukhari") "البخاري" else "مسلم") + " (" + refWords(r.groupValues[2].trim()) + ")"
        }.toList()
        if (refs.isEmpty() || refs.any { r -> r.any { it in 'a'..'z' } }) return null
        return (if (head.isEmpty()) "صحيح" else TABLE.getValue(head)) + "، رواه " + refs.joinToString(" و")
    }

    /** "715 after 1599" -> "٧١٥ بعد ١٥٩٩"; a word the app does not know makes the whole ruling fall back to the source's. */
    private fun refWords(s: String): String = HadithText.arabicDigits(
        s.replace("mukhtasar", "مختصرًا").replace("after", "بعد").replace("through", "من طريق").replace("last", "آخر").replace(",", "،")
    )

    private val SKIP = setOf("isnaad", "very", "sanad", "mauquf", "maqtu", "mursal")

    /** Sound (sahih or hasan), weak (da'if, munkar, mawdu' ...) or anything else, for the dot beside a ruling. */
    fun kind(grade: String): Kind {
        val first = norm(grade).split(' ', ',', '-').firstOrNull { it.isNotEmpty() && it !in SKIP } ?: ""
        return when (first) {
            "sahih", "hasan" -> Kind.SOUND
            "daif", "munkar", "mawdu", "batil", "shadh", "malool" -> Kind.WEAK
            else -> Kind.OTHER
        }
    }

    private val TABLE: Map<String, String> = mapOf(
        "batil" to "باطل",
        "daif" to "ضعيف",
        "daif isnaad" to "ضعيف الإسناد",
        "daif isnaad maqtu" to "ضعيف الإسناد مقطوع",
        "daif maqtu" to "ضعيف مقطوع",
        "daif mauquf" to "ضعيف موقوف",
        "daif munkar" to "ضعيف منكر",
        "hasan" to "حسن",
        "hasan isnaad" to "حسن الإسناد",
        "hasan lighairihi" to "حسن لغيره",
        "hasan maqtu" to "حسن مقطوع",
        "hasan sahih" to "حسن صحيح",
        "hasan sahih isnaad" to "حسن صحيح الإسناد",
        "isnaad daif" to "إسناده ضعيف",
        "isnaad hasan" to "إسناده حسن",
        "isnaad hasan sahih muslim" to "إسناده حسن، رواه مسلم",
        "isnaad malool" to "إسناده معلول",
        "isnaad sahih" to "إسناده صحيح",
        "isnaad sahih agreed upon" to "إسناده صحيح، متفق عليه",
        "isnaad sahih bukhari and muslim" to "إسناده صحيح، رواه البخاري ومسلم",
        "isnaad sahih sahih bukhari" to "إسناده صحيح، رواه البخاري",
        "isnaad sahih sahih muslim" to "إسناده صحيح، رواه مسلم",
        "maqtu" to "مقطوع",
        "maqtu daif" to "مقطوع ضعيف",
        "maqtu hasan" to "مقطوع حسن",
        "maqtu sahih" to "مقطوع صحيح",
        "maqtu sahih lighairihi" to "مقطوع صحيح لغيره",
        "mauquf" to "موقوف",
        "mauquf daif" to "موقوف ضعيف",
        "mauquf hasan" to "موقوف حسن",
        "mauquf hasan lighairihi" to "موقوف حسن لغيره",
        "mauquf munkar" to "موقوف منكر",
        "mauquf sahih" to "موقوف صحيح",
        "mauquf sahih lighairihi" to "موقوف صحيح لغيره",
        "mawdu" to "موضوع",
        "munkar" to "منكر",
        "munkar daif" to "منكر ضعيف",
        "mursal" to "مرسل",
        "mursal sahih isnaad" to "مرسل صحيح الإسناد",
        "sahih" to "صحيح",
        "sahih - agreed upon" to "صحيح، متفق عليه",
        "sahih - bukhari and muslim" to "صحيح، رواه البخاري ومسلم",
        "sahih bukhari" to "صحيح، رواه البخاري",
        "sahih hadith" to "حديث صحيح",
        "sahih isnaad" to "صحيح الإسناد",
        "sahih isnaad maqtu" to "صحيح الإسناد مقطوع",
        "sahih isnaad mauquf" to "صحيح الإسناد موقوف",
        "sahih isnaad mursal" to "صحيح الإسناد مرسل",
        "sahih lighairihi" to "صحيح لغيره",
        "sahih maqtu" to "صحيح مقطوع",
        "sahih matn" to "صحيح المتن",
        "sahih mauquf" to "صحيح موقوف",
        "sahih muslim" to "صحيح، رواه مسلم",
        "sahih mutawatir" to "صحيح متواتر",
        "sanad daif" to "سنده ضعيف",
        "shadh" to "شاذ",
        "shadh, sahih" to "شاذ، صحيح",
        "very daif" to "ضعيف جدًا",
        "very daif isnaad" to "ضعيف الإسناد جدًا",
    )
}
