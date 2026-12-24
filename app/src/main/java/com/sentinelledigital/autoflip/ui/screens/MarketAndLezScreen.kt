package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.data.security.SafeLinks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.engine.AdvancedProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.LezAndImportEngine
import com.sentinelledigital.autoflip.domain.engine.LezStatus
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityAssumptions
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.LiveListingStockBuilder
import com.sentinelledigital.autoflip.domain.engine.ScenarioResult
import com.sentinelledigital.autoflip.domain.engine.VatRegime
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.VehicleThumbnail
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.InfoTooltipButton
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.VehicleSelectorBar
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.CautionAmberContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalMonoNumberStyle
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

@Composable
fun MarketAndLezScreen(
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
    comparables: List<MarketComparable>,
    expenses: List<Expense>,
    defaultMarket: String,
    isSaving: Boolean,
    onSelectVehicle: (String) -> Unit,
    onAddComparable: (MarketComparable) -> Unit,
    onImportComparables: (String, String, String) -> Unit,
    onDeleteComparable: (String) -> Unit,
    onApplyMarketEstimate: (Vehicle, Double, Double, Double) -> Unit,
    onSaveProfitability: (
        vehicle: Vehicle,
        asking: Double,
        negotiated: Double,
        travel: Double,
        transport: Double,
        registration: Double,
        inspection: Double,
        carPass: Double,
        repair: Double,
        cleaning: Double,
        admin: Double,
        sellingFees: Double,
        other: Double,
        resalePrudent: Double,
        resaleRealistic: Double,
        resaleAmbitious: Double
    ) -> Unit,
    onGoToAnalyzer: () -> Unit,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val selectedVehicle = vehicles.firstOrNull { it.id == selectedVehicleId } ?: vehicles.firstOrNull()
    var subTab by remember { mutableIntStateOf(0) }
    var selectedMarket by remember(defaultMarket) { mutableStateOf(defaultMarket) }
    val context = LocalContext.current
    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val vehicleId = selectedVehicle?.id
        if (uri != null && vehicleId != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                onImportComparables(text, vehicleId, selectedMarket)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Prix du marché, bénéfice & import",
                subtitle = "Annonces similaires, 3 estimations de bénéfice et démarches par pays"
            )
        }

        if (vehicles.isEmpty()) {
            item {
                EmptyTerminalState(
                    icon = Icons.Filled.DirectionsCar,
                    title = "Aucun véhicule sélectionné",
                    subtitle = "Ajoute d'abord une voiture via l'analyse pour comparer son marché, simuler ta marge et vérifier la zone basses émissions.",
                    actionLabel = "Ouvrir l'Analyseur",
                    onAction = onGoToAnalyzer
                )
            }
            return@LazyColumn
        }

        item {
            VehicleSelectorBar(
                vehicles = vehicles,
                selectedVehicleId = selectedVehicle?.id,
                onSelect = onSelectVehicle
            )
        }

        item {
            TabRow(
                selectedTabIndex = subTab,
                containerColor = TerminalElevated,
                contentColor = SignalOrange
            ) {
                Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Prix du marché") })
                Tab(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    text = { Text(if (isDiscreetClientMode) "Fiche Client" else "Rentabilité") }
                )
                Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Villes & import") })
            }
        }

        if (selectedVehicle != null) {
            when (subTab) {
                0 -> {
                    val vehicleComparables = comparables.filter { it.vehicleId == selectedVehicle.id }
                    val marketReport = ProfitabilityEngine.buildMarketReport(selectedMarket, vehicleComparables)

                    item {
                        TerminalCardContainer {
                            Text("Pays où tu veux vendre", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("BE" to "Belgique", "NL" to "Pays-Bas", "LU" to "Luxembourg", "FR" to "France", "DE" to "Allemagne", "ES" to "Espagne").forEach { (code, label) ->
                                    FilterChip(
                                        selected = selectedMarket == code,
                                        onClick = { selectedMarket = code },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            StatusPill(
                                text = "Estimation indicative • ${marketReport.comparablesCount} annonce(s) similaire(s) • Date : ${marketReport.latestDate}",
                                textColor = CautionAmber,
                                containerColor = CautionAmberContainer
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MarketMetricBox("Prix bas", marketReport.lowPrice, TextSecondary, Modifier.weight(1f))
                                MarketMetricBox("Prix courant", marketReport.medianPrice, SignalOrange, Modifier.weight(1f))
                                MarketMetricBox("Prix haut", marketReport.highPrice, BullishGreen, Modifier.weight(1f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MarketMetricBox("Vente prudente", marketReport.prudentResale, TextPrimary, Modifier.weight(1f))
                                MarketMetricBox("Vente conseillée", marketReport.advisedResale, BullishGreen, Modifier.weight(1f))
                                MarketMetricBox("Vente ambitieuse", marketReport.ambitiousResale, MarketCyan, Modifier.weight(1f))
                            }

                            Surface(
                                color = TerminalElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(marketReport.commentary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text(marketReport.provenanceSummary, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }

                            if (marketReport.comparablesCount > 0) {
                                Button(
                                    onClick = {
                                        onApplyMarketEstimate(
                                            selectedVehicle,
                                            marketReport.prudentResale,
                                            marketReport.advisedResale,
                                            marketReport.ambitiousResale
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Utiliser ces prix dans le calcul")
                                }
                            }
                        }
                    }

                    // Add Comparable Form + CSV/JSON Import
                    item {
                        AddComparableCard(
                            vehicle = selectedVehicle,
                            market = selectedMarket,
                            onAddComparable = onAddComparable,
                            onLaunchFileImport = {
                                fileLauncher.launch(arrayOf("text/csv", "application/json", "text/plain"))
                            }
                        )
                    }

                    val marketItems = vehicleComparables.filter { it.market == selectedMarket }
                    if (marketItems.isNotEmpty()) {
                        items(marketItems, key = { it.id }) { comp ->
                            TerminalCardContainer {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(comp.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            text = "${comp.year} • ${ProfitabilityEngine.formatEuroInt(comp.mileageKm.toDouble())} km • ${comp.sourceName} (${comp.importedDate})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = "${ProfitabilityEngine.formatEuroInt(comp.price)} €",
                                        style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                                        color = BullishGreen
                                    )
                                    IconButton(onClick = { onDeleteComparable(comp.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = tr("Supprimer l'annonce"), tint = AlertRed)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        if (isDiscreetClientMode) {
                            DiscreetClientSheetCard(
                                vehicle = selectedVehicle,
                                targetMarginPercent = targetMarginPercent,
                                onCopyClientPitch = { text ->
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText(tr("Fiche Véhicule"), tr(text)))
                                    Toast.makeText(context, tr("Fiche client copiée"), Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            ProfitabilityCalculatorCard(
                                vehicle = selectedVehicle,
                                vehicleExpenses = expenses.filter { it.vehicleId == selectedVehicle.id },
                                targetMarginPercent = targetMarginPercent,
                                isSaving = isSaving,
                                onSave = { a, n, trv, trp, reg, insp, cp, rep, cln, adm, sell, oth, rp, rr, ra ->
                                    onSaveProfitability(
                                        selectedVehicle, a, n, trv, trp, reg, insp, cp, rep, cln, adm, sell, oth, rp, rr, ra
                                    )
                                }
                            )
                        }
                    }
                }

                2 -> {
                    val lezResults = LezAndImportEngine.evaluateBelgianLez(selectedVehicle)
                    val importInfo = LezAndImportEngine.evaluateImportFormalities(
                        originCountry = selectedVehicle.originCountry,
                        targetMarket = selectedMarket
                    )

                    item {
                        TerminalCardContainer {
                            SectionHeader(
                                title = "Accès aux centres-villes (Belgique)",
                                subtitle = "Vérifié le ${LezAndImportEngine.VERIFICATION_DATE} • ${selectedVehicle.fuel} • ${selectedVehicle.euroStandard}"
                            )
                            lezResults.forEach { res ->
                                val (fg, bg) = when (res.status) {
                                    LezStatus.ALLOWED -> BullishGreen to BullishGreenContainer
                                    LezStatus.RESTRICTED -> AlertRed to AlertRedContainer
                                    LezStatus.TO_VERIFY -> CautionAmber to CautionAmberContainer
                                }
                                Surface(
                                    color = TerminalElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(res.city, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                            StatusPill(text = res.status.label, textColor = fg, containerColor = bg)
                                        }
                                        Text(res.explanation, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    SafeLinks.open(context, res.officialSourceUrl)
                                                }
                                            },
                                            border = BorderStroke(1.dp, TerminalBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = MarketCyan)
                                            Spacer(Modifier.width(6.dp))
                                            Text(res.officialSourceName, style = MaterialTheme.typography.labelSmall, color = MarketCyan)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        TerminalCardContainer {
                            SectionHeader(
                                title = "Importation ${importInfo.originCountry} → ${importInfo.targetCountry}",
                                subtitle = if (importInfo.verificationDate.isBlank()) {
                                    "Repères à confirmer sur la source officielle"
                                } else {
                                    "Source officielle • Vérifié le ${importInfo.verificationDate}"
                                }
                            )
                            Text("1ère immatriculation : ${selectedVehicle.firstRegistration.ifBlank { "À vérifier" }}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("Frais estimés : ${importInfo.estimatedFeesRange}", style = MaterialTheme.typography.bodyMedium, color = SignalOrange)
                            importInfo.formalities.forEach { step ->
                                Text(step, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        SafeLinks.open(context, importInfo.officialSourceUrl)
                                    }
                                },
                                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalOrange)
                                Spacer(Modifier.width(6.dp))
                                Text("Consulter la source administrative officielle", color = SignalOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketMetricBox(
    label: String,
    price: Double,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = TerminalElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = if (price > 0.0) "${ProfitabilityEngine.formatEuroInt(price)} €" else "—",
                style = MaterialTheme.typography.titleSmall.merge(TerminalMonoNumberStyle),
                color = color
            )
        }
    }
}

@Composable
private fun AddComparableCard(
    vehicle: Vehicle,
    market: String,
    onAddComparable: (MarketComparable) -> Unit,
    onLaunchFileImport: () -> Unit
) {
    var title by remember(vehicle.id) { mutableStateOf("${vehicle.brand} ${vehicle.model}") }
    var yearStr by remember(vehicle.id) { mutableStateOf(vehicle.year.toString()) }
    var kmStr by remember(vehicle.id) { mutableStateOf(vehicle.mileageKm.toString()) }
    var priceStr by remember { mutableStateOf("") }
    var sourceName by remember { mutableStateOf("AutoScout24 $market") }

    TerminalCardContainer {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Ajouter des annonces similaires ($market)",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onLaunchFileImport,
                border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(14.dp), tint = MarketCyan)
                Spacer(Modifier.width(4.dp))
                Text("Importer", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Titre de l'annonce") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = yearStr,
                onValueChange = { yearStr = it.filter(Char::isDigit) },
                label = { Text("Année") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = kmStr,
                onValueChange = { kmStr = it.filter(Char::isDigit) },
                label = { Text("Km") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = priceStr,
                onValueChange = { priceStr = it.filter(Char::isDigit) },
                label = { Text("Prix (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = sourceName,
            onValueChange = { sourceName = it },
            label = { Text("Site trouvé (ex: AutoScout24 DE, mobile.de)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val p = priceStr.toDoubleOrNull() ?: return@Button
                onAddComparable(
                    MarketComparable(
                        vehicleId = vehicle.id,
                        market = market,
                        title = title,
                        year = yearStr.toIntOrNull() ?: vehicle.year,
                        mileageKm = kmStr.toIntOrNull() ?: vehicle.mileageKm,
                        price = p,
                        sourceName = sourceName.ifBlank { "Saisie manuelle" },
                        importedDate = "2026-12-13"
                    )
                )
                priceStr = ""
            },
            enabled = (priceStr.toDoubleOrNull() ?: 0.0) > 0.0,
            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Ajouter cette annonce")
        }
    }
}

@Composable
private fun DiscreetClientSheetCard(
    vehicle: Vehicle,
    targetMarginPercent: Double,
    onCopyClientPitch: (String) -> Unit
) {
    val strategy = ProfitabilityEngine.suggestDealStrategy(
        askingPrice = vehicle.askingPrice,
        targetMarginPercent = targetMarginPercent,
        originCountry = vehicle.originCountry
    )
    val clientPrice = when {
        vehicle.resaleRealistic > 0.0 -> vehicle.resaleRealistic
        strategy.targetResaleClient > 0.0 -> strategy.targetResaleClient
        else -> vehicle.askingPrice
    }
    val pitchText = remember(vehicle, clientPrice) {
        ProfitabilityEngine.buildDiscreetClientPitch(vehicle, clientPrice)
    }

    TerminalCardContainer(borderColor = MarketCyan.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (vehicle.imageUrl.startsWith("http")) {
                VehicleThumbnail(
                    imageUrl = vehicle.imageUrl,
                    contentDescription = vehicle.displayTitle,
                    size = 64.dp
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    text = "Vue Client • Clé en main",
                    textColor = MarketCyan,
                    containerColor = MarketCyanContainer
                )
                Text(vehicle.displayTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    "${vehicle.year} • ${ProfitabilityEngine.formatEuroInt(vehicle.mileageKm.toDouble())} km • ${vehicle.fuel} • ${vehicle.gearbox}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Surface(
            color = TerminalElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("PRIX CLIENT TOUT COMPRIS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    text = "${ProfitabilityEngine.formatEuroInt(clientPrice)} €",
                    style = MaterialTheme.typography.headlineSmall.merge(TerminalMonoNumberStyle),
                    color = BullishGreen
                )
                Text(
                    text = "Préparation complète, contrôle mécanique & dossier administratif inclus",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        listOf(
            "Historique et kilométrage vérifiés (${vehicle.originCountry})",
            "Contrôle technique et documents prêts pour immatriculation",
            "Essai routier et présentation sur rendez-vous"
        ).forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(16.dp))
                Text(item, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }

        Button(
            onClick = { onCopyClientPitch(pitchText) },
            colors = ButtonDefaults.buttonColors(containerColor = MarketCyan, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("copy_discreet_client_sheet_button")
        ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Copier la fiche client")
        }
    }
}

@Composable
private fun ProfitabilityCalculatorCard(
    vehicle: Vehicle,
    vehicleExpenses: List<Expense>,
    targetMarginPercent: Double,
    isSaving: Boolean,
    onSave: (
        asking: Double,
        negotiated: Double,
        travel: Double,
        transport: Double,
        registration: Double,
        inspection: Double,
        carPass: Double,
        repair: Double,
        cleaning: Double,
        admin: Double,
        sellingFees: Double,
        other: Double,
        resalePrudent: Double,
        resaleRealistic: Double,
        resaleAmbitious: Double
    ) -> Unit
) {
    val context = LocalContext.current
    var asking by remember(vehicle.id) { mutableStateOf(vehicle.askingPrice.toInt().toString()) }
    var negotiated by remember(vehicle.id) { mutableStateOf(vehicle.negotiatedPrice.toInt().toString()) }
    var travel by remember(vehicle.id) { mutableStateOf(vehicle.travelCost.toInt().toString()) }
    var transport by remember(vehicle.id) { mutableStateOf(vehicle.transportCost.toInt().toString()) }
    var registration by remember(vehicle.id) { mutableStateOf(vehicle.registrationCost.toInt().toString()) }
    var inspection by remember(vehicle.id) { mutableStateOf(vehicle.inspectionCost.toInt().toString()) }
    var carPass by remember(vehicle.id) { mutableStateOf(vehicle.carPassCost.toInt().toString()) }
    var repair by remember(vehicle.id) { mutableStateOf(vehicle.repairCost.toInt().toString()) }
    var cleaning by remember(vehicle.id) { mutableStateOf(vehicle.cleaningCost.toInt().toString()) }
    var admin by remember(vehicle.id) { mutableStateOf(vehicle.adminCost.toInt().toString()) }
    var sellingFees by remember(vehicle.id) { mutableStateOf(vehicle.sellingFees.toInt().toString()) }
    var other by remember(vehicle.id) { mutableStateOf(vehicle.otherCost.toInt().toString()) }
    var resalePrudent by remember(vehicle.id) { mutableStateOf(vehicle.resalePrudent.toInt().toString()) }
    var resaleRealistic by remember(vehicle.id) { mutableStateOf(vehicle.resaleRealistic.toInt().toString()) }
    var resaleAmbitious by remember(vehicle.id) { mutableStateOf(vehicle.resaleAmbitious.toInt().toString()) }

    var desiredCommissionStr by remember(vehicle.id) {
        val defaultComm = ProfitabilityEngine.suggestDealStrategy(
            askingPrice = vehicle.askingPrice,
            targetMarginPercent = targetMarginPercent,
            originCountry = vehicle.originCountry
        ).estimatedCommissionEur.toInt().coerceAtLeast(1500)
        mutableStateOf(defaultComm.toString())
    }
    // Advanced assumptions (VAT regime, capital, warranty, import) — all editable.
    var vatRegimeName by remember(vehicle.id) {
        mutableStateOf(AdvancedProfitabilityEngine.defaultAssumptions(vehicle).vatRegime.name)
    }
    var capitalDaysStr by remember(vehicle.id) { mutableStateOf("45") }
    var capitalRateStr by remember(vehicle.id) { mutableStateOf("6") }
    var warrantyStr by remember(vehicle.id) { mutableStateOf("0") }
    var importStr by remember(vehicle.id) { mutableStateOf("0") }

    LaunchedEffect(vehicle.resalePrudent, vehicle.resaleRealistic, vehicle.resaleAmbitious) {
        if (vehicle.resalePrudent > 0) resalePrudent = vehicle.resalePrudent.toInt().toString()
        if (vehicle.resaleRealistic > 0) resaleRealistic = vehicle.resaleRealistic.toInt().toString()
        if (vehicle.resaleAmbitious > 0) resaleAmbitious = vehicle.resaleAmbitious.toInt().toString()
    }

    val draftVehicle = vehicle.copy(
        askingPrice = asking.toDoubleOrNull() ?: 0.0,
        negotiatedPrice = negotiated.toDoubleOrNull() ?: 0.0,
        travelCost = travel.toDoubleOrNull() ?: 0.0,
        transportCost = transport.toDoubleOrNull() ?: 0.0,
        registrationCost = registration.toDoubleOrNull() ?: 0.0,
        inspectionCost = inspection.toDoubleOrNull() ?: 0.0,
        carPassCost = carPass.toDoubleOrNull() ?: 0.0,
        repairCost = repair.toDoubleOrNull() ?: 0.0,
        cleaningCost = cleaning.toDoubleOrNull() ?: 0.0,
        adminCost = admin.toDoubleOrNull() ?: 0.0,
        sellingFees = sellingFees.toDoubleOrNull() ?: 0.0,
        otherCost = other.toDoubleOrNull() ?: 0.0,
        resalePrudent = resalePrudent.toDoubleOrNull() ?: 0.0,
        resaleRealistic = resaleRealistic.toDoubleOrNull() ?: 0.0,
        resaleAmbitious = resaleAmbitious.toDoubleOrNull() ?: 0.0
    )

    val report = ProfitabilityEngine.calculate(draftVehicle, vehicleExpenses)
    val advancedAssumptions = ProfitabilityAssumptions(
        vatRegime = VatRegime.fromRaw(vatRegimeName),
        capitalDays = capitalDaysStr.toIntOrNull() ?: 45,
        capitalAnnualRatePercent = capitalRateStr.toDoubleOrNull() ?: 6.0,
        warrantyProvision = warrantyStr.toDoubleOrNull() ?: 0.0,
        importCost = importStr.toDoubleOrNull() ?: 0.0,
        targetMarginPercent = targetMarginPercent
    )
    val advancedReport = AdvancedProfitabilityEngine.calculate(
        vehicle = draftVehicle,
        extraExpenses = vehicleExpenses,
        assumptions = advancedAssumptions
    )
    val askingVal = asking.toDoubleOrNull() ?: 0.0
    val desiredCommVal = desiredCommissionStr.toDoubleOrNull() ?: 1500.0
    val knownFeesTotal = (report.totalFeesAndRepairs + report.sellingFees).takeIf { it > 0.0 }
    val autoStrategy = ProfitabilityEngine.suggestDealStrategy(
        askingPrice = askingVal,
        targetMarginPercent = targetMarginPercent,
        desiredCommissionEur = desiredCommVal,
        knownFeesEur = knownFeesTotal,
        originCountry = vehicle.originCountry
    )
    val currentResaleTarget = (resaleRealistic.toDoubleOrNull() ?: 0.0)
        .takeIf { it > 0.0 } ?: autoStrategy.targetResaleClient
    val maxNegotiateForTarget = if (currentResaleTarget > 0.0) {
        ProfitabilityEngine.computeMaxNegotiationForTarget(
            targetResaleClient = currentResaleTarget,
            totalFeesAndSelling = autoStrategy.estimatedFeesReserve,
            desiredCommissionEur = desiredCommVal
        )
    } else {
        autoStrategy.maxBuyCeiling
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Smart Commission & Discreet Negotiation Card
        TerminalCardContainer(borderColor = BullishGreen.copy(alpha = 0.5f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = BullishGreen)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Objectif de bénéfice & prix de vente", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Calcule le prix d'achat max et le prix à afficher au client",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1000, 1500, 2000, 2500, 3500).forEach { preset ->
                    AssistChip(
                        onClick = { desiredCommissionStr = preset.toString() },
                        label = { Text("+${ProfitabilityEngine.formatEuroInt(preset.toDouble())} €") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (desiredCommissionStr == preset.toString()) SignalOrangeContainer else TerminalElevated,
                            labelColor = if (desiredCommissionStr == preset.toString()) SignalOrange else TextPrimary
                        ),
                        border = BorderStroke(1.dp, if (desiredCommissionStr == preset.toString()) SignalOrange else TerminalBorder)
                    )
                }
            }

            OutlinedTextField(
                value = desiredCommissionStr,
                onValueChange = { desiredCommissionStr = it.filter(Char::isDigit) },
                label = { Text("Bénéfice souhaité (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("desired_commission_input")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = TerminalElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Prix d'achat max", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = if (maxNegotiateForTarget > 0.0) "${ProfitabilityEngine.formatEuroInt(maxNegotiateForTarget)} €" else "—",
                            style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                            color = SignalOrange
                        )
                        Text(
                            text = "Conseillé : ${ProfitabilityEngine.formatEuroInt(autoStrategy.recommendedNegotiatedBuy)} €",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Surface(
                    color = TerminalElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Prix de vente client", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = if (autoStrategy.targetResaleClient > 0.0) "${ProfitabilityEngine.formatEuroInt(autoStrategy.targetResaleClient)} €" else "—",
                            style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                            color = MarketCyan
                        )
                        Text(
                            text = "Arrondi discret (490/900 €)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val targetClient = autoStrategy.targetResaleClient
                    val applyBuy = maxNegotiateForTarget.takeIf { it > 0.0 && it <= askingVal }
                        ?: autoStrategy.recommendedNegotiatedBuy
                    negotiated = applyBuy.toInt().toString()
                    if (targetClient > 0.0) {
                        resaleRealistic = targetClient.toInt().toString()
                        resalePrudent = ProfitabilityEngine.roundPsychologicalRetailPrice(targetClient * 0.94).toInt().toString()
                        resaleAmbitious = ProfitabilityEngine.roundPsychologicalRetailPrice(targetClient * 1.06).toInt().toString()
                    }
                },
                enabled = askingVal > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = BullishGreen, contentColor = TerminalObsidian),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apply_commission_strategy_button")
            ) {
                Text("Utiliser ce prix d'achat & ce prix de vente")
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val offer = maxNegotiateForTarget.takeIf { it > 0.0 } ?: autoStrategy.recommendedNegotiatedBuy
                        val txt = ProfitabilityEngine.buildDiscreetSellerArguments(
                            vehicleTitle = vehicle.displayTitle,
                            negotiatedOffer = offer,
                            originCountry = vehicle.originCountry
                        )
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(tr("Argumentaire vendeur"), tr(txt)))
                        Toast.makeText(context, tr("Argumentaire vendeur copié (sans mention de marge)"), Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = SignalOrange)
                    Spacer(Modifier.width(4.dp))
                    Text("Message vendeur", style = MaterialTheme.typography.labelSmall, color = SignalOrange)
                }

                OutlinedButton(
                    onClick = {
                        val txt = ProfitabilityEngine.buildDiscreetClientPitch(
                            vehicle = draftVehicle,
                            clientPrice = currentResaleTarget
                        )
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(tr("Annonce client"), tr(txt)))
                        Toast.makeText(context, tr("Fiche client copiée (clé en main)"), Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(14.dp), tint = MarketCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Fiche Client", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
                }
            }
        }

        TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.5f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Calculate, contentDescription = null, tint = SignalOrange)
                Text("Bénéfice estimé (3 hypothèses)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                InfoTooltipButton(
                    title = "Bénéfice estimé",
                    message = "Trois scénarios de revente (prudent, conseillé, ambitieux) à partir du coût total engagé. Le bénéfice réel dépend du prix de vente final, des frais imprévus et du temps de vente.",
                    tint = TextSecondary
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Coût total engagé", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        "${ProfitabilityEngine.formatEuroInt(report.totalCost)} €",
                        style = MaterialTheme.typography.titleLarge.merge(TerminalMonoNumberStyle),
                        color = TextPrimary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Frais & réparations", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        "${ProfitabilityEngine.formatEuroInt(report.totalFeesAndRepairs)} €",
                        style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                        color = CautionAmber
                    )
                }
            }

            ScenarioCardRow(report.prudent, CautionAmber)
            ScenarioCardRow(report.realistic, BullishGreen)
            ScenarioCardRow(report.ambitious, MarketCyan)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                Text(
                    "Tous les frais sont modifiables manuellement selon le pays (${vehicle.originCountry}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Advanced dealer analysis: VAT regime, confirmed vs estimated vs unknown, capital cost
        TerminalCardContainer(borderColor = MarketCyan.copy(alpha = 0.45f)) {
            Text(
                text = "Options avancées : TVA, argent bloqué & coûts confirmés / estimés / inconnus",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VatRegime.entries.forEach { regime ->
                    FilterChip(
                        selected = vatRegimeName == regime.name,
                        onClick = { vatRegimeName = regime.name },
                        label = {
                            Text(
                                when (regime) {
                                    VatRegime.MARGIN -> "Régime marge"
                                    VatRegime.STANDARD_DEDUCTIBLE -> "TVA standard"
                                    VatRegime.EXEMPT -> "Hors TVA"
                                    VatRegime.UNKNOWN -> "À confirmer"
                                }
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MarketCyanContainer,
                            selectedLabelColor = MarketCyan
                        )
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = capitalDaysStr,
                    onValueChange = { capitalDaysStr = it.filter(Char::isDigit).take(3) },
                    label = { Text("Jours bloqués", style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = capitalRateStr,
                    onValueChange = { capitalRateStr = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                    label = { Text("Taux d'intérêt/an %", style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = warrantyStr,
                    onValueChange = { warrantyStr = it.filter(Char::isDigit).take(6) },
                    label = { Text("Réserve garantie €", style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = importStr,
                    onValueChange = { importStr = it.filter(Char::isDigit).take(6) },
                    label = { Text("Frais import €", style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            if (vehicle.missingFields.any { it.startsWith(LiveListingStockBuilder.IMPORT_ESTIMATE_NOTE) }) {
                Text(
                    text = "Les frais d'import estimés par l'app sont déjà dans Transport / Contrôle (et TVA dans Autres). Laisse « Frais import » à 0 sauf pour un coût en plus, sinon tu les comptes deux fois.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CautionAmber,
                    modifier = Modifier.testTag("import_double_count_hint")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = TerminalElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Coûts confirmés", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "${ProfitabilityEngine.formatEuroInt(advancedReport.confirmedCosts)} €",
                            style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                            color = BullishGreen
                        )
                    }
                }
                Surface(color = TerminalElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Coûts estimés", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "${ProfitabilityEngine.formatEuroInt(advancedReport.estimatedCosts)} €",
                            style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                            color = CautionAmber
                        )
                    }
                }
            }

            if (advancedReport.unknownCategories.isNotEmpty()) {
                Text(
                    text = "Coûts inconnus (non chiffrés) : ${advancedReport.unknownCategories.joinToString(" • ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CautionAmber
                )
            }
            Text(
                text = "Argent bloqué : ${advancedReport.capitalDays} j → ${ProfitabilityEngine.formatEuroInt(advancedReport.financingCost)} € • Bénéfice réaliste hors TVA : ${ProfitabilityEngine.formatEuroInt(advancedReport.realistic.netMargin)} € (rentabilité ${String.format("%.1f %%", advancedReport.realistic.roiPercent)})",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
            Text(
                text = "Prix d'achat visé : ${ProfitabilityEngine.formatEuroInt(advancedReport.targetBuyPrice)} € • Achat max conseillé : ${ProfitabilityEngine.formatEuroInt(advancedReport.maxBuyPrice)} €",
                style = MaterialTheme.typography.labelMedium,
                color = SignalOrange
            )
            Text(text = advancedReport.vatNote, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(text = advancedReport.assumptionsNote, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }

        TerminalCardContainer {
            Text("Montants achat, frais & revente (€)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)

            CostRowPair("Prix demandé", asking, { asking = it }, "Achat négocié", negotiated, { negotiated = it })
            CostRowPair("Déplacement", travel, { travel = it }, "Transport", transport, { transport = it })
            CostRowPair("Immatriculation", registration, { registration = it }, "Contrôle technique", inspection, { inspection = it })
            CostRowPair("Car-Pass", carPass, { carPass = it }, "Réparations", repair, { repair = it })
            CostRowPair("Nettoyage", cleaning, { cleaning = it }, "Frais admin", admin, { admin = it })
            CostRowPair("Frais de vente", sellingFees, { sellingFees = it }, "Autres dépenses", other, { other = it })

            Text("Prix de revente visés (3 hypothèses)", style = MaterialTheme.typography.labelMedium, color = SignalOrange)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericCostField("Prudent", resalePrudent, { resalePrudent = it }, Modifier.weight(1f))
                NumericCostField("Réaliste", resaleRealistic, { resaleRealistic = it }, Modifier.weight(1f))
                NumericCostField("Ambitieux", resaleAmbitious, { resaleAmbitious = it }, Modifier.weight(1f))
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        asking.toDoubleOrNull() ?: 0.0,
                        negotiated.toDoubleOrNull() ?: 0.0,
                        travel.toDoubleOrNull() ?: 0.0,
                        transport.toDoubleOrNull() ?: 0.0,
                        registration.toDoubleOrNull() ?: 0.0,
                        inspection.toDoubleOrNull() ?: 0.0,
                        carPass.toDoubleOrNull() ?: 0.0,
                        repair.toDoubleOrNull() ?: 0.0,
                        cleaning.toDoubleOrNull() ?: 0.0,
                        admin.toDoubleOrNull() ?: 0.0,
                        sellingFees.toDoubleOrNull() ?: 0.0,
                        other.toDoubleOrNull() ?: 0.0,
                        resalePrudent.toDoubleOrNull() ?: 0.0,
                        resaleRealistic.toDoubleOrNull() ?: 0.0,
                        resaleAmbitious.toDoubleOrNull() ?: 0.0
                    )
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_profitability_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Enregistrer le calcul")
            }
        }
    }
}

@Composable
private fun ScenarioCardRow(
    scenario: ScenarioResult,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = TerminalElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Hypothèse ${scenario.name}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = "Revente ${ProfitabilityEngine.formatEuroInt(scenario.resalePrice)} €",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val marginColor = if (scenario.netMargin >= 0) BullishGreen else AlertRed
                Text(
                    text = "${if (scenario.netMargin >= 0) "+" else ""}${ProfitabilityEngine.formatEuroInt(scenario.netMargin)} €",
                    style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                    color = marginColor
                )
                Text(
                    text = String.format("Rentabilité %.1f %%", scenario.roiPercent),
                    style = MaterialTheme.typography.labelSmall.merge(TerminalMonoNumberStyle),
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun CostRowPair(
    label1: String,
    value1: String,
    onChange1: (String) -> Unit,
    label2: String,
    value2: String,
    onChange2: (String) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumericCostField(label1, value1, onChange1, Modifier.weight(1f))
        NumericCostField(label2, value2, onChange2, Modifier.weight(1f))
    }
}

@Composable
private fun NumericCostField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier
    )
}
