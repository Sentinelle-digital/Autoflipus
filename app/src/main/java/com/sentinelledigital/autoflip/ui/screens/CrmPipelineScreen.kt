package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.security.SafeLinks

import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Text as AdvertText
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelledigital.autoflip.data.ai.BilingualNegotiationDraft
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Note
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.components.CrmStatusBadge
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.VehicleSelectorBar
import com.sentinelledigital.autoflip.ui.components.buildWhatsAppUri
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalMonoNumberStyle
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.sentinelledigital.autoflip.domain.engine.StockPortfolio
import com.sentinelledigital.autoflip.domain.engine.StockPortfolioEngine
import com.sentinelledigital.autoflip.domain.engine.StockStage
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import android.widget.Toast
import androidx.compose.material.icons.filled.Download
import com.sentinelledigital.autoflip.domain.engine.StockRegisterExporter

@Composable
fun CrmPipelineScreen(
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
    expenses: List<Expense>,
    transactions: List<Transaction>,
    documents: List<DocumentItem>,
    notes: List<Note>,
    negotiationDraftState: AiTaskState<BilingualNegotiationDraft>,
    onSelectVehicle: (String) -> Unit,
    onUpdateCrmStatus: (Vehicle, CrmStatus) -> Unit,
    onUpdateCrmFinancials: (String, Double?, Double?, Double?, String, String, String, String, String) -> Unit,
    onAddExpense: (String, String, String, Double, String) -> Unit,
    onAddTransaction: (String, TransactionType, Double, String, String) -> Unit,
    onAddDocument: (String, DocumentType, String, String, String) -> Unit,
    onAddNote: (String, NoteType, String) -> Unit,
    onGenerateNegotiation: (Vehicle, Double, String) -> Unit,
    onDeleteVehicle: (String) -> Unit,
    onGoToAnalyzer: () -> Unit,
    isDiscreetClientMode: Boolean = false,
    onOpenMarket: (String) -> Unit = {},
    onOpenRadar: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Light Kanban pipeline: four buckets that match how a pro reads his stock.
    val kanbanColumns = remember {
        listOf(
            "À contacter" to setOf(CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED),
            "En négociation" to setOf(CrmStatus.NEGOTIATING),
            "Acheté" to setOf(CrmStatus.PURCHASED, CrmStatus.IN_PREP, CrmStatus.FOR_SALE),
            "Archivé" to setOf(CrmStatus.SOLD, CrmStatus.ABANDONED)
        )
    }
    var kanbanFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(DossierTab.SUMMARY) }
    var showAllStatuses by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Vehicle?>(null) }
    val portfolio = remember(vehicles, expenses) { StockPortfolioEngine.summarize(vehicles, expenses) }
    val filteredVehicles = if (kanbanFilter == null) vehicles else vehicles.filter { it.statusEnum in kanbanColumns[kanbanFilter!!].second }
    // An explicit selection always wins over the stage filter: a vehicle that just moved to the
    // next stage, or one opened from another screen, must stay on screen.
    val selectedVehicle = vehicles.firstOrNull { it.id == selectedVehicleId }
        ?: filteredVehicles.firstOrNull()
        ?: vehicles.firstOrNull()
    // Keep the ViewModel selection in sync only when nothing valid is selected,
    // so the shared negotiation draft always belongs to the dossier on screen.
    LaunchedEffect(selectedVehicle?.id) {
        if (vehicles.none { it.id == selectedVehicleId }) selectedVehicle?.id?.let(onSelectVehicle)
    }
    val tabs = if (isDiscreetClientMode) listOf(DossierTab.SUMMARY, DossierTab.NOTES)
    // The messages are written by the AI.
    else DossierTab.entries.filter { BuildConfig.AI_ENABLED || it != DossierTab.NEGOTIATION }
    val fileScope = rememberCoroutineScope()
    val registerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            val snapshotVehicles = vehicles
            val snapshotExpenses = expenses
            fileScope.launch {
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                            it.write(StockRegisterExporter.toCsv(snapshotVehicles, snapshotExpenses))
                        } ?: error("Fichier inaccessible")
                    }
                }
                Toast.makeText(
                    context,
                    tr(if (written.isSuccess) "Stock exporté (${snapshotVehicles.size} véhicule(s))." else "Export impossible."),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    val activeTab = selectedTab.takeIf { it in tabs } ?: DossierTab.SUMMARY

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer ce dossier ?") },
            text = { Text("${target.displayTitle} et son suivi (frais, notes, documents) seront supprimés.") },
            confirmButton = {
                TextButton(onClick = { pendingDelete = null; onDeleteVehicle(target.id) }) { Text("Supprimer", color = AlertRed) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Annuler", color = TextSecondary) } },
            containerColor = TerminalCard
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader(title = "Ton stock", subtitle = "Du premier appel à la vente") }

        if (vehicles.isEmpty() || selectedVehicle == null) {
            item {
                EmptyTerminalState(
                    icon = Icons.Filled.DirectionsCar,
                    title = "Aucune voiture suivie",
                    subtitle = "Suis une annonce depuis Sourcing ou analyse-en une pour ouvrir un dossier.",
                    actionLabel = "Analyser une annonce",
                    onAction = onGoToAnalyzer
                )
            }
            return@LazyColumn
        }

        if (!isDiscreetClientMode) {
            item {
                PortfolioStrip(portfolio)
                TextButton(
                    onClick = { registerLauncher.launch("registre_stock_autoflip.csv") },
                    modifier = Modifier.testTag("export_stock_register")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = MarketCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Exporter mon stock (Excel/CSV)", color = MarketCyan)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    kanbanColumns.forEachIndexed { index, (label, statuses) ->
                        val count = vehicles.count { it.statusEnum in statuses }
                        val selected = kanbanFilter == index
                        Surface(
                            onClick = { kanbanFilter = if (kanbanFilter == index) null else index },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SignalOrangeContainer else TerminalCard,
                            border = BorderStroke(1.dp, if (selected) SignalOrange.copy(alpha = 0.5f) else TerminalBorder),
                            modifier = Modifier
                                .width(128.dp)
                                .testTag("stock_kanban_$index")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) SignalOrange else TextMuted)
                                    )
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) SignalOrange else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
                if (kanbanFilter != null) {
                    TextButton(
                        onClick = { kanbanFilter = null },
                        modifier = Modifier.testTag("stock_kanban_clear")
                    ) {
                        Text("Voir tout le stock (${vehicles.size})", color = TextSecondary)
                    }
                }
            }
        }

        item {
            VehicleSelectorBar(
                vehicles = filteredVehicles.ifEmpty { vehicles },
                selectedVehicleId = selectedVehicle.id,
                onSelect = onSelectVehicle
            )
        }

        val vExpenses = expenses.filter { it.vehicleId == selectedVehicle.id }
        val vTransactions = transactions.filter { it.vehicleId == selectedVehicle.id }
        val vDocs = documents.filter { it.vehicleId == selectedVehicle.id }
        val vNotes = notes.filter { it.vehicleId == selectedVehicle.id }
        val profitReport = ProfitabilityEngine.calculate(selectedVehicle, vExpenses)
        val realizedMargin = selectedVehicle.salePrice?.let { sale ->
            sale - profitReport.totalCost - profitReport.sellingFees
        }

        item {
            TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            selectedVehicle.displayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${selectedVehicle.year} • ${ProfitabilityEngine.formatEuroInt(selectedVehicle.mileageKm.toDouble())} km • ${selectedVehicle.originCountry}" +
                                selectedVehicle.location.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { pendingDelete = selectedVehicle }) {
                        Icon(Icons.Filled.Delete, contentDescription = tr("Supprimer véhicule"), tint = AlertRed.copy(alpha = 0.8f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CrmStatusBadge(status = selectedVehicle.statusEnum)
                    when {
                        isDiscreetClientMode -> StatusPill(
                            text = "Vue Client • Clé en main",
                            textColor = MarketCyan,
                            containerColor = com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
                        )
                        realizedMargin != null -> StatusPill(
                            text = "Réalisée : ${signedEuro(realizedMargin)}",
                            textColor = if (realizedMargin >= 0) BullishGreen else AlertRed,
                            containerColor = if (realizedMargin >= 0) BullishGreenContainer else AlertRedContainer
                        )
                        else -> {
                            val m = profitReport.realistic.netMargin
                            StatusPill(
                                text = "Marge est. : ${signedEuro(m)}",
                                textColor = if (m >= 0) BullishGreen else AlertRed,
                                containerColor = if (m >= 0) BullishGreenContainer else AlertRedContainer
                            )
                        }
                    }
                }

                if (!isDiscreetClientMode) {
                    SellerContactRow(selectedVehicle)
                }

                val nextStatus = StockPortfolioEngine.nextStatus(selectedVehicle.statusEnum)
                val nextLabel = StockPortfolioEngine.nextActionLabel(selectedVehicle.statusEnum)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (nextStatus != null && nextLabel != null) {
                        Button(
                            onClick = { onUpdateCrmStatus(selectedVehicle, nextStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("crm_next_step_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(nextLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = { showAllStatuses = !showAllStatuses }, modifier = Modifier.testTag("crm_other_status_button")) {
                        Text(if (showAllStatuses) "Fermer" else "Autre statut", color = TextSecondary)
                    }
                }
                AnimatedVisibility(visible = showAllStatuses) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CrmStatus.entries.forEach { st ->
                            FilterChip(
                                selected = selectedVehicle.statusEnum == st,
                                onClick = { onUpdateCrmStatus(selectedVehicle, st); showAllStatuses = false },
                                label = { Text(st.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SignalOrange,
                                    selectedLabelColor = TerminalObsidian,
                                    containerColor = TerminalElevated,
                                    labelColor = TextPrimary
                                ),
                                modifier = Modifier.testTag("crm_status_${st.name}")
                            )
                        }
                    }
                }
            }
        }

        item {
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOf(activeTab).coerceAtLeast(0),
                containerColor = TerminalObsidian,
                contentColor = SignalOrange,
                edgePadding = 0.dp,
                divider = {}
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = tab == activeTab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                tab.label(vExpenses.size + vTransactions.size, vDocs.size + vNotes.size),
                                color = if (tab == activeTab) SignalOrange else TextSecondary,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("dossier_tab_${tab.name}")
                    )
                }
            }
        }

        when (activeTab) {
            DossierTab.SUMMARY -> item {
                if (isDiscreetClientMode) {
                    TerminalCardContainer(borderColor = MarketCyan.copy(alpha = 0.45f)) {
                        Text("Infos client de la voiture", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        val displayRetail = selectedVehicle.salePrice ?: profitReport.realistic.resalePrice
                        if (displayRetail > 0.0) {
                            Text(
                                text = "Prix clé en main : ${ProfitabilityEngine.formatEuroInt(displayRetail)} €",
                                style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                                color = BullishGreen
                            )
                        }
                        Text(
                            text = "Numéro de châssis : ${selectedVehicle.vin.ifBlank { "En cours de vérification" }} • Norme Euro : ${selectedVehicle.euroStandard}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    DossierSummaryCard(
                        vehicle = selectedVehicle,
                        report = profitReport,
                        loggedCosts = vExpenses.sumOf { it.amount },
                        paid = vTransactions
                            .filter { it.txType == TransactionType.DEPOSIT.name || it.txType == TransactionType.PURCHASE.name }
                            .sumOf { it.amount },
                        followUpCount = vExpenses.size + vTransactions.size + vDocs.size + vNotes.size,
                        onOpenTab = { selectedTab = it },
                        onOpenMarket = { onOpenMarket(selectedVehicle.id) },
                        onOpenRadar = { onOpenRadar(selectedVehicle.id) }
                    )
                }
            }
            DossierTab.FIGURES -> item {
                CrmFinancialsCard(vehicle = selectedVehicle, onSave = onUpdateCrmFinancials)
            }
            DossierTab.COSTS -> item {
                ExpensesAndTransactionsCard(
                    vehicle = selectedVehicle,
                    expenses = vExpenses,
                    transactions = vTransactions,
                    onAddExpense = onAddExpense,
                    onAddTransaction = onAddTransaction
                )
            }
            DossierTab.NEGOTIATION -> item {
                NegotiationGeneratorCard(
                    vehicle = selectedVehicle,
                    draftState = negotiationDraftState,
                    onGenerate = onGenerateNegotiation,
                    onSaveMessageToLog = { noteType, text -> onAddNote(selectedVehicle.id, noteType, text) },
                    onCopyText = { text ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Flipus Message", text))
                    }
                )
            }
            DossierTab.NOTES -> {
                item { NotesAndExchangesCard(vehicle = selectedVehicle, notes = vNotes, onAddNote = onAddNote) }
                item { DocumentsCard(vehicle = selectedVehicle, documents = vDocs, onAddDocument = onAddDocument) }
            }
        }
    }
}

