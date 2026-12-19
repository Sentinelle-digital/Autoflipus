package com.sentinelledigital.autoflip.data.repository

import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Listing
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Note
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Parsed content of an AutoFlip JSON export (schema 2). Timestamps are not restored. */
data class AutoFlipBackup(
    val schemaVersion: Int,
    val displayName: String,
    val defaultMarket: String,
    val targetMarginPercent: Double,
    val vehicles: List<Vehicle>,
    val listings: List<Listing>,
    val comparables: List<MarketComparable>,
    val riskAssessments: List<RiskAssessment>,
    val vehicleChecks: List<VehicleCheck>,
    val expenses: List<Expense>,
    val transactions: List<Transaction>,
    val documents: List<DocumentItem>,
    val notes: List<Note>
)

data class BackupImportSummary(
    val vehiclesImported: Int = 0,
    val vehiclesSkipped: Int = 0,
    val comparables: Int = 0,
    val expenses: Int = 0,
    val transactions: Int = 0,
    val documents: Int = 0,
    val notes: Int = 0,
    val completedChecks: Int = 0,
    val failures: Int = 0
) {
    val label: String
        get() = buildString {
            append("$vehiclesImported véhicule(s) importé(s)")
            if (vehiclesSkipped > 0) append(", $vehiclesSkipped déjà présent(s)")
            val extras = comparables + expenses + transactions + documents + notes
            if (extras > 0) append(", $extras élément(s) liés")
            if (failures > 0) append(" • $failures erreur(s)")
        }
}

internal object AutoFlipBackupReader {
    const val MAX_VEHICLES = 500
    /** Per-list cap for the other record types, so a hostile or corrupt file cannot flood the store. */
    const val MAX_RECORDS_PER_LIST = 5_000
    const val MAX_COMPARABLES_PER_VEHICLE = 50
    private const val MAX_TEXT = 2_000
    private const val MAX_RAW_LISTING = 20_000

