package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.catalog.VehicleCatalog
import java.text.Normalizer
import java.util.Locale

/**
 * Brand → model catalogue shared by the search suggestions and the exact model filter.
 * Models are written as sellers usually type them; matching ignores case, accents, spaces
 * and hyphens ("RS3", "RS 3" and "rs-3" are the same model, "S3" is not).
 */
object VehicleModelCatalog {

    data class Brand(val name: String, val models: List<String>, val aliases: List<String> = emptyList())

    /** Hand-tuned core list (aliases and model spellings checked against real ads). */
    private val baseBrands: List<Brand> = listOf(
        Brand("Audi", listOf(
            "A1", "A1 Sportback", "A3", "A3 Sportback", "A3 Berline", "A4", "A4 Avant", "A5", "A5 Sportback",
            "A6", "A6 Avant", "A7", "A8", "Q2", "Q3", "Q3 Sportback", "Q4 e-tron", "Q5", "Q5 Sportback",
            "Q7", "Q8", "e-tron", "e-tron GT", "TT", "TTS", "TT RS", "R8", "S1", "S3", "S4", "S5", "S6",
            "S7", "S8", "SQ5", "SQ7", "SQ8", "RS3", "RS4", "RS5", "RS6", "RS7", "RS Q3", "RS Q8"
        )),
        Brand("BMW", listOf(
            "Série 1", "Série 3", "Série 5", "X1", "X3", "X5", "X6", "M3", "M4", "320d", "Série 2", "Série 4",
            "Série 6", "Série 7", "Série 8", "X2", "X4", "X7", "X3 M", "X5 M", "M2", "M5", "M8", "M135i",
            "M140i", "M235i", "M240i", "M340i", "116d", "118d", "118i", "120d", "218d", "220d", "316d",
            "318d", "320i", "330d", "330e", "330i", "420d", "520d", "530d", "530e", "540i", "730d", "Z4",
            "i3", "i4", "i5", "i7", "iX", "iX1", "iX3"
        )),
        Brand("Mercedes-Benz", listOf(
            "Classe A", "Classe B", "Classe C", "Classe E", "Classe S", "Classe G", "Classe V", "CLA", "CLS",
            "GLA", "GLB", "GLC", "GLE", "GLS", "SL", "SLK", "SLC", "AMG GT", "A35 AMG", "A45 AMG",
            "C43 AMG", "C63 AMG", "E63 AMG", "EQA", "EQB", "EQC", "EQE", "EQS", "Vito", "Sprinter", "Citan"
        ), aliases = listOf("Mercedes")),
        Brand("Volkswagen", listOf(
            "Polo", "Polo GTI", "Golf", "Golf GTI", "Golf GTD", "Golf R", "Golf Variant", "Passat", "Passat Variant", "Arteon", "T-Roc", "T-Cross", "Tiguan", "Tiguan Allspace",
            "Touareg", "Touran", "Sharan", "Up", "Scirocco", "ID.3", "ID.4", "ID.5", "ID. Buzz", "Caddy",
            "Transporter", "Multivan", "California", "Crafter", "Amarok"
        ), aliases = listOf("VW")),
        Brand("Porsche", listOf("911", "Cayenne", "Macan", "Panamera", "Taycan", "Boxster", "Cayman", "718")),
        Brand("Peugeot", listOf(
            "108", "208", "2008", "308", "3008", "408", "508", "5008", "e-208", "e-2008", "Rifter", "Partner",
            "Expert", "Boxer", "Traveller"
        )),
        Brand("Renault", listOf(
            "Twingo", "Clio", "Clio RS", "Captur", "Megane", "Megane RS", "Arkana", "Austral", "Kadjar", "Koleos",
            "Scenic", "Espace", "Zoe", "Kangoo", "Trafic", "Master"
        )),
        Brand("Citroën", listOf(
            "C1", "C3", "C3 Aircross", "C4", "C4 Picasso", "C5", "C5 Aircross", "C5 X", "Berlingo", "SpaceTourer",
            "Jumpy", "Jumper", "DS3", "DS4", "DS7"
        ), aliases = listOf("Citroen")),
        Brand("Dacia", listOf("Sandero", "Sandero Stepway", "Logan", "Duster", "Jogger", "Spring", "Dokker", "Lodgy")),
        Brand("Toyota", listOf(
            "Aygo", "Aygo X", "Yaris", "Yaris Cross", "GR Yaris", "Corolla", "C-HR", "RAV4", "Land Cruiser",
            "Hilux", "Prius", "Supra", "Proace", "bZ4X"
        )),
        Brand("Ford", listOf(
            "Fiesta", "Fiesta ST", "Focus", "Focus ST", "Focus RS", "Puma", "Kuga", "Mondeo", "Mustang",
            "Mustang Mach-E", "Ranger", "Transit", "Transit Custom", "Tourneo"
        )),
        Brand("Opel", listOf("Corsa", "Astra", "Insignia", "Mokka", "Crossland", "Grandland", "Zafira", "Vivaro", "Movano", "Combo")),
        Brand("Skoda", listOf("Fabia", "Scala", "Octavia", "Octavia RS", "Superb", "Kamiq", "Karoq", "Kodiaq", "Enyaq"),
            aliases = listOf("Škoda")),
        Brand("Seat", listOf("Ibiza", "Leon", "Arona", "Ateca", "Tarraco", "Alhambra")),
        Brand("Cupra", listOf("Formentor", "Born", "Leon", "Ateca", "Tavascan")),
        Brand("Fiat", listOf("500", "500X", "500e", "Panda", "Tipo", "Punto", "Doblo", "Ducato", "Fiorino")),
        Brand("Alfa Romeo", listOf("Giulia", "Giulietta", "Stelvio", "Tonale", "MiTo")),
        Brand("Mini", listOf("Cooper", "Cooper S", "One", "Countryman", "Clubman", "John Cooper Works")),
        Brand("Volvo", listOf("XC40", "XC60", "XC90", "V40", "V60", "V90", "S60", "S90", "EX30", "C40")),
        Brand("Kia", listOf("Picanto", "Rio", "Ceed", "ProCeed", "Stonic", "Niro", "Sportage", "Sorento", "EV6", "EV9")),
        Brand("Hyundai", listOf("i10", "i20", "i30", "i30 N", "Bayon", "Kona", "Tucson", "Santa Fe", "Ioniq", "Ioniq 5", "Ioniq 6")),
        Brand("Nissan", listOf("Micra", "Juke", "Qashqai", "X-Trail", "Leaf", "Ariya", "Navara", "GT-R", "370Z")),
        Brand("Mazda", listOf("Mazda2", "Mazda3", "Mazda6", "CX-3", "CX-30", "CX-5", "CX-60", "MX-5")),
        Brand("Tesla", listOf("Model 3", "Model Y", "Model S", "Model X")),
        Brand("Land Rover", listOf(
            "Range Rover", "Range Rover Sport", "Range Rover Evoque", "Range Rover Velar", "Defender",
            "Discovery", "Discovery Sport"
        )),
        Brand("Jeep", listOf("Renegade", "Compass", "Wrangler", "Grand Cherokee", "Avenger")),
        Brand("Lexus", listOf("CT", "IS", "ES", "NX", "RX", "UX", "LBX")),
        Brand("Honda", listOf("Jazz", "Civic", "Civic Type R", "HR-V", "CR-V", "ZR-V")),
        Brand("Suzuki", listOf("Swift", "Ignis", "Vitara", "S-Cross", "Jimny")),
        Brand("Iveco", listOf("Daily"))
    )

