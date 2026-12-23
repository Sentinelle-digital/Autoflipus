package com.sentinelledigital.autoflip.domain.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

@Serializable
data class CatalogGeneration(
    val name: String,
    val code: String = "",
    val from: Int,
    val to: Int? = null,
    val fuels: List<String> = emptyList(),
    /** Euro norms a vehicle of this generation can carry, oldest first ("Euro 5", "Euro 6d"...). */
    val euro: List<String> = emptyList()
) {
    /** "2012–2020", "2020–auj." */
    val yearsLabel: String get() = "$from–${to?.toString() ?: "auj."}"
}

@Serializable
data class CatalogModel(
    val name: String,
    val aliases: List<String> = emptyList(),
    val category: String = "auto",
    val body: String = "",
    val generations: List<CatalogGeneration> = emptyList()
) {
    val firstYear: Int? get() = generations.minOfOrNull { it.from }
    val lastYear: Int? get() = if (generations.any { it.to == null }) null else generations.maxOfOrNull { it.to ?: 0 }
    val fuels: List<String> get() = generations.flatMap { it.fuels }.distinct()
}

@Serializable
data class CatalogBrand(
    val brand: String,
    val aliases: List<String> = emptyList(),
    val country: String = "",
    val models: List<CatalogModel> = emptyList()
) {
    val categories: Set<String> get() = models.map { it.category }.toSet()
}

@Serializable
data class CatalogFile(val version: String = "", val brands: List<CatalogBrand> = emptyList())

/**
 * Full brand → model → generation catalogue (assets/vehicle_catalog.json), loaded once at
 * start-up. Used by the brand / model picker and to recognise every model in a search.
 */
object VehicleCatalog {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    var brands: List<CatalogBrand> = emptyList()
        private set

    /** Changes each time a catalogue is loaded, so derived indexes can be rebuilt. */
    @Volatile
    var revision: Int = 0
        private set

    val isLoaded: Boolean get() = brands.isNotEmpty()

    fun load(raw: String) {
        val parsed = json.decodeFromString(CatalogFile.serializer(), raw)
        brands = parsed.brands.sortedBy { fold(it.brand) }
        revision++
    }

    /** Empties the catalogue (tests). */
    fun clear() {
        brands = emptyList()
        revision++
    }

    /** Category keys used in the picker, in display order. */
    val CATEGORY_LABELS: List<Pair<String, String>> = listOf(
        "" to "Tout",
        "auto" to "Voitures",
        "moto" to "Motos & scooters",
        "utilitaire" to "Utilitaires",
        "camion" to "Camions",
        "camping-car" to "Camping-cars",
        "quad" to "Quads",
        "voiture-sans-permis" to "Sans permis"
    )

    fun fold(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]"), "")

    private fun matchesText(names: List<String>, typed: String): Boolean {
        val wanted = fold(typed)
        if (wanted.isEmpty()) return true
        return names.any { fold(it).contains(wanted) }
    }

    /** Brands of [category] ("" = all) whose name or alias contains [typed]. */
    fun searchBrands(typed: String, category: String = ""): List<CatalogBrand> =
        brands.filter { brand ->
            (category.isEmpty() || category in brand.categories) &&
                matchesText(listOf(brand.brand) + brand.aliases, typed)
        }

    fun modelsOf(brand: CatalogBrand, typed: String = "", category: String = ""): List<CatalogModel> =
        brand.models
            .filter { (category.isEmpty() || it.category == category) && matchesText(listOf(it.name) + it.aliases, typed) }
            .sortedBy { fold(it.name) }

    /**
     * Models typed without their brand ("Golf", "TMAX"), for the search box. Each result is
     * the brand and the model; aliases count ("T-Max" finds TMAX).
     */
    fun searchModels(typed: String, limit: Int = 30, category: String = ""): List<Pair<CatalogBrand, CatalogModel>> {
        val wanted = fold(typed)
        if (wanted.length < 2) return emptyList()
        return brands.asSequence()
            .flatMap { brand -> brand.models.asSequence().map { brand to it } }
            .filter { (_, model) -> category.isEmpty() || model.category == category }
            .mapNotNull { pair ->
                val names = (listOf(pair.second.name) + pair.second.aliases).map(::fold)
                val score = when {
                    names.any { it == wanted } -> 0
                    names.any { it.startsWith(wanted) } -> 1
                    names.any { it.contains(wanted) } -> 2
                    else -> return@mapNotNull null
                }
                score to pair
            }
            .sortedWith(compareBy({ it.first }, { fold(it.second.second.name).length }))
            .map { it.second }
            .take(limit)
            .toList()
    }

    fun findBrand(name: String): CatalogBrand? {
        val wanted = fold(name)
        return brands.firstOrNull { brand -> (listOf(brand.brand) + brand.aliases).any { fold(it) == wanted } }
    }

    val modelCount: Int get() = brands.sumOf { it.models.size }
    val generationCount: Int get() = brands.sumOf { b -> b.models.sumOf { it.generations.size } }
}

/** What the picker hands back to the search screen. */
data class VehiclePick(
    val brand: CatalogBrand,
    val model: CatalogModel? = null,
    val generation: CatalogGeneration? = null,
    val fuel: String? = null
) {
    /** Text put in the search box: "Volkswagen Golf". */
    val query: String get() = listOfNotNull(brand.brand, model?.name).joinToString(" ")
    val minYear: Int? get() = generation?.from
    val maxYear: Int? get() = generation?.to
    val category: String get() = model?.category ?: brand.categories.singleOrNull().orEmpty()
}
