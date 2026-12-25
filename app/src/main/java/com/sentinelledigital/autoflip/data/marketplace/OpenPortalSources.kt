package com.sentinelledigital.autoflip.data.marketplace

import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VehicleModelCatalog
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.text.Normalizer
import java.util.IdentityHashMap
import java.util.Locale

/**
 * Portals whose robots.txt leaves the used-vehicle pages open and whose ads are readable
 * without an account (checked on 2026-12-24 and 2026-12-25). Only paths and parameters their robots.txt
 * allows are requested: brand/model pages and page numbers, never filter or sort parameters.
 */
internal object OpenPortalSources {

    /** What the user searches, as URL slugs. Blank brand = browse the newest ads. */
    data class Target(val brand: String = "", val model: String = "") {
        val isBrowse: Boolean get() = brand.isBlank()
    }

    data class Portal(
        val id: String,
        val label: String,
        val country: String,
        val domain: String,
        /** Matches the URL of one ad, never a brand, model or category page. */
        val detailUrl: Regex,
        val moto: Boolean = false,
        val sellerType: String = "DEALER",
        /** The site's model pages show the version without the model ("Volkswagen 1.5 TSI Life"). */
        val titleOmitsModel: Boolean = false,
        val urls: (Target) -> List<String>
    )

    data class PageRequest(
        val portal: Portal,
        val url: String,
        /** Page of one brand or model: "not found" then means the site has none, not a failure. */
        val isTargeted: Boolean = false,
        /** Model every ad of the page is about, blank when the page mixes several. */
        val model: String = ""
    )

    private fun autohero(country: String, path: String) = Portal(
        id = "autohero_${country.lowercase(Locale.ROOT)}",
        label = "Autohero $country",
        country = country,
        domain = "autohero.com",
        detailUrl = Regex("""/$path/[^/?#]+/id/[0-9a-f\-]{36}"""),
        // Only the German site is known to have public brand and model pages.
        urls = { target ->
            val search = "https://www.autohero.com/$path/search/"
            when {
                country != "DE" || target.isBrowse -> listOf(search)
                target.model.isBlank() -> listOf("https://www.autohero.com/de/auto/${target.brand}/")
                else -> listOf(
                    "https://www.autohero.com/de/auto/${target.brand}-${target.model}/",
                    "https://www.autohero.com/de/auto/${target.brand}/"
                )
            }
        }
    )

    /** Model page first (most precise), then the brand page, then the next page of the best one. */
    private fun brandModelPages(base: String, target: Target, pages: Int): List<String> {
        val main = when {
            target.isBrowse -> listOf(base)
            target.model.isBlank() -> listOf("$base/${target.brand}")
            else -> listOf("$base/${target.brand}/${target.model}", "$base/${target.brand}")
        }
        return main + (2..pages).map { "${main.first()}?page=$it" }
    }

    /** One page per search: the model's, else the brand's, else the newest ads. */
    private fun onePage(target: Target, browse: String?, brand: (String) -> String, model: ((String, String) -> String)? = null): List<String> =
        listOfNotNull(
            when {
                target.isBrowse -> browse
                target.model.isBlank() || model == null -> brand(target.brand)
                else -> model(target.brand, target.model)
            }
        )

    /** Several sites write "vw" and "mercedes". */
    private fun shortBrand(brand: String): String = when (brand) {
        "volkswagen" -> "vw"
        "mercedes-benz" -> "mercedes"
        else -> brand
    }

    private val socoBrandPages = mapOf(
        "bmw" to "bmw-4", "peugeot" to "peugeot-22", "renault" to "renault-23", "volkswagen" to "volkswagen-28"
    )

