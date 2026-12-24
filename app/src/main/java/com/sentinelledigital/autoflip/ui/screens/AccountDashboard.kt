package com.sentinelledigital.autoflip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.monetization.BillingApi
import com.sentinelledigital.autoflip.data.monetization.BillingPage
import com.sentinelledigital.autoflip.data.monetization.SalesStatus
import com.sentinelledigital.autoflip.data.security.SafeLinks
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
import com.sentinelledigital.autoflip.domain.monetization.OfferCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanOffer
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.TrialTexts
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PLAN_REFRESH_ATTEMPTS = 6
private const val PLAN_REFRESH_DELAY_MS = 3_000L

/**
 * User dashboard: current plan, today's usage, AI credits, then the plans and credit packs to
 * pick from. Payment happens on a Stripe page opened in the browser; the plan is read again when
 * the user comes back.
 */
@Composable
fun AccountDashboard(
    entitlement: UserEntitlement,
    usageToday: UsageCounters,
    savedSearchCount: Int,
    modifier: Modifier = Modifier,
    liveSearchesToday: Int = 0,
    stockCount: Int = 0,
    isSignedIn: Boolean = false,
    onRefreshPlan: suspend () -> Unit = {},
    billing: BillingApi = remember { BillingApi() },
    webPaymentsAllowed: Boolean = BillingApi.webPaymentsAllowed,
    aiEnabled: Boolean = BuildConfig.AI_ENABLED
) {
    val nowMs = System.currentTimeMillis()
    val tier = entitlement.effectiveTier(nowMs)
    val isTrial = entitlement.isTrialActive(nowMs)
    val limits = PlanCatalog.limitsFor(tier)
    val aiUsed = EntitlementsEngine.usageToday(usageToday, nowMs).aiAnalyses
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isOpeningPage by remember { mutableStateOf(false) }
    var isWaitingForReturn by rememberSaveable { mutableStateOf(false) }
    var billingMessage by remember { mutableStateOf<String?>(null) }
    var order by remember { mutableStateOf<Order?>(null) }
    var sales by remember { mutableStateOf<SalesStatus?>(null) }
    val canBuy = webPaymentsAllowed && entitlement.tier == PlanTier.FREE

    fun openInBrowser(url: String) {
        isWaitingForReturn = SafeLinks.open(context, url)
        if (!isWaitingForReturn) billingMessage = "Aucun navigateur trouvé pour ouvrir la page de paiement."
    }

    // Until the server says that sales are open for this account, Pro can only be reserved.
    LaunchedEffect(isSignedIn, canBuy) {
        if (isSignedIn && canBuy) billing.salesStatus()?.let { sales = it }
    }

    /** [amount] and [isMonthly] describe a purchase; null opens the page without asking to confirm. */
    fun openBillingPage(amount: String? = null, isMonthly: Boolean = false, request: suspend () -> BillingPage) {
        if (isOpeningPage) return
        if (!isSignedIn) {
            billingMessage = "Connecte-toi d'abord avec ton compte Google (plus bas sur cette page) : " +
                "ton achat sera lié à ce compte."
            return
        }
        isOpeningPage = true
        scope.launch {
            try {
                when (val page = request()) {
                    is BillingPage.Ready ->
                        if (amount == null) openInBrowser(page.url) else order = Order(page, amount, isMonthly)
                    is BillingPage.Unavailable -> billingMessage = page.message
                }
            } finally {
                isOpeningPage = false
            }
        }
    }

    fun reservePro() {
        if (isOpeningPage) return
        if (!isSignedIn) {
            billingMessage = "Connecte-toi d'abord avec ton compte Google (plus bas sur cette page) pour réserver Pro."
            return
        }
        isOpeningPage = true
        scope.launch {
            try {
                billingMessage = if (billing.reservePro()) {
                    sales = SalesStatus(open = false, reserved = true)
                    "C'est réservé ! On te prévient en premier à l'ouverture. Tu n'as rien à payer et tu n'es pas engagé."
                } else {
                    "La réservation n'est pas passée. Vérifie ta connexion et réessaie."
                }
            } finally {
                isOpeningPage = false
            }
        }
    }

    // Stripe confirms the payment to the server a few seconds after the user is back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (isWaitingForReturn) {
            isWaitingForReturn = false
            scope.launch {
                repeat(PLAN_REFRESH_ATTEMPTS) {
                    onRefreshPlan()
                    delay(PLAN_REFRESH_DELAY_MS)
                }
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Summary: plan, usage bars, credits.
        TerminalCardContainer(modifier = Modifier.testTag("account_summary_card")) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mon forfait", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                StatusPill(text = tier.label, textColor = SignalOrange, containerColor = SignalOrangeContainer)
            }
            TrialTexts.status(entitlement, nowMs)?.let { status ->
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = BullishGreen,
                    modifier = Modifier.testTag("trial_status")
                )
            }
            TrialTexts.subscription(entitlement, nowMs)?.let { status ->
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = BullishGreen,
                    modifier = Modifier.testTag("subscription_status")
                )
            }
            if (entitlement.trialNeedsEmail) {
                Text(
                    "Confirme ton adresse e-mail pour recevoir tes 14 jours de Pro offerts : touche le lien dans l'e-mail reçu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SignalOrange,
                    modifier = Modifier.testTag("trial_needs_email")
                )
            }
            if (aiEnabled) UsageLine("Analyses IA aujourd'hui", aiUsed, limits.maxAiAnalysesPerDay)
            UsageLine("Recherches aujourd'hui", liveSearchesToday, limits.maxLiveSearchesPerDay)
            UsageLine("Recherches sauvegardées", savedSearchCount, limits.maxSavedSearches)
            UsageLine("Véhicules en stock", stockCount, limits.maxStockVehicles)
            if (aiEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(20.dp))
                    Text(
                        "${entitlement.aiCredits} crédits IA",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        modifier = Modifier.testTag("account_credits")
                    )
                }
                Text(
                    "1 crédit = 1 analyse IA en plus quand ta limite du jour est atteinte.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (webPaymentsAllowed && entitlement.paidWithStripe) {
            OutlinedButton(
                onClick = { openBillingPage(request = billing::manageSubscription) },
                enabled = !isOpeningPage,
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("manage_subscription")
            ) { Text("Gérer ou résilier mon abonnement, mes factures", color = SignalOrange) }
            TextButton(
                onClick = { SafeLinks.open(context, billing.publicPage("/retractation")) },
                modifier = Modifier.testTag("withdraw")
            ) { Text("Renoncer au contrat ici (14 jours)", color = TextSecondary) }
        }

        Text("Changer de forfait", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        OfferCatalog.plans.forEach { offer ->
            PlanCard(
                offer = offer,
                // During the trial nothing is chosen yet: Pro can still be bought.
                isCurrent = offer.tier == tier && !isTrial,
                isOnTrial = offer.tier == tier && isTrial,
                enabled = !isOpeningPage,
                // Free is reached by cancelling, not by buying it.
                onChoose = offer.productId?.takeIf { canBuy && sales?.open == true }?.let { productId ->
                    { openBillingPage(offer.amount, isMonthly = true) { billing.checkout(productId) } }
                },
                onReserve = if (canBuy && offer.productId != null && sales?.open != true) {
                    { reservePro() }
                } else {
                    null
                },
                isReserved = sales?.reserved == true
            )
        }

        if (webPaymentsAllowed) {
            TextButton(onClick = { SafeLinks.open(context, billing.publicPage("/conditions-de-vente")) }) {
                Text("Conditions de vente", color = TextSecondary)
            }
        }

        // Paid plans have no daily limit: credits would be useless there.
        if (aiEnabled && webPaymentsAllowed && tier == PlanTier.FREE) {
            Text("Acheter des crédits", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OfferCatalog.creditPacks.forEach { pack ->
                    Surface(
                        color = TerminalCard,
                        border = BorderStroke(1.dp, TerminalBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("${pack.credits} crédits", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(pack.price, style = MaterialTheme.typography.bodyMedium, color = SignalOrange)
                            OutlinedButton(
                                onClick = { openBillingPage(pack.price) { billing.checkout(pack.productId) } },
                                enabled = !isOpeningPage,
                                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("credit_pack_${pack.credits}")
                            ) { Text("Acheter", color = SignalOrange) }
                        }
                    }
                }
            }
        }
    }

    billingMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { billingMessage = null },
            title = { Text("Paiement") },
            text = { Text(message, modifier = Modifier.testTag("billing_message")) },
            confirmButton = {
                TextButton(onClick = { billingMessage = null }) { Text("OK", color = SignalOrange) }
            },
            containerColor = TerminalCard
        )
    }

    order?.let { (page, amount, isMonthly) ->
        AlertDialog(
            onDismissRequest = { order = null },
            title = { Text(if (page.testMode) "Commande en mode test" else "Ta commande") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page.testMode) {
                        Text(
                            "Aucun argent ne sera débité. N'utilise pas ta vraie carte : tape 4242 4242 4242 4242, " +
                                "une date future et n'importe quel code.",
                            color = SignalOrange
                        )
                    }
                    Text(
                        TrialTexts.order(amount, isMonthly, page.firstChargeAtMs),
                        modifier = Modifier.testTag("order_terms")
                    )
                    Text("Tu as 14 jours pour changer d'avis et être remboursé.")
                }
            },
            confirmButton = {
                TextButton(onClick = { order = null; openInBrowser(page.url) }) {
                    Text("Commander avec obligation de paiement", color = SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { order = null }) { Text("Annuler", color = TextSecondary) }
            },
            containerColor = TerminalCard
        )
    }
}

