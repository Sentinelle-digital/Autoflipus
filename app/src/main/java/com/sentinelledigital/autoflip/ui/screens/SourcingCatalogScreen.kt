package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.data.security.SafeLinks

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.marketplace.CatalogPage
import com.sentinelledigital.autoflip.domain.marketplace.MarketplaceRegistry
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

/**
 * Complete sourcing directory: every market (Benelux, FR, DE, ES) x every category x every
 * platform, with the current filters encoded in each generated search URL.
 */
@Composable
fun SourcingCatalogScreen(
    baseFilters: SearchFilters,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var country by remember { mutableStateOf(baseFilters.regionOrCountry.takeIf { it.isNotBlank() } ?: "Tous") }
    var category by remember { mutableStateOf(baseFilters.category) }
    var language by remember { mutableStateOf(baseFilters.language) }

    val filters = remember(baseFilters, country, category, language) {
        baseFilters.copy(
            regionOrCountry = country,
            category = category,
            language = language
        )
    }
    val pages = remember(filters) { SourcingCatalogEngine.catalogPages(filters, country) }
    val grouped = remember(pages) { pages.groupBy { it.platformId.countryTag } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = tr("Retour"), tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Catalogue de sourcing", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("Tous les marchés, catégories et filtres en pages prêtes à ouvrir", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                StatusPill("${pages.size} pages", MarketCyan, MarketCyanContainer)
            }
        }

        item {
            TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.4f)) {
                Text("1. Marché", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourcingMarkets.options.forEach { market ->
                        FilterChip(
                            selected = country.equals(market.code, ignoreCase = true),
                            onClick = { country = market.code },
                            label = { Text(market.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalOrangeContainer,
                                selectedLabelColor = SignalOrange
                            ),
                            modifier = Modifier.testTag("catalog_market_${market.code}")
                        )
                    }
                }

                Text("2. Langue", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourcingLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = language == lang,
                            onClick = { language = lang },
                            label = { Text(lang.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MarketCyanContainer,
                                selectedLabelColor = MarketCyan
                            )
                        )
                    }
                }

                Text("3. Catégorie", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text("${cat.icon} ${SourcingCatalogEngine.categoryLabel(cat, language)}", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BullishGreenContainer,
                                selectedLabelColor = BullishGreen
                            ),
                            modifier = Modifier.testTag("catalog_category_${cat.name}")
                        )
                    }
                }

                Text(
                    text = "Les filtres de la recherche (prix, année, km, carburant, boîte, vendeur, tri, provenance) sont repris dans chaque lien. Les annonces affichées dans l'app sont aussi filtrées localement, y compris sur la norme Euro.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (pages.isEmpty()) {
            item {
                TerminalCardContainer {
                    Text(
                        "Aucun site pour ce marché. Choisis « Tous » ou « Benelux ».",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        grouped.forEach { (countryTag, countryPages) ->
            item {
                Text(
                    text = when (countryTag) {
                        "EU" -> "Réseaux sociaux & Europe"
                        "BE" -> "Belgique / België"
                        "NL" -> "Pays-Bas / Nederland"
                        "LU" -> "Luxembourg / Lëtzebuerg"
                        "FR" -> "France"
                        "DE" -> "Allemagne / Deutschland"
                        "ES" -> "Espagne / España"
                        else -> countryTag
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MarketCyan
                )
            }
            items(countryPages, key = { "${it.platformId.name}_${it.url.hashCode()}" }) { page ->
                CatalogPageCard(page = page) { url ->
                    runCatching { SafeLinks.open(context, url) }
                }
            }
        }
    }
}

@Composable
private fun CatalogPageCard(page: CatalogPage, onOpen: (String) -> Unit) {
    TerminalCardContainer(borderColor = TerminalCard) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = MarketCyan, modifier = Modifier.size(15.dp))
                    Text(page.platformId.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                Text(page.platformId.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(
                    page.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onOpen(page.url) },
                colors = ButtonDefaults.buttonColors(containerColor = TerminalCard, contentColor = SignalOrange),
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Ouvrir", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
            }
        }
    }
}