    fun parse(json: String): AutoFlipBackup {
        val root = try {
            JSONObject(json.trim())
        } catch (e: JSONException) {
            throw IllegalArgumentException("Fichier illisible : ce n'est pas une sauvegarde AutoFlip.", e)
        }
        val vehiclesArr = root.optJSONArray("vehicles")
            ?: throw IllegalArgumentException("Sauvegarde invalide : aucune liste de véhicules.")
        val schema = root.optInt("schemaVersion", 1)
        require(schema <= 2) { "Sauvegarde créée par une version plus récente de l'app (format $schema)." }
        val profile = root.optJSONObject("profile")
        return AutoFlipBackup(
            schemaVersion = schema,
            displayName = profile?.optString("displayName").orEmpty().ifBlank { root.optString("displayName") },
            defaultMarket = (profile?.optString("defaultMarket") ?: root.optString("defaultMarket")).ifBlank { "BE" },
            targetMarginPercent = profile?.optDouble("targetMarginPercent", 15.0)?.takeIf { it.isFinite() } ?: 15.0,
            vehicles = vehiclesArr.objects().take(MAX_VEHICLES).map(::vehicle).filter { it.id.isNotBlank() },
            listings = root.optJSONArray("listings").objects().take(MAX_RECORDS_PER_LIST).map(::listing),
            comparables = root.optJSONArray("comparables").objects().take(MAX_RECORDS_PER_LIST).map(::comparable),
            riskAssessments = root.optJSONArray("riskAssessments").objects().take(MAX_RECORDS_PER_LIST).map(::risk),
            vehicleChecks = root.optJSONArray("vehicleChecks").objects().take(MAX_RECORDS_PER_LIST).map(::check),
            expenses = root.optJSONArray("expenses").objects().take(MAX_RECORDS_PER_LIST).map(::expense),
            transactions = root.optJSONArray("transactions").objects().take(MAX_RECORDS_PER_LIST).map(::transaction),
            documents = root.optJSONArray("documents").objects().take(MAX_RECORDS_PER_LIST).map(::document),
            notes = root.optJSONArray("notes").objects().take(MAX_RECORDS_PER_LIST).map(::note)
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }

    private fun JSONObject.num(name: String, default: Double = 0.0): Double =
        optDouble(name, default).takeIf { it.isFinite() } ?: default

    /** Optional prices: legacy exports wrote 0 for "not set", so 0 and below mean absent. */
    private fun JSONObject.nullableNum(name: String): Double? =
        if (has(name) && !isNull(name)) optDouble(name).takeIf { it.isFinite() && it > 0.0 } else null

    /** org.json returns the text "null" for JSON nulls; treat it as empty. */
    private fun JSONObject.str(name: String, default: String = "", maxLength: Int = MAX_TEXT): String =
        if (!has(name) || isNull(name)) default else optString(name, default).take(maxLength)

    private fun vehicle(o: JSONObject) = Vehicle(
        id = o.str("id"), brand = o.str("brand"), model = o.str("model"),
        version = o.str("version"), year = o.optInt("year", 2020), mileageKm = o.optInt("mileageKm"),
        engine = o.str("engine"), fuel = o.str("fuel", "Essence"), powerHp = o.optInt("powerHp"),
        gearbox = o.str("gearbox", "Manuelle"), euroStandard = o.str("euroStandard", "Inconnue"),
        originCountry = o.str("originCountry", "BE"), location = o.str("location"),
        sellerType = o.str("sellerType", "UNKNOWN"),
        askingPrice = o.num("askingPrice"), negotiatedPrice = o.num("negotiatedPrice"),
        offeredPrice = o.nullableNum("offeredPrice"), finalPurchasePrice = o.nullableNum("finalPurchasePrice"),
        salePrice = o.nullableNum("salePrice"),
        resalePrudent = o.num("resalePrudent"), resaleRealistic = o.num("resaleRealistic"), resaleAmbitious = o.num("resaleAmbitious"),
        travelCost = o.num("travelCost"), transportCost = o.num("transportCost"), registrationCost = o.num("registrationCost"),
        inspectionCost = o.num("inspectionCost"), carPassCost = o.num("carPassCost"), repairCost = o.num("repairCost"),
        cleaningCost = o.num("cleaningCost"), adminCost = o.num("adminCost"), sellingFees = o.num("sellingFees"),
        otherCost = o.num("otherCost"),
        crmStatus = o.str("crmStatus").takeIf { s -> CrmStatus.entries.any { it.name == s } } ?: CrmStatus.TO_CONTACT.name,
        riskScore = o.optInt("riskScore", 75), riskLevel = o.str("riskLevel", "MODERATE"),
        vin = o.str("vin"), firstRegistration = o.str("firstRegistration"),
        sourcePlatform = o.str("sourcePlatform", "Manuel"), listingUrl = o.str("listingUrl"),
        imageUrl = o.str("imageUrl"), sellerPhone = o.str("sellerPhone"), sellerName = o.str("sellerName"),
        equipment = o.optJSONArray("equipment").strings(), missingFields = o.optJSONArray("missingFields").strings(),
        reminderText = o.str("reminderText")
    )

    private fun listing(o: JSONObject) = Listing(
        id = o.str("id"), vehicleId = o.str("vehicleId"), sourcePlatform = o.str("sourcePlatform"),
        sourceFormat = ListingSourceFormat.fromRaw(o.str("sourceFormat")).name,
        rawContent = o.str("rawContent", maxLength = MAX_RAW_LISTING), extractionMode = o.str("extractionMode", "IMPORT")
    )

    private fun comparable(o: JSONObject) = MarketComparable(
        id = o.str("id"), vehicleId = o.str("vehicleId"), market = o.str("market", "BE"),
        title = o.str("title"), year = o.optInt("year", 2020), mileageKm = o.optInt("mileageKm"),
        price = o.num("price"), sourceName = o.str("sourceName", "Import utilisateur"),
        sourceUrl = o.str("sourceUrl"), region = o.str("region"),
        conditionNote = o.str("conditionNote"), importedDate = o.str("importedDate")
    )

    private fun risk(o: JSONObject) = RiskAssessment(
        id = o.str("id"), vehicleId = o.str("vehicleId"), vigilanceScore = o.optInt("vigilanceScore", 75),
        riskLevel = o.str("riskLevel", "MODERATE"), recommendation = o.str("recommendation", "VERIFY"),
        detectedFlags = o.optJSONArray("detectedFlags").strings(),
        triggeredMotifs = o.optJSONArray("triggeredMotifs").strings(),
        pendingVerifications = o.optJSONArray("pendingVerifications").strings()
    )

    private fun check(o: JSONObject) = VehicleCheck(
        id = o.str("id"), vehicleId = o.str("vehicleId"), checkKey = o.str("checkKey"),
        label = o.str("label"), completed = o.optBoolean("completed"), detailNote = o.str("detailNote")
    )

    private fun expense(o: JSONObject) = Expense(
        id = o.str("id"), vehicleId = o.str("vehicleId"), category = o.str("category"),
        label = o.str("label"), amount = o.num("amount").coerceAtLeast(0.0), country = o.str("country", "BE")
    )

    private fun transaction(o: JSONObject) = Transaction(
        id = o.str("id"), vehicleId = o.str("vehicleId"),
        txType = TransactionType.fromRaw(o.str("txType")).name, amount = o.num("amount").coerceAtLeast(0.0),
        counterparty = o.str("counterparty"), reference = o.str("reference")
    )

    private fun document(o: JSONObject) = DocumentItem(
        id = o.str("id"), vehicleId = o.str("vehicleId"),
        docType = DocumentType.fromRaw(o.str("docType")).name, title = o.str("title"),
        uriString = o.str("uriString"), mimeType = o.str("mimeType")
    )

    private fun note(o: JSONObject) = Note(
        id = o.str("id"), vehicleId = o.str("vehicleId"),
        noteType = NoteType.fromRaw(o.str("noteType")).name, content = o.str("content", maxLength = MAX_RAW_LISTING)
    )
}

/**
 * Replays a backup through the regular write paths, so the same code feeds the local store and
 * Firestore (whose security rules validate every create). New ids are generated; vehicles that
 * already exist (same listing URL or VIN) are skipped to keep a second import idempotent.
 */
internal object AutoFlipBackupImporter {
    suspend fun import(
        target: AutoFlipDataSource,
        backup: AutoFlipBackup,
        existingVehicles: List<Vehicle>
    ): BackupImportSummary {
        var summary = BackupImportSummary()
        val knownUrls = existingVehicles.mapNotNull { it.listingUrl.trim().lowercase().ifBlank { null } }.toMutableSet()
        val knownVins = existingVehicles.mapNotNull { it.vin.trim().uppercase().ifBlank { null } }.toMutableSet()
        val knownFingerprints = existingVehicles.map(::fingerprint).toMutableSet()
        // Group once: re-filtering every list for each vehicle is quadratic on large backups.
        val listingsBy = backup.listings.groupBy { it.vehicleId }
        val risksBy = backup.riskAssessments.groupBy { it.vehicleId }
        val checksBy = backup.vehicleChecks.groupBy { it.vehicleId }
        val comparablesBy = backup.comparables.groupBy { it.vehicleId }
        val expensesBy = backup.expenses.groupBy { it.vehicleId }
        val transactionsBy = backup.transactions.groupBy { it.vehicleId }
        val documentsBy = backup.documents.groupBy { it.vehicleId }
        val notesBy = backup.notes.groupBy { it.vehicleId }
        val standardChecks = AntiScamRadarEngine.standardChecklist.associateBy { it.key }

        for (vehicle in backup.vehicles) {
            val url = vehicle.listingUrl.trim().lowercase()
            val vin = vehicle.vin.trim().uppercase()
            val print = fingerprint(vehicle)
            // The fingerprint is only a fallback: two real cars can share brand, model, year, km and price.
            val duplicate = when {
                url.isNotBlank() || vin.length >= 11 -> (url.isNotBlank() && url in knownUrls) || (vin.length >= 11 && vin in knownVins)
                else -> print in knownFingerprints
            }
            if (duplicate) {
                summary = summary.copy(vehiclesSkipped = summary.vehiclesSkipped + 1)
                continue
            }
            val oldId = vehicle.id
            val listing = listingsBy[oldId]?.firstOrNull()
            val flags = risksBy[oldId]?.firstOrNull()?.detectedFlags.orEmpty().toSet()
            val newId = target.saveAnalyzedVehicleBundle(
                vehicle = vehicle.copy(id = "", userId = "", createdAt = null, updatedAt = null),
                rawListingText = listing?.rawContent,
                sourceFormat = ListingSourceFormat.fromRaw(listing?.sourceFormat),
                extractionMode = listing?.extractionMode ?: "IMPORT",
                initialFlags = flags
            ).getOrNull()
            if (newId == null) {
                summary = summary.copy(failures = summary.failures + 1)
                continue
            }
            if (url.isNotBlank()) knownUrls += url
            if (vin.length >= 11) knownVins += vin
            knownFingerprints += print
            summary = summary.copy(vehiclesImported = summary.vehiclesImported + 1)

            // Only standard checks are replayed: the key ends up in a Firestore document id.
            val completed = checksBy[oldId].orEmpty().filter { it.completed && it.checkKey in standardChecks }
            var failures = 0
            completed.forEach { c ->
                val label = standardChecks.getValue(c.checkKey).label
                if (target.toggleVehicleCheck(newId, c.checkKey, label, true).isFailure) failures++
            }
            if (completed.isNotEmpty()) {
                val checks = AntiScamRadarEngine.standardChecklist.map { tpl ->
                    VehicleCheck(vehicleId = newId, checkKey = tpl.key, label = tpl.label, completed = completed.any { it.checkKey == tpl.key })
                }
                if (target.saveRiskEvaluation(newId, AntiScamRadarEngine.evaluate(flags, checks)).isFailure) failures++
            }

            val comps = comparablesBy[oldId].orEmpty().take(AutoFlipBackupReader.MAX_COMPARABLES_PER_VEHICLE)
                .map { it.copy(id = "", userId = "", vehicleId = newId, createdAt = null, updatedAt = null) }
            var compCount = 0
            comps.chunked(50).forEach { chunk ->
                target.importComparables(chunk).onSuccess { compCount += it }.onFailure { failures++ }
            }
            val exp = expensesBy[oldId].orEmpty().count { e ->
                target.addExpense(newId, e.category, e.label, e.amount, e.country).also { if (it.isFailure) failures++ }.isSuccess
            }
            val tx = transactionsBy[oldId].orEmpty().count { t ->
                target.addTransaction(newId, TransactionType.fromRaw(t.txType), t.amount, t.counterparty, t.reference)
                    .also { if (it.isFailure) failures++ }.isSuccess
            }
            val docs = documentsBy[oldId].orEmpty().filter { it.uriString.isNotBlank() }.count { d ->
                target.addDocument(newId, DocumentType.fromRaw(d.docType), d.title, d.uriString, d.mimeType)
                    .also { if (it.isFailure) failures++ }.isSuccess
            }
            val notes = notesBy[oldId].orEmpty().filter { it.content.isNotBlank() }.count { n ->
                target.addNote(newId, NoteType.fromRaw(n.noteType), n.content).also { if (it.isFailure) failures++ }.isSuccess
            }
            summary = summary.copy(
                comparables = summary.comparables + compCount,
                expenses = summary.expenses + exp,
                transactions = summary.transactions + tx,
                documents = summary.documents + docs,
                notes = summary.notes + notes,
                completedChecks = summary.completedChecks + completed.size,
                failures = summary.failures + failures
            )
        }
        return summary
    }

    /** Fallback identity for vehicles without link or VIN (e.g. legacy exports). */
    private fun fingerprint(v: Vehicle): String = listOf(
        v.brand.trim().lowercase(), v.model.trim().lowercase(), v.year, v.mileageKm, v.askingPrice.toLong()
    ).joinToString("|")
}
