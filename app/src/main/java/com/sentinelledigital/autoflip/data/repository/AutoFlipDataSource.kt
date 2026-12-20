package com.sentinelledigital.autoflip.data.repository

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
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.UserProfile
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import kotlinx.coroutines.flow.Flow

/**
 * Contrat de persistance du stock, du CRM et des réglages. Implémenté par le stockage local
 * JSON (sans compte) et par [AutoFlipRepository] (Firestore avec compte Google).
 */
interface AutoFlipDataSource {
    fun observeUserProfile(userId: String): Flow<UserProfile?>
    fun observeVehicles(userId: String): Flow<List<Vehicle>>
    fun observeListings(userId: String): Flow<List<Listing>>
    fun observeComparables(userId: String): Flow<List<MarketComparable>>
    fun observeRiskAssessments(userId: String): Flow<List<RiskAssessment>>
    fun observeVehicleChecks(userId: String): Flow<List<VehicleCheck>>
    fun observeExpenses(userId: String): Flow<List<Expense>>
    fun observeTransactions(userId: String): Flow<List<Transaction>>
    fun observeDocuments(userId: String): Flow<List<DocumentItem>>
    fun observeNotes(userId: String): Flow<List<Note>>
    fun observeNotifications(userId: String): Flow<List<NotificationItem>>

    suspend fun updateUserSettings(
        displayName: String,
        defaultMarket: String,
        targetMarginPercent: Double
    ): Result<Unit>

    suspend fun saveAnalyzedVehicleBundle(
        vehicle: Vehicle,
        rawListingText: String?,
        sourceFormat: ListingSourceFormat,
        extractionMode: String,
        initialFlags: Set<String>
    ): Result<String>

    suspend fun updateVehicleFields(vehicleId: String, updates: Map<String, Any>): Result<Unit>
    suspend fun deleteVehicle(vehicleId: String): Result<Unit>

    suspend fun addComparable(comparable: MarketComparable): Result<Unit>
    suspend fun importComparables(comparables: List<MarketComparable>): Result<Int>
    suspend fun deleteComparable(comparableId: String): Result<Unit>

    suspend fun saveRiskEvaluation(vehicleId: String, evaluation: VigilanceEvaluation): Result<Unit>
    suspend fun toggleVehicleCheck(
        vehicleId: String,
        checkKey: String,
        label: String,
        newCompleted: Boolean
    ): Result<Unit>

    suspend fun addExpense(
        vehicleId: String,
        category: String,
        label: String,
        amount: Double,
        country: String
    ): Result<Unit>

    suspend fun addTransaction(
        vehicleId: String,
        txType: TransactionType,
        amount: Double,
        counterparty: String,
        reference: String
    ): Result<Unit>

    suspend fun addDocument(
        vehicleId: String,
        docType: DocumentType,
        title: String,
        uriString: String,
        mimeType: String
    ): Result<Unit>

    suspend fun addNote(
        vehicleId: String,
        noteType: NoteType,
        content: String
    ): Result<Unit>

    suspend fun markNotificationRead(notificationId: String): Result<Unit>
    suspend fun updateCrmStatus(vehicle: Vehicle, newStatus: CrmStatus): Result<Unit>

    fun buildBackupJson(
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
    ): String
}
