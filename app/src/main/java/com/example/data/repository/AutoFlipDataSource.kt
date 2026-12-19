package com.example.data.repository

import com.example.domain.engine.VigilanceEvaluation
import com.example.domain.model.CrmStatus
import com.example.domain.model.DocumentItem
import com.example.domain.model.DocumentType
import com.example.domain.model.Expense
import com.example.domain.model.Listing
import com.example.domain.model.ListingSourceFormat
import com.example.domain.model.MarketComparable
import com.example.domain.model.Note
import com.example.domain.model.NoteType
import com.example.domain.model.NotificationItem
import com.example.domain.model.RiskAssessment
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import com.example.domain.model.UserProfile
import com.example.domain.model.Vehicle
import com.example.domain.model.VehicleCheck
import kotlinx.coroutines.flow.Flow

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