    @Volatile private var mergedRevision = -1
    @Volatile private var mergedBrands: List<Brand> = baseBrands
    @Volatile private var mergedIndex: List<Pair<Brand, String>> = baseBrands.flatMap { b -> b.models.map { b to it } }

    /**
     * Core list merged with the full catalogue (assets/vehicle_catalog.json) once it is loaded:
     * every brand and every model can then be suggested and recognised.
     */
    val brands: List<Brand>
        get() {
            refreshFromCatalog()
            return mergedBrands
        }

    /** Models recognised without their brand: the core list plus catalogue names with a digit ("MT-07", "308"). */
    private val modelIndex: List<Pair<Brand, String>>
        get() {
            refreshFromCatalog()
            return mergedIndex
        }

    private fun refreshFromCatalog() {
        val revision = VehicleCatalog.revision
        if (revision == mergedRevision) return
        synchronized(this) {
            if (revision == mergedRevision) return
            val catalog = VehicleCatalog.brands
            val merged = baseBrands.toMutableList()
            val extraIndex = mutableListOf<Pair<Brand, String>>()
            catalog.forEach { entry ->
                val names = (listOf(entry.brand) + entry.aliases).map(::compact)
                val existing = merged.indexOfFirst { b -> (listOf(b.name) + b.aliases).any { compact(it) in names } }
                val catalogModels = entry.models.map { it.name }
                if (existing >= 0) {
                    val base = merged[existing]
                    val known = base.models.map(::compact).toSet()
                    val added = catalogModels.filter { compact(it) !in known }.distinctBy(::compact)
                    merged[existing] = base.copy(models = base.models + added)
                    added.filter(::hasDigitAndLetters).forEach { extraIndex += merged[existing] to it }
                } else {
                    val aliases = entry.aliases.filter { compact(it).length >= 2 && compact(it) !in GENERIC_WORDS }
                    val brand = Brand(entry.brand, catalogModels.distinctBy(::compact), aliases)
                    merged += brand
                    brand.models.filter(::hasDigitAndLetters).forEach { extraIndex += brand to it }
                }
            }
            // Re-point base index entries to the merged brand objects.
            val byName = merged.associateBy { it.name }
            mergedBrands = merged
            mergedIndex = baseBrands.flatMap { b -> b.models.map { (byName[b.name] ?: b) to it } } +
                extraIndex.map { (b, m) -> (byName[b.name] ?: b) to m }
            mergedRevision = revision
        }
    }

