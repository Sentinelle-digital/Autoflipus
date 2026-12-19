package com.sentinelledigital.autoflip.data.repository

import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Listing
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Note
import com.sentinelledigital.autoflip.domain.model.NotificationItem
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.UserProfile
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/** Writes a portable, versioned export. It deliberately contains no auth credentials. */
internal object AutoFlipBackupWriter {
    fun build(
        profile: UserProfile?,
        vehicles: List<Vehicle>,
        listings: List<Listing>,
        comparables: List<MarketComparable>,
        riskAssessments: List<RiskAssessment>,
        vehicleChecks: List<VehicleCheck>,
        expenses: List<Expense>,
        transactions: List<Transaction>,
        documents: List<DocumentItem>,
        notes: List<Note>,
        notifications: List<NotificationItem>
    ): String = JSONObject().apply {
        put("app", "AutoFlip Pro")
        put("schemaVersion", 2)
        put("exportedAtEpochMs", System.currentTimeMillis())
        put("profile", JSONObject().apply {
            put("displayName", profile?.displayName.orEmpty())
            put("defaultMarket", profile?.defaultMarket ?: "BE")
            put("targetMarginPercent", profile?.targetMarginPercent ?: 15.0)
        })
        put("vehicles", JSONArray().apply { vehicles.forEach { put(it.toJson()) } })
        put("listings", JSONArray().apply { listings.forEach { put(it.toJson()) } })
        put("comparables", JSONArray().apply { comparables.forEach { put(it.toJson()) } })
        put("riskAssessments", JSONArray().apply { riskAssessments.forEach { put(it.toJson()) } })
        put("vehicleChecks", JSONArray().apply { vehicleChecks.forEach { put(it.toJson()) } })
        put("expenses", JSONArray().apply { expenses.forEach { put(it.toJson()) } })
        put("transactions", JSONArray().apply { transactions.forEach { put(it.toJson()) } })
        put("documents", JSONArray().apply { documents.forEach { put(it.toJson()) } })
        put("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } })
        put("notifications", JSONArray().apply { notifications.forEach { put(it.toJson()) } })
    }.toString(2)

    private fun Vehicle.toJson() = JSONObject().apply {
        put("id", id); put("brand", brand); put("model", model); put("version", version)
        put("year", year); put("mileageKm", mileageKm); put("engine", engine); put("fuel", fuel)
        put("powerHp", powerHp); put("gearbox", gearbox); put("euroStandard", euroStandard)
        put("originCountry", originCountry); put("location", location); put("sellerType", sellerType)
        put("askingPrice", safe(askingPrice)); put("negotiatedPrice", safe(negotiatedPrice))
        putNullable("offeredPrice", offeredPrice); putNullable("finalPurchasePrice", finalPurchasePrice); putNullable("salePrice", salePrice)
        put("resalePrudent", safe(resalePrudent)); put("resaleRealistic", safe(resaleRealistic)); put("resaleAmbitious", safe(resaleAmbitious))
        put("travelCost", safe(travelCost)); put("transportCost", safe(transportCost)); put("registrationCost", safe(registrationCost))
        put("inspectionCost", safe(inspectionCost)); put("carPassCost", safe(carPassCost)); put("repairCost", safe(repairCost))
        put("cleaningCost", safe(cleaningCost)); put("adminCost", safe(adminCost)); put("sellingFees", safe(sellingFees)); put("otherCost", safe(otherCost))
        put("crmStatus", crmStatus); put("riskScore", riskScore); put("riskLevel", riskLevel); put("vin", vin)
        put("firstRegistration", firstRegistration); put("sourcePlatform", sourcePlatform); put("listingUrl", listingUrl)
        put("imageUrl", imageUrl); put("sellerPhone", sellerPhone); put("sellerName", sellerName)
        put("equipment", JSONArray(equipment)); put("missingFields", JSONArray(missingFields)); put("reminderText", reminderText)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun Listing.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("sourcePlatform", sourcePlatform)
        put("sourceFormat", sourceFormat); put("rawContent", rawContent); put("extractionMode", extractionMode)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun MarketComparable.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("market", market); put("title", title)
        put("year", year); put("mileageKm", mileageKm); put("price", safe(price)); put("sourceName", sourceName)
        put("sourceUrl", sourceUrl); put("region", region); put("conditionNote", conditionNote); put("importedDate", importedDate)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun RiskAssessment.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("vigilanceScore", vigilanceScore); put("riskLevel", riskLevel)
        put("recommendation", recommendation); put("detectedFlags", JSONArray(detectedFlags))
        put("triggeredMotifs", JSONArray(triggeredMotifs)); put("pendingVerifications", JSONArray(pendingVerifications))
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun VehicleCheck.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("checkKey", checkKey); put("label", label)
        put("completed", completed); put("detailNote", detailNote)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun Expense.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("category", category); put("label", label)
        put("amount", safe(amount)); put("country", country)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun Transaction.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("txType", txType); put("amount", safe(amount))
        put("counterparty", counterparty); put("reference", reference)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun DocumentItem.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("docType", docType); put("title", title)
        put("uriString", uriString); put("mimeType", mimeType)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun Note.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("noteType", noteType); put("content", content)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun NotificationItem.toJson() = JSONObject().apply {
        put("id", id); put("vehicleId", vehicleId); put("severity", severity); put("title", title)
        put("message", message); put("readFlag", readFlag)
        putTimestamp("createdAt", createdAt?.toDate()); putTimestamp("updatedAt", updatedAt?.toDate())
    }

    private fun JSONObject.putNullable(name: String, value: Double?) {
        if (value != null && value.isFinite()) put(name, value)
    }

    private fun JSONObject.putTimestamp(name: String, date: Date?) {
        if (date != null) put("${name}EpochMs", date.time)
    }

    private fun safe(value: Double): Double = value.takeIf(Double::isFinite) ?: 0.0
}