private enum class DossierTab {
    SUMMARY, FIGURES, COSTS, NEGOTIATION, NOTES;

    fun label(costCount: Int, notesCount: Int): String = when (this) {
        SUMMARY -> "Résumé"
        FIGURES -> "Chiffres"
        COSTS -> if (costCount > 0) "Frais ($costCount)" else "Frais"
        NEGOTIATION -> "Négociation"
        NOTES -> if (notesCount > 0) "Notes & docs ($notesCount)" else "Notes & docs"
    }
}

private fun signedEuro(value: Double): String =
    "${if (value >= 0) "+" else "−"}${ProfitabilityEngine.formatEuroInt(kotlin.math.abs(value))} €"

@Composable
private fun PortfolioStrip(portfolio: StockPortfolio) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PortfolioTile("Argent investi", "${ProfitabilityEngine.formatEuroInt(portfolio.capitalEngaged)} €", TextPrimary, Modifier.weight(1f))
            PortfolioTile(
                "Marge prévue",
                signedEuro(portfolio.latentMargin),
                if (portfolio.latentMargin >= 0) BullishGreen else AlertRed,
                Modifier.weight(1f)
            )
            PortfolioTile(
                "Marge réalisée",
                if (portfolio.soldWithPriceCount == 0) "—" else signedEuro(portfolio.realizedMargin),
                if (portfolio.realizedMargin >= 0) BullishGreen else AlertRed,
                Modifier.weight(1f)
            )
        }
        val stale = portfolio.staleVehicleIds.size
        if (stale > 0) {
            StatusPill(
                text = "$stale véhicule(s) en stock, suivi(s) depuis plus de ${StockPortfolioEngine.STALE_DAYS} jours",
                textColor = SignalOrange,
                containerColor = SignalOrangeContainer
            )
        } else portfolio.averageDaysInStock?.let { days ->
            Text("Stock moyen : $days jour(s) depuis l'ajout", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

@Composable
private fun PortfolioTile(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Surface(
        color = TerminalCard,
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.merge(TerminalMonoNumberStyle),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DossierSummaryCard(
    vehicle: Vehicle,
    report: com.sentinelledigital.autoflip.domain.engine.ProfitabilityReport,
    loggedCosts: Double,
    paid: Double,
    followUpCount: Int,
    onOpenTab: (DossierTab) -> Unit,
    onOpenMarket: () -> Unit,
    onOpenRadar: () -> Unit
) {
    TerminalCardContainer {
        Text("Bilan de la voiture", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        SummaryLine("Prix d'achat", report.purchasePrice)
        SummaryLine("Frais & remise en état", report.totalFeesAndRepairs, hint = if (loggedCosts > 0) "dont ${ProfitabilityEngine.formatEuroInt(loggedCosts)} € saisis" else null)
        SummaryLine("Coût total", report.totalCost, emphasize = true)
        SummaryLine(
            when {
                vehicle.salePrice != null -> "Vente"
                vehicle.resaleRealistic > 0.0 -> "Revente réaliste"
                else -> "Revente estimée"
            },
            vehicle.salePrice ?: report.realistic.resalePrice,
            hint = if (vehicle.salePrice == null && vehicle.resaleRealistic <= 0.0) "estimation indicative, sans annonces similaires" else null
        )
        val margin = vehicle.salePrice?.let { it - report.totalCost - report.sellingFees } ?: report.realistic.netMargin
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Marge nette", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(
                "${signedEuro(margin)} • Rentabilité ${if (report.totalCost > 0) (margin / report.totalCost * 100).toInt() else 0} %",
                style = MaterialTheme.typography.bodyMedium.merge(TerminalMonoNumberStyle),
                color = if (margin >= 0) BullishGreen else AlertRed
            )
        }
        if (paid > 0) {
            Text("Acomptes et achat payés : ${ProfitabilityEngine.formatEuroInt(paid)} €", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        if (vehicle.reminderText.isNotBlank()) {
            Surface(color = SignalOrangeContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Rappel : ${vehicle.reminderText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SignalOrange,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        val missing = buildList {
            if (vehicle.vin.isBlank()) add("numéro de châssis")
            if (vehicle.finalPurchasePrice == null && vehicle.statusEnum.order >= CrmStatus.PURCHASED.order && vehicle.statusEnum != CrmStatus.ABANDONED) add("prix d'achat final")
            if (vehicle.resaleRealistic <= 0.0) add("prix de revente")
        }
        if (missing.isNotEmpty()) {
            Text("À compléter : ${missing.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onOpenTab(DossierTab.FIGURES) }, border = BorderStroke(1.dp, TerminalBorder), shape = RoundedCornerShape(10.dp)) {
                Text("Modifier les chiffres", color = TextPrimary, maxLines = 1)
            }
            OutlinedButton(onClick = { onOpenTab(DossierTab.COSTS) }, border = BorderStroke(1.dp, TerminalBorder), shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalOrange)
                Spacer(Modifier.width(4.dp))
                Text("Frais", color = TextPrimary, maxLines = 1)
            }
        }
        if (followUpCount == 0) {
            Text("Aucun suivi enregistré pour l'instant.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onOpenMarket, modifier = Modifier.testTag("dossier_open_market")) {
                Text("Prix du marché & import →", color = MarketCyan)
            }
            TextButton(onClick = onOpenRadar, modifier = Modifier.testTag("dossier_open_radar")) {
                Text("Vérifier l'annonce →", color = MarketCyan)
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: Double, hint: String? = null, emphasize: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = if (emphasize) TextPrimary else TextSecondary)
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Text(
            "${ProfitabilityEngine.formatEuroInt(value)} €",
            style = MaterialTheme.typography.bodySmall.merge(TerminalMonoNumberStyle),
            color = TextPrimary
        )
    }
}

@Composable
private fun SellerContactRow(vehicle: Vehicle) {
    val context = LocalContext.current
    val hasPhone = vehicle.sellerPhone.isNotBlank()
    val hasUrl = vehicle.listingUrl.startsWith("http")
    if (!hasPhone && !hasUrl && vehicle.sellerName.isBlank()) return
    val contactLine = listOfNotNull(
        vehicle.sellerName.takeIf { it.isNotBlank() },
        vehicle.sellerPhone.takeIf { it.isNotBlank() }
    ).joinToString(" • ")
    if (contactLine.isNotBlank()) {
        Text(text = "Vendeur : $contactLine", style = MaterialTheme.typography.bodySmall, color = MarketCyan)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasPhone) {
            ContactButton("Appeler", Icons.Filled.Call, BullishGreen, "crm_call_seller_button", Modifier.weight(1f)) {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${vehicle.sellerPhone}")))
            }
            ContactButton("WhatsApp", Icons.AutoMirrored.Filled.Chat, MarketCyan, "crm_whatsapp_seller_button", Modifier.weight(1f)) {
                context.startActivity(Intent(Intent.ACTION_VIEW, buildWhatsAppUri(vehicle.sellerPhone, vehicle.originCountry)))
            }
        }
        if (hasUrl) {
            ContactButton("Annonce", Icons.AutoMirrored.Filled.OpenInNew, SignalOrange, "crm_open_listing_button") {
                SafeLinks.open(context, vehicle.listingUrl)
            }
        }
    }
}

@Composable
private fun ContactButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = { runCatching(onClick) },
        border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = modifier.testTag(tag)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = tint)
        Spacer(Modifier.width(4.dp))
        Text(label, color = TextPrimary, maxLines = 1)
    }
}

@Composable
private fun CrmFinancialsCard(
    vehicle: Vehicle,
    onSave: (String, Double?, Double?, Double?, String, String, String, String, String) -> Unit
) {
    var offeredStr by remember(vehicle.id) { mutableStateOf(vehicle.offeredPrice?.toInt()?.toString() ?: "") }
    var finalPurchaseStr by remember(vehicle.id) { mutableStateOf(vehicle.finalPurchasePrice?.toInt()?.toString() ?: "") }
    var salePriceStr by remember(vehicle.id) { mutableStateOf(vehicle.salePrice?.toInt()?.toString() ?: "") }
    var reminder by remember(vehicle.id) { mutableStateOf(vehicle.reminderText) }
    var vin by remember(vehicle.id) { mutableStateOf(vehicle.vin) }
    var euro by remember(vehicle.id) { mutableStateOf(vehicle.euroStandard) }
    var sellerName by remember(vehicle.id) { mutableStateOf(vehicle.sellerName) }
    var sellerPhone by remember(vehicle.id) { mutableStateOf(vehicle.sellerPhone) }

    TerminalCardContainer {
        Text("Prix, contact du vendeur & rappel", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = offeredStr,
                onValueChange = { offeredStr = it.filter(Char::isDigit) },
                label = { Text("Prix proposé (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = finalPurchaseStr,
                onValueChange = { finalPurchaseStr = it.filter(Char::isDigit) },
                label = { Text("Achat final (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = salePriceStr,
                onValueChange = { salePriceStr = it.filter(Char::isDigit) },
                label = { Text("Vente (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = sellerName,
                onValueChange = { sellerName = it },
                label = { Text("Nom vendeur / Garage") },
                singleLine = true,
                modifier = Modifier.weight(1.1f)
            )
            OutlinedTextField(
                value = sellerPhone,
                onValueChange = { sellerPhone = it },
                label = { Text("Téléphone (+32 / +33...)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.weight(1.1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = vin,
                onValueChange = { vin = it.uppercase() },
                label = { Text("Numéro de châssis (VIN)") },
                singleLine = true,
                modifier = Modifier.weight(1.4f)
            )
            OutlinedTextField(
                value = euro,
                onValueChange = { euro = it },
                label = { Text("Norme Euro") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = reminder,
            onValueChange = { reminder = it },
            label = { Text("Rappel (ex: Relancer le vendeur vendredi 10h)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onSave(
                    vehicle.id,
                    offeredStr.toDoubleOrNull(),
                    finalPurchaseStr.toDoubleOrNull(),
                    salePriceStr.toDoubleOrNull(),
                    reminder,
                    vin,
                    euro,
                    sellerPhone,
                    sellerName
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Enregistrer la fiche")
        }
    }
}

@Composable
private fun NegotiationGeneratorCard(
    vehicle: Vehicle,
    draftState: AiTaskState<BilingualNegotiationDraft>,
    onGenerate: (Vehicle, Double, String) -> Unit,
    onSaveMessageToLog: (NoteType, String) -> Unit,
    onCopyText: (String) -> Unit
) {
    var targetPriceStr by remember(vehicle.id) {
        mutableStateOf(
            (vehicle.offeredPrice ?: vehicle.negotiatedPrice.takeIf { it > 0 } ?: (vehicle.askingPrice * 0.9))
                .toInt()
                .toString()
        )
    }
    var contextNote by remember(vehicle.id) { mutableStateOf("") }

    TerminalCardContainer {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SignalOrange)
            Text("Messages de négociation FR & NL", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = targetPriceStr,
                onValueChange = { targetPriceStr = it.filter(Char::isDigit) },
                label = { Text("Offre cible (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = contextNote,
                onValueChange = { contextNote = it },
                label = { Text("Arguments (pneus, entretien...)") },
                singleLine = true,
                modifier = Modifier.weight(1.6f)
            )
        }

        Button(
            onClick = {
                onGenerate(vehicle, targetPriceStr.toDoubleOrNull() ?: vehicle.askingPrice, contextNote)
            },
            enabled = draftState !is AiTaskState.Loading,
            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("crm_generate_negotiation_button")
        ) {
            if (draftState is AiTaskState.Loading) {
                CircularProgressIndicator(Modifier.size(18.dp), color = TerminalObsidian, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Rédaction FR / NL en cours...")
            } else {
                Text("Générer messages FR & NL")
            }
        }

        when (draftState) {
            is AiTaskState.Error -> {
                Text(draftState.message, style = MaterialTheme.typography.bodySmall, color = AlertRed)
            }
            is AiTaskState.Success -> {
                val draft = draftState.data
                if (draft.negotiationStrategy.isNotBlank()) {
                    Text("Conseil : ${draft.negotiationStrategy}", style = MaterialTheme.typography.bodySmall, color = MarketCyan)
                }
                DraftMessageBox(
                    title = "Version Français (FR)",
                    message = draft.frenchMessage,
                    onCopy = { onCopyText(draft.frenchMessage) },
                    onSave = { onSaveMessageToLog(NoteType.NEGOTIATION_FR, draft.frenchMessage) }
                )
                DraftMessageBox(
                    title = "Version Nederlands (NL)",
                    message = draft.dutchMessage,
                    onCopy = { onCopyText(draft.dutchMessage) },
                    onSave = { onSaveMessageToLog(NoteType.NEGOTIATION_NL, draft.dutchMessage) }
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun DraftMessageBox(
    title: String,
    message: String,
    onCopy: () -> Unit,
    onSave: () -> Unit
) {
    Surface(
        color = TerminalElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = SignalOrange)
            Text(message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCopy,
                    border = BorderStroke(1.dp, TerminalBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextPrimary)
                    Spacer(Modifier.width(4.dp))
                    Text("Copier", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                }
                OutlinedButton(
                    onClick = onSave,
                    border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Enregistrer", style = MaterialTheme.typography.labelSmall, color = BullishGreen)
                }
            }
        }
    }
}

@Composable
private fun ExpensesAndTransactionsCard(
    vehicle: Vehicle,
    expenses: List<Expense>,
    transactions: List<Transaction>,
    onAddExpense: (String, String, String, Double, String) -> Unit,
    onAddTransaction: (String, TransactionType, Double, String, String) -> Unit
) {
    var expLabel by remember { mutableStateOf("") }
    var expAmount by remember { mutableStateOf("") }
    var expCategory by remember { mutableStateOf("RÉPARATIONS") }

    var txType by remember { mutableStateOf(TransactionType.PURCHASE) }
    var txAmount by remember { mutableStateOf("") }
    var txParty by remember { mutableStateOf("") }

    TerminalCardContainer {
        Text("Dépenses (${expenses.size}) & Paiements (${transactions.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("TRANSPORT", "RÉPARATIONS", "IMMAT", "CT / CAR-PASS", "NETTOYAGE", "AUTRE").forEach { cat ->
                FilterChip(
                    selected = expCategory == cat,
                    onClick = { expCategory = cat },
                    label = { Text(cat) }
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = expLabel,
                onValueChange = { expLabel = it },
                label = { Text("Description de la dépense") },
                singleLine = true,
                modifier = Modifier.weight(1.5f)
            )
            OutlinedTextField(
                value = expAmount,
                onValueChange = { expAmount = it.filter(Char::isDigit) },
                label = { Text("€") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(0.8f)
            )
        }
        OutlinedButton(
            onClick = {
                val amt = expAmount.toDoubleOrNull() ?: return@OutlinedButton
                onAddExpense(vehicle.id, expCategory, expLabel.ifBlank { expCategory }, amt, vehicle.originCountry)
                expLabel = ""
                expAmount = ""
            },
            enabled = (expAmount.toDoubleOrNull() ?: 0.0) > 0.0,
            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalOrange)
            Spacer(Modifier.width(6.dp))
            Text("Ajouter une dépense", color = SignalOrange)
        }

        expenses.take(5).forEach { exp ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${exp.category} • ${exp.label}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("-${ProfitabilityEngine.formatEuroInt(exp.amount)} €", style = MaterialTheme.typography.labelMedium.merge(TerminalMonoNumberStyle), color = AlertRed)
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("Ajouter un paiement (acompte, achat, vente)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TransactionType.entries.forEach { t ->
                FilterChip(
                    selected = txType == t,
                    onClick = { txType = t },
                    label = { Text(t.label) }
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = txParty,
                onValueChange = { txParty = it },
                label = { Text("Qui / à qui") },
                singleLine = true,
                modifier = Modifier.weight(1.4f)
            )
            OutlinedTextField(
                value = txAmount,
                onValueChange = { txAmount = it.filter(Char::isDigit) },
                label = { Text("Montant €") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedButton(
            onClick = {
                val amt = txAmount.toDoubleOrNull() ?: return@OutlinedButton
                onAddTransaction(vehicle.id, txType, amt, txParty, "")
                txAmount = ""
                txParty = ""
            },
            enabled = (txAmount.toDoubleOrNull() ?: 0.0) > 0.0,
            border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Ajouter ce paiement", color = BullishGreen)
        }
        transactions.take(5).forEach { tx ->
            val tEnum = TransactionType.fromRaw(tx.txType)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${tEnum.label} • ${tx.counterparty.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(
                    "${ProfitabilityEngine.formatEuroInt(tx.amount)} €",
                    style = MaterialTheme.typography.labelMedium.merge(TerminalMonoNumberStyle),
                    color = if (tEnum == TransactionType.SALE) BullishGreen else TextPrimary
                )
            }
        }
    }
}

@Composable
private fun DocumentsCard(
    vehicle: Vehicle,
    documents: List<DocumentItem>,
    onAddDocument: (String, DocumentType, String, String, String) -> Unit
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onAddDocument(vehicle.id, DocumentType.PHOTO, "Photo_${documents.size + 1}", uri.toString(), "image/*")
        }
    }
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onAddDocument(vehicle.id, DocumentType.DOCUMENT, uri.lastPathSegment ?: "Document_CRM", uri.toString(), "application/pdf")
        }
    }

    TerminalCardContainer {
        Text("Photos & Documents (${documents.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = MarketCyan)
                Spacer(Modifier.width(6.dp))
                Text("Ajouter photo", color = TextPrimary)
            }
            OutlinedButton(
                onClick = { docPicker.launch(arrayOf("application/pdf", "image/*", "text/plain")) },
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalOrange)
                Spacer(Modifier.width(6.dp))
                Text("Ajouter doc", color = TextPrimary)
            }
        }
        documents.forEach { doc ->
            Text("• [${doc.docType}] ${doc.title}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NotesAndExchangesCard(
    vehicle: Vehicle,
    notes: List<Note>,
    onAddNote: (String, NoteType, String) -> Unit
) {
    var noteType by remember { mutableStateOf(NoteType.NOTE) }
    var content by remember { mutableStateOf("") }

    TerminalCardContainer {
        Text("Notes & historique des échanges (${notes.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NoteType.entries.forEach { nt ->
                FilterChip(
                    selected = noteType == nt,
                    onClick = { noteType = nt },
                    label = { Text(nt.label) }
                )
            }
        }
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Ajouter une note ou un compte-rendu d'appel") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onAddNote(vehicle.id, noteType, content)
                content = ""
            },
            enabled = content.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Enregistrer dans l'historique")
        }

        notes.take(8).forEach { note ->
            val nt = NoteType.fromRaw(note.noteType)
            Surface(
                color = TerminalElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(nt.label, style = MaterialTheme.typography.labelSmall, color = SignalOrange)
                    AdvertText(note.content, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                }
            }
        }
    }
}