    private fun hasDigitAndLetters(model: String): Boolean {
        val c = compact(model)
        return c.length >= 3 && c.any(Char::isDigit) && c.any(Char::isLetter)
    }

    /** Brand names that are also everyday words: never read as a brand inside a sentence. */
    private val GENERIC_WORDS = setOf("beta", "silence", "clever", "indian", "hobby", "mash", "concorde", "laika", "pilote", "challenger")

    /** Lower-case, accent-free form with spaces, dots and hyphens removed. */
    fun compact(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]"), "")

    /** Words of [raw], lower-case and accent-free. */
    fun words(raw: String): List<String> =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }

    /** Brand whose name or alias appears as whole words in [text]. */
    fun findBrand(text: String): Brand? {
        val textWords = words(text)
        return brands.firstOrNull { brand ->
            (listOf(brand.name) + brand.aliases).any {
                containsPhrase(textWords, it) && !(compact(it) in GENERIC_WORDS && textWords.size > 2)
            }
        }
    }

    /**
     * Models named in [query], longest first so "Golf GTI" wins over "Golf". When a brand is
     * known only its models are considered; otherwise any catalogue model can match.
     */
    fun findModels(query: String, brand: Brand? = findBrand(query)): List<String> {
        val queryWords = words(query)
        val candidates = brand?.models ?: modelIndex.map { it.second }.filter(::isDistinctiveAlone)
        val found = candidates.distinct()
            .filter { containsPhrase(queryWords, it) }
            .sortedByDescending { compact(it).length }
        // Keep only the most specific: drop "Golf" when "Golf GTI" was found.
        return found.filterNot { short ->
            found.any { long -> long != short && containsPhrase(words(long), short) }
        }
    }

    /** Brand and model when only a distinctive model is named ("Golf 7 TDI" → Volkswagen Golf). */
    fun brandOfModel(text: String): Pair<Brand, String>? {
        val textWords = words(text)
        return modelIndex
            .filter { (_, model) -> isDistinctiveAlone(model) && containsPhrase(textWords, model) }
            .maxByOrNull { compact(it.second).length }
    }

    /**
     * Without a brand, short plain words ("Up", "One", "IS") are too common to be read as a
     * model; keep names with a digit or at least 4 letters.
     */
    private fun isDistinctiveAlone(model: String): Boolean {
        val c = compact(model)
        return c.any(Char::isDigit) || c.length >= 4
    }

    /**
     * True when the listing text names [model]. Glued or split forms count ("RS 3" = "RS3");
     * a multi-word model also matches when each of its words (2+ letters) is present, so
     * "A3 35 TFSI Sportback" still matches "A3 Sportback".
     */
    fun listingMatchesModel(text: String, model: String): Boolean {
        val textWords = words(text)
        if (containsPhrase(textWords, model)) return true
        if (matchesRange(textWords, compact(model))) return true
        val modelWords = words(model)
        return modelWords.size > 1 && modelWords.all { it.length >= 2 } &&
            modelWords.all { containsPhrase(textWords, it) }
    }

    /**
     * A range name also covers its engine versions: "Série 3" = "320d", "M340i", "3er",
     * "3 Series"; "Classe C" = "C220d", "C 200", "C-Klasse".
     */
    private fun matchesRange(textWords: List<String>, target: String): Boolean {
        Regex("serie(\\d)").matchEntire(target)?.let { m ->
            val n = m.groupValues[1]
            // "320d", "M340i", or "320" followed by "d"; a bare "150" (horsepower) is not a version.
            val version = Regex("m?$n\\d{2}[a-z]{1,2}")
            val bareNumber = Regex("m?$n\\d{2}")
            val suffixes = setOf("d", "i", "e", "xd", "xdrive", "sd", "li", "ci")
            return textWords.any { version.matches(it) || it == "${n}er" } ||
                textWords.zipWithNext().any { (a, b) -> bareNumber.matches(a) && b in suffixes } ||
                containsPhrase(textWords, "series $n") || containsPhrase(textWords, "$n series") ||
                containsPhrase(textWords, "$n reeks")
        }
        Regex("classe([a-z])").matchEntire(target)?.let { m ->
            val letter = m.groupValues[1]
            val version = Regex("$letter\\d{2,3}[a-z]{0,2}")
            val number = Regex("\\d{2,3}[a-z]{0,2}")
            return textWords.any { version.matches(it) } ||
                textWords.zipWithNext().any { (a, b) -> a == letter && number.matches(b) } ||
                containsPhrase(textWords, "$letter klasse")
        }
        return false
    }

    /**
     * True when the words of [model] appear in [textWords], allowing the seller to glue or
     * split them ("RS3" = "RS 3", "Q4 e-tron" = "Q4 etron"). "A3" never matches "S3" or "RS3".
     */
    fun containsPhrase(textWords: List<String>, model: String): Boolean {
        val target = compact(model)
        if (target.isEmpty()) return false
        for (start in textWords.indices) {
            val joined = StringBuilder()
            for (end in start until minOf(textWords.size, start + 5)) {
                joined.append(textWords[end])
                if (joined.length > target.length) break
                if (joined.length == target.length) {
                    if (joined.toString() == target) return true
                    break
                }
            }
        }
        return false
    }

    /**
     * Ready-made search terms for what the user is typing:
     * "Au" → brands, "Audi" → "Audi A1", "Audi A3"…, "Audi RS" → "Audi RS3", "Audi RS4"…,
     * "RS3" → "Audi RS3".
     */
    fun suggestions(input: String, limit: Int = 20): List<String> {
        val typed = input.trim()
        if (typed.isEmpty()) return emptyList()
        val typedCompact = compact(typed)
        if (typedCompact.isEmpty()) return emptyList()
        val typedWords = words(typed)

        val brand = findBrand(typed)
        if (brand != null) {
            val brandWords = (listOf(brand.name) + brand.aliases)
                .map { words(it) }
                .firstOrNull { bw -> typedWords.take(bw.size) == bw }
            val rest = if (brandWords != null) compact(typedWords.drop(brandWords.size).joinToString(" ")) else ""
            val models = brand.models.filter { rest.isEmpty() || compact(it).startsWith(rest) }
            // Once a full model is typed there is nothing left to suggest.
            if (models.size == 1 && compact(models.first()) == rest) return emptyList()
            return models.map { "${brand.name} $it" }.take(limit)
        }

        val brandMatches = brands
            .filter { b -> (listOf(b.name) + b.aliases).any { compact(it).startsWith(typedCompact) } }
            .map { it.name }
        val modelMatches = modelIndex
            .filter { (_, model) -> compact(model).startsWith(typedCompact) }
            .sortedBy { (_, model) -> compact(model).length }
            .map { (b, model) -> "${b.name} $model" }
        // Full catalogue: any model or seller spelling ("Tmax", "T-Max" → Yamaha TMAX).
        val catalogMatches = VehicleCatalog.searchModels(typed, limit = limit).map { (b, m) -> "${b.brand} ${m.name}" }
        return (brandMatches + modelMatches + catalogMatches).distinct().take(limit)
    }
}
