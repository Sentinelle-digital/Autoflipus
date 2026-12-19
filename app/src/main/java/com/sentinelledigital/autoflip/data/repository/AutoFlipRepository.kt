package com.sentinelledigital.autoflip.data.repository

import android.content.Context
import com.sentinelledigital.autoflip.R
import com.sentinelledigital.autoflip.data.firebase.OperationType
import com.sentinelledigital.autoflip.data.firebase.handleFirestoreError
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.VigilanceEvaluation
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Listing
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.MarketCountry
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class AutoFlipRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : AutoFlipDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion Google requise pour accéder aux données.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeUserCollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val path = "users/$userId/$collectionName"
        emitAll(
            userDoc(userId).collection(collectionName)
                .snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeVehicles(userId: String): Flow<List<Vehicle>> =
        observeUserCollection(userId, "vehicles", Vehicle::class.java)

    override fun observeListings(userId: String): Flow<List<Listing>> =
        observeUserCollection(userId, "listings", Listing::class.java)

    override fun observeComparables(userId: String): Flow<List<MarketComparable>> =
        observeUserCollection(userId, "marketComparables", MarketComparable::class.java)

    override fun observeRiskAssessments(userId: String): Flow<List<RiskAssessment>> =
        observeUserCollection(userId, "riskAssessments", RiskAssessment::class.java)

    override fun observeVehicleChecks(userId: String): Flow<List<VehicleCheck>> =
        observeUserCollection(userId, "vehicleChecks", VehicleCheck::class.java)

    override fun observeExpenses(userId: String): Flow<List<Expense>> =
        observeUserCollection(userId, "expenses", Expense::class.java)

    override fun observeTransactions(userId: String): Flow<List<Transaction>> =
        observeUserCollection(userId, "transactions", Transaction::class.java)

    override fun observeDocuments(userId: String): Flow<List<DocumentItem>> =
        observeUserCollection(userId, "documents", DocumentItem::class.java)

    override fun observeNotes(userId: String): Flow<List<Note>> =
        observeUserCollection(userId, "notes", Note::class.java)

    override fun observeNotifications(userId: String): Flow<List<NotificationItem>> =
        observeUserCollection(userId, "notifications", NotificationItem::class.java)

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val displayName = user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Acheteur Pro"
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.take(120),
                    "email" to (user.email ?: "").take(160),
                    "defaultMarket" to "BE",
                    "targetMarginPercent" to 15.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != "" }
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateUserSettings(
        displayName: String,
        defaultMarket: String,
        targetMarginPercent: Double
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val market = defaultMarket.uppercase().takeIf { it in MarketCountry.SUPPORTED_CODES } ?: "BE"
            val name = displayName.trim().ifBlank { "Acheteur Pro" }.take(120)
            val margin = targetMarginPercent.coerceIn(0.0, 100.0)
            userDoc(uid).update(
                mapOf(
                    "displayName" to name,
                    "defaultMarket" to market,
                    "targetMarginPercent" to margin,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveAnalyzedVehicleBundle(
        vehicle: Vehicle,
        rawListingText: String?,
        sourceFormat: ListingSourceFormat,
        extractionMode: String,
        initialFlags: Set<String>
    ): Result<String> {
        var path = "users/unknown/vehicles"
        return try {
            val uid = requireUserId()
            val vehicleRef = userDoc(uid).collection("vehicles").document()
            val vehicleId = vehicleRef.id
            path = vehicleRef.path

            val initialChecks = AntiScamRadarEngine.standardChecklist.map { tpl ->
                VehicleCheck(
                    userId = uid,
                    vehicleId = vehicleId,
                    checkKey = tpl.key,
                    label = tpl.label,
                    completed = false
                )
            }
            val eval = AntiScamRadarEngine.evaluate(initialFlags, initialChecks)
            val preparedVehicle = vehicle.copy(
                riskScore = eval.vigilanceScore,
                riskLevel = eval.riskLevel.name
            )

            val batch = db.batch()
            batch.set(vehicleRef, preparedVehicle.toCreateMap(uid))

            if (!rawListingText.isNullOrBlank()) {
                val listingRef = userDoc(uid).collection("listings").document()
                batch.set(
                    listingRef,
                    mapOf(
                        "userId" to uid,
                        "vehicleId" to vehicleId,
                        "sourcePlatform" to vehicle.sourcePlatform.ifBlank { "Annonce" }.take(80),
                        "sourceFormat" to sourceFormat.name,
                        "rawContent" to rawListingText.take(20000),
                        "extractionMode" to extractionMode.take(40),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val riskRef = userDoc(uid).collection("riskAssessments").document(vehicleId)
            batch.set(
                riskRef,
                mapOf(
                    "userId" to uid,
                    "vehicleId" to vehicleId,
                    "vigilanceScore" to eval.vigilanceScore,
                    "riskLevel" to eval.riskLevel.name,
                    "recommendation" to eval.recommendation.name,
                    "detectedFlags" to eval.detectedFlags.take(30),
                    "triggeredMotifs" to eval.triggeredMotifs.take(30),
                    "pendingVerifications" to eval.pendingVerifications.take(30),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            AntiScamRadarEngine.standardChecklist.forEach { tpl ->
                val checkRef = userDoc(uid).collection("vehicleChecks").document("${vehicleId}_${tpl.key}")
                batch.set(
                    checkRef,
                    mapOf(
                        "userId" to uid,
                        "vehicleId" to vehicleId,
                        "checkKey" to tpl.key,
                        "label" to tpl.label,
                        "completed" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val notifRef = userDoc(uid).collection("notifications").document()
            val severity = if (eval.vigilanceScore < 50) NotificationSeverity.CRITICAL else NotificationSeverity.INFO
            batch.set(
                notifRef,
                mapOf(
                    "userId" to uid,
                    "vehicleId" to vehicleId,
                    "severity" to severity.name,
                    "title" to "Analyse enregistrée : ${preparedVehicle.displayTitle}".take(140),
                    "message" to "Score de vigilance ${eval.vigilanceScore}/100 (${eval.recommendation.label}).".take(600),
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(vehicleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateVehicleFields(vehicleId: String, updates: Map<String, Any>): Result<Unit> {
        var path = "users/unknown/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            require(vehicleId.isNotBlank())
            val docRef = userDoc(uid).collection("vehicles").document(vehicleId)
            path = docRef.path
            val safeUpdates = updates.toMutableMap().apply {
                remove("id")
                remove("userId")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        var path = "users/unknown/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("vehicles").document(vehicleId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun addComparable(comparable: MarketComparable): Result<Unit> {
        var path = "users/unknown/marketComparables"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("marketComparables").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "vehicleId" to comparable.vehicleId.take(128),
                "market" to (comparable.market.uppercase().takeIf { it in MarketCountry.SUPPORTED_CODES } ?: "BE"),
                "title" to comparable.title.ifBlank { "Comparable" }.take(160),
                "year" to comparable.year.coerceIn(1950, 2035),
                "mileageKm" to comparable.mileageKm.coerceIn(0, 2_000_000),
                "price" to comparable.price.coerceAtLeast(0.0),
                "sourceName" to comparable.sourceName.ifBlank { "Import utilisateur" }.take(100),
                "sourceUrl" to comparable.sourceUrl.take(500).ifBlank { null },
                "region" to comparable.region.take(100).ifBlank { null },
                "conditionNote" to comparable.conditionNote.take(240).ifBlank { null },
                "importedDate" to comparable.importedDate.ifBlank { "2026-12-13" }.take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun importComparables(comparables: List<MarketComparable>): Result<Int> {
        var path = "users/unknown/marketComparables"
        return try {
            val uid = requireUserId()
            if (comparables.isEmpty()) return Result.success(0)
            val batch = db.batch()
            comparables.take(50).forEach { comparable ->
                val ref = userDoc(uid).collection("marketComparables").document()
                path = ref.path
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "vehicleId" to comparable.vehicleId.take(128),
                    "market" to (comparable.market.uppercase().takeIf { it in MarketCountry.SUPPORTED_CODES } ?: "BE"),
                    "title" to comparable.title.ifBlank { "Comparable" }.take(160),
                    "year" to comparable.year.coerceIn(1950, 2035),
                    "mileageKm" to comparable.mileageKm.coerceIn(0, 2_000_000),
                    "price" to comparable.price.coerceAtLeast(0.0),
                    "sourceName" to comparable.sourceName.ifBlank { "Import utilisateur" }.take(100),
                    "sourceUrl" to comparable.sourceUrl.take(500).ifBlank { null },
                    "region" to comparable.region.take(100).ifBlank { null },
                    "conditionNote" to comparable.conditionNote.take(240).ifBlank { null },
                    "importedDate" to comparable.importedDate.ifBlank { "2026-12-13" }.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                @Suppress("UNCHECKED_CAST")
                batch.set(ref, payload.filterValues { it != null } as Map<String, Any>)
            }
            batch.commit().await()
            Result.success(comparables.size.coerceAtMost(50))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteComparable(comparableId: String): Result<Unit> {
        var path = "users/unknown/marketComparables/$comparableId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("marketComparables").document(comparableId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveRiskEvaluation(vehicleId: String, evaluation: VigilanceEvaluation): Result<Unit> {
        var path = "users/unknown/riskAssessments/$vehicleId"
        return try {
            val uid = requireUserId()
            val riskRef = userDoc(uid).collection("riskAssessments").document(vehicleId)
            path = riskRef.path
            val existingSnap = riskRef.get().await()
            val batch = db.batch()
            if (existingSnap.exists()) {
                batch.update(
                    riskRef,
                    mapOf(
                        "vigilanceScore" to evaluation.vigilanceScore,
                        "riskLevel" to evaluation.riskLevel.name,
                        "recommendation" to evaluation.recommendation.name,
                        "detectedFlags" to evaluation.detectedFlags.take(30),
                        "triggeredMotifs" to evaluation.triggeredMotifs.take(30),
                        "pendingVerifications" to evaluation.pendingVerifications.take(30),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    riskRef,
                    mapOf(
                        "userId" to uid,
                        "vehicleId" to vehicleId,
                        "vigilanceScore" to evaluation.vigilanceScore,
                        "riskLevel" to evaluation.riskLevel.name,
                        "recommendation" to evaluation.recommendation.name,
                        "detectedFlags" to evaluation.detectedFlags.take(30),
                        "triggeredMotifs" to evaluation.triggeredMotifs.take(30),
                        "pendingVerifications" to evaluation.pendingVerifications.take(30),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val vehRef = userDoc(uid).collection("vehicles").document(vehicleId)
            batch.update(
                vehRef,
                mapOf(
                    "riskScore" to evaluation.vigilanceScore,
                    "riskLevel" to evaluation.riskLevel.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleVehicleCheck(
        vehicleId: String,
        checkKey: String,
        label: String,
        newCompleted: Boolean
    ): Result<Unit> {
        val docId = "${vehicleId}_$checkKey"
        var path = "users/unknown/vehicleChecks/$docId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("vehicleChecks").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "completed" to newCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "vehicleId" to vehicleId,
                        "checkKey" to checkKey.take(60),
                        "label" to label.take(160),
                        "completed" to newCompleted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun addExpense(
        vehicleId: String,
        category: String,
        label: String,
        amount: Double,
        country: String
    ): Result<Unit> {
        var path = "users/unknown/expenses"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("expenses").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "vehicleId" to vehicleId,
                    "category" to category.ifBlank { "AUTRE" }.take(60),
                    "label" to label.ifBlank { "Dépense" }.take(160),
                    "amount" to amount.coerceAtLeast(0.0),
                    "country" to country.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addTransaction(
        vehicleId: String,
        txType: TransactionType,
        amount: Double,
        counterparty: String,
        reference: String
    ): Result<Unit> {
        var path = "users/unknown/transactions"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("transactions").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "vehicleId" to vehicleId,
                "txType" to txType.name,
                "amount" to amount.coerceAtLeast(0.0),
                "counterparty" to counterparty.take(120).ifBlank { null },
                "reference" to reference.take(120).ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addDocument(
        vehicleId: String,
        docType: DocumentType,
        title: String,
        uriString: String,
        mimeType: String
    ): Result<Unit> {
        var path = "users/unknown/documents"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("documents").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "vehicleId" to vehicleId,
                "docType" to docType.name,
                "title" to title.ifBlank { "Pièce jointe" }.take(160),
                "uriString" to uriString.take(1000),
                "mimeType" to mimeType.take(100).ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            ref.set(payload.filterValues { it != null } as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addNote(
        vehicleId: String,
        noteType: NoteType,
        content: String
    ): Result<Unit> {
        var path = "users/unknown/notes"
        return try {
            val uid = requireUserId()
            require(content.isNotBlank()) { "Le contenu de la note ne peut pas être vide." }
            val ref = userDoc(uid).collection("notes").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "vehicleId" to vehicleId,
                    "noteType" to noteType.name,
                    "content" to content.trim().take(4000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var path = "users/unknown/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("notifications").document(notificationId)
            path = ref.path
            ref.update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateCrmStatus(vehicle: Vehicle, newStatus: CrmStatus): Result<Unit> {
        val res = updateVehicleFields(vehicle.id, mapOf("crmStatus" to newStatus.name))
        if (res.isSuccess) {
            val uid = auth.currentUser?.uid ?: return res
            try {
                userDoc(uid).collection("notifications").document().set(
                    mapOf(
                        "userId" to uid,
                        "vehicleId" to vehicle.id,
                        "severity" to NotificationSeverity.INFO.name,
                        "title" to "Statut CRM mis à jour".take(140),
                        "message" to "${vehicle.displayTitle} → ${newStatus.label}".take(600),
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                // Non-blocking audit log
            }
        }
        return res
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
        profile,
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
}
