package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Vehicle
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Spreadsheet export of the stock (one row per vehicle) for the merchant or the accountant.
 * Semicolon separated with a UTF-8 BOM so Excel FR/BE/NL opens it with the right columns and accents.
 */
object StockRegisterExporter {
    private val header = listOf(
        "Date d'ajout", "Statut", "Marque", "Modèle", "Version", "Année", "Kilométrage", "VIN",
        "Pays d'origine", "Vendeur", "Téléphone vendeur", "Source", "Prix affiché", "Prix d'achat",
        "Frais", "Coût de revient", "Prix de vente", "Marge nette", "Annonce"
    )

    fun toCsv(vehicles: List<Vehicle>, expenses: List<Expense>, timeZone: TimeZone = TimeZone.getDefault()): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { this.timeZone = timeZone }
        val byVehicle = expenses.groupBy { it.vehicleId }
        val rows = vehicles
            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            .map { v ->
                val report = ProfitabilityEngine.calculate(v, byVehicle[v.id].orEmpty())
                val margin = v.salePrice?.takeIf { it > 0.0 }?.let { it - report.totalCost - report.sellingFees }
                listOf(
                    v.createdAt?.toDate()?.let(dateFormat::format).orEmpty(),
                    v.statusEnum.label,
                    v.brand, v.model, v.version,
                    v.year.toString(), v.mileageKm.toString(), v.vin,
                    v.originCountry, v.sellerName,
                    PhoneNumberNormalizer.toE164(v.sellerPhone, v.originCountry) ?: v.sellerPhone,
                    v.sourcePlatform,
                    amount(v.askingPrice),
                    amount(v.finalPurchasePrice),
                    amount(report.totalFeesAndRepairs),
                    amount(report.totalCost),
                    amount(v.salePrice),
                    amount(margin),
                    v.listingUrl
                )
            }
        return "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") { row -> row.joinToString(";") { escape(it) } } + "\r\n"
    }

    /** Decimal comma, no thousands separator: what spreadsheets in BE/FR/NL/DE/ES parse as a number. */
    private fun amount(value: Double?): String =
        value?.takeIf { it.isFinite() }?.let { String.format(Locale.ROOT, "%.2f", it).replace('.', ',') }.orEmpty()

    private val numberPattern = Regex("""^[-+]?\d+(,\d+)?$""")

    private fun escape(field: String): String {
        // Neutralise spreadsheet formulas coming from scraped text (CSV injection).
        // Our own amounts ("-350,00") and E.164 phones ("+32470…") stay numeric; tab and CR are triggers too.
        val isPlainNumber = numberPattern.matches(field)
        val safe = if (field.isNotEmpty() && field[0] in "=+-@\t\r" && !isPlainNumber) "'$field" else field
        return if (safe.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
