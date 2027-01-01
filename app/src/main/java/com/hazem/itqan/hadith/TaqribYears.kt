package com.hazem.itqan.hadith

import android.content.Context
import org.json.JSONObject

/**
 * The Taqrib's death years written without their hundreds ("مات سنة ست وثلاثين"), read into numbers where that is
 * certain. Ibn Hajar's own rule (Taqrib, introduction) puts the 1st-2nd generations before 100, the 3rd-8th after
 * 100 and the 9th-12th after 200; a year read by that rule is kept only when al-Kashif, Tahdhib al-Tahdhib or Tahdhib
 * al-Kamal puts the same man's death in the same century, or gives the whole year with the same units and tens (which
 * also settles the men the rule misplaces). Years with their hundreds written out are read as written.
 * Everything else stays as written and is on the review sheet. Built by tools/rijal-years/taqrib_years.py into
 * assets/rijal/taqrib_years.json, for the narrator pack named in it.
 */
object TaqribYears {
    private const val ASSET = "rijal/taqrib_years.json"

    @Volatile private var years: Map<Int, List<HijriYears.Phrase>>? = null

    /** The certain years in [died], the "died" field of narrator [id], as places in that text. */
    fun of(context: Context, id: Int, died: String): List<HijriYears.Phrase> {
        val all = years ?: runCatching {
            com.hazem.itqan.data.DataFiles.open(context, ASSET).use { parse(it.readBytes().decodeToString(), RijalData.PACK.fileName(context)) }
        }.getOrDefault(emptyMap()).also { years = it }
        return check(all[id].orEmpty(), died)
    }

    /** Only places that still fall on a year phrase in [died], in case the text and the list ever part ways. */
    fun check(found: List<HijriYears.Phrase>, died: String): List<HijriYears.Phrase> =
        found.filter { it.start >= 0 && it.end <= died.length && it.start < it.end && died.startsWith("سن", it.start) }

    /** The list, when it was made for [pack]; empty otherwise. */
    fun parse(json: String, pack: String): Map<Int, List<HijriYears.Phrase>> {
        val o = JSONObject(json)
        if (o.optInt("format") != 1 || o.optString("pack") != pack) return emptyMap()
        val y = o.getJSONObject("years")
        val out = HashMap<Int, List<HijriYears.Phrase>>(y.length() * 2)
        for (k in y.keys()) {
            val a = y.getJSONArray(k)
            out[k.toInt()] = (0 until a.length()).map {
                val p = a.getJSONArray(it)
                HijriYears.Phrase(p.getInt(0), p.getInt(1), p.getInt(2), hundreds = true, certain = true)
            }
        }
        return out
    }
}
