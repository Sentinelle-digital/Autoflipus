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
    fun build(listing: LiveWebListing, targetMarginPercent: Double = 15.0): OpportunityDossier {
        val peers = listing.marketComparables.filter { it.price > 0 }
        val prices = peers.map { it.price }.sorted()
        val hasMarket = prices.size >= 3 && listing.marketMedianPrice != null
        val vehicle = listing.toVehicle(targetMarginPercent).copy(
            negotiatedPrice = 0.0,
            resalePrudent = if (hasMarket) prices.first() else 0.0,
            resaleRealistic = listing.marketMedianPrice?.takeIf { hasMarket } ?: 0.0,
            resaleAmbitious = if (hasMarket) prices.last() else 0.0
        )
        val report = if (hasMarket) AdvancedProfitabilityEngine.calculate(
            vehicle,
            assumptions = AdvancedProfitabilityEngine.defaultAssumptions(vehicle).copy(
                vatRegime = VatRegime.UNKNOWN,
                targetMarketCountry = listing.marketTargetCountry,
                targetMarginPercent = targetMarginPercent
            )
        ) else null
        val language = listing.originCountry.uppercase()
        val questions = sellerQuestions(listing, language)
        val risks = buildList {
            if (listing.scamRiskLevel == "HIGH" || listing.scamScore < 55) addAll(listing.scamFlags.ifEmpty { listOf("Score anti-arnaque élevé : vérification indépendante nécessaire") })
            else if (listing.scamRiskLevel == "MODERATE") addAll(listing.scamFlags)
            if (!hasMarket) add("Pas assez de comparables distincts : marge de revente non chiffrée")
            if (listing.year !in 1950..2035) add("Année non confirmée")
            if (listing.mileageKm <= 0) add("Kilométrage non confirmé")
            if (!listing.originCountry.equals(listing.marketTargetCountry, ignoreCase = true)) add("Frais d'importation et formalités vers ${listing.marketTargetCountry} à chiffrer")
            if (listing.isPossiblyExpired) add("Annonce absente du dernier scan : disponibilité à confirmer")
        }.distinct()
        val strengths = buildList {
            if (listing.confidenceScore >= 70) add("Extraction de données plutôt complète (${listing.confidenceScore}/100)")
            if (listing.imageUrl.startsWith("http")) add("Annonce avec photo accessible (image non authentifiée)")
            if (listing.sellerPhone.isNotBlank()) add("Coordonnée vendeur affichée")
            if (listing.comparableCount >= 3) add("${listing.comparableCount} annonces comparables du même scan")
            if (listing.isFreshDrop) add("Nouvelle annonce dans ce scan")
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
            report != null && listing.comparableCount >= 3 -> "Cible calculée depuis la médiane de ${listing.comparableCount} annonces comparables, avec frais estimés et TVA non renseignée. Ce sont des prix affichés, pas des ventes conclues."
            else -> "Aucune référence de revente fiable : les prix cible et plafond ne sont pas calculables."
        }
        val message = negotiationMessage(language, targetBuy)
        return OpportunityDossier(
            listing, report,
            when { peers.size >= 8 -> "Fiabilité marché : bonne (annonces collectées)"; peers.size >= 3 -> "Fiabilité marché : limitée (${peers.size} comparables)"; else -> "Estimation peu fiable : comparables insuffisants" },
            strengths, risks, questions, listOf(
                "Comparer VIN, certificat d'immatriculation et identité du vendeur",
                "Voir et essayer le véhicule avant tout acompte",
                "Faire contrôler l'état mécanique et les témoins au tableau de bord",
                "Vérifier kilométrage, entretien, contrôle technique et conformité des documents"
            ), targetBuy, maximum, targetMarginPercent.coerceIn(5.0, 50.0), pricingBasis, basis, message
        )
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

    private fun negotiationMessage(language: String, targetBuy: Double?): String {
        val price = targetBuy?.let { ProfitabilityEngine.formatEuroInt(it) }
        return when (language) {
            "DE" -> if (price != null) "Guten Tag, ich interessiere mich für Ihr Fahrzeug. Ist es noch verfügbar? Können Sie bitte die Wartungsnachweise und Fahrzeugunterlagen bestätigen? Mein unverbindlicher Zielpreis liegt bei $price €. Vielen Dank."
                else "Guten Tag, ich interessiere mich für Ihr Fahrzeug. Ist es noch verfügbar? Können Sie bitte die Wartungsnachweise und Fahrzeugunterlagen bestätigen? Nach Besichtigung und Prüfung der Unterlagen kann ich ein unverbindliches Angebot machen. Vielen Dank."
            "NL" -> if (price != null) "Goedendag, ik ben geïnteresseerd in uw voertuig. Is het nog beschikbaar? Kunt u de onderhoudshistorie en voertuigdocumenten bevestigen? Mijn vrijblijvende richtprijs is $price €. Bedankt."
                else "Goedendag, ik ben geïnteresseerd in uw voertuig. Is het nog beschikbaar? Kunt u de onderhoudshistorie en voertuigdocumenten bevestigen? Na bezichtiging en controle van de documenten kan ik een vrijblijvend bod doen. Bedankt."
            "ES" -> if (price != null) "Hola, me interesa su vehículo. ¿Sigue disponible? ¿Podría confirmar el historial de mantenimiento y la documentación? Mi precio orientativo, sin compromiso, es $price €. Gracias."
                else "Hola, me interesa su vehículo. ¿Sigue disponible? ¿Podría confirmar el historial de mantenimiento y la documentación? Después de revisar el vehículo y los documentos, podré hacer una oferta orientativa. Gracias."
            else -> if (price != null) "Bonjour, votre véhicule m'intéresse. Est-il toujours disponible ? Pourriez-vous confirmer l'historique d'entretien et les documents disponibles ? Mon prix indicatif, sans engagement, est de $price €. Merci."
                else "Bonjour, votre véhicule m'intéresse. Est-il toujours disponible ? Pourriez-vous confirmer l'historique d'entretien et les documents disponibles ? Après examen du véhicule et des documents, je pourrai faire une offre indicative. Merci."
        }
    }

}
