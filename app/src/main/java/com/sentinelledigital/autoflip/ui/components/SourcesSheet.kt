package com.sentinelledigital.autoflip.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Background
import com.sentinelledigital.autoflip.ui.theme.Border
import com.sentinelledigital.autoflip.ui.theme.Danger
import com.sentinelledigital.autoflip.ui.theme.DangerMuted
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.PrimaryMuted
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.SurfaceElevated
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary

private const val FAILED_KEY = "FAILED"
private val countryOrder = listOf("BE", "NL", "LU", "FR", "DE", "ES", "IT", "AT", "PT")

/**
 * Clean "Sources actives" panel: grouped by country, one row per source with status dot,
 * listing count, latency and an on/off switch that hides that source's listings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSourcesSheet(
    reports: List<SourceFetchReport>,
    lastSyncLabel: String,
    isRefreshing: Boolean,
    disabledSourceIds: Set<String>,
    onToggleSource: (SourceFetchReport, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Border) }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .testTag("sources_sheet"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sources actives",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        AutoFlipPrimaryButton(
                            text = if (isRefreshing) "En cours…" else "Actualiser",
                            onClick = onRefresh,
                            enabled = !isRefreshing,
                            leadingIcon = Icons.Filled.Refresh,
                            height = 40.dp,
                            testTag = "sources_refresh_button"
                        )
                    }
                    Text(
                        text = "Dernière synchronisation · $lastSyncLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (reports.isNotEmpty()) {
                val okCount = reports.count { it.status == SourceStatus.OK }
                val failedCount = reports.count { it.status != SourceStatus.OK && it.status != SourceStatus.EMPTY }
                val totalListings = reports.sumOf { it.resultCount }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceElevated, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        SourceStat("Actives", okCount.toString(), Primary, Modifier.weight(1f))
                        SourceStat("Annonces", totalListings.toString(), TextPrimary, Modifier.weight(1f))
                        SourceStat("En échec", failedCount.toString(), if (failedCount > 0) Danger else TextSecondary, Modifier.weight(1f))
                    }
                }
            }

            if (reports.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceElevated, RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Aucune source interrogée pour le moment", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            "Lance une recherche pour voir l'état, le nombre d'annonces et la latence de chaque site.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                // Failed sources first: they are the ones to look at.
                val (failed, answered) = reports.partition { it.status != SourceStatus.OK && it.status != SourceStatus.EMPTY }
                val grouped = answered.groupBy { report ->
                    val c = report.country.trim().uppercase()
                    if (c in countryOrder) c else "INTL"
                }
                val orderedKeys = listOf(FAILED_KEY).filter { failed.isNotEmpty() } +
                    countryOrder.filter { grouped.containsKey(it) } + listOf("INTL").filter { grouped.containsKey(it) }
                orderedKeys.forEach { key ->
                    val sources = (if (key == FAILED_KEY) failed else grouped[key].orEmpty()).sortedBy { it.label.lowercase() }
                    item(key = "header_$key") {
                        Text(
                            text = when (key) {
                                FAILED_KEY -> "EN ÉCHEC"
                                "INTL" -> "INTERNATIONAL"
                                else -> countryName(key).uppercase()
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextTertiary,
                            modifier = Modifier.padding(top = 8.dp, start = 2.dp)
                        )
                    }
                    item(key = "group_$key") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceElevated.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        ) {
                            sources.forEachIndexed { index, report ->
                                SourceRow(
                                    report = report,
                                    enabled = report.sourceId !in disabledSourceIds,
                                    onToggle = { enabled -> onToggleSource(report, enabled) }
                                )
                                if (index != sources.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        thickness = 1.dp,
                                        color = Border
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    Text(
                        text = "Désactiver une source masque ses annonces pour cette recherche. Les autres sources continuent normalement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceStat(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = valueColor)
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }
}

@Composable
private fun SourceRow(
    report: SourceFetchReport,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val dotColor = when {
        !enabled -> TextTertiary
        report.status == SourceStatus.OK -> Primary
        report.status == SourceStatus.EMPTY -> TextTertiary
        else -> Danger
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            .testTag("source_row_${report.sourceId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(dotColor, CircleShape)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${countryFlag(report.country)} ${report.label}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) TextPrimary else TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val latency = if (report.durationMs > 0) " · ${report.durationMs} ms" else ""
            val detail = when (report.status) {
                SourceStatus.OK -> "${report.resultCount} annonce${if (report.resultCount > 1) "s" else ""}$latency"
                SourceStatus.EMPTY -> "Aucun résultat$latency"
                SourceStatus.HTTP_ERROR -> "Erreur HTTP ${report.httpCode ?: "?"}$latency"
                else -> {
                    val code = report.httpCode?.let { " (HTTP $it)" }.orEmpty()
                    "${report.status.label}$code$latency"
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    !enabled -> TextTertiary
                    report.status == SourceStatus.OK -> TextSecondary
                    report.status == SourceStatus.EMPTY -> TextTertiary
                    else -> Danger
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Background,
                checkedTrackColor = Primary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Surface,
                uncheckedBorderColor = Border
            ),
            modifier = Modifier.testTag("source_switch_${report.sourceId}")
        )
    }
}
