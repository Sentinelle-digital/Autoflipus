package com.sentinelledigital.autoflip.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.LiveWebListingCard
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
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
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState

private data class AutoScanFocusPreset(
    val label: String,
    val query: String,
    val country: String,
    val maxBudget: String,
    val includeCommercial: Boolean
)

private val autoScanPresets = listOf(
    AutoScanFocusPreset("Tout scanner", "voitures occasion et utilitaires bonnes affaires", "Tous", "", true),
    AutoScanFocusPreset("Bonnes affaires < 15k", "voiture occasion bonne affaire fiable", "Tous", "15000", false),
    AutoScanFocusPreset("Pépites < 1000", "voiture occasion", "Tous", "1000", true),
    AutoScanFocusPreset("Utilitaires / Pro", "fourgon utilitaire camionnette trafic transit sprinter", "Tous", "", true),
    AutoScanFocusPreset("Belgique", "voiture occasion Belgique Car-Pass", "BE", "", true),
    AutoScanFocusPreset("France", "voiture occasion France controle technique", "FR", "", true),
    AutoScanFocusPreset("Allemagne", "voiture occasion Allemagne export", "DE", "", true)
)

/** Résultat visible juste sous le bouton : ce qui a été lu, et si c'est l'IA ou l'analyse locale. */
@Composable
internal fun AiAnalysisResultBanner(draft: ParsedListingDraft, aiEnabled: Boolean = BuildConfig.AI_ENABLED) {
    val byAi = draft.extractionSource.startsWith("Analyse IA")
    // Without AI the local reading is the normal way, not a fallback to warn about.
    val asExpected = byAi || !aiEnabled
    val accent = if (asExpected) BullishGreen else CautionAmber
    val vehicle = draft.vehicle
    val facts = listOfNotNull(
        vehicle.year.takeIf { draft.hasYear && it > 0 }?.toString(),
        vehicle.mileageKm.takeIf { draft.hasMileage && it > 0 }?.let { "$it km" },
        vehicle.askingPrice.takeIf { draft.hasPrice && it > 0 }?.let { "${it.toInt()} €" }
    )
    Surface(
        color = if (asExpected) BullishGreenContainer else CautionAmberContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analyzer_ai_result")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (byAi) "Analyse IA terminée" else if (!aiEnabled) "Annonce lue" else draft.extractionSource,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
            Text(
                text = (listOf("${vehicle.brand} ${vehicle.model}".trim()) + facts).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Text(
                text = "Vérifie la fiche remplie plus bas, puis touche « Enregistrer ce véhicule ».",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListingAnalyzerScreen(
    liveSearchQuery: String,
    liveCountryFilter: String,
    liveMaxBudget: String,
    liveIncludeCommercial: Boolean,
    liveListingsState: AiTaskState<LiveWebSearchResult>,
    aiExtractionState: AiTaskState<ParsedListingDraft>,
    isSaving: Boolean,
    onQueryChange: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    onMaxBudgetChange: (String) -> Unit,
    onIncludeCommercialChange: (Boolean) -> Unit,
    onAutoScanAllSites: (query: String, country: String, maxBudget: String, includeCommercial: Boolean) -> Unit,
    onFollowLiveListing: (LiveWebListing) -> Unit,
    /** Link or text of one advert. */
    onAnalyzeAdvert: (String) -> Unit,
    onAnalyzeScreenshot: (Uri) -> Unit,
    onImportBatch: (String, ListingSourceFormat) -> Unit,
    onSaveVehicle: (
        vehicle: Vehicle,
        rawText: String?,
        format: ListingSourceFormat,
        mode: String,
        scamHints: List<String>,
        docs: List<Triple<DocumentType, String, String>>
    ) -> Unit,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false,
    /** Ouvre directement la carte d'analyse IA (raccourcis « Analyse IA »), au lieu de la laisser repliée. */
    startWithAiAnalysis: Boolean = false,
    /** Texte d'annonce déjà connu (annonce partagée depuis une autre application). */
    initialListingText: String = "",
    aiEnabled: Boolean = BuildConfig.AI_ENABLED,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedSiteFilter by remember { mutableStateOf<String?>(null) }
    var showManualTools by remember(startWithAiAnalysis) { mutableStateOf(startWithAiAnalysis) }
    var selectedManualTab by remember { mutableIntStateOf(0) }
    var showOtherWays by remember { mutableStateOf(false) }

    var pastedText by remember(initialListingText) { mutableStateOf(initialListingText) }
    var sourcePlatform by remember { mutableStateOf("Annonce collée") }
    var batchContent by remember { mutableStateOf("") }

    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var yearStr by remember { mutableStateOf("2021") }
    var mileageStr by remember { mutableStateOf("") }
    var engine by remember { mutableStateOf("") }
    var fuel by remember { mutableStateOf("Essence") }
    var powerStr by remember { mutableStateOf("") }
    var gearbox by remember { mutableStateOf("Automatique") }
    var euroStandard by remember { mutableStateOf("Euro 6d") }
    var askingPriceStr by remember { mutableStateOf("") }
    var originCountry by remember { mutableStateOf("BE") }
    var location by remember { mutableStateOf("") }
    var sellerType by remember { mutableStateOf("PRIVATE") }
    var vin by remember { mutableStateOf("") }
    var listingUrl by remember { mutableStateOf("") }
    var equipmentText by remember { mutableStateOf("") }
    var missingFields by remember { mutableStateOf<List<String>>(emptyList()) }
    var scamHints by remember { mutableStateOf<List<String>>(emptyList()) }
    var extractionSource by remember { mutableStateOf("Saisie manuelle") }

    val attachedMedia = remember { mutableStateListOf<Triple<DocumentType, String, String>>() }

    LaunchedEffect(aiExtractionState) {
        if (aiExtractionState is AiTaskState.Success) {
            showManualTools = true
            val v = aiExtractionState.data.vehicle
            brand = v.brand
            model = v.model
            version = v.version
            yearStr = if (aiExtractionState.data.hasYear) v.year.toString() else ""
            mileageStr = if (v.mileageKm > 0) v.mileageKm.toString() else ""
            engine = v.engine
            fuel = v.fuel
            powerStr = if (v.powerHp > 0) v.powerHp.toString() else ""
            gearbox = v.gearbox
            euroStandard = v.euroStandard
            askingPriceStr = if (v.askingPrice > 0) v.askingPrice.toInt().toString() else ""
            originCountry = v.originCountry
            location = v.location
            sellerType = v.sellerType
            vin = v.vin
            listingUrl = v.listingUrl
            sourcePlatform = v.sourcePlatform
            equipmentText = v.equipment.joinToString(", ")
            missingFields = v.missingFields
            scamHints = aiExtractionState.data.detectedScamHints
            extractionSource = aiExtractionState.data.extractionSource
        }
    }

    val csvJsonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                batchContent = text
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        uris.forEachIndexed { idx, uri ->
            attachedMedia += Triple(DocumentType.PHOTO, "Photo annonce #${attachedMedia.size + idx + 1}", uri.toString())
        }
    }

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onAnalyzeScreenshot(uri) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            attachedMedia += Triple(DocumentType.DOCUMENT, uri.lastPathSegment ?: "Document véhicule", uri.toString())
        }
    }

    val isAutoScanning = liveListingsState is AiTaskState.Loading

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Analyse tous sites",
                subtitle = "Un clic : les offres réelles des portails BE · NL · LU · FR · DE · ES"
            )
        }

        // Paste one advert (Facebook / WhatsApp / site) or import a file: kept at the top so it is found at once.
        item {
            TerminalCardContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showManualTools = !showManualTools }
                        .testTag("analyzer_ai_card_header"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = SignalOrange,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (aiEnabled) "Analyse IA d'une annonce" else "Analyser une annonce",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (aiEnabled) "Colle un lien, ou envoie une capture d'écran" else "Colle son lien ou son texte",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { showManualTools = !showManualTools }) {
                        Icon(
                            if (showManualTools) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = tr(if (showManualTools) "Replier l'analyse" else "Ouvrir l'analyse"),
                            tint = SignalOrange
                        )
                    }
                }

                AnimatedVisibility(visible = showManualTools) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (selectedManualTab == 0) {
                            val isAnalyzing = aiExtractionState is AiTaskState.Loading
                            OutlinedTextField(
                                value = pastedText,
                                onValueChange = { pastedText = it },
                                label = { Text("Lien ou texte de l'annonce") },
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("analyzer_paste_input")
                            )

                            Button(
                                onClick = { onAnalyzeAdvert(pastedText) },
                                enabled = !isAnalyzing && pastedText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SignalOrange,
                                    contentColor = TerminalObsidian
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("analyzer_ai_extract_button")
                            ) {
                                Text(if (isAnalyzing) "Je lis l'annonce..." else "Analyser")
                            }

                            if (aiEnabled) OutlinedButton(
                                onClick = {
                                    screenshotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                enabled = !isAnalyzing,
                                border = BorderStroke(1.dp, TerminalBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("analyzer_screenshot_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp), tint = MarketCyan)
                                Spacer(Modifier.width(8.dp))
                                Text("Envoyer une capture d'écran", color = TextPrimary)
                            }

                            if (aiExtractionState is AiTaskState.Success) {
                                AiAnalysisResultBanner(aiExtractionState.data, aiEnabled)
                            }

                            if (aiExtractionState is AiTaskState.Error) {
                                Surface(
                                    color = AlertRedContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = aiExtractionState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AlertRed,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        if (showOtherWays) {
                            TabRow(
                                selectedTabIndex = selectedManualTab,
                                containerColor = TerminalElevated,
                                contentColor = SignalOrange
                            ) {
                                Tab(
                                    selected = selectedManualTab == 0,
                                    onClick = { selectedManualTab = 0 },
                                    text = { Text("Lien / texte") }
                                )
                                Tab(
                                    selected = selectedManualTab == 1,
                                    onClick = { selectedManualTab = 1 },
                                    text = { Text("CSV / JSON") }
                                )
                                Tab(
                                    selected = selectedManualTab == 2,
                                    onClick = { selectedManualTab = 2 },
                                    text = { Text("Manuel") }
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { showOtherWays = true },
                                modifier = Modifier.testTag("analyzer_other_ways_button")
                            ) {
                                Text("Remplir à la main ou importer un fichier", color = TextSecondary)
                            }
                        }

                        if (selectedManualTab == 1) {
                            OutlinedButton(
                                onClick = { csvJsonPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/plain")) },
                                border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.FileUpload, contentDescription = null, tint = MarketCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Choisir un fichier CSV / JSON", color = MarketCyan)
                            }

                            OutlinedTextField(
                                value = batchContent,
                                onValueChange = { batchContent = it },
                                label = { Text("Ou coller le contenu CSV / JSON ici") },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    val fmt = if (batchContent.trim().startsWith("[") || batchContent.trim().startsWith("{")) {
                                        ListingSourceFormat.JSON
                                    } else {
                                        ListingSourceFormat.CSV
                                    }
                                    onImportBatch(batchContent, fmt)
                                },
                                enabled = batchContent.isNotBlank() && !isSaving,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Importer les véhicules")
                            }
                        }

                        // The sheet to check and save: once an advert was read, or to fill in by hand.
                        if (selectedManualTab == 2 || (selectedManualTab == 0 && aiExtractionState is AiTaskState.Success)) {
                            if (missingFields.isNotEmpty() || scamHints.isNotEmpty()) {
                                Surface(
                                    color = CautionAmberContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Filled.Warning, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(16.dp))
                                            Text("Données manquantes ($extractionSource)", style = MaterialTheme.typography.labelLarge, color = CautionAmber)
                                        }
                                        if (missingFields.isNotEmpty()) {
                                            Text(missingFields.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        }
                                        scamHints.forEach { hint ->
                                            Text("• $hint", style = MaterialTheme.typography.bodySmall, color = AlertRed)
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = brand,
                                    onValueChange = { brand = it },
                                    label = { Text("Marque *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("analyzer_brand_input")
                                )
                                OutlinedTextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = { Text("Modèle *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("analyzer_model_input")
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = yearStr,
                                    onValueChange = { yearStr = it.filter(Char::isDigit) },
                                    label = { Text("Année") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = mileageStr,
                                    onValueChange = { mileageStr = it.filter(Char::isDigit) },
                                    label = { Text("Km") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = askingPriceStr,
                                    onValueChange = { askingPriceStr = it.filter(Char::isDigit) },
                                    label = { Text("Prix (€)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("analyzer_price_input")
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = fuel,
                                    onValueChange = { fuel = it },
                                    label = { Text("Carburant") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = gearbox,
                                    onValueChange = { gearbox = it },
                                    label = { Text("Boîte") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("BE", "FR", "DE", "OTHER").forEach { code ->
                                    FilterChip(
                                        selected = originCountry == code,
                                        onClick = { originCountry = code },
                                        label = { Text(code) }
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = location,
                                    onValueChange = { location = it },
                                    label = { Text("Ville") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = vin,
                                    onValueChange = { vin = it.uppercase() },
                                    label = { Text("VIN (optionnel)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    border = BorderStroke(1.dp, TerminalBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = MarketCyan)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Photos (${attachedMedia.count { it.first == DocumentType.PHOTO }})", color = TextPrimary)
                                }
                                OutlinedButton(
                                    onClick = { docPicker.launch(arrayOf("application/pdf", "image/*", "text/plain")) },
                                    border = BorderStroke(1.dp, TerminalBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalOrange)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Docs (${attachedMedia.count { it.first == DocumentType.DOCUMENT }})", color = TextPrimary)
                                }
                            }

                            if (attachedMedia.isNotEmpty()) {
                                attachedMedia.forEach { (type, title, _) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(14.dp))
                                        Text("${type.label} : $title", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val asking = askingPriceStr.toDoubleOrNull() ?: 0.0
                                    val strategy = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.suggestDealStrategy(
                                        askingPrice = asking,
                                        targetMarginPercent = targetMarginPercent,
                                        originCountry = originCountry
                                    )
                                    val realist = strategy.targetResaleClient
                                    val equipList = equipmentText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                    val vehicle = Vehicle(
                                        brand = brand.ifBlank { "À préciser" },
                                        model = model.ifBlank { "Modèle" },
                                        version = version,
                                        year = yearStr.toIntOrNull()?.coerceIn(1950, 2035) ?: 2020,
                                        mileageKm = mileageStr.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                        engine = engine,
                                        fuel = fuel.ifBlank { "À vérifier" },
                                        powerHp = powerStr.toIntOrNull() ?: 0,
                                        gearbox = gearbox.ifBlank { "À vérifier" },
                                        euroStandard = euroStandard.ifBlank { "Inconnue" },
                                        originCountry = originCountry,
                                        location = location,
                                        sellerType = sellerType,
                                        askingPrice = asking,
                                        negotiatedPrice = strategy.recommendedNegotiatedBuy,
                                        resalePrudent = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.roundPsychologicalRetailPrice(realist * 0.94),
                                        resaleRealistic = realist,
                                        resaleAmbitious = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.roundPsychologicalRetailPrice(realist * 1.06),
                                        vin = vin,
                                        sourcePlatform = sourcePlatform,
                                        listingUrl = listingUrl,
                                        equipment = equipList,
                                        missingFields = missingFields
                                    )
                                    onSaveVehicle(
                                        vehicle,
                                        pastedText.takeIf { it.isNotBlank() },
                                        if (selectedManualTab == 2) ListingSourceFormat.MANUAL else ListingSourceFormat.TEXT,
                                        extractionSource,
                                        scamHints,
                                        attachedMedia.toList()
                                    )
                                },
                                enabled = !isSaving && (brand.isNotBlank() || model.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BullishGreen,
                                    contentColor = TerminalObsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("analyzer_save_vehicle_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isSaving) "Enregistrement..." else "Enregistrer ce véhicule")
                            }
                        }
                    }
                }
            }
        }

        // PRIMARY 1-TAP AUTOMATIC MULTI-SITE ANALYZER CARD (Zero mandatory form!)
        item {
            TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.55f)) {
                OutlinedTextField(
                    value = liveSearchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Optionnel : ex. Golf, BMW 320d, utilitaire...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SignalOrange) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            selectedSiteFilter = null
                            onAutoScanAllSites(liveSearchQuery, liveCountryFilter, liveMaxBudget, liveIncludeCommercial)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analyzer_auto_query_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    autoScanPresets.forEach { preset ->
                        AssistChip(
                            onClick = {
                                selectedSiteFilter = null
                                onQueryChange(preset.query)
                                onCountryChange(preset.country)
                                onMaxBudgetChange(preset.maxBudget)
                                onIncludeCommercialChange(preset.includeCommercial)
                                onAutoScanAllSites(preset.query, preset.country, preset.maxBudget, preset.includeCommercial)
                            },
                            label = { Text(preset.label) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = TerminalElevated,
                                labelColor = TextPrimary
                            ),
                            border = BorderStroke(1.dp, TerminalBorder)
                        )
                    }
                }

                Button(
                    onClick = {
                        selectedSiteFilter = null
                        val queryToRun = liveSearchQuery.ifBlank { "voitures occasion et utilitaires bonnes affaires" }
                        onAutoScanAllSites(queryToRun, liveCountryFilter, liveMaxBudget, liveIncludeCommercial)
                    },
                    enabled = !isAutoScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalOrange,
                        contentColor = TerminalObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("analyzer_auto_scan_all_button")
                ) {
                    if (isAutoScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = TerminalObsidian,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Analyse de tous les sites en cours...",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Scanner tous les sites",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // AUTOMATIC MULTI-SITE OFFERS RESULTS
        when (liveListingsState) {
            is AiTaskState.Idle -> Unit
            is AiTaskState.Loading -> {
                item {
                    TerminalCardContainer {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = SignalOrange,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "Collecte des offres réelles en cours sur tous les portails BE / FR / DE / NL...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    EmptyTerminalState(
                        icon = Icons.Filled.Public,
                        title = "Analyse web indisponible",
                        subtitle = liveListingsState.message,
                        actionLabel = "Réessayer le scan",
                        onAction = {
                            onAutoScanAllSites(
                                liveSearchQuery.ifBlank { "voitures occasion et utilitaires bonnes affaires" },
                                liveCountryFilter,
                                liveMaxBudget,
                                liveIncludeCommercial
                            )
                        }
                    )
                }
            }
            is AiTaskState.Success -> {
                val result = liveListingsState.data
                val allListings = result.listings
                val siteCounts = allListings.groupingBy { it.sourcePlatform }.eachCount()
                val visibleListings = if (selectedSiteFilter == null) {
                    allListings
                } else {
                    allListings.filter { it.sourcePlatform == selectedSiteFilter }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = "${allListings.size} offres analysées sur ${siteCounts.size} sites",
                                textColor = BullishGreen,
                                containerColor = BullishGreenContainer
                            )
                            Text(
                                text = "Temps réel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MarketCyan
                            )
                        }

                        if (siteCounts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSiteFilter == null,
                                    onClick = { selectedSiteFilter = null },
                                    label = { Text("Tous (${allListings.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SignalOrangeContainer,
                                        selectedLabelColor = SignalOrange
                                    )
                                )
                                siteCounts.forEach { (platform, count) ->
                                    FilterChip(
                                        selected = selectedSiteFilter == platform,
                                        onClick = {
                                            selectedSiteFilter = if (selectedSiteFilter == platform) null else platform
                                        },
                                        label = { Text("$platform ($count)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MarketCyanContainer,
                                            selectedLabelColor = MarketCyan
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                if (visibleListings.isEmpty()) {
                    item {
                        EmptyTerminalState(
                            icon = Icons.Filled.Search,
                            title = "Aucune offre retournée",
                            subtitle = "Appuyez sur « Analyser tous les sites automatiquement » pour relancer le scan.",
                            actionLabel = "Réessayer",
                            onAction = {
                                selectedSiteFilter = null
                                onAutoScanAllSites("voitures occasion et utilitaires bonnes affaires", "Tous", "", true)
                            }
                        )
                    }
                } else {
                    items(visibleListings, key = { "analyzer_live_${it.id}" }) { listing ->
                        LiveWebListingCard(
                            listing = listing,
                            isSaving = isSaving,
                            onFollow = onFollowLiveListing,
                            targetMarginPercent = targetMarginPercent,
                            isDiscreetClientMode = isDiscreetClientMode
                        )
                    }
                }
            }
        }

    }
}
