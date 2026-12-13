package com.hazem.itqan.salah

import android.content.Context
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A city from GeoNames (CC BY 4.0): its English and Arabic names, country, place and time zone. */
data class City(val name: String, val arabic: String, val country: String, val lat: Double, val lon: Double, val tz: String, val population: Long) {
    fun label(arabic: Boolean): String = if (arabic && this.arabic.isNotBlank()) this.arabic else name

    /** Both names folded once, for the search as the reader types. */
    internal val foldedName: String by lazy { Cities.fold(name) }
    internal val foldedArabic: String by lazy { Cities.fold(arabic) }
}

/** The offline city list (assets/salah/cities.tsv), for picking a city by hand and naming the phone's location. */
object Cities {
    @Volatile private var cached: List<City>? = null

    fun all(context: Context): List<City> = cached ?: synchronized(this) {
        cached ?: context.assets.open("salah/cities.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.mapNotNull { parse(it) }.toList()
        }.also { cached = it }
    }

    fun parse(line: String): City? {
        val f = line.split('\t')
        if (f.size < 7) return null
        return City(f[0], f[1], f[2], f[3].toDoubleOrNull() ?: return null, f[4].toDoubleOrNull() ?: return null, f[5], f[6].toLongOrNull() ?: 0)
    }

    /** Cities whose English or Arabic name starts with (then contains) [query], biggest first. */
    fun search(all: List<City>, query: String, limit: Int = 60): List<City> {
        val q = fold(query)
        if (q.isEmpty()) return all.take(limit)
        val starts = all.filter { it.foldedName.startsWith(q) || it.foldedArabic.startsWith(q) }
        if (starts.size >= limit) return starts.take(limit)
        val contains = all.asSequence()
            .filter { !(it.foldedName.startsWith(q) || it.foldedArabic.startsWith(q)) && (it.foldedName.contains(q) || it.foldedArabic.contains(q)) }
            .take(limit - starts.size)
        return starts + contains
    }

    /**
     * The city that names the place the phone is at. A big city reaches further than a small one (about 21 km for
     * Cairo, 1.5 km for a district), so a point in central Cairo is named Cairo and not the district next to it, while
     * a point in Giza is still Giza. Outside every city's reach, the nearest one within [maxKm]. Only the name and the
     * country come from it: the times use the phone's own place.
     */
    fun nearest(all: List<City>, lat: Double, lon: Double, maxKm: Double = 60.0): City? {
        var best: City? = null
        var bestScore = Double.MAX_VALUE
        var closest: City? = null
        var closestKm = Double.MAX_VALUE
        for (c in all) {
            val d = distanceKm(lat, lon, c.lat, c.lon)
            if (d < closestKm) { closest = c; closestKm = d }
            val score = d / reachKm(c.population)
            if (score <= 1 && score < bestScore) { best = c; bestScore = score }
        }
        return best ?: closest?.takeIf { closestKm <= maxKm }
    }

    internal fun reachKm(population: Long): Double = maxOf(1.5, sqrt(population.toDouble()) / 150)

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    /** Case, accents, hamza forms and tashkeel folded away, so "cairo" finds Cairo and "القاهره" finds القاهرة. */
    fun fold(s: String): String {
        val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        return buildString {
            for (c in n) {
                when {
                    Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> {}
                    c in "أإآٱ" -> append('ا')
                    c == 'ة' -> append('ه')
                    c == 'ى' -> append('ي')
                    c == 'ـ' -> {}
                    else -> append(c)
                }
            }
        }.trim()
    }
}
