package com.sentinelledigital.autoflip.data.repository

import android.content.Context
import android.util.Log
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.VigilanceEvaluation
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Listing
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Note
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.NotificationItem
import com.sentinelledigital.autoflip.domain.model.NotificationSeverity
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.UserProfile
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.sentinelledigital.autoflip.data.security.LocalCrypto
import java.util.Date
import java.util.UUID

private const val TAG = "LocalAutoFlipDataSource"
private const val LOCAL_UID = "local_open_user"
private const val LOCAL_DB_FILE = "autoflip_local_state.json"

class LocalAutoFlipDataSource(context: Context) : AutoFlipDataSource {

    private val storageFile = File(context.applicationContext.filesDir, LOCAL_DB_FILE)
    private val mutex = Mutex()

    private val _profile = MutableStateFlow(
        UserProfile(
            id = LOCAL_UID,
            userId = LOCAL_UID,
            displayName = "Acheteur Pro (Accès Ouvert)",
            email = "",
            defaultMarket = "BE",
            targetMarginPercent = 15.0
        )
    )
    private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
    private val _listings = MutableStateFlow<List<Listing>>(emptyList())
    private val _comparables = MutableStateFlow<List<MarketComparable>>(emptyList())
    private val _riskAssessments = MutableStateFlow<List<RiskAssessment>>(emptyList())
    private val _vehicleChecks = MutableStateFlow<List<VehicleCheck>>(emptyList())
    private val _expenses = MutableStateFlow<List<Expense>>(emptyList())
    private val _transactions = MutableStateFlow<List<Transaction>>(emptyList())
    private val _documents = MutableStateFlow<List<DocumentItem>>(emptyList())
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())

    init {
        loadFromDisk()
    }

    private fun nowTs(): Timestamp = Timestamp(Date())
    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = _profile
    override fun observeVehicles(userId: String): Flow<List<Vehicle>> = _vehicles
    override fun observeListings(userId: String): Flow<List<Listing>> = _listings
    override fun observeComparables(userId: String): Flow<List<MarketComparable>> = _comparables
    override fun observeRiskAssessments(userId: String): Flow<List<RiskAssessment>> = _riskAssessments
    override fun observeVehicleChecks(userId: String): Flow<List<VehicleCheck>> = _vehicleChecks
    override fun observeExpenses(userId: String): Flow<List<Expense>> = _expenses
    override fun observeTransactions(userId: String): Flow<List<Transaction>> = _transactions
    override fun observeDocuments(userId: String): Flow<List<DocumentItem>> = _documents
    override fun observeNotes(userId: String): Flow<List<Note>> = _notes
    override fun observeNotifications(userId: String): Flow<List<NotificationItem>> = _notifications

    override suspend fun updateUserSettings(
        displayName: String,
        defaultMarket: String,
        targetMarginPercent: Double
    ): Result<Unit> = runCatchingMutation {
        val market = defaultMarket.uppercase().takeIf { it in setOf("BE", "DE", "FR", "NL", "LU", "ES") } ?: "BE"
        _profile.value = _profile.value.copy(
            displayName = displayName.trim().ifBlank { "Acheteur Pro" }.take(120),
            defaultMarket = market,
            targetMarginPercent = targetMarginPercent.coerceIn(0.0, 100.0),
            updatedAt = nowTs()
        )
    }

    override suspend fun saveAnalyzedVehicleBundle(
        vehicle: Vehicle,
        rawListingText: String?,
        sourceFormat: ListingSourceFormat,
        extractionMode: String,
        initialFlags: Set<String>
    ): Result<String> = runCatchingMutation {
        val vehicleId = newId()
        val now = nowTs()
        val checks = AntiScamRadarEngine.standardChecklist.map { tpl ->
            VehicleCheck(
                id = "${vehicleId}_${tpl.key}",
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                checkKey = tpl.key,
                label = tpl.label,
                completed = false,
                createdAt = now,
                updatedAt = now
            )
        }
        val eval = AntiScamRadarEngine.evaluate(initialFlags, checks)
        val savedVehicle = vehicle.copy(
            id = vehicleId,
            userId = LOCAL_UID,
            riskScore = eval.vigilanceScore,
            riskLevel = eval.riskLevel.name,
            createdAt = now,
            updatedAt = now
        )

        _vehicles.value = listOf(savedVehicle) + _vehicles.value
        _vehicleChecks.value = _vehicleChecks.value + checks
        _riskAssessments.value = listOf(
            RiskAssessment(
                id = vehicleId,
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                vigilanceScore = eval.vigilanceScore,
                riskLevel = eval.riskLevel.name,
                recommendation = eval.recommendation.name,
                detectedFlags = eval.detectedFlags,
                triggeredMotifs = eval.triggeredMotifs,
                pendingVerifications = eval.pendingVerifications,
                createdAt = now,
                updatedAt = now
            )
        ) + _riskAssessments.value

        if (!rawListingText.isNullOrBlank()) {
            _listings.value = listOf(
                Listing(
                    id = newId(),
                    userId = LOCAL_UID,
                    vehicleId = vehicleId,
                    sourcePlatform = vehicle.sourcePlatform.ifBlank { "Annonce" },
                    sourceFormat = sourceFormat.name,
                    rawContent = rawListingText.take(20000),
                    extractionMode = extractionMode,
                    createdAt = now,
                    updatedAt = now
                )
            ) + _listings.value
        }

        val severity = if (eval.vigilanceScore < 50) NotificationSeverity.CRITICAL else NotificationSeverity.INFO
        _notifications.value = listOf(
            NotificationItem(
                id = newId(),
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                severity = severity.name,
                title = "Analyse enregistrée : ${savedVehicle.displayTitle}",
                message = "Score de vigilance ${eval.vigilanceScore}/100 (${eval.recommendation.label}).",
                readFlag = false,
                createdAt = now,
                updatedAt = now
            )
        ) + _notifications.value

        vehicleId
    }

    override suspend fun updateVehicleFields(vehicleId: String, updates: Map<String, Any>): Result<Unit> =
        runCatchingMutation {
            val now = nowTs()
            _vehicles.value = _vehicles.value.map { v ->
                if (v.id != vehicleId) return@map v
                v.copy(
                    askingPrice = (updates["askingPrice"] as? Number)?.toDouble() ?: v.askingPrice,
                    negotiatedPrice = (updates["negotiatedPrice"] as? Number)?.toDouble() ?: v.negotiatedPrice,
                    offeredPrice = (updates["offeredPrice"] as? Number)?.toDouble() ?: v.offeredPrice,
                    finalPurchasePrice = (updates["finalPurchasePrice"] as? Number)?.toDouble() ?: v.finalPurchasePrice,
                    salePrice = (updates["salePrice"] as? Number)?.toDouble() ?: v.salePrice,
                    resalePrudent = (updates["resalePrudent"] as? Number)?.toDouble() ?: v.resalePrudent,
                    resaleRealistic = (updates["resaleRealistic"] as? Number)?.toDouble() ?: v.resaleRealistic,
                    resaleAmbitious = (updates["resaleAmbitious"] as? Number)?.toDouble() ?: v.resaleAmbitious,
                    travelCost = (updates["travelCost"] as? Number)?.toDouble() ?: v.travelCost,
                    transportCost = (updates["transportCost"] as? Number)?.toDouble() ?: v.transportCost,
                    registrationCost = (updates["registrationCost"] as? Number)?.toDouble() ?: v.registrationCost,
                    inspectionCost = (updates["inspectionCost"] as? Number)?.toDouble() ?: v.inspectionCost,
                    carPassCost = (updates["carPassCost"] as? Number)?.toDouble() ?: v.carPassCost,
                    repairCost = (updates["repairCost"] as? Number)?.toDouble() ?: v.repairCost,
                    cleaningCost = (updates["cleaningCost"] as? Number)?.toDouble() ?: v.cleaningCost,
                    adminCost = (updates["adminCost"] as? Number)?.toDouble() ?: v.adminCost,
                    sellingFees = (updates["sellingFees"] as? Number)?.toDouble() ?: v.sellingFees,
                    otherCost = (updates["otherCost"] as? Number)?.toDouble() ?: v.otherCost,
                    crmStatus = (updates["crmStatus"] as? String) ?: v.crmStatus,
                    riskScore = (updates["riskScore"] as? Number)?.toInt() ?: v.riskScore,
                    riskLevel = (updates["riskLevel"] as? String) ?: v.riskLevel,
                    vin = (updates["vin"] as? String) ?: v.vin,
                    euroStandard = (updates["euroStandard"] as? String) ?: v.euroStandard,
                    imageUrl = (updates["imageUrl"] as? String) ?: v.imageUrl,
                    sellerPhone = (updates["sellerPhone"] as? String) ?: v.sellerPhone,
                    sellerName = (updates["sellerName"] as? String) ?: v.sellerName,
                    reminderText = (updates["reminderText"] as? String) ?: v.reminderText,
                    updatedAt = now
                )
            }
        }

    override suspend fun deleteVehicle(vehicleId: String): Result<Unit> = runCatchingMutation {
        _vehicles.value = _vehicles.value.filterNot { it.id == vehicleId }
        _comparables.value = _comparables.value.filterNot { it.vehicleId == vehicleId }
        _riskAssessments.value = _riskAssessments.value.filterNot { it.vehicleId == vehicleId }
        _vehicleChecks.value = _vehicleChecks.value.filterNot { it.vehicleId == vehicleId }
        _expenses.value = _expenses.value.filterNot { it.vehicleId == vehicleId }
        _transactions.value = _transactions.value.filterNot { it.vehicleId == vehicleId }
        _documents.value = _documents.value.filterNot { it.vehicleId == vehicleId }
        _notes.value = _notes.value.filterNot { it.vehicleId == vehicleId }
        // The raw ad text holds the seller's name and phone: it must not outlive the dossier.
        _listings.value = _listings.value.filterNot { it.vehicleId == vehicleId }
        _notifications.value = _notifications.value.filterNot { it.vehicleId == vehicleId }
    }

    override suspend fun addComparable(comparable: MarketComparable): Result<Unit> = runCatchingMutation {
        val now = nowTs()
        _comparables.value = listOf(
            comparable.copy(id = newId(), userId = LOCAL_UID, createdAt = now, updatedAt = now)
        ) + _comparables.value
    }

    override suspend fun importComparables(comparables: List<MarketComparable>): Result<Int> =
        runCatchingMutation {
            val now = nowTs()
            val added = comparables.take(50).map {
                it.copy(id = newId(), userId = LOCAL_UID, createdAt = now, updatedAt = now)
            }
            _comparables.value = added + _comparables.value
            added.size
        }

    override suspend fun deleteComparable(comparableId: String): Result<Unit> = runCatchingMutation {
        _comparables.value = _comparables.value.filterNot { it.id == comparableId }
    }

    override suspend fun saveRiskEvaluation(vehicleId: String, evaluation: VigilanceEvaluation): Result<Unit> =
        runCatchingMutation {
            val now = nowTs()
            val updatedItem = RiskAssessment(
                id = vehicleId,
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                vigilanceScore = evaluation.vigilanceScore,
                riskLevel = evaluation.riskLevel.name,
                recommendation = evaluation.recommendation.name,
                detectedFlags = evaluation.detectedFlags,
                triggeredMotifs = evaluation.triggeredMotifs,
                pendingVerifications = evaluation.pendingVerifications,
                createdAt = now,
                updatedAt = now
            )
            val others = _riskAssessments.value.filterNot { it.vehicleId == vehicleId }
            _riskAssessments.value = listOf(updatedItem) + others
            _vehicles.value = _vehicles.value.map {
                if (it.id == vehicleId) {
                    it.copy(riskScore = evaluation.vigilanceScore, riskLevel = evaluation.riskLevel.name, updatedAt = now)
                } else it
            }
        }

    override suspend fun toggleVehicleCheck(
        vehicleId: String,
        checkKey: String,
        label: String,
        newCompleted: Boolean
    ): Result<Unit> = runCatchingMutation {
        val now = nowTs()
        val id = "${vehicleId}_$checkKey"
        val exists = _vehicleChecks.value.any { it.vehicleId == vehicleId && it.checkKey == checkKey }
        _vehicleChecks.value = if (exists) {
            _vehicleChecks.value.map {
                if (it.vehicleId == vehicleId && it.checkKey == checkKey) {
                    it.copy(completed = newCompleted, updatedAt = now)
                } else it
            }
        } else {
            _vehicleChecks.value + VehicleCheck(
                id = id,
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                checkKey = checkKey,
                label = label,
                completed = newCompleted,
                createdAt = now,
                updatedAt = now
            )
        }
    }

    override suspend fun addExpense(
        vehicleId: String,
        category: String,
        label: String,
        amount: Double,
        country: String
    ): Result<Unit> = runCatchingMutation {
        val now = nowTs()
        _expenses.value = listOf(
            Expense(
                id = newId(),
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                category = category.ifBlank { "AUTRE" },
                label = label.ifBlank { "Dépense" },
                amount = amount.coerceAtLeast(0.0),
                country = country,
                createdAt = now,
                updatedAt = now
            )
        ) + _expenses.value
    }

    override suspend fun addTransaction(
        vehicleId: String,
        txType: TransactionType,
        amount: Double,
        counterparty: String,
        reference: String
    ): Result<Unit> = runCatchingMutation {
        val now = nowTs()
        _transactions.value = listOf(
            Transaction(
                id = newId(),
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                txType = txType.name,
                amount = amount.coerceAtLeast(0.0),
                counterparty = counterparty,
                reference = reference,
                createdAt = now,
                updatedAt = now
            )
        ) + _transactions.value
    }

    override suspend fun addDocument(
        vehicleId: String,
        docType: DocumentType,
        title: String,
        uriString: String,
        mimeType: String
    ): Result<Unit> = runCatchingMutation {
        val now = nowTs()
        _documents.value = listOf(
            DocumentItem(
                id = newId(),
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                docType = docType.name,
                title = title.ifBlank { "Pièce jointe" },
                uriString = uriString,
                mimeType = mimeType,
                createdAt = now,
                updatedAt = now
            )
        ) + _documents.value
    }

    override suspend fun addNote(
        vehicleId: String,
        noteType: NoteType,
        content: String
    ): Result<Unit> = runCatchingMutation {
        require(content.isNotBlank()) { "Le contenu de la note ne peut pas être vide." }
        val now = nowTs()
        _notes.value = listOf(
            Note(
                id = newId(),
                userId = LOCAL_UID,
                vehicleId = vehicleId,
                noteType = noteType.name,
                content = content.trim().take(4000),
                createdAt = now,
                updatedAt = now
            )
        ) + _notes.value
    }

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> = runCatchingMutation {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(readFlag = true, updatedAt = nowTs()) else it
        }
    }

    override suspend fun updateCrmStatus(vehicle: Vehicle, newStatus: CrmStatus): Result<Unit> =
        runCatchingMutation {
            val now = nowTs()
            _vehicles.value = _vehicles.value.map {
                if (it.id == vehicle.id) it.copy(crmStatus = newStatus.name, updatedAt = now) else it
            }
            _notifications.value = listOf(
                NotificationItem(
                    id = newId(),
                    userId = LOCAL_UID,
                    vehicleId = vehicle.id,
                    severity = NotificationSeverity.INFO.name,
                    title = "Statut CRM mis à jour",
                    message = "${vehicle.displayTitle} → ${newStatus.label}",
                    readFlag = false,
                    createdAt = now,
                    updatedAt = now
                )
            ) + _notifications.value
        }

    override fun buildBackupJson(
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
    ): String = AutoFlipBackupWriter.build(
        profile ?: _profile.value,
        vehicles,
        listings,
        comparables,
        riskAssessments,
        vehicleChecks,
        expenses,
        transactions,
        documents,
        notes,
        notifications
    )

    private suspend inline fun <T> runCatchingMutation(crossinline block: () -> T): Result<T> {
        return try {
            val result = mutex.withLock {
                val out = block()
                saveToDisk()
                out
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Local persistence mutation failed", e)
            Result.failure(e)
        }
    }

    private suspend fun saveToDisk() = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject().apply {
                put("profile", JSONObject().apply {
                    put("displayName", _profile.value.displayName)
                    put("defaultMarket", _profile.value.defaultMarket)
                    put("targetMarginPercent", _profile.value.targetMarginPercent)
                })
                put("vehicles", JSONArray().apply { _vehicles.value.forEach { put(vehicleToJson(it)) } })
                put("comparables", JSONArray().apply {
                    _comparables.value.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            putTimestamps(c.createdAt, c.updatedAt)
                            put("vehicleId", c.vehicleId)
                            put("market", c.market)
                            put("title", c.title)
                            put("year", c.year)
                            put("mileageKm", c.mileageKm)
                            put("price", c.price)
                            put("sourceName", c.sourceName)
                            put("sourceUrl", c.sourceUrl)
                            put("region", c.region)
                            put("importedDate", c.importedDate)
                            put("conditionNote", c.conditionNote)
                        })
                    }
                })
                put("riskAssessments", JSONArray().apply {
                    _riskAssessments.value.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            putTimestamps(r.createdAt, r.updatedAt)
                            put("vehicleId", r.vehicleId)
                            put("vigilanceScore", r.vigilanceScore)
                            put("riskLevel", r.riskLevel)
                            put("recommendation", r.recommendation)
                            put("detectedFlags", JSONArray(r.detectedFlags))
                            put("triggeredMotifs", JSONArray(r.triggeredMotifs))
                            put("pendingVerifications", JSONArray(r.pendingVerifications))
                        })
                    }
                })
                put("vehicleChecks", JSONArray().apply {
                    _vehicleChecks.value.forEach { ch ->
                        put(JSONObject().apply {
                            put("id", ch.id)
                            put("vehicleId", ch.vehicleId)
                            put("checkKey", ch.checkKey)
                            put("label", ch.label)
                            put("completed", ch.completed)
                            put("detailNote", ch.detailNote)
                        })
                    }
                })
                put("expenses", JSONArray().apply {
                    _expenses.value.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            putTimestamps(e.createdAt, e.updatedAt)
                            put("vehicleId", e.vehicleId)
                            put("category", e.category)
                            put("label", e.label)
                            put("amount", e.amount)
                            put("country", e.country)
                        })
                    }
                })
                put("transactions", JSONArray().apply {
                    _transactions.value.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            putTimestamps(t.createdAt, t.updatedAt)
                            put("vehicleId", t.vehicleId)
                            put("txType", t.txType)
                            put("amount", t.amount)
                            put("counterparty", t.counterparty)
                            put("reference", t.reference)
                        })
                    }
                })
                put("documents", JSONArray().apply {
                    _documents.value.forEach { d ->
                        put(JSONObject().apply {
                            put("id", d.id)
                            putTimestamps(d.createdAt, d.updatedAt)
                            put("vehicleId", d.vehicleId)
                            put("docType", d.docType)
                            put("title", d.title)
                            put("uriString", d.uriString)
                            put("mimeType", d.mimeType)
                        })
                    }
                })
                put("notes", JSONArray().apply {
                    _notes.value.forEach { n ->
                        put(JSONObject().apply {
                            put("id", n.id)
                            putTimestamps(n.createdAt, n.updatedAt)
                            put("vehicleId", n.vehicleId)
                            put("noteType", n.noteType)
                            put("content", n.content)
                        })
                    }
                })
                put("listings", JSONArray().apply {
                    _listings.value.forEach { l ->
                        put(JSONObject().apply {
                            put("id", l.id)
                            putTimestamps(l.createdAt, l.updatedAt)
                            put("vehicleId", l.vehicleId)
                            put("sourcePlatform", l.sourcePlatform)
                            put("sourceFormat", l.sourceFormat)
                            put("rawContent", l.rawContent)
                            put("extractionMode", l.extractionMode)
                        })
                    }
                })
                put("notifications", JSONArray().apply {
                    _notifications.value.take(200).forEach { n ->
                        put(JSONObject().apply {
                            put("id", n.id)
                            putTimestamps(n.createdAt, n.updatedAt)
                            put("vehicleId", n.vehicleId)
                            put("severity", n.severity)
                            put("title", n.title)
                            put("message", n.message)
                            put("readFlag", n.readFlag)
                        })
                    }
                })
            }
            val tmp = File(storageFile.parentFile, "$LOCAL_DB_FILE.tmp")
            // AES-256-GCM, Keystore key: VIN, seller phones, prices and margins never sit in clear on disk.
            tmp.writeText(LocalCrypto.encrypt(root.toString()))
            if (!tmp.renameTo(storageFile)) {
                tmp.copyTo(storageFile, overwrite = true)
                tmp.delete()
            }
        }.onFailure {
            Log.w(TAG, "Could not persist local state", it)
        }.getOrThrow() // A full disk must surface as a failed mutation, not as a silent success.
    }

    private fun loadFromDisk() {
        if (!storageFile.exists()) return
        runCatching {
            val stored = storageFile.readText()
            val root = JSONObject(LocalCrypto.decrypt(stored))
            if (!LocalCrypto.isEncrypted(stored)) {
                // Old clear-text file from an earlier version: rewrite it encrypted right away.
                val sealed = LocalCrypto.encrypt(stored)
                if (LocalCrypto.isEncrypted(sealed)) {
                    val tmp = File(storageFile.parentFile, "$LOCAL_DB_FILE.tmp")
                    tmp.writeText(sealed)
                    if (!tmp.renameTo(storageFile)) {
                        tmp.copyTo(storageFile, overwrite = true)
                        tmp.delete()
                    }
                }
            }
            root.optJSONObject("profile")?.let { p ->
                _profile.value = _profile.value.copy(
                    displayName = p.optString("displayName", _profile.value.displayName),
                    defaultMarket = p.optString("defaultMarket", "BE"),
                    targetMarginPercent = p.optDouble("targetMarginPercent", 15.0)
                )
            }
            root.optJSONArray("vehicles")?.let { arr ->
                _vehicles.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let(::vehicleFromJson)
                }
            }
            root.optJSONArray("comparables")?.let { arr ->
                _comparables.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        MarketComparable(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            market = o.optString("market", "BE"),
                            title = o.optString("title"),
                            year = o.optInt("year", 2020),
                            mileageKm = o.optInt("mileageKm", 0),
                            price = o.optDouble("price", 0.0),
                            sourceName = o.optString("sourceName"),
                            sourceUrl = o.optString("sourceUrl"),
                            region = o.optString("region"),
                            importedDate = o.optString("importedDate"),
                            conditionNote = o.optString("conditionNote")
                        )
                    }
                }
            }
            root.optJSONArray("riskAssessments")?.let { arr ->
                _riskAssessments.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        RiskAssessment(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            vigilanceScore = o.optInt("vigilanceScore", 75),
                            riskLevel = o.optString("riskLevel", "MODERATE"),
                            recommendation = o.optString("recommendation", "VERIFY"),
                            detectedFlags = jsonStringList(o.optJSONArray("detectedFlags")),
                            triggeredMotifs = jsonStringList(o.optJSONArray("triggeredMotifs")),
                            pendingVerifications = jsonStringList(o.optJSONArray("pendingVerifications"))
                        )
                    }
                }
            }
            root.optJSONArray("vehicleChecks")?.let { arr ->
                _vehicleChecks.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        VehicleCheck(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            checkKey = o.optString("checkKey"),
                            label = o.optString("label"),
                            completed = o.optBoolean("completed", false),
                            detailNote = o.optString("detailNote")
                        )
                    }
                }
            }
            root.optJSONArray("expenses")?.let { arr ->
                _expenses.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        Expense(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            category = o.optString("category"),
                            label = o.optString("label"),
                            amount = o.optDouble("amount", 0.0),
                            country = o.optString("country", "BE")
                        )
                    }
                }
            }
            root.optJSONArray("transactions")?.let { arr ->
                _transactions.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        Transaction(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            txType = o.optString("txType", "PURCHASE"),
                            amount = o.optDouble("amount", 0.0),
                            counterparty = o.optString("counterparty"),
                            reference = o.optString("reference")
                        )
                    }
                }
            }
            root.optJSONArray("documents")?.let { arr ->
                _documents.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        DocumentItem(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            docType = o.optString("docType", "DOCUMENT"),
                            title = o.optString("title"),
                            uriString = o.optString("uriString"),
                            mimeType = o.optString("mimeType")
                        )
                    }
                }
            }
            root.optJSONArray("notes")?.let { arr ->
                _notes.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        Note(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            noteType = o.optString("noteType", "NOTE"),
                            content = o.optString("content")
                        )
                    }
                }
            }
            root.optJSONArray("listings")?.let { arr ->
                _listings.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        Listing(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            sourcePlatform = o.optString("sourcePlatform"),
                            sourceFormat = o.optString("sourceFormat", "TEXT"),
                            rawContent = o.optString("rawContent"),
                            extractionMode = o.optString("extractionMode", "LOCAL")
                        )
                    }
                }
            }
            root.optJSONArray("notifications")?.let { arr ->
                _notifications.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { o ->
                        NotificationItem(
                            id = o.optString("id"),
                            createdAt = o.timestamp("createdAt"),
                            updatedAt = o.timestamp("updatedAt"),
                            userId = LOCAL_UID,
                            vehicleId = o.optString("vehicleId"),
                            severity = o.optString("severity", "INFO"),
                            title = o.optString("title"),
                            message = o.optString("message"),
                            readFlag = o.optBoolean("readFlag", false)
                        )
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed to read local DB, starting fresh", it)
        }
    }

    private fun jsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
    }

    private fun JSONObject.putTimestamps(createdAt: Timestamp?, updatedAt: Timestamp?) {
        createdAt?.let { put("createdAtMs", it.toDate().time) }
        updatedAt?.let { put("updatedAtMs", it.toDate().time) }
    }

    /** Older local files have no dates: they stay null rather than being reset to "now". */
    private fun JSONObject.timestamp(name: String): Timestamp? =
        optLong("${name}Ms", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }

    private fun safeDouble(value: Double): Double = if (value.isFinite()) value else 0.0

    private fun vehicleToJson(v: Vehicle): JSONObject = JSONObject().apply {
        put("id", v.id)
        putTimestamps(v.createdAt, v.updatedAt)
        put("brand", v.brand)
        put("model", v.model)
        put("version", v.version)
        put("year", v.year)
        put("mileageKm", v.mileageKm)
        put("engine", v.engine)
        put("fuel", v.fuel)
        put("powerHp", v.powerHp)
        put("gearbox", v.gearbox)
        put("euroStandard", v.euroStandard)
        put("originCountry", v.originCountry)
        put("location", v.location)
        put("sellerType", v.sellerType)
        put("askingPrice", safeDouble(v.askingPrice))
        put("negotiatedPrice", safeDouble(v.negotiatedPrice))
        v.offeredPrice?.takeIf { it.isFinite() }?.let { put("offeredPrice", it) }
        v.finalPurchasePrice?.takeIf { it.isFinite() }?.let { put("finalPurchasePrice", it) }
        v.salePrice?.takeIf { it.isFinite() }?.let { put("salePrice", it) }
        put("resalePrudent", safeDouble(v.resalePrudent))
        put("resaleRealistic", safeDouble(v.resaleRealistic))
        put("resaleAmbitious", safeDouble(v.resaleAmbitious))
        put("travelCost", safeDouble(v.travelCost))
        put("transportCost", safeDouble(v.transportCost))
        put("registrationCost", safeDouble(v.registrationCost))
        put("inspectionCost", safeDouble(v.inspectionCost))
        put("carPassCost", safeDouble(v.carPassCost))
        put("repairCost", safeDouble(v.repairCost))
        put("cleaningCost", safeDouble(v.cleaningCost))
        put("adminCost", safeDouble(v.adminCost))
        put("sellingFees", safeDouble(v.sellingFees))
        put("otherCost", safeDouble(v.otherCost))
        put("crmStatus", v.crmStatus)
        put("riskScore", v.riskScore)
        put("riskLevel", v.riskLevel)
        put("vin", v.vin)
        put("firstRegistration", v.firstRegistration)
        put("sourcePlatform", v.sourcePlatform)
        put("listingUrl", v.listingUrl)
        put("imageUrl", v.imageUrl)
        put("sellerPhone", v.sellerPhone)
        put("sellerName", v.sellerName)
        put("equipment", JSONArray(v.equipment))
        put("missingFields", JSONArray(v.missingFields))
        put("reminderText", v.reminderText)
    }

    private fun vehicleFromJson(o: JSONObject): Vehicle = Vehicle(
        id = o.optString("id"),
        createdAt = o.timestamp("createdAt"),
        updatedAt = o.timestamp("updatedAt"),
        userId = LOCAL_UID,
        brand = o.optString("brand"),
        model = o.optString("model"),
        version = o.optString("version"),
        year = o.optInt("year", 2020),
        mileageKm = o.optInt("mileageKm", 0),
        engine = o.optString("engine"),
        fuel = o.optString("fuel", "Essence"),
        powerHp = o.optInt("powerHp", 0),
        gearbox = o.optString("gearbox", "Manuelle"),
        euroStandard = o.optString("euroStandard", "Inconnue"),
        originCountry = o.optString("originCountry", "BE"),
        location = o.optString("location"),
        sellerType = o.optString("sellerType", "UNKNOWN"),
        askingPrice = o.optDouble("askingPrice", 0.0),
        negotiatedPrice = o.optDouble("negotiatedPrice", 0.0),
        offeredPrice = if (!o.isNull("offeredPrice")) o.optDouble("offeredPrice") else null,
        finalPurchasePrice = if (!o.isNull("finalPurchasePrice")) o.optDouble("finalPurchasePrice") else null,
        salePrice = if (!o.isNull("salePrice")) o.optDouble("salePrice") else null,
        resalePrudent = o.optDouble("resalePrudent", 0.0),
        resaleRealistic = o.optDouble("resaleRealistic", 0.0),
        resaleAmbitious = o.optDouble("resaleAmbitious", 0.0),
        travelCost = o.optDouble("travelCost", 0.0),
        transportCost = o.optDouble("transportCost", 0.0),
        registrationCost = o.optDouble("registrationCost", 0.0),
        inspectionCost = o.optDouble("inspectionCost", 0.0),
        carPassCost = o.optDouble("carPassCost", 0.0),
        repairCost = o.optDouble("repairCost", 0.0),
        cleaningCost = o.optDouble("cleaningCost", 0.0),
        adminCost = o.optDouble("adminCost", 0.0),
        sellingFees = o.optDouble("sellingFees", 0.0),
        otherCost = o.optDouble("otherCost", 0.0),
        crmStatus = o.optString("crmStatus", "TO_CONTACT"),
        riskScore = o.optInt("riskScore", 75),
        riskLevel = o.optString("riskLevel", "MODERATE"),
        vin = o.optString("vin"),
        firstRegistration = o.optString("firstRegistration"),
        sourcePlatform = o.optString("sourcePlatform", "Manuel"),
        listingUrl = o.optString("listingUrl"),
        imageUrl = o.optString("imageUrl"),
        sellerPhone = o.optString("sellerPhone"),
        sellerName = o.optString("sellerName"),
        equipment = jsonStringList(o.optJSONArray("equipment")),
        missingFields = jsonStringList(o.optJSONArray("missingFields")),
        reminderText = o.optString("reminderText")
    )
}
