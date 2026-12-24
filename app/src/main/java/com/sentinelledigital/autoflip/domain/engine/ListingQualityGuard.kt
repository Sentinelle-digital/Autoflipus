package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

/** One listing the quality agent took out of the results, with the reason shown to the user. */
data class QualityRemoval(
    val title: String,
    val source: String,
    val url: String,
    val reason: String,
    /** "RULES" (checked on every listing) or "AI" (random / doubtful sample checked by the AI agent). */
    val by: String = "RULES"
)

enum class QualityAction { KEEP, SUSPECT, REJECT }

data class QualityVerdict(
    val action: QualityAction,
    val reason: String = "",
    /** Listing with impossible values cleared (year 2099, 9 999 999 km...). */
    val listing: LiveWebListing
)

/**
 * Quality agent, rule part: every listing of every search goes through it before it is shown.
 * It removes what is not a vehicle for sale (funerals, jobs, flats, pets, phones, "looking
 * for"...), loose parts, rentals and monthly prices, and clears impossible values. Doubtful
 * listings are marked SUSPECT for the AI check ([ListingAuditPlan]).
 */
object ListingQualityGuard {

    private fun fold(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private fun wordsRegex(words: List<String>): Regex =
        Regex("(?<![a-z0-9])(?:" + words.joinToString("|") { Regex.escape(fold(it)).replace("\\ ", "\\s+") } + ")(?![a-z0-9])")

    /** Life events, religion, money offers, property, jobs, pets, other goods: never a vehicle ad. */
    val OFF_TOPIC = listOf(
        // death / family events
        "funerailles", "funeraille", "obseques", "deces", "condoleances", "enterrement", "inhumation", "rip",
        "repose en paix", "uitvaart", "begrafenis", "overlijden", "overleden", "beerdigung", "trauerfeier", "funeral",
        "funeral service", "funeraria", "entierro", "mariage", "huwelijk", "hochzeit", "anniversaire", "verjaardag",
        "bapteme", "naissance", "geboorte",
        // religion / charity
        "priere", "doua", "mosquee", "eglise", "zakat", "sadaqa", "cagnotte", "collecte de fonds", "gofundme",
        // money / scams
        "pret d argent", "pret entre particulier", "credit rapide", "bitcoin", "crypto", "forex", "trading",
        "investissement garanti", "gagnez de l argent", "travail a domicile", "lening", "geld lenen",
        // property / rooms
        "appartement", "studio a louer", "kot", "chambre a louer", "colocation", "maison a vendre", "maison a louer",
        "terrain a vendre", "te huur appartement", "huis te koop", "wohnung", "piso en alquiler",
        // jobs / services
        "offre d emploi", "emploi", "interim", "vacature", "we zoeken", "stellenangebot", "job",
        "chauffeur recherche", "cours particuliers", "demenagement", "verhuizing", "nettoyage", "coiffure",
        // animals
        "chiot", "chaton", "chien", "chat a donner", "perroquet", "hond", "puppy", "kitten", "katze", "hund",
        // lost / found
        "perdu", "trouve", "vermist", "gevonden", "vermisst",
        // other goods
        "iphone", "samsung galaxy", "playstation", "ps5", "ps4", "xbox", "nintendo", "poussette", "vetements", "robe", "parfum", "bijoux", "sneakers", "nike", "adidas"
    )

    /** Wanted ads: a buyer asking, not a vehicle on sale. */
    val WANTED = listOf(
        "je cherche", "je recherche", "recherche une", "recherche un", "cherche voiture", "cherche une voiture",
        "cherche moto", "qui vend", "quelqu un vend", "a la recherche", "gezocht", "ik zoek", "zoek een", "zoekt",
        "suche", "ich suche", "gesucht", "busco", "se busca", "wanted", "looking for", "wtb", "achete toutes voitures",
        "rachat cash", "achat voiture cash", "koop alle auto", "kaufe alle autos", "we buy any car"
    )

    /** Loose parts and gear: kept only when the ad is clearly a whole vehicle (year and km, real price). */
    val PARTS = listOf(
        "piece", "pieces", "piece detachee", "pieces detachees", "onderdelen", "onderdeel", "ersatzteile", "teile",
        "recambios", "jante", "jantes", "velgen", "felgen", "pneu", "pneus", "banden", "reifen", "neumaticos",
        "echappement", "pot d echappement", "uitlaat", "auspuff", "carenage", "kuip", "verkleidung",
        "retroviseur", "spiegel", "spiegelkap", "phare", "koplamp", "scheinwerfer", "pare choc", "bumper",
        "moteur seul", "bloc moteur", "motorblok", "boite de vitesse seule", "versnellingsbak", "turbo seul",
        "injecteur", "injecteurs", "calculateur", "batterie", "accu", "chargeur", "autoradio", "gps", "siege auto",
        "porte velo", "attache remorque", "trekhaak", "barres de toit", "coffre de toit", "housse", "bache", "tapis",
        "casque", "helm", "helmet", "blouson", "jas", "gants", "handschoenen", "bottes", "top case", "topkoffer",
        "valise", "sacoche", "antivol", "bequille", "carbon cover", "stickers", "kit deco", "miniature", "jouet",
        "speelgoed", "modelauto", "1 18", "1 43", "lego"
    )

    /** Renting and monthly prices: not a purchase price. */
    val RENT = listOf(
        "a louer", "location courte duree", "location voiture", "en location", "te huur", "huren", "verhuur",
        "zu vermieten", "mieten", "alquiler", "rent a car", "for rent", "par jour", "per dag", "pro tag"
    )
    val MONTHLY = listOf(
        "par mois", "mensualite", "mensualites", "per maand", "maandelijks", "pro monat", "monatlich",
        "al mes", "leasing", "lease", "sans apport"
    )

    /** Words that show the text speaks about a vehicle. */
    private val VEHICLE_WORDS = listOf(
        "voiture", "auto", "vehicule", "moto", "scooter", "camionnette", "utilitaire", "camion", "fourgon", "break",
        "berline", "citadine", "suv", "4x4", "pick up", "cabriolet", "coupe", "monospace", "wagen", "fahrzeug",
        "pkw", "coche", "furgoneta", "motor", "bromfiets", "quad", "camping car", "mobilhome", "bestelwagen",
        "km", "kms", "kilometrage", "kilometerstand", "carpass", "car pass", "controle technique", "keuring",
        "diesel", "essence", "benzine", "hybride", "electrique", "boite auto", "automatique", "manuelle", "pk",
        "immatricul", "1ere main", "eerste eigenaar", "euro 5", "euro 6"
    )

    private val offTopicRegex by lazy { wordsRegex(OFF_TOPIC) }
    private val wantedRegex by lazy { wordsRegex(WANTED) }
    private val partsRegex by lazy { wordsRegex(PARTS) }
    private val rentRegex by lazy { wordsRegex(RENT) }
    private val monthlyRegex by lazy { Regex("(?:€|eur|euros?)\\s*(?:/|par|per|pro|al)\\s*(?:mois|m|maand|monat|mes)\\b|" + wordsRegex(MONTHLY).pattern) }
    private val vehicleWordsRegex by lazy { wordsRegex(VEHICLE_WORDS) }

    private val SOCIAL = setOf(SourceKind.FACEBOOK_GROUPE, SourceKind.WHATSAPP, SourceKind.TELEGRAM)

    fun isSocial(listing: LiveWebListing): Boolean = SourceKind.fromListing(listing) in SOCIAL

    /** Brand, vehicle family, km/year or vehicle vocabulary found in the text. */
    fun hasVehicleSignal(listing: LiveWebListing, text: String = "${listing.title} ${listing.summary}"): Boolean {
        val folded = fold(text)
        if (VehicleModelCatalog.findBrand("${listing.brand} ${listing.title}") != null) return true
        if (VehicleCategory.detectFromText(text) != VehicleCategory.TOUTES) return true
        if (listing.mileageKm > 0 || listing.year in 1950..2035) return true
        return vehicleWordsRegex.containsMatchIn(folded)
    }

    private fun clearlyAVehicle(listing: LiveWebListing): Boolean =
        listing.year in 1950..2035 && listing.mileageKm > 0 && listing.askingPrice >= 500.0

    fun check(listing: LiveWebListing, currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)): QualityVerdict {
        val fixed = fixImpossibleValues(listing, currentYear)
        val title = fold(fixed.title)
        val text = fold("${fixed.title} ${fixed.version} ${fixed.summary}")
        val social = isSocial(fixed)

        if (wantedRegex.containsMatchIn(title) || (social && wantedRegex.containsMatchIn(text) && !clearlyAVehicle(fixed))) {
            return QualityVerdict(QualityAction.REJECT, "Demande d'achat, pas une annonce de vente", fixed)
        }
        offTopicRegex.find(text)?.let { hit ->
            val vehicle = VehicleModelCatalog.findBrand("${fixed.brand} ${fixed.title}") != null && clearlyAVehicle(fixed)
            if (!vehicle) return QualityVerdict(QualityAction.REJECT, "Hors sujet (« ${hit.value.trim()} »), pas un véhicule", fixed)
            return QualityVerdict(QualityAction.SUSPECT, "Mot hors sujet « ${hit.value.trim()} » dans une annonce de véhicule", fixed)
        }
        partsRegex.find(title)?.let { hit ->
            if (!clearlyAVehicle(fixed) && fixed.askingPrice < 2500.0) {
                val reason = "Pièce ou accessoire (« ${hit.value.trim()} »), pas un véhicule entier"
                // Cheap and without mileage: a part. Otherwise the AI agent decides.
                return if (fixed.askingPrice < 800.0 && fixed.mileageKm == 0) {
                    QualityVerdict(QualityAction.REJECT, reason, fixed)
                } else {
                    QualityVerdict(QualityAction.SUSPECT, reason, fixed)
                }
            }
        }
        if (rentRegex.containsMatchIn(text) && fixed.askingPrice in 1.0..1499.0) {
            return QualityVerdict(QualityAction.REJECT, "Location, pas une vente", fixed)
        }
        if (monthlyRegex.containsMatchIn(text) && fixed.askingPrice in 1.0..1499.0) {
            return QualityVerdict(QualityAction.REJECT, "Mensualité de leasing / crédit, pas un prix de vente", fixed)
        }
        if (!hasVehicleSignal(fixed)) {
            return if (social) {
                QualityVerdict(QualityAction.REJECT, "Aucun véhicule reconnu dans ce message", fixed)
            } else {
                QualityVerdict(QualityAction.SUSPECT, "Aucun véhicule reconnu", fixed)
            }
        }
        // Inconsistent figures: kept but sent to the AI check.
        if (fixed.askingPrice in 1.0..299.0) {
            return QualityVerdict(QualityAction.SUSPECT, "Prix anormalement bas (${fixed.askingPrice.toInt()} €)", fixed)
        }
        if (fixed.year >= currentYear - 1 && fixed.mileageKm > 150_000) {
            return QualityVerdict(QualityAction.SUSPECT, "Kilométrage incohérent pour l'année", fixed)
        }
        if (fixed.year in 1950..(currentYear - 6) && fixed.mileageKm in 1..999) {
            return QualityVerdict(QualityAction.SUSPECT, "Kilométrage incohérent (${fixed.mileageKm} km pour ${fixed.year})", fixed)
        }
        return QualityVerdict(QualityAction.KEEP, listing = fixed)
    }

