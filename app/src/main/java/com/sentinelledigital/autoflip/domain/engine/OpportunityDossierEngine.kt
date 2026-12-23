package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing

data class OpportunityDossier(
    val listing: LiveWebListing,
    val profitability: AdvancedProfitabilityReport?,
    val marketReliabilityLabel: String,
    val strengths: List<String>,
    val risks: List<String>,
    val sellerQuestions: List<String>,
    val beforePurchaseChecks: List<String>,
    val negotiationTarget: Double?,
    val maximumBuyPrice: Double?,
    val targetMarginPercent: Double,
    val pricingBasis: String,
    val negotiationBasis: String,
    val editableMessage: String
)

/** Prepares a sourced, caveated deal dossier using existing profitability/scam engines. */
object OpportunityDossierEngine {
    fun build(
        listing: LiveWebListing,
        targetMarginPercent: Double = 15.0,
        nowMs: Long = System.currentTimeMillis()
    ): OpportunityDossier {
        val peers = listing.marketComparables.filter { it.price > 0 }
        val prices = peers.map { it.price }.sorted()
        val hasMarket = prices.size >= 3 && listing.marketMedianPrice != null
        // Peers are asking prices, not sales: the final buyer also negotiates, so resale is
        // taken [BUYER_DISCOUNT] below them. Quartiles instead of min/max keep one odd advert
        // (damaged car, typo price) from setting the prudent or ambitious case.
        val vehicle = listing.toVehicle(targetMarginPercent).copy(
            negotiatedPrice = 0.0,
            resalePrudent = if (hasMarket) quantile(prices, 0.25) * (1 - BUYER_DISCOUNT) else 0.0,
            resaleRealistic = listing.marketMedianPrice?.takeIf { hasMarket }?.let { it * (1 - BUYER_DISCOUNT) } ?: 0.0,
            resaleAmbitious = if (hasMarket) quantile(prices, 0.75) * (1 - BUYER_DISCOUNT) else 0.0
        )
        val report = if (hasMarket) AdvancedProfitabilityEngine.calculate(
            vehicle,
            assumptions = AdvancedProfitabilityEngine.defaultAssumptions(vehicle).copy(
                vatRegime = VatRegime.UNKNOWN,
                targetMarketCountry = listing.marketTargetCountry,
                targetMarginPercent = targetMarginPercent,
                importCost = listing.importCostEstimate
            )
        ) else null
        val language = listing.originCountry.uppercase()
        val questions = sellerQuestions(listing, language)
        val risks = buildList {
            if (listing.scamRiskLevel == "HIGH" || listing.scamScore < 55) addAll(listing.scamFlags.ifEmpty { listOf("Alerte arnaque : vérifie bien avant de payer") })
            else if (listing.scamRiskLevel == "MODERATE") addAll(listing.scamFlags)
            if (!hasMarket) add("Pas assez d'annonces similaires : bénéfice non chiffré")
            if (listing.year !in 1950..2035) add("Année non confirmée")
            if (listing.mileageKm <= 0) add("Kilométrage non confirmé")
            if (!listing.originCountry.equals(listing.marketTargetCountry, ignoreCase = true)) {
                add(
                    if (listing.importCostEstimate > 0.0) "Frais d'import vers ${listing.marketTargetCountry} estimés (~${ProfitabilityEngine.formatEuroInt(listing.importCostEstimate)} €), à confirmer par un devis"
                    else "Frais d'importation et papiers vers ${listing.marketTargetCountry} à prévoir"
                )
            }
            if (listing.isPossiblyExpired) add("Annonce absente du dernier scan : disponibilité à confirmer")
        }.distinct()
        val strengths = buildList {
            if (listing.confidenceScore >= 70) add("Annonce bien remplie")
            if (listing.imageUrl.startsWith("http")) add("Photo disponible sur l'annonce (à vérifier)")
            if (listing.sellerPhone.isNotBlank()) add("Coordonnées du vendeur affichées")
            if (listing.comparableCount >= 3) add("${listing.comparableCount} annonces similaires trouvées")
            if (listing.isFreshDrop) add("Nouvelle annonce")
        }
        // A defensible buy ceiling requires actual market comparables; a formula
        // derived from the asking price alone must never look like a quote.
        val targetBuy = report?.targetBuyPrice?.takeIf { it > 0 }
        val maximum = report?.maxBuyPrice?.takeIf { it > 0 }
        val pricingBasis = when {
            report != null && listing.comparableCount >= 3 -> "COMPARABLES"
            else -> "AUCUNE"
        }
        val basis = when {
            report != null && listing.comparableCount >= 3 -> "Prix cible calculé à partir de ${listing.comparableCount} annonces similaires, avec des frais estimés, sans TVA renseignée et 5 % de négociation de ton acheteur. Ce sont des prix affichés, pas des ventes conclues."
            else -> "Pas assez d'annonces similaires : les prix cible et plafond ne sont pas calculables."
        }
        val message = negotiationMessage(language, targetBuy, leversFor(listing, nowMs))
        return OpportunityDossier(
            listing, report,
            when { peers.size >= 8 -> "Prix du marché : bien connu (annonces similaires trouvées)"; peers.size >= 3 -> "Prix du marché : estimé sur ${peers.size} annonces similaires"; else -> "Estimation peu fiable : pas assez d'annonces similaires" },
            strengths, risks, questions, listOf(
                "Vérifier la carte grise, le numéro de châssis (VIN) et l'identité du vendeur",
                "Voir et essayer le véhicule avant tout acompte",
                "Faire contrôler l'état mécanique et les témoins au tableau de bord",
                "Vérifier kilométrage, entretien, contrôle technique et conformité des documents"
            ), targetBuy, maximum, targetMarginPercent.coerceIn(5.0, 50.0), pricingBasis, basis, message
        )
    }

