package com.sentinelledigital.autoflip.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sentinelledigital.autoflip.data.catalog.VehicleCatalogLoader
import com.sentinelledigital.autoflip.domain.catalog.CatalogBrand
import com.sentinelledigital.autoflip.domain.catalog.CatalogGeneration
import com.sentinelledigital.autoflip.domain.catalog.CatalogModel
import com.sentinelledigital.autoflip.domain.catalog.VehicleCatalog
import com.sentinelledigital.autoflip.domain.catalog.VehiclePick
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Background
import com.sentinelledigital.autoflip.ui.theme.Border
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scrollable brand → model → generation picker over the full catalogue. Each step has its
 * own search box, so a list of several hundred brands stays quick to use.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehiclePickerDialog(
    onDismiss: () -> Unit,
    onPick: (VehiclePick) -> Unit,
    initialCategory: String = ""
) {
    val context = LocalContext.current
    var loaded by remember { mutableStateOf(VehicleCatalog.isLoaded) }
    LaunchedEffect(Unit) {
        if (!loaded) {
            withContext(Dispatchers.IO) { VehicleCatalogLoader.ensureLoaded(context) }
            loaded = VehicleCatalog.isLoaded
        }
    }
    var category by remember { mutableStateOf(initialCategory) }
    var brand by remember { mutableStateOf<CatalogBrand?>(null) }
    var model by remember { mutableStateOf<CatalogModel?>(null) }
    var typed by remember { mutableStateOf("") }

    fun back() {
        typed = ""
        when {
            model != null -> model = null
            brand != null -> brand = null
            else -> onDismiss()
        }
    }
    BackHandler { back() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .systemBarsPadding()
                .testTag("vehicle_picker")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                IconButton(onClick = ::back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Retour"), tint = TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            model != null -> "${brand?.brand} ${model?.name}"
                            brand != null -> brand!!.brand
                            else -> "Choisir une marque"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            model != null -> "Choisis la génération (années, carburant, norme Euro)"
                            brand != null -> "${VehicleCatalog.modelsOf(brand!!, category = category).size} modèles"
                            else -> "${VehicleCatalog.searchBrands("", category).size} marques • ${VehicleCatalog.modelCount} modèles"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Fermer"), tint = TextSecondary)
                }
            }

            if (!loaded) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Primary)
                }
                return@Column
            }

            if (model == null) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    placeholder = { Text(if (brand == null) "Marque ou modèle (ex. Golf, TMAX)…" else "Modèle…", color = TextTertiary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = Border,
                        cursorColor = Primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .testTag("vehicle_picker_search")
                )
            }
            if (brand == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleCatalog.CATEGORY_LABELS.forEach { (key, label) ->
                        AutoFlipFilterChip(text = label, selected = category == key, onClick = { category = key })
                    }
                }
            }

            when {
                brand == null -> BrandStep(typed, category) { picked, pickedModel ->
                    brand = picked
                    model = pickedModel
                    typed = ""
                }
                model == null -> ModelStep(
                    brand = brand!!,
                    typed = typed,
                    category = category,
                    onAllModels = { onPick(VehiclePick(brand!!)) },
                    onModel = { model = it; typed = "" }
                )
                else -> GenerationStep(brand!!, model!!, onPick)
            }
        }
    }
}

