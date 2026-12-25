package com.sentinelledigital.autoflip.domain.engine

import java.text.Normalizer
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class Town(val country: String, val name: String, val latitude: Double, val longitude: Double)

/**
 * Towns of the six markets, read from `resources/geo/towns.txt` (GeoNames, CC BY 4.0), so distances
 * are computed on the phone: no address or position ever leaves it.
 */
object Towns {
    private class Entry(val town: Town, val keys: List<String>)

    /** Largest first: the bigger town wins when two share a name. */
    private val towns: List<Entry> by lazy {
        val stream = Towns::class.java.getResourceAsStream("/geo/towns.txt")
        stream?.bufferedReader(Charsets.UTF_8)?.useLines { lines ->
            lines.filterNot { it.startsWith("#") }.mapNotNull(::parse).toList()
        }.orEmpty()
    }

    private val byName: Map<String, Town> by lazy {
        HashMap<String, Town>(towns.size * 2).apply {
            towns.forEach { entry -> entry.keys.forEach { putIfAbsent("${entry.town.country}|$it", entry.town) } }
        }
    }

    private fun parse(line: String): Entry? {
        val parts = line.split('|')
        if (parts.size != 4) return null
        val names = parts[1].split(';')
        val latitude = parts[2].toDoubleOrNull() ?: return null
        val longitude = parts[3].toDoubleOrNull() ?: return null
        return Entry(Town(parts[0], names.first(), latitude, longitude), names.map(::key))
    }

    /** "5000 Namur", "Sint-Niklaas (Oost-Vlaanderen)", "Liège, Belgique": the town is what counts. */
    fun find(place: String, country: String): Town? {
        val market = country.trim().uppercase(Locale.ROOT)
        val cleaned = place.replace(BRACKETS, " ")
        return cleaned.split(',', '/', '•', '·').firstNotNullOfOrNull { part ->
            key(part.replace(POSTCODE, " ")).takeIf { it.isNotEmpty() }?.let { byName["$market|$it"] }
        }
    }

    /** Towns whose name starts with [typed], largest first. */
    fun suggest(typed: String, limit: Int = 6): List<Town> {
        val start = key(typed)
        if (start.length < 2) return emptyList()
        return towns.asSequence().filter { entry -> entry.keys.any { it.startsWith(start) } }
            .map { it.town }.take(limit).toList()
    }

    private fun key(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .replace(SAINT, "saint ")
        .replace(OTHER, " ")
        .trim()

    private val BRACKETS = Regex("\\([^)]*\\)")
    private val POSTCODE = Regex("\\b(?:[A-Z]{1,2}-)?\\d{4,5}(?:\\s?[A-Z]{2}\\b)?")
    private val ACCENTS = Regex("\\p{Mn}+")
    private val SAINT = Regex("\\b(?:st|sint)[ .-]+")
    private val OTHER = Regex("[^\\p{L}\\p{N}]+")
}

/** Where the person looks from, and how far they accept to drive. */
data class NearMe(val label: String, val latitude: Double, val longitude: Double, val radiusKm: Int = DEFAULT_RADIUS_KM) {
    /** Straight line in kilometres, null when the advert does not name a known town. */
    fun distanceKm(place: String, country: String): Int? =
        Towns.find(place, country)?.let { straightLineKm(latitude, longitude, it.latitude, it.longitude).roundToInt() }

    companion object {
        const val DEFAULT_RADIUS_KM = 50
        val RADII_KM = listOf(25, 50, 100, 200)
        private const val EARTH_RADIUS_KM = 6371.0

        internal fun straightLineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val a = sin(Math.toRadians(lat2 - lat1) / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(Math.toRadians(lon2 - lon1) / 2).pow(2)
            return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceAtMost(1.0)))
        }
    }
}