    /** Typical gap between an advert's asking price and the price it really sells for. */
    private const val BUYER_DISCOUNT = 0.05

    /** Linear-interpolated quantile of a sorted list. */
    private fun quantile(sorted: List<Double>, q: Double): Double {
        if (sorted.size == 1) return sorted.first()
        val pos = q * (sorted.size - 1)
        val low = sorted[pos.toInt()]
        val high = sorted[minOf(pos.toInt() + 1, sorted.size - 1)]
        return low + (high - low) * (pos - pos.toInt())
    }

    private fun sellerQuestions(listing: LiveWebListing, language: String): List<String> = when (language) {
        "DE" -> buildList {
            if (listing.year !in 1950..2035) add("Wann war die Erstzulassung?")
            if (listing.mileageKm <= 0) add("Können Sie den Kilometerstand und die Wartungsbelege bestätigen?")
            add("Können Sie die FIN zur Prüfung der Fahrzeugunterlagen mitteilen?")
            add("Ist das Fahrzeug für eine Besichtigung und Probefahrt verfügbar?")
            add("Welche Unterlagen liegen vor (Zulassung, HU, Servicehistorie, COC)?")
            if (!listing.originCountry.equals(listing.marketTargetCountry, true)) add("Sind Eigentums- und Ausfuhrunterlagen vollständig?")
        }
        "NL" -> buildList {
            if (listing.year !in 1950..2035) add("Wat is de datum van eerste inschrijving?")
            if (listing.mileageKm <= 0) add("Kunt u de kilometerstand en onderhoudsbewijzen bevestigen?")
            add("Kunt u het VIN delen zodat de voertuigdocumenten kunnen worden gecontroleerd?")
            add("Is de auto beschikbaar voor bezichtiging en een proefrit?")
            add("Welke documenten zijn beschikbaar (inschrijving, keuring, onderhoud, COC)?")
            if (!listing.originCountry.equals(listing.marketTargetCountry, true)) add("Zijn de eigendoms- en exportdocumenten volledig?")
        }
        "ES" -> buildList {
            if (listing.year !in 1950..2035) add("¿Cuál es la fecha de primera matriculación?")
            if (listing.mileageKm <= 0) add("¿Puede confirmar el kilometraje y aportar justificantes de mantenimiento?")
            add("¿Puede facilitar el VIN para revisar la documentación del vehículo?")
            add("¿Está disponible para una inspección y una prueba de conducción?")
            add("¿Qué documentos están disponibles (permiso, ITV, historial, COC)?")
            if (!listing.originCountry.equals(listing.marketTargetCountry, true)) add("¿Están completos los documentos de propiedad y exportación?")
        }
        else -> buildList {
            if (listing.year !in 1950..2035) add("Quelle est la date de première immatriculation ?")
            if (listing.mileageKm <= 0) add("Pouvez-vous confirmer le kilométrage et fournir les justificatifs d'entretien ?")
            add("Le VIN peut-il être communiqué pour vérifier les documents avant déplacement ?")
            add("Le véhicule est-il disponible pour une inspection et un essai sur place ?")
            add("Quels documents sont disponibles (certificat de conformité, contrôle technique, historique) ?")
            if (!listing.originCountry.equals(listing.marketTargetCountry, true)) add("Les documents d'exportation et de propriété sont-ils complets ?")
        }
    }

    /** Facts the buyer can politely use to justify a lower offer. */
    data class NegotiationLevers(
        val longOnline: Boolean = false,
        val priceAlreadyDropped: Boolean = false,
        /** Buyer's country code when the car must be transported there, else null. */
        val buyerCountry: String? = null
    )

