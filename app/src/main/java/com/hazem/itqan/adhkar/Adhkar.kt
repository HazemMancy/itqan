package com.hazem.itqan.adhkar

import android.content.Context
import org.json.JSONObject

/** One dhikr: its text with tashkeel, how many times it's said, its virtue (if the book gives one) and its reference. */
data class Dhikr(val text: String, val count: Int, val virtue: String, val ref: String)

/** A chapter of Hisn al-Muslim, e.g. "أذكار الصباح". [id] is stable for the well-known ones (morning, evening, sleep...). */
data class DhikrChapter(val id: String, val title: String, val items: List<Dhikr>)

data class DhikrGroup(val id: String, val title: String, val titleEn: String, val chapters: List<DhikrChapter>)

/**
 * The adhkar of Hisn al-Muslim (Sa'id bin Ali bin Wahf al-Qahtani), as built by tools/adhkar/build.py: the text from
 * azkar-db (public domain), each with the book's own reference (takhrij).
 */
object Adhkar {
    const val MORNING = "morning"
    const val EVENING = "evening"
    const val SLEEP = "sleep"
    const val WAKING = "waking"
    const val AFTER_PRAYER = "after_prayer"

    @Volatile private var cached: List<DhikrGroup>? = null

    fun groups(context: Context): List<DhikrGroup> = cached ?: synchronized(this) {
        cached ?: parse(context.assets.open("adhkar/adhkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }).also { cached = it }
    }

    fun chapter(context: Context, id: String): DhikrChapter? = groups(context).asSequence().flatMap { it.chapters }.firstOrNull { it.id == id }

    fun parse(json: String): List<DhikrGroup> {
        val groups = JSONObject(json).getJSONArray("groups")
        return List(groups.length()) { gi ->
            val g = groups.getJSONObject(gi)
            val cats = g.getJSONArray("categories")
            DhikrGroup(
                g.getString("id"), g.getString("title"), g.getString("titleEn"),
                List(cats.length()) { ci ->
                    val c = cats.getJSONObject(ci)
                    val items = c.getJSONArray("items")
                    DhikrChapter(
                        c.getString("id"), c.getString("title"),
                        List(items.length()) { ii ->
                            val i = items.getJSONObject(ii)
                            Dhikr(i.getString("text"), i.optInt("count", 1).coerceAtLeast(1), i.optString("virtue"), i.optString("ref"))
                        },
                    )
                },
            )
        }
    }

    /**
     * Short adhkar from the book's chapters on tasbih, istighfar and the prayer on the Prophet ﷺ, with the book's own
     * reference for each (checked against adhkar.json). Short adhkar from the book for the reminders through the day, each with its reference. Picked in turn, so the
     * reader sees a different one each time.
     */
    val SHORT = listOf(
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ" to "البخاري 7/168، ومسلم 4/2071",
        "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ" to "البخاري 7/67، ومسلم 4/2071",
        "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ" to "مسلم 3/1685",
        "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ" to "البخاري مع الفتح 11/101، ومسلم 4/2075",
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ" to "البخاري مع الفتح 11/213، ومسلم 4/2076",
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ" to "البخاري 7/167، ومسلم 4/2072",
        "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ، كَمَا صَلَّيْتَ عَلَى إِبْرَاهِيمَ وَعَلَى آلِ إِبْرَاهِيمَ، إِنَّكَ حَمِيدٌ مَجِيدٌ" to "البخاري مع الفتح 6/408",
        "سُبْحَانَ اللَّهِ الْعَظِيمِ وَبِحَمْدِهِ" to "الترمذي 5/511، والحاكم 1/501",
        "رَبِّ اغْفِرْ لِي، وَتُبْ عَلَيَّ، إِنَّكَ أَنْتَ التَّوَّابُ الرَّحِيمُ" to "الترمذي، وانظر صحيح الترمذي 3/153 وصحيح ابن ماجه 2/321",
        "الْحَمْدُ لِلَّهِ" to "الترمذي 5/462، وابن ماجه 2/1249، والحاكم 1/503",
    )
}
