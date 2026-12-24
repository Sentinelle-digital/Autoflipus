package com.sentinelledigital.autoflip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.FindingStatus
import com.sentinelledigital.autoflip.domain.engine.ScamFlag
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.RiskRecommendation
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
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
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalMonoNumberStyle
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

@Composable
fun AntiScamRadarScreen(
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
    riskAssessments: List<RiskAssessment>,
    vehicleChecks: List<VehicleCheck>,
    onSelectVehicle: (String) -> Unit,
    onToggleFlag: (String, List<String>, String, List<VehicleCheck>) -> Unit,
    onToggleCheck: (String, String, String, Boolean, List<String>, List<VehicleCheck>) -> Unit,
    onGoToAnalyzer: () -> Unit,
    isDiscreetClientMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val selectedVehicle = vehicles.firstOrNull { it.id == selectedVehicleId } ?: vehicles.firstOrNull()
    val dutchPlate = rememberDutchPlateState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = if (isDiscreetClientMode) "Contrôle & Conformité" else "Radar Anti-Arnaque",
                subtitle = if (isDiscreetClientMode) "Liste des contrôles du véhicule" else "Un score de vigilance sur 100 et la liste des contrôles à faire"
            )
        }

        item { DutchPlateCard(dutchPlate) }

        if (vehicles.isEmpty() || selectedVehicle == null) {
            item {
                EmptyTerminalState(
                    icon = Icons.Filled.Shield,
                    title = "Aucun véhicule à auditer",
                    subtitle = "Analyse d'abord une annonce pour lancer le radar anti-arnaque et la checklist.",
                    actionLabel = "Ouvrir l'Analyseur",
                    onAction = onGoToAnalyzer
                )
            }
            return@LazyColumn
        }

        item {
            VehicleSelectorBar(
                vehicles = vehicles,
                selectedVehicleId = selectedVehicle.id,
                onSelect = onSelectVehicle
            )
        }

        val assessment = riskAssessments.firstOrNull { it.vehicleId == selectedVehicle.id }
        val activeFlags = assessment?.detectedFlags ?: emptyList()
        val checksForVehicle = AntiScamRadarEngine.standardChecklist.map { tpl ->
            vehicleChecks.firstOrNull { it.vehicleId == selectedVehicle.id && it.checkKey == tpl.key }
                ?: VehicleCheck(
                    vehicleId = selectedVehicle.id,
                    checkKey = tpl.key,
                    label = tpl.label,
                    completed = false
                )
        }
        val eval = AntiScamRadarEngine.evaluate(activeFlags.toSet(), checksForVehicle)
        val antiScamReport = AntiScamRadarEngine.analyze(
            vehicle = selectedVehicle,
            rawListingText = buildString {
                append(selectedVehicle.displayTitle).append(' ')
                append(selectedVehicle.sourcePlatform).append(' ')
                append(selectedVehicle.location).append(' ')
                append(selectedVehicle.missingFields.joinToString(" "))
            },
            marketMedianPrice = null,
            checks = checksForVehicle,
            activeFlagsOverride = activeFlags.toSet()
        )

        val (scoreColor, scoreContainer) = when (eval.riskLevel) {
            RiskLevel.LOW -> BullishGreen to BullishGreenContainer
            RiskLevel.MODERATE -> CautionAmber to CautionAmberContainer
            RiskLevel.HIGH -> AlertRed to AlertRedContainer
        }

        // Vigilance Gauge + Recommendation
        item {
            TerminalCardContainer(borderColor = scoreColor.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = TerminalElevated,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 16f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = scoreColor,
                                startAngle = -90f,
                                sweepAngle = (eval.vigilanceScore / 100f) * 360f,
                                useCenter = false,
                                style = Stroke(width = 16f, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${eval.vigilanceScore}",
                                style = MaterialTheme.typography.headlineSmall.merge(TerminalMonoNumberStyle),
                                color = scoreColor
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("/100", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                InfoTooltipButton(
                                    title = "Score de vigilance",
                                    message = "Un score sur 100 qui résume les signes repérés dans l'annonce. Plus il est haut, plus l'annonce semble fiable. Ce n'est ni une preuve de fraude ni une garantie : vérifie toujours les documents et le véhicule sur place.",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(selectedVehicle.displayTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        StatusPill(text = eval.riskLevel.label, textColor = scoreColor, containerColor = scoreContainer)
                        val recColor = when (eval.recommendation) {
                            RiskRecommendation.PROCEED -> BullishGreen
                            RiskRecommendation.VERIFY -> CautionAmber
                            RiskRecommendation.HOLD -> AlertRed
                        }
                        Text(
                            text = "Recommandation : ${eval.recommendation.label}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = recColor
                        )
                    }
                }

                if (!isDiscreetClientMode && eval.triggeredMotifs.isNotEmpty()) {
                    Surface(
                        color = AlertRedContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Ce qui a déclenché l'alerte :", style = MaterialTheme.typography.labelMedium, color = AlertRed)
                            eval.triggeredMotifs.forEach { motif ->
                                Text("• $motif", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                    }
                }

                if (eval.pendingVerifications.isNotEmpty()) {
                    Text(
                        text = "Contrôles encore à faire (${eval.pendingVerifications.size}/${AntiScamRadarEngine.standardChecklist.size}) : ${eval.pendingVerifications.take(3).joinToString(", ")}${if (eval.pendingVerifications.size > 3) "…" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CautionAmber
                    )
                }

                Surface(
                    color = TerminalElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Ce score t'aide à rester vigilant. Il s'appuie sur des éléments vérifiables (prix, numéro de châssis, documents, paiements). Ce n'est ni une preuve de fraude ni une garantie de fiabilité.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Risk table: risk, evidence, severity, verification to do, status
        item {
            SectionHeader(
                title = "Détail des points à vérifier",
                subtitle = "Problème • élément trouvé • niveau • contrôle à faire • état"
            )
        }

        items(
            antiScamReport.findings,
            key = { "finding_${selectedVehicle.id}_${it.key}" }
        ) { finding ->
            val (fg, bg) = when (finding.status) {
                FindingStatus.ANOMALY_DETECTED -> AlertRed to AlertRedContainer
                FindingStatus.UNVERIFIED -> CautionAmber to CautionAmberContainer
                FindingStatus.VERIFIED -> BullishGreen to BullishGreenContainer
            }
            Surface(
                color = TerminalElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("risk_finding_${finding.key}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = finding.risk,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(text = finding.status.label, textColor = fg, containerColor = bg)
                    }
                    Text(
                        text = "Élément trouvé : ${finding.evidence}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Niveau : ${finding.severity.label} • À faire : ${finding.verificationToDo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg
                    )
                }
            }
        }

        item {
            Text(
                text = antiScamReport.disclaimer,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // 9-point Verification Checklist
        item {
            SectionHeader(
                title = "Contrôles à faire sur place",
                subtitle = "${checksForVehicle.count { it.completed }}/${checksForVehicle.size} contrôles effectués"
            )
        }

        items(checksForVehicle, key = { "chk_${selectedVehicle.id}_${it.checkKey}" }) { check ->
            Surface(
                color = TerminalElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (check.completed) BullishGreen.copy(alpha = 0.45f) else TerminalBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onToggleCheck(
                            selectedVehicle.id,
                            check.checkKey,
                            check.label,
                            !check.completed,
                            activeFlags,
                            checksForVehicle
                        )
                    }
                    .testTag("radar_check_${check.checkKey}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = check.completed,
                        onCheckedChange = { checked ->
                            onToggleCheck(
                                selectedVehicle.id,
                                check.checkKey,
                                check.label,
                                checked,
                                activeFlags,
                                checksForVehicle
                            )
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = BullishGreen,
                            uncheckedColor = TextSecondary
                        )
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = check.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (check.completed) BullishGreen else TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (check.completed) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // 13 Verifiable Scam Signals (Pro mode only)
        if (!isDiscreetClientMode) {
            item {
                SectionHeader(
                    title = "Signes à vérifier dans l'annonce",
                    subtitle = "Active chaque signe repéré dans l'annonce ou chez le vendeur"
                )
            }

            items(ScamFlag.entries, key = { it.key }) { flag ->
                val isTriggered = flag.key in activeFlags
                Surface(
                    color = if (isTriggered) AlertRedContainer else TerminalElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isTriggered) AlertRed.copy(alpha = 0.5f) else TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (isTriggered) AlertRed else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = flag.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${flag.motif} (-${flag.penalty} points)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = isTriggered,
                            onCheckedChange = {
                                onToggleFlag(selectedVehicle.id, activeFlags, flag.key, checksForVehicle)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AlertRed,
                                checkedTrackColor = AlertRedContainer,
                                uncheckedThumbColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("radar_flag_${flag.key}")
                        )
                    }
                }
            }
        }
    }
}
