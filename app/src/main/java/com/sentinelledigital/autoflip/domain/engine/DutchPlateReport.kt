package com.sentinelledigital.autoflip.domain.engine

import java.util.Locale

enum class PlateFindingLevel { GOOD, INFO, WARNING, DANGER }

data class PlateFinding(val level: PlateFindingLevel, val text: String)

/** What the Dutch vehicle register (RDW) publishes about one plate, put in plain French. */
data class DutchPlateReport(
    val plate: String,
    val title: String,
    val details: String,
    val findings: List<PlateFinding>
) {
    companion object {
        /** "G-650-KN" → "G650KN"; null when it cannot be a Dutch plate. */
        fun normalizePlate(raw: String): String? = raw.uppercase(Locale.ROOT)
            .filterNot { it.isWhitespace() || it == '-' || it == '.' }
            .takeIf { plate ->
                plate.length == 6 && plate.all { it in 'A'..'Z' || it in '0'..'9' } &&
                    plate.any { it in 'A'..'Z' } && plate.any { it in '0'..'9' }
            }

        /**
         * @param vehicle first row of RDW dataset m9d7-ebf2
         * @param fuels `brandstof_omschrijving` values of dataset 8ys7-d773
         * @param today date as yyyyMMdd, the format RDW uses
         */
        fun from(plate: String, vehicle: Map<String, String>, fuels: List<String>, today: String): DutchPlateReport {
            fun value(key: String) = vehicle[key]?.trim().orEmpty()
            val firstUse = value("datum_eerste_toelating")
            val details = listOfNotNull(
                displayDate(firstUse)?.let { "1re mise en circulation $it" },
                fuels.distinct().joinToString(" + ", transform = ::fuelLabel).ifBlank { null },
                value("catalogusprijs").toDoubleOrNull()?.takeIf { it > 0 }
                    ?.let { "prix neuf ${ProfitabilityEngine.formatEuroInt(it)} €" }
            ).joinToString(" • ")
            return DutchPlateReport(
                plate = plate,
                title = listOf(value("merk"), value("handelsbenaming").removePrefix(value("merk")).trim())
                    .filter { it.isNotBlank() }.joinToString(" ").ifBlank { plate },
                details = details,
                findings = findings(::value, firstUse, today).sortedByDescending { it.level }
            )
        }

        private fun findings(value: (String) -> String, firstUse: String, today: String): List<PlateFinding> =
            listOfNotNull(
                odometer(value("tellerstandoordeel"), value("jaar_laatste_registratie_tellerstand")),
                inspection(value("vervaldatum_apk"), today),
                when (value("openstaande_terugroepactie_indicator")) {
                    "Ja" -> PlateFinding(PlateFindingLevel.WARNING, "Rappel constructeur pas encore réparé. Demande la preuve de réparation.")
                    "Nee" -> PlateFinding(PlateFindingLevel.GOOD, "Aucun rappel constructeur en attente.")
                    else -> null
                },
                PlateFinding(PlateFindingLevel.DANGER, "Changement de propriétaire bloqué au registre. Fais régler ça avant de payer.")
                    .takeIf { value("tenaamstellen_mogelijk") == "Nee" },
                PlateFinding(PlateFindingLevel.WARNING, "Déclarée exportée : elle n'est plus censée rouler avec cette plaque.")
                    .takeIf { value("export_indicator") == "Ja" },
                PlateFinding(PlateFindingLevel.WARNING, "Enregistrée comme taxi : usure et kilométrage souvent élevés.")
                    .takeIf { value("taxi_indicator") == "Ja" },
                PlateFinding(PlateFindingLevel.INFO, "Pas d'assurance obligatoire active. C'est courant chez un marchand, mais pas d'essai sur route sans assurance.")
                    .takeIf { value("wam_verzekerd") == "Nee" },
                imported(firstUse, value("datum_eerste_tenaamstelling_in_nederland"))
            )

        private fun odometer(verdict: String, lastYear: String): PlateFinding {
            val last = if (lastYear.isBlank()) "" else " Dernier relevé : $lastYear."
            return when (verdict) {
                "Logisch" -> PlateFinding(PlateFindingLevel.GOOD, "Kilométrage logique : chaque relevé est plus haut que le précédent.$last")
                "Onlogisch" -> PlateFinding(
                    PlateFindingLevel.DANGER,
                    "Kilométrage illogique : un relevé est plus bas que le précédent. Compteur peut-être trafiqué, ou erreur de saisie.$last"
                )
                else -> PlateFinding(PlateFindingLevel.INFO, "Le registre ne se prononce pas sur le kilométrage. Demande les factures d'entretien.$last")
            }
        }

        private fun inspection(expiry: String, today: String): PlateFinding {
            val date = displayDate(expiry)
                ?: return PlateFinding(PlateFindingLevel.INFO, "Aucune date de contrôle technique (APK) au registre.")
            return if (expiry < today) {
                PlateFinding(PlateFindingLevel.WARNING, "Contrôle technique (APK) expiré depuis le $date.")
            } else {
                PlateFinding(PlateFindingLevel.GOOD, "Contrôle technique (APK) valable jusqu'au $date.")
            }
        }

        /** A new Dutch car gets its first Dutch owner within days, so a later year means an import. */
        private fun imported(firstUse: String, firstDutchOwner: String): PlateFinding? {
            val dutchDate = displayDate(firstDutchOwner) ?: return null
            if (displayDate(firstUse) == null || firstDutchOwner.take(4) <= firstUse.take(4)) return null
            return PlateFinding(
                PlateFindingLevel.INFO,
                "Sans doute importée : aux Pays-Bas depuis le $dutchDate seulement. Son passé à l'étranger peut manquer ici."
            )
        }

        private fun displayDate(raw: String): String? =
            raw.takeIf { it.length == 8 && it.all(Char::isDigit) }
                ?.let { "${it.substring(6)}/${it.substring(4, 6)}/${it.take(4)}" }

        private fun fuelLabel(dutch: String): String = when (dutch) {
            "Benzine" -> "Essence"
            "Elektriciteit" -> "Électrique"
            "Waterstof" -> "Hydrogène"
            "Alcohol" -> "Éthanol"
            else -> dutch
        }
    }
}
