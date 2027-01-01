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
        cached ?: parse(com.hazem.itqan.data.DataFiles.open(context, "adhkar/adhkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }).also { cached = it }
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
     * The dhikr reminder through the day: short adhkar, one each time in turn, the seven chosen for 1.9.8. Only the
     * words are shown, with no reference, in full tashkeel; without it the letters are exactly the words chosen.
     */
    val REMINDERS = listOf(
        "اللَّهُ أَكْبَرُ",
        "لَا إِلَهَ إِلَّا اللَّهُ",
        "الْحَمْدُ لِلَّهِ",
        "سُبْحَانَ اللَّهِ",
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
        "اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
    )
}