    val portals: List<Portal> = listOf(
        Portal(
            id = "beautos_be", label = "BeAutos", country = "BE", domain = "beautos.be",
            detailUrl = Regex("""/(?:fr|nl)/(?:offre|aanbod)/[a-z0-9\-]+-\d+""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val brand = if (target.brand == "ds") "ds-automobiles" else target.brand
                brandModelPages("https://beautos.be/fr/voitures", target.copy(brand = brand), pages = 2)
            }
        ),
        Portal(
            id = "vroom_be", label = "Vroom.be", country = "BE", domain = "vroom.be",
            detailUrl = Regex("""/fr/voitures-occasion/[a-z0-9\-]+-\d{6,}""", RegexOption.IGNORE_CASE),
            urls = {
                val base = "https://www.vroom.be/fr/offres/voitures-occasion"
                listOf(base, "$base?page=2")
            }
        ),
        Portal(
            id = "dex_be", label = "Dex", country = "BE", domain = "dex.be",
            detailUrl = Regex("""/fr/voiture/[^?#]+/\d{4,}(?:[/?#]|$)""", RegexOption.IGNORE_CASE),
            // robots.txt closes every query string here: one page only.
            urls = { target ->
                val base = "https://www.dex.be/fr/voitures"
                listOf(if (target.isBrowse) base else "$base/merk/${target.brand.uppercase(Locale.ROOT)}")
            }
        ),
        autohero("BE", "fr-be"),
        Portal(
            id = "viabovag_nl", label = "viaBOVAG.nl", country = "NL", domain = "viabovag.nl",
            detailUrl = Regex("""/auto/aanbod/[a-z0-9\-]+""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://www.viabovag.nl/auto"
                when {
                    target.isBrowse -> listOf("$base/occasion", "$base/occasion/pagina-2")
                    target.model.isBlank() -> listOf("$base/merk-${target.brand}")
                    else -> listOf("$base/merk-${target.brand}/model-${target.model}", "$base/merk-${target.brand}")
                }
            }
        ),
        Portal(
            id = "viabovag_moto_nl", label = "viaBOVAG.nl motos", country = "NL", domain = "viabovag.nl", moto = true,
            detailUrl = Regex("""/motor/aanbod/[a-z0-9\-]+""", RegexOption.IGNORE_CASE),
            urls = { listOf("https://www.viabovag.nl/motoren/occasion") }
        ),
        Portal(
            id = "autotrack_nl", label = "AutoTrack", country = "NL", domain = "autotrack.nl",
            detailUrl = Regex("""/a/[a-z0-9\-]+-\d{6,}""", RegexOption.IGNORE_CASE),
            // robots.txt only leaves the first page open.
            urls = { listOf("https://www.autotrack.nl/aanbod") }
        ),
        autohero("NL", "nl"),
        Portal(
            id = "annonces_automobile_fr", label = "Annonces-Automobile", country = "FR", domain = "annonces-automobile.com",
            detailUrl = Regex("""annonces-automobile\.com/d/\d{5,}"""),
            // Private sellers and dealers are mixed, and a list page does not say which is which.
            sellerType = "UNKNOWN",
            // The site has no page of its newest ads: nothing to read without a brand.
            urls = { target ->
                val base = "https://www.annonces-automobile.com"
                when {
                    target.isBrowse -> emptyList()
                    target.model.isBlank() -> listOf("$base/l-b/${target.brand}")
                    else -> listOf("$base/l-bm/${target.brand}/${target.model}")
                }
            }
        ),
        autohero("FR", "fr"),
        Portal(
            id = "capcar_fr", label = "CapCar", country = "FR", domain = "capcar.fr",
            detailUrl = Regex("""/voiture-occasion/[a-z0-9\-]+-r\d{5,}""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://www.capcar.fr/voiture-occasion"
                if (target.model.isBlank()) listOf(base) else listOf("$base/modele/${target.brand}-${target.model}", base)
            }
        ),
        autohero("DE", "de"),
        autohero("ES", "es"),
        Portal(
            id = "clicars_es", label = "Clicars", country = "ES", domain = "clicars.com",
            detailUrl = Regex("""/coches-segunda-mano-ocasion/comprar-[a-z0-9\-]+-\d+""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://www.clicars.com/coches-segunda-mano-ocasion"
                listOf(if (target.isBrowse) base else "$base/${target.brand}")
            }
        ),
        Portal(
            id = "flexicar_es", label = "Flexicar", country = "ES", domain = "flexicar.es",
            detailUrl = Regex("""/coches-ocasion/[a-z0-9\-]+_\d+""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val path = if (target.isBrowse) "coches-segunda-mano" else "${target.brand}/segunda-mano"
                listOf("https://www.flexicar.es/$path/")
            }
        ),
        Portal(
            id = "ocasionplus_es", label = "OcasionPlus", country = "ES", domain = "ocasionplus.com",
            detailUrl = Regex("""/coches-segunda-mano/[a-z0-9\-]+-con-\d+km-\d{4}-[a-z0-9]+""", RegexOption.IGNORE_CASE),
            urls = { target -> brandModelPages("https://www.ocasionplus.com/coches-segunda-mano", target, pages = 1) }
        ),
        // Added on 2026-12-25. One page per search each, so that a search stays short.
        Portal(
            id = "autogids_be", label = "AutoGids", country = "BE", domain = "autogids.be",
            detailUrl = Regex("""/detail-id--\d+--[^/]*/tweedehands\.html"""),
            sellerType = "UNKNOWN", titleOmitsModel = true,
            urls = { target ->
                val base = "https://www.autogids.be"
                onePage(
                    target, "$base/tweedehands/auto-kopen.html",
                    { "$base/merk--$it/auto-kopen/tweedehands.html" },
                    { b, m -> "$base/model--$b--$m/auto-kopen/tweedehands.html" }
                )
            }
        ),
        Portal(
            id = "autotrends_be", label = "AutoTrends", country = "BE", domain = "autotrends.be",
            detailUrl = Regex("""/voiture-occasion-belgique/auto/.*-vente-\d+"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.autotrends.be/fr/occasions/voiture-occasion-belgique/auto"
                onePage(target, "$base/", { "$base/$it" })
            }
        ),
        Portal(
            id = "soco_be", label = "Soco", country = "BE", domain = "soco.be",
            detailUrl = Regex("""/fr/voiture/(?!modele/)[a-z0-9\-]+/[a-z0-9\-]+/[a-z0-9]+$""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val page = socoBrandPages[target.brand]
                listOf("https://soco.be/fr/voiture" + if (page == null) "" else "/modele/$page")
            }
        ),
        Portal(
            id = "autokopen_nl", label = "Autokopen.nl", country = "NL", domain = "autokopen.nl",
            detailUrl = Regex("""/auto/detail/[a-z0-9\-]+-\d{5,}""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://autokopen.nl/auto"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "autotrader_nl", label = "AutoTrader", country = "NL", domain = "autotrader.nl",
            detailUrl = Regex("""/voertuig/[^/]+/[0-9a-f\-]{36}"""),
            urls = { target ->
                val base = "https://www.autotrader.nl/auto"
                onePage(target, null, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "ad_fr", label = "AD Occasions", country = "FR", domain = "ad.fr",
            detailUrl = Regex("""/annonces-vehicules/[a-z0-9\-]+/[a-z0-9\-]+$""", RegexOption.IGNORE_CASE),
            // robots.txt leaves only the page number open.
            urls = { listOf("https://www.ad.fr/annonces-vehicules") }
        ),
        Portal(
            id = "elite_auto_fr", label = "Elite Auto", country = "FR", domain = "elite-auto.fr",
            detailUrl = Regex("""/occasion/[^/?#]+/[^/?#]+/[^/?#]+/\d{4,}"""),
            urls = { target ->
                val base = "https://www.elite-auto.fr/occasion"
                onePage(
                    target, "$base/type-particulier",
                    { "$base/type-particulier/marque-${if (it == "mercedes-benz") "mercedes" else it}" },
                    { b, m -> "$base/${if (b == "mercedes-benz") "mercedes" else b}/$m" }
                )
            }
        ),
        Portal(
            id = "bymycar_fr", label = "ByMyCar", country = "FR", domain = "bymycar.fr",
            detailUrl = Regex("""/[a-z0-9\-]+-occasion-\d{4}-[a-z0-9\-]+-\d{5,}""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://www.bymycar.fr/voiture-occasion"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "watchmycar_fr", label = "WatchMyCar", country = "FR", domain = "watchmycar.fr",
            detailUrl = Regex("""/annonce-voitures-occasion/[^/]+/[^/]+/\d{4}/[^/?#]+-\d+"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.watchmycar.fr/annonce-voitures-occasion"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "motoplanete_fr", label = "Motoplanète", country = "FR", domain = "motoplanete.com", moto = true,
            detailUrl = Regex("""/occasion-moto/\d+/[^/]*/fiche\.html"""),
            sellerType = "UNKNOWN",
            urls = { listOf("https://www.motoplanete.com/occasion-moto.html") }
        ),
        Portal(
            id = "repaire_motards_fr", label = "Le Repaire des Motards", country = "FR", domain = "lerepairedesmotards.com", moto = true,
            detailUrl = Regex("""/annonces/occasion-moto-[a-z0-9\-]+-\d+\.php""", RegexOption.IGNORE_CASE),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.lerepairedesmotards.com/annonces"
                onePage(target, "$base/index.php", { "$base/occasions-moto-$it.php" })
            }
        ),
        Portal(
            id = "autobild_de", label = "AUTO BILD", country = "DE", domain = "autobild.de",
            // The ads of this market open on mobile.de.
            detailUrl = Regex("""suchen\.mobile\.de/auto-inserat/.+/\d+\.html"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://gebrauchtwagen.autobild.de/a-z"
                onePage(target, null, { "$base/${shortBrand(it)}/" }, { b, m ->
                    val brand = shortBrand(b)
                    "$base/$brand/$brand-$m/"
                })
            }
        ),
        Portal(
            id = "autohaus24_de", label = "Autohaus24", country = "DE", domain = "autohaus24.de",
            detailUrl = Regex("""/gebrauchtwagen/cars/\d+"""),
            urls = { target ->
                val base = "https://www.autohaus24.de/gebrauchtwagen"
                onePage(target, base, { "$base/lst/${shortBrand(it)}" }, { b, m -> "$base/lst/${shortBrand(b)}/$m" })
            }
        ),
        Portal(
            id = "dasweltauto_at", label = "Das WeltAuto", country = "AT", domain = "dasweltauto.at",
            detailUrl = Regex("""dasweltauto\.at/vehicle/\d+"""),
            urls = { target ->
                val base = "https://www.dasweltauto.at/s"
                onePage(target, "$base/vw", { "$base/${shortBrand(it)}" }, { b, m ->
                    val brand = shortBrand(b)
                    "$base/$brand/$brand-$m"
                })
            }
        ),
        Portal(
            id = "carnovo_es", label = "Carnovo", country = "ES", domain = "carnovo.com",
            detailUrl = Regex("""/es/stock/[^/]+/[^/]+/[0-9a-f\-]{36}"""),
            urls = { target ->
                val base = "https://carnovo.com/es/stock"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "rmotion_es", label = "R Motion", country = "ES", domain = "rmotion.es",
            detailUrl = Regex("""/coches-ocasion/[^/]+/[^/]+/[^/?#]+-\d{8,}"""),
            urls = { target ->
                val base = "https://www.rmotion.es/coches-ocasion"
                onePage(target, "$base/", { "$base/$it/" }, { b, m -> "$base/$b/$m/" })
            }
        ),
        Portal(
            id = "quattroruote_it", label = "Quattroruote", country = "IT", domain = "quattroruote.it",
            detailUrl = Regex("""/auto-usate/annuncio/[a-z0-9\-]+-\d{6,}""", RegexOption.IGNORE_CASE),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.quattroruote.it/auto-usate/annunci"
                onePage(target, null, { "$base/marca-${if (it == "mercedes-benz") "mercedes" else it}" }, { b, m ->
                    "$base/marca-${if (b == "mercedes-benz") "mercedes" else b}/modello-$m"
                })
            }
        ),
        Portal(
            id = "brumbrum_it", label = "BrumBrum", country = "IT", domain = "brumbrum.it",
            detailUrl = Regex("""/auto/usata/[^/]+/[^/]+/BR\d+""", RegexOption.IGNORE_CASE),
            urls = { target ->
                val base = "https://www.brumbrum.it/auto/usata"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "automobile_it", label = "Automobile.it", country = "IT", domain = "automobile.it",
            detailUrl = Regex("""automobile\.it/[a-z0-9\-]+/\d{8,}""", RegexOption.IGNORE_CASE),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.automobile.it"
                onePage(target, "$base/usate", { "$base/${shortBrand(it)}" }, { b, m -> "$base/${shortBrand(b)}-$m" })
            }
        ),
        Portal(
            id = "autosupermarket_it", label = "AutoSuperMarket", country = "IT", domain = "autosupermarket.it",
            detailUrl = Regex("""/annunci/[a-z0-9\-]+-[0-9a-f]{16}$"""),
            urls = { target ->
                val base = "https://autosupermarket.it/auto-usate"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "motorionline_it", label = "Motorionline", country = "IT", domain = "motorionline.com",
            detailUrl = Regex("""annunci\.motorionline\.com/scheda/\d+/"""),
            urls = { target ->
                val base = "https://annunci.motorionline.com"
                onePage(target, "$base/auto-usate/", { "$base/$it.html" })
            }
        ),
        Portal(
            id = "moto_it", label = "Moto.it", country = "IT", domain = "moto.it", moto = true,
            detailUrl = Regex("""/moto-usate/[^/]+/[^/]+/[^/]+/\d{6,}"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.moto.it/moto-usate"
                onePage(target, base, { "$base/$it" }, { b, m -> "$base/$b/$m" })
            }
        ),
        Portal(
            id = "dueruote_it", label = "Dueruote", country = "IT", domain = "dueruote.it", moto = true,
            detailUrl = Regex("""/moto-usate/annuncio/[a-z0-9\-]+-\d+""", RegexOption.IGNORE_CASE),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.dueruote.it/moto-usate/annunci"
                onePage(target, base, { "$base/marca-$it" }, { b, m -> "$base/marca-$b/modello-$m" })
            }
        ),
        Portal(
            id = "standvirtual_pt", label = "Standvirtual", country = "PT", domain = "standvirtual.com",
            detailUrl = Regex("""/carros/anuncio/[^/?#]+-ID[0-9A-Za-z]+\.html"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://www.standvirtual.com/carros"
                onePage(target, base, { "$base/${if (it == "volkswagen") "vw" else it}" }, { b, m ->
                    "$base/${if (b == "volkswagen") "vw" else b}/$m"
                })
            }
        ),
        Portal(
            id = "automoto_pt", label = "Auto Moto", country = "PT", domain = "auto.moto.pt",
            detailUrl = Regex("""auto\.moto\.pt/carros/.+/\d{6,}$"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://auto.moto.pt/carros"
                onePage(target, base, { "$base/${if (it == "volkswagen") "vw" else it}" }, { b, m ->
                    "$base/${if (b == "volkswagen") "vw" else b}/$m"
                })
            }
        ),
        Portal(
            id = "automoto_moto_pt", label = "Auto Moto motos", country = "PT", domain = "auto.moto.pt", moto = true,
            detailUrl = Regex("""auto\.moto\.pt/motos/.+/\d{6,}$"""),
            sellerType = "UNKNOWN",
            urls = { target ->
                val base = "https://auto.moto.pt/motos"
                onePage(target, base, { "$base/$it" })
            }
        )
    )

    fun slug(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')

    /** "golf 7 tdi" → volkswagen / golf. */
    fun targetOf(query: String): Target =
        brandAndModelOf(query)?.let { (brand, model) -> Target(slug(brand), slug(model)) } ?: Target()

    private fun brandAndModelOf(query: String): Pair<String, String>? {
        val criteria = SourcingCriteriaParser.parse(query)
        val named = VehicleModelCatalog.brandOfModel(query)
        val brand = criteria.brand ?: named?.first?.name ?: return null
        val model = criteria.models.firstOrNull() ?: named?.takeIf { it.first.name.equals(brand, ignoreCase = true) }?.second
        return brand to model.orEmpty()
    }

    /**
     * Pages to read for one search. [thorough] is false for the background watch, which runs
     * often and on mobile data: one page per portal is enough there to see the newest ads.
     */
    fun plan(query: String, countries: Set<String>, isMoto: Boolean, thorough: Boolean): List<PageRequest> {
        val target = targetOf(query)
        val named = brandAndModelOf(query)
        return portals
            .filter { it.moto == isMoto && it.country in countries }
            .flatMap { portal ->
                val urls = portal.urls(target).distinct()
                (if (thorough) urls else urls.take(1)).mapIndexed { index, url ->
                    PageRequest(
                        portal, url,
                        isTargeted = !target.isBrowse,
                        model = if (portal.titleOmitsModel && index == 0) named?.second.orEmpty() else ""
                    )
                }
            }
    }

    fun fetchOrThrow(request: PageRequest, budgetInt: Int?): List<LiveWebListing> {
        val html = try {
            LiveMarketplaceFetcher.requireBody(request.url, request.portal.label)
        } catch (e: LiveMarketplaceFetcher.SourceFetchException) {
            if (request.isTargeted && e.httpCode == 404) return emptyList()
            throw e
        }
        return parse(html, request.url, request.portal)
            .map { if (request.model.isBlank()) it else withModel(it, request.model) }
            .filter { budgetInt == null || it.askingPrice <= 0.0 || it.askingPrice <= budgetInt }
    }

    /** "Volkswagen 1.5 TSI Life" on the Golf page → "Volkswagen Golf 1.5 TSI Life". */
    fun withModel(ad: LiveWebListing, model: String): LiveWebListing {
        if (ad.title.contains(model, ignoreCase = true)) return ad.copy(model = ad.model.ifBlank { model })
        val rest = ad.title.removePrefix(ad.brand).trim()
        return ad.copy(title = "${ad.brand} $model $rest".trim().take(100), model = model)
    }

    fun parse(html: String, pageUrl: String, portal: Portal): List<LiveWebListing> {
        val doc = Jsoup.parse(html, pageUrl)
        val fromCards = cardsOf(doc, portal).mapNotNull { (url, card) -> listingFromCard(url, card, portal) }
        if (fromCards.isNotEmpty()) return fromCards.take(MAX_PER_PAGE)
        // Pages that only carry structured data (AutoTrack's JSON-LD list).
        return LiveMarketplaceFetcher.parsePortalHtml(html, pageUrl, portal.label, portal.domain, portal.country)
            .filter { portal.detailUrl.containsMatchIn(it.listingUrl) }
            .map { it.copy(title = it.title.substringBefore(" | ").replace(PLATE_SUFFIX, "").trim()) }
    }

    /**
     * One element per ad: the largest one around the ad's link that holds no other ad. It does
     * not depend on class names, and a price printed before the link stays with its own ad.
     */
    private fun cardsOf(doc: Document, portal: Portal): List<Pair<String, Element>> {
        val links = doc.select("a[href]").mapNotNull { link ->
            val url = link.absUrl("href").substringBefore('?').substringBefore('#')
            if (portal.detailUrl.containsMatchIn(url)) url to link else null
        }
        // One walk up per link, instead of searching each ancestor again for its links.
        val adsInside = IdentityHashMap<Element, MutableSet<String>>()
        links.forEach { (url, link) ->
            var element: Element? = link
            while (element != null) {
                adsInside.getOrPut(element) { HashSet() }.add(url)
                element = element.parent()
            }
        }
        val cards = linkedMapOf<String, Element>()
        links.forEach { (url, link) ->
            if (url in cards) return@forEach
            var card: Element = link
            while (true) {
                val parent = card.parent() ?: break
                if (parent.normalName() in PAGE_TAGS || adsInside.getValue(parent).size > 1) break
                card = parent
            }
            cards[url] = card
        }
        return cards.toList()
    }

    private fun listingFromCard(url: String, card: Element, portal: Portal): LiveWebListing? {
        // One entry per tag: card.text() would glue "<span>2020</span><span>33 949 km</span>" together.
        val leaves = card.select("*")
            .map { it.ownText().replace('\u00A0', ' ').replace('\u202F', ' ').trim() }
            .filter { it.isNotBlank() }
        val text = leaves.joinToString(" ")
        if (leaves.any { UNAVAILABLE.matches(it) }) return null
        val price = priceOf(text) ?: return null

        val heading = card.select("h1,h2,h3,h4,h5").firstOrNull { it.text().length >= 3 }
        val rawTitle = heading?.text()?.trim()
            ?: card.select("a[title]").firstOrNull()?.attr("title")?.trim()?.takeIf { it.length >= 4 }
            ?: card.select("img[alt]").firstOrNull { it.attr("alt").length >= 6 }?.attr("alt")?.trim()
            ?: titleFromUrl(url)
        val subtitle = heading?.nextElementSibling()?.text()?.trim()
            ?.takeIf { it.length in 3..140 && '€' !in it && !KM.containsMatchIn(it) }
            .orEmpty()
        // "3008 GT Line" alone does not name the brand: the ad's own URL does.
        val brandInTitle = VehicleModelCatalog.findBrand("$rawTitle $subtitle")
        val brand = brandInTitle ?: VehicleModelCatalog.findBrand(titleFromUrl(url))
        val title = if (brandInTitle == null && brand != null) "${brand.name} $rawTitle" else rawTitle
        if (title.length < 4) return null

        val facts = ListingParserEngine.parseFromTextHeuristic(text, portal.label)
        val v = facts.vehicle
        val year = yearOf(leaves, text, listOf(rawTitle, subtitle))
        val km = (leaves.asSequence() + text).flatMap { KM.findAll(it) }.mapNotNull { it.groupValues[1].filter(Char::isDigit).toIntOrNull() }
            .firstOrNull { it in 1..1_500_000 } ?: 0
        val model = VehicleModelCatalog.findModels("$title $subtitle", brand).firstOrNull().orEmpty()
        val image = card.select("img").asSequence()
            .flatMap { img -> sequenceOf(img.absUrl("src"), img.absUrl("data-src"), firstOfSrcset(img)) }
            .firstOrNull { LiveMarketplaceFetcher.isLikelyListingPhotoUrl(it) }
            .orEmpty()
        val specs = listOfNotNull(
            subtitle.takeIf { it.isNotBlank() },
            year.takeIf { it > 0 }?.toString(),
            km.takeIf { it > 0 }?.let { "$it km" },
            v.fuel.takeIf { facts.hasFuel },
            v.gearbox.takeIf { facts.hasGearbox }
        ).joinToString(" · ")
        return LiveMarketplaceFetcher.stampListing(
            LiveWebListing(
                id = "open_${portal.id}_${url.hashCode()}",
                title = title.take(100),
                brand = brand?.name ?: title.substringBefore(' '),
                model = model,
                version = subtitle.take(100),
                year = year,
                mileageKm = km,
                fuel = if (facts.hasFuel) v.fuel else "À vérifier",
                gearbox = if (facts.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (facts.hasPower) v.powerHp else 0,
                askingPrice = price,
                originCountry = portal.country,
                sellerType = portal.sellerType,
                sourcePlatform = portal.label,
                sourceDomain = portal.domain,
                listingUrl = url,
                imageUrl = image,
                summary = specs.ifBlank { "Annonce trouvée sur ${portal.label} : ouvre-la pour tout lire." }.take(220),
                isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText("$title $subtitle")
            ),
            method = "PORTAL_HTML"
        )
    }

    private fun firstOfSrcset(img: Element): String =
        img.attr("srcset").trim().substringBefore(' ').takeIf { it.startsWith("http") }.orEmpty()

    private fun titleFromUrl(url: String): String {
        val path = url.substringAfter("://").substringAfter('/')
        val part = if ("/id/" in path) path.substringBefore("/id/").substringAfterLast('/') else path.trimEnd('/').substringAfterLast('/')
        val words = if (part.all(Char::isDigit)) path.split('/').drop(2).take(3).joinToString(" ") else part
        return words.replace('-', ' ').replace('_', ' ').removePrefix("comprar ").trim()
            .replaceFirstChar { it.uppercase() }
    }

    /**
     * Cash price of a card. Monthly payments, financed prices and old prices are left out; when
     * two prices remain (old one struck through without a label), the lower one is the current one.
     */
    fun priceOf(text: String): Double? {
        data class Amount(val value: Double, val before: String)
        val amounts = PRICE.findAll(text).mapNotNull { match ->
            val digits = (match.groupValues[1] + match.groupValues[2]).filter(Char::isDigit)
            val value = digits.toDoubleOrNull()?.takeIf { it in 400.0..3_000_000.0 } ?: return@mapNotNull null
            val after = text.substring(match.range.last + 1).take(14).lowercase(Locale.ROOT)
            if (MONTHLY_AFTER.containsMatchIn(after)) return@mapNotNull null
            // Only the words between the previous amount and this one describe this one.
            val before = text.substring(0, match.range.first).takeLast(26).substringAfterLast('€').lowercase(Locale.ROOT)
            Amount(value, before)
        }.toList()
        amounts.firstOrNull { CASH_BEFORE.containsMatchIn(it.before) }?.let { return it.value }
        val current = amounts.filterNot { NOT_THE_PRICE_BEFORE.containsMatchIn(it.before) }
        val highest = current.maxOfOrNull { it.value } ?: return null
        return current.map { it.value }.filter { it >= highest * 0.4 }.min()
    }

    /** "2021", "05-2025" or "03/2023" in its own tag, else the first year outside the title ("Peugeot 2008"). */
    private fun yearOf(leaves: List<String>, text: String, titles: List<String>): Int {
        leaves.firstNotNullOfOrNull { YEAR_ONLY.matchEntire(it) }?.let { return it.groupValues[1].toInt() }
        var rest = PRICE.replace(text, " ")
        titles.filter { it.isNotBlank() }.forEach { rest = rest.replace(it, " ") }
        return YEAR.find(rest)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private const val MAX_PER_PAGE = 40
    private val PAGE_TAGS = setOf("body", "html", "main")
    private const val AMOUNT = """\d{1,3}(?:[ .,']\d{3})+|\d{3,7}"""
    /** "11.499 €", "€11.499", "€ 18.950,-" or "18.950,-". */
    private val PRICE = Regex("""(?<![\d.,])(?:€\s*($AMOUNT)(?![\d])|($AMOUNT)(?:,\d{2})?\s*(?:€|EUR\b|euros?\b|,-))""", RegexOption.IGNORE_CASE)
    private val MONTHLY_AFTER = Regex("""^(?:,-|,\d{2})?\s*\*?\s*(?:€\s*)?(?:/|par|per|por|pro|al|im)?\s*(?:mois|mes\b|mês|mese\b|mtl|monat|maand|mnd|p\.?\s?m\b)""")
    private val CASH_BEFORE = Regex("""contado|comptant|cash|contant|pronto pagamento""")
    private val NOT_THE_PRICE_BEFORE = Regex("""financ|était|etait|ancien|au lieu|antes|statt|\bwas\b|\buvp\b|\bpvp\b|nieuwprijs|acompte|entrada|anticipo|\brata\b|listino""")
    private val KM = Regex("""(?<![\d.,])(\d{1,3}(?:[ .,']\d{3})+|\d{1,7})\s*km\b(?!\s*/)""", RegexOption.IGNORE_CASE)
    private const val YEAR_VALUE = """(19[5-9]\d|20[0-3]\d)"""
    private val YEAR = Regex("""(?<![\d.,])$YEAR_VALUE(?![\d.,]*\d|\s*km)""")
    private val YEAR_ONLY = Regex("""(?:\d{1,2}\s?[-/.]\s?)?$YEAR_VALUE""")
    private val UNAVAILABLE = Regex("""(?:vendue?|verkocht|vendid[oa]|vendut[oa]|verkauft|réservée?|reservado|gereserveerd|reserviert|prenotat[oa])\s*!?""", RegexOption.IGNORE_CASE)
    private val PLATE_SUFFIX = Regex("""\s*\[[A-Z0-9\-]+]\s*$""")
}
