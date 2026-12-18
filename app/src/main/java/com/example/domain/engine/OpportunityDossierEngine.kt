package com.example.domain.engine

import com.example.domain.model.LiveWebListing
import com.example.domain.model.RiskLevel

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
        val strategy = ProfitabilityEngine.suggestDealStrategy(
            askingPrice = listing.askingPrice,
            targetMarginPercent = targetMarginPercent,
            originCountry = listing.originCountry
        )
        val objectiveDiscount = listing.belowMarketPercent?.takeIf { it > 0 && listing.comparableCount >= 3 }
        val questions = buildList {
            if (listing.year <= 0) add("Quelle est la date de première immatriculation ?")
            if (listing.mileageKm <= 0) add("Pouvez-vous confirmer le kilométrage et fournir les justificatifs d'entretien ?")
            add("Le VIN peut-il être communiqué pour vérifier les documents avant déplacement ?")
            add("Le véhicule est-il disponible pour une inspection et un essai sur place ?")
            add("Quels documents sont disponibles (certificat de conformité, contrôle technique, historique) ?")
            if (listing.originCountry != "BE") add("Les documents d'exportation et de propriété sont-ils complets ?")
        }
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
        val targetBuy = when {
            report != null && report.targetBuyPrice > 0 -> report.targetBuyPrice
            listing.askingPrice > 0 && strategy.recommendedNegotiatedBuy > 0 -> strategy.recommendedNegotiatedBuy
            else -> null
        }
        val maximum = report?.maxBuyPrice?.takeIf { it > 0 }
        val basis = when {
            report != null -> "Repère calculé avec la médiane des prix affichés des comparables, les provisions de frais de l'engine et TVA non renseignée. À confirmer avec les coûts réels."
            else -> "Pas de prix maximum défendable sans comparables. Le prix cible indicatif éventuel applique seulement les hypothèses du moteur de négociation."
        }
        val targetText = targetBuy?.let { ProfitabilityEngine.formatEuroInt(it) } ?: "à définir après vérifications"
        val lang = listing.originCountry.uppercase()
        val message = when (lang) {
            "DE" -> "Guten Tag, ich interessiere mich für Ihr Fahrzeug. Ist es noch verfügbar? Können Sie bitte die Wartungsnachweise und Fahrzeugunterlagen bestätigen? Mein unverbindlicher Zielpreis liegt bei $targetText €. Vielen Dank."
            "NL" -> "Goedendag, ik ben geïnteresseerd in uw voertuig. Is het nog beschikbaar? Kunt u de onderhoudshistorie en voertuigdocumenten bevestigen? Mijn vrijblijvende richtprijs is $targetText €. Bedankt."
            "ES" -> "Hola, me interesa su vehículo. ¿Sigue disponible? ¿Podría confirmar el historial de mantenimiento y la documentación? Mi precio orientativo, sin compromiso, es $targetText €. Gracias."
            else -> "Bonjour, votre véhicule m'intéresse. Est-il toujours disponible ? Pourriez-vous confirmer l'historique d'entretien et les documents disponibles ? Mon prix indicatif, sans engagement, est de $targetText €. Merci."
        }
        return OpportunityDossier(
            listing, report,
            when { peers.size >= 8 -> "Fiabilité marché : bonne (annonces collectées)"; peers.size >= 3 -> "Fiabilité marché : limitée (${peers.size} comparables)"; else -> "Estimation peu fiable : comparables insuffisants" },
            strengths, risks, questions, listOf(
                "Comparer VIN, certificat d'immatriculation et identité du vendeur",
                "Voir et essayer le véhicule avant tout acompte",
                "Faire contrôler l'état mécanique et les témoins au tableau de bord",
                "Vérifier kilométrage, entretien, contrôle technique et conformité des documents"
            ), targetBuy, maximum, basis, message
        )
    }

}