@Composable
private fun BrandStep(typed: String, category: String, onBrand: (CatalogBrand, CatalogModel?) -> Unit) {
    val brands = remember(typed, category, VehicleCatalog.revision) { VehicleCatalog.searchBrands(typed, category) }
    // A model typed without its brand ("Golf", "Tmax") is offered directly.
    val models = remember(typed, category, VehicleCatalog.revision) {
        if (typed.trim().length >= 2) VehicleCatalog.searchModels(typed, limit = 15, category = category) else emptyList()
    }
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("vehicle_picker_brands")) {
        if (models.isNotEmpty()) {
            item { SectionLabel("Modèles") }
            items(models, key = { "m:${it.first.brand}:${it.second.name}" }) { (b, m) ->
                PickerRow(
                    title = "${b.brand} ${m.name}",
                    subtitle = modelSubtitle(m),
                    onClick = { onBrand(b, m) }
                )
            }
            if (brands.isNotEmpty()) item { SectionLabel("Marques") }
        }
        var lastLetter = ' '
        brands.forEach { b ->
            val letter = VehicleCatalog.fold(b.brand).firstOrNull()?.uppercaseChar() ?: '#'
            if (letter != lastLetter && typed.isBlank()) {
                lastLetter = letter
                item(key = "h:$letter") { SectionLabel(letter.toString()) }
            }
            item(key = "b:${b.brand}") {
                PickerRow(
                    title = b.brand,
                    subtitle = "${b.models.size} modèles" + (b.country.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                    onClick = { onBrand(b, null) }
                )
            }
        }
        if (brands.isEmpty() && models.isEmpty()) {
            item { EmptyLine("Aucune marque trouvée") }
        }
    }
}

@Composable
private fun ModelStep(
    brand: CatalogBrand,
    typed: String,
    category: String,
    onAllModels: () -> Unit,
    onModel: (CatalogModel) -> Unit
) {
    val models = remember(brand, typed, category) {
        VehicleCatalog.modelsOf(brand, typed, category).ifEmpty { VehicleCatalog.modelsOf(brand, typed) }
    }
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("vehicle_picker_models")) {
        item {
            PickerRow(title = "Tous les modèles ${brand.brand}", subtitle = "Chercher toute la marque", onClick = onAllModels, accent = true)
        }
        items(models, key = { it.name }) { m ->
            PickerRow(title = m.name, subtitle = modelSubtitle(m), onClick = { onModel(m) })
        }
        if (models.isEmpty()) item { EmptyLine("Aucun modèle trouvé") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerationStep(brand: CatalogBrand, model: CatalogModel, onPick: (VehiclePick) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("vehicle_picker_generations")) {
        item {
            PickerRow(
                title = "Toutes les générations",
                subtitle = model.firstYear?.let { "$it–${model.lastYear ?: "auj."}" } ?: "",
                onClick = { onPick(VehiclePick(brand, model)) },
                accent = true
            )
        }
        items(model.generations.sortedByDescending { it.from }, key = { "${it.name}:${it.from}" }) { gen ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(VehiclePick(brand, model, gen)) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = listOf(gen.name, gen.code.takeIf { it.isNotBlank() }?.let { "($it)" }).filterNotNull().joinToString(" "),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Text(
                    text = gen.yearsLabel + (gen.euro.takeIf { it.isNotEmpty() }?.let { " • " + euroRange(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (gen.fuels.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        gen.fuels.forEach { fuel ->
                            AutoFlipFilterChip(
                                text = fuel,
                                selected = false,
                                onClick = { onPick(VehiclePick(brand, model, gen, fuel)) }
                            )
                        }
                    }
                } else if (gen.fuels.size == 1) {
                    Text(gen.fuels.first(), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                }
            }
            HorizontalDivider(color = Border)
        }
    }
}

private fun euroRange(norms: List<String>): String =
    if (norms.size <= 1) norms.firstOrNull().orEmpty() else "${norms.first()} → ${norms.last()}"

private fun modelSubtitle(model: CatalogModel): String {
    val years = model.firstYear?.let { "$it–${model.lastYear ?: "auj."}" }
    val gens = model.generations.size.takeIf { it > 1 }?.let { "$it générations" }
    return listOfNotNull(years, gens, model.fuels.take(4).joinToString(", ").takeIf { it.isNotBlank() }).joinToString(" • ")
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = Primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun EmptyLine(text: String) {
    Text(text, color = TextTertiary, modifier = Modifier.padding(16.dp))
}

@Composable
private fun PickerRow(title: String, subtitle: String, onClick: () -> Unit, accent: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal),
            color = if (accent) Primary else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    HorizontalDivider(color = Border)
}