    fun leversFor(listing: LiveWebListing, nowMs: Long): NegotiationLevers = NegotiationLevers(
        longOnline = (ListingHistoryEngine.daysOnline(listing, nowMs) ?: 0) >= 21,
        priceAlreadyDropped = ListingHistoryEngine.totalDrop(listing) != null,
        buyerCountry = listing.marketTargetCountry.uppercase()
            .takeIf { it.isNotBlank() && !listing.originCountry.equals(it, ignoreCase = true) }
    )

    private val countryNames = mapOf(
        "FR" to mapOf("BE" to "de Belgique", "DE" to "d'Allemagne", "FR" to "de France", "NL" to "des Pays-Bas", "LU" to "du Luxembourg", "ES" to "d'Espagne"),
        "DE" to mapOf("BE" to "Belgien", "DE" to "Deutschland", "FR" to "Frankreich", "NL" to "den Niederlanden", "LU" to "Luxemburg", "ES" to "Spanien"),
        "NL" to mapOf("BE" to "België", "DE" to "Duitsland", "FR" to "Frankrijk", "NL" to "Nederland", "LU" to "Luxemburg", "ES" to "Spanje"),
        "ES" to mapOf("BE" to "Bélgica", "DE" to "Alemania", "FR" to "Francia", "NL" to "los Países Bajos", "LU" to "Luxemburgo", "ES" to "España")
    )

    private fun leverSentences(language: String, levers: NegotiationLevers): String {
        val lang = if (language in setOf("DE", "NL", "ES")) language else "FR"
        val country = levers.buyerCountry?.let { countryNames[lang]?.get(it) }
        val parts = buildList {
            when (lang) {
                "DE" -> {
                    if (levers.longOnline) add("Ich sehe, dass die Anzeige schon eine Weile online ist.")
                    if (levers.priceAlreadyDropped) add("Ich habe gesehen, dass der Preis bereits gesenkt wurde.")
                    if (country != null) add("Ich komme aus $country, Transport und Zulassung gehen auf meine Kosten.")
                }
                "NL" -> {
                    if (levers.longOnline) add("Ik zie dat de advertentie al een tijdje online staat.")
                    if (levers.priceAlreadyDropped) add("Ik zag dat de prijs al verlaagd is.")
                    if (country != null) add("Ik kom uit $country, transport en inschrijving zijn voor mijn rekening.")
                }
                "ES" -> {
                    if (levers.longOnline) add("Veo que el anuncio lleva un tiempo publicado.")
                    if (levers.priceAlreadyDropped) add("He visto que el precio ya ha bajado.")
                    if (country != null) add("Vengo de $country, el transporte y la matriculación corren de mi cuenta.")
                }
                else -> {
                    if (levers.longOnline) add("Je vois que l'annonce est en ligne depuis un moment.")
                    if (levers.priceAlreadyDropped) add("J'ai vu que le prix a déjà baissé.")
                    if (country != null) add("Je viens $country, le transport et l'immatriculation sont à ma charge.")
                }
            }
        }
        return if (parts.isEmpty()) "" else " " + parts.joinToString(" ")
    }

    private fun negotiationMessage(language: String, targetBuy: Double?, levers: NegotiationLevers = NegotiationLevers()): String {
        val price = targetBuy?.let { ProfitabilityEngine.formatEuroInt(it) }
        val extra = leverSentences(language, levers)
        return when (language) {
            "DE" -> "Guten Tag, ich interessiere mich für Ihr Fahrzeug. Ist es noch verfügbar? Können Sie bitte die Wartungsnachweise und Fahrzeugunterlagen bestätigen?$extra " +
                if (price != null) "Mein unverbindlicher Zielpreis liegt bei $price €. Vielen Dank."
                else "Nach Besichtigung und Prüfung der Unterlagen kann ich ein unverbindliches Angebot machen. Vielen Dank."
            "NL" -> "Goedendag, ik ben geïnteresseerd in uw voertuig. Is het nog beschikbaar? Kunt u de onderhoudshistorie en voertuigdocumenten bevestigen?$extra " +
                if (price != null) "Mijn vrijblijvende richtprijs is $price €. Bedankt."
                else "Na bezichtiging en controle van de documenten kan ik een vrijblijvend bod doen. Bedankt."
            "ES" -> "Hola, me interesa su vehículo. ¿Sigue disponible? ¿Podría confirmar el historial de mantenimiento y la documentación?$extra " +
                if (price != null) "Mi precio orientativo, sin compromiso, es $price €. Gracias."
                else "Después de revisar el vehículo y los documentos, podré hacer una oferta orientativa. Gracias."
            else -> "Bonjour, votre véhicule m'intéresse. Est-il toujours disponible ? Pourriez-vous confirmer l'historique d'entretien et les documents disponibles ?$extra " +
                if (price != null) "Mon prix indicatif, sans engagement, est de $price €. Merci."
                else "Après examen du véhicule et des documents, je pourrai faire une offre indicative. Merci."
        }
    }

}
