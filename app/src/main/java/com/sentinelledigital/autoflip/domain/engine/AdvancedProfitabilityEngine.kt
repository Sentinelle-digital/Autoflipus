package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlin.math.floor
import kotlin.math.roundToInt

/** VAT regime applicable to the operation. Never assumed silently. */
enum class VatRegime(val label: String) {
    MARGIN("Régime marge (TVA sur marge, véhicule d'occasion)"),
    STANDARD_DEDUCTIBLE("TVA standard déductible (assujetti)"),
    EXEMPT("Sans TVA (particulier / exonéré)"),
    UNKNOWN("Régime TVA à confirmer");

    companion object {
        fun fromRaw(raw: String?): VatRegime = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/** Confirmed = amount entered by the user. Estimated = computed provision. Unknown = not filled. */
enum class CostStatus(val label: String) {
    CONFIRMED("Confirmé"),
    ESTIMATED("Estimé"),
    UNKNOWN("Inconnu")
}

data class CostLine(
    val key: String,
    val label: String,
    val amount: Double?,
    val status: CostStatus,
    val note: String = ""
)

/** User-editable assumptions. Every value is shown in the report so nothing is hidden. */
data class ProfitabilityAssumptions(
    val vatRegime: VatRegime = VatRegime.UNKNOWN,
    val vatRatePercent: Double = 21.0,
    val targetMarketCountry: String = "BE",
    val capitalDays: Int = 45,
    val capitalAnnualRatePercent: Double = 6.0,
    val warrantyProvision: Double = 0.0,
    val importCost: Double = 0.0,
    val preparationCost: Double = 0.0,
    val targetMarginPercent: Double = 15.0
)

data class AdvancedScenario(
    val name: String,
    val resalePrice: Double,
    val otherCosts: Double,
    val vatAdjustment: Double,
    val netMargin: Double,
    val roiPercent: Double
)

data class AdvancedProfitabilityReport(
    val purchasePrice: Double,
    val purchaseStatus: CostStatus,
    val vatRegime: VatRegime,
    val costLines: List<CostLine>,
    val confirmedCosts: Double,
    val estimatedCosts: Double,
    val unknownCategories: List<String>,
    val financingCost: Double,
    val sellingFees: Double,
    val vatNote: String,
    val pessimistic: AdvancedScenario,
    val realistic: AdvancedScenario,
    val optimistic: AdvancedScenario,
    val targetBuyPrice: Double,
    val maxBuyPrice: Double,
    val capitalDays: Int,
    val assumptionsNote: String,
    val isHypothetical: Boolean = true
)

/**
 * Advanced dealer profitability calculator.
 *
 * - Separates confirmed, estimated and unknown costs.
 * - Applies VAT only when the regime is explicit, and never hides an unknown regime.
 * - Adds capital immobilization cost and warranty provision when provided.
 * - Always returns three scenarios (pessimistic / realistic / optimistic).
 * - A net margin here is an estimate, never a guaranteed profit.
 */
object AdvancedProfitabilityEngine {

    fun defaultAssumptions(vehicle: Vehicle): ProfitabilityAssumptions = ProfitabilityAssumptions(
        vatRegime = if (vehicle.sellerType == "PRIVATE") VatRegime.MARGIN else VatRegime.UNKNOWN,
        capitalDays = 45,
        capitalAnnualRatePercent = 6.0,
        targetMarginPercent = 15.0
    )

    fun calculate(
        vehicle: Vehicle,
        extraExpenses: List<Expense> = emptyList(),
        assumptions: ProfitabilityAssumptions = defaultAssumptions(vehicle)
    ): AdvancedProfitabilityReport {
        val hasFinal = vehicle.finalPurchasePrice != null && vehicle.finalPurchasePrice > 0.0
        val hasNegotiated = vehicle.negotiatedPrice > 0.0
        val purchasePrice = when {
            hasFinal -> vehicle.finalPurchasePrice ?: 0.0
            hasNegotiated -> vehicle.negotiatedPrice
            else -> vehicle.askingPrice
        }.coerceAtLeast(0.0)
        val purchaseStatus = when {
            hasFinal -> CostStatus.CONFIRMED
            hasNegotiated || vehicle.askingPrice > 0.0 -> CostStatus.ESTIMATED
            else -> CostStatus.UNKNOWN
        }

        val lines = mutableListOf<CostLine>()
        fun addVehicleCost(key: String, label: String, value: Double, unknownNote: String = "Non renseigné") {
            if (value > 0.0) {
                lines += CostLine(key, label, value, CostStatus.CONFIRMED)
            } else {
                lines += CostLine(key, label, null, CostStatus.UNKNOWN, unknownNote)
            }
        }

        addVehicleCost("travel", "Déplacement / trajet", vehicle.travelCost)
        addVehicleCost("transport", "Transport / rapatriement", vehicle.transportCost)
        addVehicleCost("registration", "Frais administratifs / immatriculation", vehicle.adminCost + vehicle.registrationCost)
        addVehicleCost("inspection", "Contrôle technique", vehicle.inspectionCost + vehicle.carPassCost)
        addVehicleCost("repairs", "Réparations mécaniques", vehicle.repairCost, "Aucun montant saisi : risque non chiffré")
        if (assumptions.preparationCost > 0.0) {
            lines += CostLine("prep", "Préparation esthétique", assumptions.preparationCost, CostStatus.ESTIMATED, "Hypothèse utilisateur")
        } else if (vehicle.cleaningCost > 0.0) {
            lines += CostLine("prep", "Préparation esthétique", vehicle.cleaningCost, CostStatus.CONFIRMED)
        } else {
            val estimatedPrep = (ProfitabilityEngine.estimateDefaultPrepReserve(vehicle.askingPrice, vehicle.originCountry) * 0.4)
                .roundToInt()
                .toDouble()
            lines += CostLine(
                "prep",
                "Préparation esthétique",
                estimatedPrep,
                CostStatus.ESTIMATED,
                "Provision par défaut : à confirmer selon l'état réel"
            )
        }
        if (assumptions.warrantyProvision > 0.0) {
            lines += CostLine("warranty", "Garantie / provision SAV", assumptions.warrantyProvision, CostStatus.ESTIMATED, "Hypothèse utilisateur")
        } else if (vehicle.sellerType == "DEALER") {
            lines += CostLine("warranty", "Garantie / provision SAV", null, CostStatus.UNKNOWN, "Vendeur pro : garantie légale éventuelle à chiffrer")
        }

        val isCrossBorder = !vehicle.originCountry.equals(assumptions.targetMarketCountry, ignoreCase = true)
        // A vehicle added from a foreign advert already carries the import estimate in its
        // transport / inspection / registration lines: do not flag the import as missing.
        val importEnteredOnVehicle = vehicle.transportCost > 0.0 &&
            vehicle.missingFields.any { it.startsWith(LiveListingStockBuilder.IMPORT_ESTIMATE_NOTE) }
        if (isCrossBorder && !importEnteredOnVehicle) {
            if (assumptions.importCost > 0.0) {
                lines += CostLine("import", "Frais d'importation / TVA import", assumptions.importCost, CostStatus.ESTIMATED, "Transport, contrôle et immatriculation estimés")
            } else {
                lines += CostLine("import", "Frais d'importation / formalités", null, CostStatus.UNKNOWN, "Import ${vehicle.originCountry} → ${assumptions.targetMarketCountry.uppercase()} : montant à confirmer (immatriculation, conformité, taxes)")
            }
        }
        if (vehicle.sellingFees > 0.0) {
            lines += CostLine("selling", "Frais de vente / annonce", vehicle.sellingFees, CostStatus.CONFIRMED)
        }
        val extraTotal = extraExpenses.sumOf { it.amount.coerceAtLeast(0.0) }
        if (extraTotal > 0.0) {
            lines += CostLine("extras", "Dépenses saisies (${extraExpenses.size})", extraTotal, CostStatus.CONFIRMED)
        }
        if (vehicle.otherCost > 0.0) {
            lines += CostLine("other", "Autres frais", vehicle.otherCost, CostStatus.CONFIRMED)
        }

        val otherConfirmed = lines.filter { it.status == CostStatus.CONFIRMED }.sumOf { it.amount ?: 0.0 }
        val otherEstimated = lines.filter { it.status == CostStatus.ESTIMATED }.sumOf { it.amount ?: 0.0 }
        val unknownCategories = lines.filter { it.status == CostStatus.UNKNOWN }.map { it.label }

        val fallbackRealistic = when {
            vehicle.resaleRealistic > 0.0 -> vehicle.resaleRealistic
            vehicle.askingPrice > 0.0 -> ProfitabilityEngine.suggestDealStrategy(
                askingPrice = vehicle.askingPrice,
                originCountry = vehicle.originCountry,
                targetMarginPercent = assumptions.targetMarginPercent
            ).targetResaleClient
            else -> 0.0
        }
        val prudentResale = if (vehicle.resalePrudent > 0.0) vehicle.resalePrudent
        else ProfitabilityEngine.roundPsychologicalRetailPrice(fallbackRealistic * 0.92)
        val ambitiousResale = if (vehicle.resaleAmbitious > 0.0) vehicle.resaleAmbitious
        else ProfitabilityEngine.roundPsychologicalRetailPrice(fallbackRealistic * 1.06)

        // Selling fee is an estimated provision when the user did not enter it.
        val estimatedSellingFee = if (vehicle.sellingFees > 0.0) 0.0
        else if (fallbackRealistic > 0.0) maxOf(120.0, fallbackRealistic * 0.02).roundToInt().toDouble() else 0.0
        if (estimatedSellingFee > 0.0) {
            lines += CostLine(
                "selling",
                "Frais de vente / annonce",
                estimatedSellingFee,
                CostStatus.ESTIMATED,
                "Provision 2 % du prix de revente (minimum 120 €) : à confirmer"
            )
        }

        val capitalDays = assumptions.capitalDays.coerceIn(0, 365)
        val capitalRate = assumptions.capitalAnnualRatePercent.coerceIn(0.0, 40.0)
        val financingCost = ((purchasePrice + otherConfirmed + otherEstimated) * (capitalRate / 100.0) * (capitalDays / 365.0))
            .roundToInt()
            .toDouble()

        val fixedOtherCosts = otherConfirmed + otherEstimated + estimatedSellingFee + financingCost
        val vatRate = assumptions.vatRatePercent.coerceIn(0.0, 30.0)

        fun buildScenario(name: String, resale: Double): AdvancedScenario {
            var vatAdjustment = 0.0
            val netMarginBeforeVat = resale - purchasePrice - fixedOtherCosts
            val netMargin = when (assumptions.vatRegime) {
                VatRegime.MARGIN -> {
                    if (netMarginBeforeVat > 0.0) {
                        vatAdjustment = netMarginBeforeVat * (vatRate / (100.0 + vatRate))
                    }
                    netMarginBeforeVat - vatAdjustment
                }
                VatRegime.STANDARD_DEDUCTIBLE -> {
                    val netResale = resale / (1.0 + vatRate / 100.0)
                    val netPurchase = purchasePrice / (1.0 + vatRate / 100.0)
                    vatAdjustment = (resale - netResale) - (purchasePrice - netPurchase)
                    netResale - netPurchase - fixedOtherCosts
                }
                VatRegime.EXEMPT, VatRegime.UNKNOWN -> netMarginBeforeVat
            }
            val invested = purchasePrice + fixedOtherCosts
            val roi = if (invested > 0.0) (netMargin / invested) * 100.0 else 0.0
            return AdvancedScenario(
                name = name,
                resalePrice = resale,
                otherCosts = fixedOtherCosts,
                vatAdjustment = vatAdjustment,
                netMargin = netMargin,
                roiPercent = roi
            )
        }

        val pessimistic = buildScenario("Pessimiste", prudentResale)
        val realistic = buildScenario("Réaliste", fallbackRealistic)
        val optimistic = buildScenario("Optimiste", ambitiousResale)

        // Target buy price: price that reaches the target ROI on the realistic scenario.
        val targetRoi = assumptions.targetMarginPercent.coerceIn(5.0, 50.0)
        val targetBuyPrice = if (fallbackRealistic > 0.0) {
            val vatDivisor = if (assumptions.vatRegime == VatRegime.STANDARD_DEDUCTIBLE) (1.0 + vatRate / 100.0) else 1.0
            val netResale = if (assumptions.vatRegime == VatRegime.STANDARD_DEDUCTIBLE) {
                fallbackRealistic / vatDivisor
            } else if (assumptions.vatRegime == VatRegime.MARGIN) {
                // Conservative target: work with pre-VAT margin offset.
                fallbackRealistic * (1.0 - vatRate / (100.0 + vatRate))
            } else {
                fallbackRealistic
            }
            val raw = netResale / (1.0 + targetRoi / 100.0) - fixedOtherCosts
            floor(raw.coerceAtLeast(0.0) / 50.0) * 50.0
        } else 0.0

        // Max recommended buy price: last price keeping a 5 % net margin on resale and 8 % ROI.
        val maxBuyPrice = if (fallbackRealistic > 0.0) {
            val conservativeResale = when (assumptions.vatRegime) {
                VatRegime.MARGIN -> fallbackRealistic * (1.0 - vatRate / (100.0 + vatRate))
                VatRegime.STANDARD_DEDUCTIBLE -> fallbackRealistic / (1.0 + vatRate / 100.0)
                else -> fallbackRealistic
            }
            val ceilingMargin = conservativeResale - fixedOtherCosts - fallbackRealistic * 0.05
            val ceilingRoi = conservativeResale / 1.08 - fixedOtherCosts
            floor(minOf(ceilingMargin, ceilingRoi).coerceAtLeast(0.0) / 50.0) * 50.0
        } else 0.0

        val vatNote = when (assumptions.vatRegime) {
            VatRegime.MARGIN -> "TVA sur marge (${vatRate.roundToInt()} %) : la TVA est calculée sur la marge uniquement, comme pour un véhicule d'occasion vendu par un assujetti en BELGIQUE. À confirmer avec votre comptable."
            VatRegime.STANDARD_DEDUCTIBLE -> "TVA standard (${vatRate.roundToInt()} %) : achat et vente calculés hors TVA. Les autres coûts sont supposés TVA non récupérable dans ce calcul."
            VatRegime.EXEMPT -> "Opération hors TVA (particulier / exonéré)."
            VatRegime.UNKNOWN -> "Régime TVA NON RENSEIGNÉ : calcul présenté hors TVA. Vérifiez le régime applicable avant toute décision."
        }

        val confirmedCosts = (if (purchaseStatus == CostStatus.CONFIRMED) purchasePrice else 0.0) + otherConfirmed
        val estimatedCosts = (if (purchaseStatus == CostStatus.ESTIMATED) purchasePrice else 0.0) +
            otherEstimated + estimatedSellingFee + financingCost
        val assumptionsNote = "Hypothèses : ${capitalDays} j d'immobilisation à ${capitalRate.roundToInt()} %/an, frais de vente provisionnés ${estimatedSellingFee.roundToInt()} €, objectif ROI ${targetRoi.roundToInt()} %. Marge estimée ≠ bénéfice garanti."

        return AdvancedProfitabilityReport(
            purchasePrice = purchasePrice,
            purchaseStatus = purchaseStatus,
            vatRegime = assumptions.vatRegime,
            costLines = lines,
            confirmedCosts = confirmedCosts,
            estimatedCosts = estimatedCosts,
            unknownCategories = unknownCategories,
            financingCost = financingCost,
            sellingFees = estimatedSellingFee,
            vatNote = vatNote,
            pessimistic = pessimistic,
            realistic = realistic,
            optimistic = optimistic,
            targetBuyPrice = targetBuyPrice,
            maxBuyPrice = maxBuyPrice,
            capitalDays = capitalDays,
            assumptionsNote = assumptionsNote,
            isHypothetical = true
        )
    }
}