    /** Clears values no real ad can have, so filters and cards never show them. */
    fun fixImpossibleValues(listing: LiveWebListing, currentYear: Int): LiveWebListing {
        var out = listing
        if (out.year != 0 && out.year !in 1950..(currentYear + 1)) out = out.copy(year = 0)
        if (out.mileageKm !in 0..1_500_000) out = out.copy(mileageKm = 0)
        if (out.askingPrice > 3_000_000.0 || out.askingPrice < 0.0) out = out.copy(askingPrice = 0.0)
        if (out.powerHp !in 0..2000) out = out.copy(powerHp = 0)
        return out
    }

    data class Outcome(
        val kept: List<LiveWebListing>,
        val removed: List<QualityRemoval>,
        /** Kept listings the AI agent should look at (doubtful ones first). */
        val suspects: List<LiveWebListing>
    )

    fun screen(listings: List<LiveWebListing>, currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)): Outcome {
        val kept = mutableListOf<LiveWebListing>()
        val removed = mutableListOf<QualityRemoval>()
        val suspects = mutableListOf<LiveWebListing>()
        listings.forEach { listing ->
            val verdict = check(listing, currentYear)
            when (verdict.action) {
                QualityAction.REJECT -> removed += QualityRemoval(
                    listing.title, listing.sourcePlatform.ifBlank { listing.sourceDomain }, listing.listingUrl, verdict.reason
                )
                QualityAction.SUSPECT -> {
                    kept += verdict.listing
                    suspects += verdict.listing
                }
                QualityAction.KEEP -> kept += verdict.listing
            }
        }
        return Outcome(kept, removed, suspects)
    }
}

/**
 * Which listings the AI agent checks after a search: every doubtful one, plus a random
 * sample of the others (social groups first), so mistakes the rules miss are still caught.
 */
object ListingAuditPlan {
    const val MAX_PER_SEARCH = 12

    fun pick(
        listings: List<LiveWebListing>,
        suspects: List<LiveWebListing>,
        random: kotlin.random.Random = kotlin.random.Random.Default,
        max: Int = MAX_PER_SEARCH
    ): List<LiveWebListing> {
        val suspectIds = suspects.map { it.id }.toSet()
        // Telegram's terms forbid feeding content from its platform to an AI: only the local rules check it.
        val auditable = listings.filterNot { SourceKind.fromListing(it) == SourceKind.TELEGRAM }
        val doubtful = auditable.filter { it.id in suspectIds }
        val others = auditable.filter { it.id !in suspectIds }
        val social = others.filter(ListingQualityGuard::isSocial).shuffled(random)
        val rest = others.filterNot(ListingQualityGuard::isSocial).shuffled(random)
        val randomCount = (max - doubtful.size).coerceAtLeast(3)
        return (doubtful + (social + rest).take(randomCount)).distinctBy { it.id }.take(max + 3)
    }
}
