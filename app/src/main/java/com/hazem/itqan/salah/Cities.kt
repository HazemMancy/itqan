package com.hazem.itqan.salah

import android.content.Context
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A city from GeoNames (CC BY 4.0): its English and Arabic names, country, place and time zone, and whether it is the
 * capital ([kind] 'C') or the seat of a governorate, province or emirate ('A'), with that division's names.
 */
data class City(
    val name: String, val arabic: String, val country: String, val lat: Double, val lon: Double, val tz: String, val population: Long,
    val kind: Char = ' ', val regionEn: String = "", val regionAr: String = "",
) {
    fun label(arabic: Boolean): String = if (arabic && this.arabic.isNotBlank()) this.arabic else name

    /** The division it is the seat of, in the reader's language, when its name says more than the city's own. */
    fun region(arabic: Boolean): String {
        val r = if (arabic && regionAr.isNotBlank()) regionAr else regionEn
        return if (r.isBlank() || Cities.fold(r) == Cities.fold(label(arabic))) "" else r
    }

    /** A capital or a division's seat. */
    val seat: Boolean get() = kind == 'C' || kind == 'A'

    /** Both names folded once, for the search as the reader types. */
    internal val foldedName: String by lazy { Cities.fold(name) }
    internal val foldedArabic: String by lazy { Cities.fold(arabic) }
    internal val foldedRegions: List<String> by lazy { listOf(regionEn, regionAr).filter { it.isNotBlank() }.map { Cities.fold(it) } }
}

/** The offline city list (assets/salah/cities.tsv), for picking a city by hand and naming the phone's location. */
object Cities {
    @Volatile private var cached: List<City>? = null

    /** The Arab League's countries, shown right after the reader's own country. */
    val ARAB = setOf("EG", "SA", "AE", "KW", "QA", "BH", "OM", "YE", "IQ", "SY", "JO", "LB", "PS", "SD", "LY", "TN", "DZ", "MA", "MR", "SO", "DJ", "KM")

    fun all(context: Context): List<City> = cached ?: synchronized(this) {
        cached ?: com.hazem.itqan.data.DataFiles.open(context, "salah/cities.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.mapNotNull { parse(it) }.toList()
        }.also { cached = it }
    }

    fun parse(line: String): City? {
        val f = line.split('\t')
        if (f.size < 7) return null
        return City(
            f[0], f[1], f[2], f[3].toDoubleOrNull() ?: return null, f[4].toDoubleOrNull() ?: return null, f[5], f[6].toLongOrNull() ?: 0,
            kind = f.getOrNull(7)?.firstOrNull() ?: ' ', regionEn = f.getOrNull(8).orEmpty(), regionAr = f.getOrNull(9).orEmpty(),
        )
    }

    /**
     * The countries in the order the picker shows them: [home] (the reader's country) first, then the Arab countries,
     * then the rest, each country's capital and division seats first and then its other cities, biggest first.
     */
    fun byCountry(all: List<City>, home: String?): List<Pair<String, List<City>>> {
        val groups = all.groupBy { it.country }
        val size = groups.mapValues { (_, l) -> l.sumOf { it.population } }
        fun rank(cc: String) = when {
            cc == home -> 0
            cc in ARAB -> 1
            else -> 2
        }
        return groups.keys.sortedWith(compareBy<String>({ rank(it) }, { -(size[it] ?: 0) }))
            .map { cc -> cc to sortInCountry(groups.getValue(cc)) }
    }

    private fun sortInCountry(l: List<City>) = l.sortedWith(compareBy<City>({ if (it.kind == 'C') 0 else if (it.kind == 'A') 1 else 2 }, { -it.population }))

    /**
     * What the reader typed, found in a city's name (Arabic or English, with or without spaces, hamza and tashkeel), in
     * the name of the governorate or province it is the seat of, or in its country's name ([countryNames]): a country
     * named in full first, then names that start with it, then the seats of the divisions it names, then the cities of
     * a country whose name starts with it, then names that contain it. The reader's country ([home]) first within each,
     * then the biggest.
     */
    fun search(all: List<City>, query: String, home: String? = null, countryNames: (String) -> List<String> = { emptyList() }, limit: Int = 80): List<City> {
        val q = fold(query)
        if (q.isEmpty()) return all.take(limit)
        val qs = q.replace(" ", "")
        fun String.hit(start: Boolean) = if (start) startsWith(q) || replace(" ", "").startsWith(qs) else contains(q) || replace(" ", "").contains(qs)
        fun starts(c: City) = c.foldedName.hit(true) || c.foldedArabic.hit(true)
        fun inRegion(c: City) = c.seat && c.foldedRegions.any { it.hit(false) }
        fun contains(c: City) = c.foldedName.hit(false) || c.foldedArabic.hit(false)
        val countries = if (q.length >= 3) all.asSequence().map { it.country }.distinct()
            .filter { cc -> countryNames(cc).any { fold(it).hit(true) } }.toList() else emptyList()
        val order = compareBy<City>({ if (it.country == home) 0 else 1 }, { -it.population })
        val out = LinkedHashSet<City>()
        // A country's whole name ("مصر") lists that country first, before cities whose names start with it (مصراتة).
        val exact = countries.filter { cc -> countryNames(cc).any { fold(it).replace(" ", "") == qs } }
        for (cc in exact) out += sortInCountry(all.filter { it.country == cc })
        out += all.filter(::starts).sortedWith(order)
        out += all.filter(::inRegion).sortedWith(order)
        for (cc in countries) out += sortInCountry(all.filter { it.country == cc })
        if (out.size < limit) out += all.filter(::contains).sortedWith(order)
        return out.take(limit)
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
