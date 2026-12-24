package com.sentinelledigital.autoflip.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

private data class OnboardingPage(
    val icon: ImageVector,
    val title: String,
    val body: String
)

private val ONBOARDING_PAGES = listOf(
    OnboardingPage(
        icon = Icons.Filled.Dashboard,
        title = "Bienvenue sur Flipus",
        body = "Trouve une annonce, calcule ton bénéfice et revends plus cher. Tout se fait en 4 onglets en bas de l'écran."
    ),
    OnboardingPage(
        icon = Icons.Filled.Search,
        title = "Sourcing : trouve les bonnes affaires",
        body = "Cherche des voitures en Belgique, France, Allemagne… Suis une annonce d'un tap pour l'ajouter à ton stock."
    ),
    OnboardingPage(
        icon = Icons.Filled.BusinessCenter,
        title = "Stock : suis tes voitures",
        body = "Prix d'achat, frais, dépenses, documents : tout est regroupé par voiture. Tu vois la marge prévue en un coup d'œil."
    ),
    OnboardingPage(
        icon = Icons.Filled.Shield,
        title = "Radar et Marché : vérifie et calcule",
        body = "Le Radar donne un score de vigilance sur 100 et la liste des contrôles à faire. Le Marché compare les prix et calcule ton bénéfice sur 3 scénarios."
    )
)

@Composable
fun OnboardingOverlay(onFinished: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val current = ONBOARDING_PAGES[page]
    val isLast = page == ONBOARDING_PAGES.lastIndex

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TerminalObsidian.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxSize()
        ) {}
        Card(
            colors = CardDefaults.cardColors(containerColor = TerminalCard),
            border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    color = SignalOrange.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = current.icon,
                            contentDescription = null,
                            tint = SignalOrange,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = current.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                // Page dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    ONBOARDING_PAGES.forEachIndexed { index, _ ->
                        Surface(
                            color = if (index == page) SignalOrange else TerminalBorder,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.size(if (index == page) 18.dp else 8.dp, 8.dp)
                        ) {}
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onFinished) {
                        Text("Passer", color = TextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (page > 0) {
                            TextButton(onClick = { page-- }) {
                                Text("Précédent", color = TextSecondary)
                            }
                        }
                        Button(
                            onClick = {
                                if (isLast) onFinished() else page++
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isLast) "Commencer" else "Suivant")
                        }
                    }
                }
            }
        }
    }
}