/** Purchase waiting for the person's agreement, before Stripe's page opens. */
private data class Order(val page: BillingPage.Ready, val amount: String, val isMonthly: Boolean)

@Composable
private fun UsageLine(label: String, used: Int, max: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                if (max <= 0) "$used · illimité" else "$used / $max",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
        if (max > 0) {
            LinearProgressIndicator(
                progress = { (used.toFloat() / max).coerceIn(0f, 1f) },
                color = if (used >= max) SignalOrange else BullishGreen,
                trackColor = TerminalBorder,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        }
    }
}

@Composable
private fun PlanCard(
    offer: PlanOffer,
    isCurrent: Boolean,
    isOnTrial: Boolean,
    enabled: Boolean,
    onChoose: (() -> Unit)?,
    onReserve: (() -> Unit)?,
    isReserved: Boolean
) {
    TerminalCardContainer(
        borderColor = if (isCurrent || isOnTrial) SignalOrange else TerminalBorder,
        modifier = Modifier.testTag("plan_card_${offer.tier.name}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (offer.tier != PlanTier.FREE) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(18.dp))
                }
                Text(offer.tier.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Text(offer.priceLabel, style = MaterialTheme.typography.titleSmall, color = SignalOrange)
        }
        offer.perks.forEach { perk ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(16.dp))
                Text(perk, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        if (isOnTrial) {
            Text("Offert pendant ton essai", style = MaterialTheme.typography.labelMedium, color = BullishGreen)
        }
        if (isCurrent) {
            Text("Ton forfait actuel", style = MaterialTheme.typography.labelMedium, color = TextMuted)
        } else if (offer.comingSoon) {
            Text("Pas encore disponible", style = MaterialTheme.typography.labelMedium, color = TextMuted)
        } else if (onChoose != null) {
            OutlinedButton(
                onClick = onChoose,
                enabled = enabled,
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("choose_plan_${offer.tier.name}")
            ) { Text("Choisir ${offer.tier.label}", color = SignalOrange) }
        } else if (onReserve != null && isReserved) {
            Text(
                "Réservé : on te prévient en premier à l'ouverture",
                style = MaterialTheme.typography.labelMedium,
                color = BullishGreen,
                modifier = Modifier.testTag("pro_reserved")
            )
        } else if (onReserve != null) {
            OutlinedButton(
                onClick = onReserve,
                enabled = enabled,
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("reserve_pro")
            ) { Text("Réserver Pro", color = SignalOrange) }
            Text(
                "Pas encore en vente. Sans carte et sans engagement.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}
