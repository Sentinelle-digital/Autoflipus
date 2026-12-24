package com.sentinelledigital.autoflip.ui

import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.glassSurface
import com.sentinelledigital.autoflip.ui.components.FlipusAnimatedLogo
import com.sentinelledigital.autoflip.ui.components.FlipusIntro
import com.sentinelledigital.autoflip.ui.components.AuroraBackground
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import android.Manifest
import android.app.ActivityManager
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sentinelledigital.autoflip.ui.i18n.Text
import kotlinx.coroutines.launch
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sentinelledigital.autoflip.R
import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.data.alerts.FollowedAdvertSync
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.data.marketplace.FirestoreListingReader
import com.sentinelledigital.autoflip.data.marketplace.ListingHistoryStore
import com.sentinelledigital.autoflip.worker.FollowedListingsWorker
import com.sentinelledigital.autoflip.worker.FollowedListingsScheduler
import com.sentinelledigital.autoflip.data.marketplace.FollowedListingTracker
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.data.marketplace.LiveSearchCacheStore
import com.sentinelledigital.autoflip.data.monetization.FirestoreMonetizationRepository
import com.sentinelledigital.autoflip.data.monetization.LocalMonetizationRepository
import com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource
import com.sentinelledigital.autoflip.data.repository.AutoFlipRepository
import com.sentinelledigital.autoflip.data.groups.GroupWatchShareRouter
import com.sentinelledigital.autoflip.data.groups.GroupWatchStore
import com.sentinelledigital.autoflip.data.repository.LocalAutoFlipDataSource
import com.sentinelledigital.autoflip.data.media.AdvertImageLoader
import com.sentinelledigital.autoflip.domain.engine.AdvertInput
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.SharedListingAssessment
import com.sentinelledigital.autoflip.domain.engine.SharedListingIntake
import com.sentinelledigital.autoflip.ui.components.GroupReaderDialog
import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.monetization.Feature
import com.sentinelledigital.autoflip.domain.monetization.PaywallPrompt
import com.sentinelledigital.autoflip.domain.monetization.PlanCatalog
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.sentinelledigital.autoflip.ui.auth.AuthScreen
import com.sentinelledigital.autoflip.ui.auth.onGoogleSignInClicked
import com.sentinelledigital.autoflip.ui.auth.deleteAccount
import com.sentinelledigital.autoflip.ui.auth.signOutUser
import com.sentinelledigital.autoflip.ui.components.AccountDeletedDialog
import com.sentinelledigital.autoflip.ui.components.DeleteAccountDialog
import com.sentinelledigital.autoflip.ui.components.UpdateAvailableDialog
import com.sentinelledigital.autoflip.data.security.SafeLinks
import com.sentinelledigital.autoflip.data.update.AppUpdate
import com.sentinelledigital.autoflip.data.update.AppUpdates
import com.sentinelledigital.autoflip.worker.LiveOffersScheduler
import com.sentinelledigital.autoflip.worker.LiveWatchPrefs
import com.sentinelledigital.autoflip.ui.screens.AntiScamRadarScreen
import com.sentinelledigital.autoflip.ui.screens.CrmPipelineScreen
import com.sentinelledigital.autoflip.ui.screens.ListingAnalyzerScreen
import com.sentinelledigital.autoflip.ui.screens.MarketAndLezScreen
import com.sentinelledigital.autoflip.ui.screens.MarketplaceSearchScreen
import com.sentinelledigital.autoflip.ui.screens.SettingsScreen
import com.sentinelledigital.autoflip.ui.screens.SourcingCatalogScreen
import com.sentinelledigital.autoflip.ui.screens.TerminalDashboardScreen
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel
import com.sentinelledigital.autoflip.ui.viewmodel.StreamState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

sealed interface AutoFlipRoute {
    @Serializable data object Dashboard : AutoFlipRoute
    @Serializable data object Search : AutoFlipRoute
    @Serializable data object Catalog : AutoFlipRoute
    @Serializable data object Analyzer : AutoFlipRoute
    @Serializable data object Radar : AutoFlipRoute
    @Serializable data object Market : AutoFlipRoute
    @Serializable data object Crm : AutoFlipRoute
    @Serializable data object Settings : AutoFlipRoute
}

private data class NavDestinationItem(
    val route: AutoFlipRoute,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val primaryDestinations = listOf(
    NavDestinationItem(AutoFlipRoute.Dashboard, "Accueil", Icons.Filled.Dashboard, "nav_dashboard"),
    NavDestinationItem(AutoFlipRoute.Search, "Sourcing", Icons.Filled.Search, "nav_search"),
    NavDestinationItem(AutoFlipRoute.Crm, "Stock", Icons.Filled.BusinessCenter, "nav_crm"),
    NavDestinationItem(AutoFlipRoute.Settings, "Compte", Icons.Filled.Person, "nav_profile")
)

private val allRailDestinations = listOf(
    NavDestinationItem(AutoFlipRoute.Dashboard, "Accueil", Icons.Filled.Dashboard, "rail_dashboard"),
    NavDestinationItem(AutoFlipRoute.Search, "Sourcing", Icons.Filled.Search, "rail_search"),
    NavDestinationItem(AutoFlipRoute.Crm, "Stock", Icons.Filled.BusinessCenter, "rail_crm"),
    NavDestinationItem(AutoFlipRoute.Radar, "Radar", Icons.Filled.Shield, "rail_radar"),
    NavDestinationItem(AutoFlipRoute.Market, "Marché", Icons.Filled.CompareArrows, "rail_market"),
    NavDestinationItem(AutoFlipRoute.Settings, "Compte", Icons.Filled.Person, "rail_settings")
)

@Composable
fun AutoFlipApp() {
    val appContext = LocalContext.current.applicationContext
    val isFirebaseReady = remember(appContext) { FirebaseApp.getApps(appContext).isNotEmpty() }
    var currentUser by remember {
        mutableStateOf(if (isFirebaseReady) Firebase.auth.currentUser else null)
    }

    DisposableEffect(isFirebaseReady) {
        if (!isFirebaseReady) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    val activeUserId = user?.uid ?: "local_open_user"
    val isCloudSynced = user != null

    // Shown instead of the sign-in screen, which could open a new account with the same Google sign-in.
    var isAccountDeleted by rememberSaveable { mutableStateOf(false) }
    if (isAccountDeleted) {
        val activity = LocalActivity.current
        AuroraBackground {
            AccountDeletedDialog(onClose = {
                // Also erases what is left on the phone (Firestore cache, saved plan) and stops the app.
                val cleared = appContext.getSystemService(ActivityManager::class.java)?.clearApplicationUserData()
                if (cleared != true) {
                    isAccountDeleted = false
                    activity?.finish()
                }
            })
        }
        return
    }

    // Sign-in is mandatory. Only a build without Firebase configuration may go on without an
    // account, since nobody could sign in there; that choice is ignored once Firebase is set up.
    val authPrefs = remember(appContext) {
        appContext.getSharedPreferences("autoflip_auth", android.content.Context.MODE_PRIVATE)
    }
    var continuedWithoutAccount by remember {
        mutableStateOf(!isFirebaseReady && authPrefs.getBoolean("offline", false))
    }
    if (user == null && !continuedWithoutAccount) {
        AuthScreen(
            isFirebaseReady = isFirebaseReady,
            onAuthSuccess = {
                if (isFirebaseReady) currentUser = Firebase.auth.currentUser
            },
            onContinueWithoutAccount = {
                authPrefs.edit().putBoolean("offline", true).apply()
                continuedWithoutAccount = true
            }
        )
        return
    }

    key(activeUserId) {
        TerminalShell(
            currentUserId = activeUserId,
            userEmail = user?.email,
            isCloudSynced = isCloudSynced,
            onGoogleSignedIn = {
                if (isFirebaseReady) {
                    currentUser = Firebase.auth.currentUser
                }
            },
            onAccountDeleted = { isAccountDeleted = true }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TerminalShell(
    currentUserId: String,
    userEmail: String?,
    isCloudSynced: Boolean,
    onGoogleSignedIn: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isConnectingGoogle by remember { mutableStateOf(false) }
    var googleConnectError by remember { mutableStateOf<String?>(null) }
    var showDeleteAccount by rememberSaveable { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var showUpdate by remember { mutableStateOf(false) }
    // Each time the app comes back to the screen: it can stay open for days.
    LifecycleResumeEffect(Unit) {
        val check = scope.launch {
            if (!AppUpdates.isEnabled) return@launch
            availableUpdate = AppUpdates.findNewer()
            showUpdate = availableUpdate != null && !AppUpdates.isSnoozed(context)
        }
        onPauseOrDispose { check.cancel() }
    }

    val viewModel: AutoFlipViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val cloudDb = if (isCloudSynced) {
                    FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                } else {
                    null
                }
                val dataSource: AutoFlipDataSource = if (cloudDb != null) {
                    AutoFlipRepository(cloudDb)
                } else {
                    LocalAutoFlipDataSource(app)
                }
                val monetization = if (cloudDb != null) {
                    FirestoreMonetizationRepository(cloudDb, currentUserId, app)
                } else {
                    LocalMonetizationRepository(app)
                }
                AutoFlipViewModel(
                    repository = dataSource,
                    aiService = AutoFlipAiService(),
                    currentUserId = currentUserId,
                    onNewListingsPopup = { freshListings ->
                        val top = freshListings.firstOrNull() ?: return@AutoFlipViewModel
                        val priceLabel = if (top.askingPrice > 0) {
                            "${ProfitabilityEngine.formatEuroInt(top.askingPrice)} €"
                        } else {
                            "Prix à voir"
                        }
                        val allRealDeals = freshListings.all { RealDealEngine.isRealDeal(it) }
                        val gapSuffix = RealDealEngine.landedGapPercent(top)
                            ?.takeIf { allRealDeals }?.let { " • ${it.toInt()} % sous le marché" }.orEmpty()
                        val title = when {
                            allRealDeals && freshListings.size == 1 -> "Vraie bonne affaire ${top.sourcePlatform}"
                            allRealDeals -> "${freshListings.size} vraies bonnes affaires"
                            freshListings.size == 1 -> "Nouvelle offre ${top.sourcePlatform}"
                            else -> "${freshListings.size} nouvelles offres trouvées"
                        }
                        val phoneSuffix = if (top.sellerPhone.isNotBlank()) " • Tél: ${top.sellerPhone}" else ""
                        OfferNotificationManager.showNewOfferPopup(
                            context = app,
                            title = title,
                            message = "${top.title} ($priceLabel) • ${top.originCountry}$gapSuffix$phoneSuffix",
                            listingUrl = top.listingUrl
                        )
                    },
                    followedChecker = { vehicles, force ->
                        FollowedListingTracker.run(app, dataSource, vehicles, force = force)
                    },
                    onFollowedEvents = { events -> FollowedListingsWorker.notify(app, events) },
                    initialFollowedTracking = FollowedListingTracker.isEnabled(app),
                    onSyncFollowedTracking = { enabled ->
                        FollowedListingTracker.setEnabled(app, enabled)
                        FollowedListingsScheduler.sync(app)
                    },
                    initialRegion = LiveWatchPrefs.readRegion(app),
                    onSyncRegion = { region -> LiveWatchPrefs.saveRegion(app, region) },
                    onFollowedPriceDrops = { drops ->
                        val top = drops.first()
                        val drop = (top.previousAskingPrice - top.askingPrice).coerceAtLeast(0.0)
                        OfferNotificationManager.showNewOfferPopup(
                            context = app,
                            title = if (drops.size == 1) "Baisse de prix sur une annonce suivie" else "${drops.size} annonces suivies moins chères",
                            message = "${top.title} : ${ProfitabilityEngine.formatEuroInt(top.previousAskingPrice)} € → ${ProfitabilityEngine.formatEuroInt(top.askingPrice)} € (−${ProfitabilityEngine.formatEuroInt(drop)} €)",
                            listingUrl = top.listingUrl
                        )
                    },
                    onSyncWatchPrefs = { q, country, budget, commercial, enabled, seenUrls ->
                        LiveWatchPrefs.saveConfig(
                            context = app,
                            query = q,
                            country = country,
                            maxBudget = budget,
                            includeCommercial = commercial,
                            enabled = enabled,
                            seenUrls = seenUrls
                        )
                        LiveOffersScheduler.scheduleBackgroundWatch(app, enabled)
                    },
                    initialAutoWatchSave = LiveWatchPrefs.isAutoSaveEnabled(app),
                    onSyncAutoWatchSave = { enabled -> LiveWatchPrefs.saveAutoSave(app, enabled) },
                    initialOnlyRealDeals = LiveWatchPrefs.isOnlyRealDeals(app),
                    onSyncRealDealAlerts = { only, market ->
                        LiveWatchPrefs.saveOnlyRealDeals(app, only)
                        LiveWatchPrefs.saveTargetMarket(app, market)
                    },
                    listingHistory = ListingHistoryStore(app),
                    monetization = monetization,
                    liveSearchCache = LiveSearchCacheStore(app),
                    backendListingLoader = cloudDb?.let { db ->
                        {
                            FirestoreListingReader.fetchRecent(db = db, limit = 60)
                        }
                    }
                )
            }
        }
    )

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val vehiclesState by viewModel.vehiclesState.collectAsStateWithLifecycle()
    val listingRecordsState by viewModel.listingsState.collectAsStateWithLifecycle()
    val comparablesState by viewModel.comparablesState.collectAsStateWithLifecycle()
    val riskAssessmentsState by viewModel.riskAssessmentsState.collectAsStateWithLifecycle()
    val vehicleChecksState by viewModel.vehicleChecksState.collectAsStateWithLifecycle()
    val expensesState by viewModel.expensesState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val documentsState by viewModel.documentsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()

    val selectedVehicleId by viewModel.selectedVehicleId.collectAsStateWithLifecycle()
    val aiExtractionState by viewModel.aiExtractionState.collectAsStateWithLifecycle()
    val negotiationDraftState by viewModel.negotiationDraftState.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val liveSearchQuery by viewModel.liveSearchQuery.collectAsStateWithLifecycle()
    val liveCountryFilter by viewModel.liveCountryFilter.collectAsStateWithLifecycle()
    val liveMaxBudget by viewModel.liveMaxBudget.collectAsStateWithLifecycle()
    val liveIncludeCommercial by viewModel.liveIncludeCommercial.collectAsStateWithLifecycle()
    val liveMinBudget by viewModel.liveMinBudget.collectAsStateWithLifecycle()
    val liveCategory by viewModel.liveCategory.collectAsStateWithLifecycle()
    val liveEuroFilter by viewModel.liveEuroFilter.collectAsStateWithLifecycle()
    val liveSort by viewModel.liveSort.collectAsStateWithLifecycle()
    val liveSourceKind by viewModel.liveSourceKind.collectAsStateWithLifecycle()
    val liveLanguage by viewModel.liveLanguage.collectAsStateWithLifecycle()
    val liveFuel by viewModel.liveFuel.collectAsStateWithLifecycle()
    val liveGearbox by viewModel.liveGearbox.collectAsStateWithLifecycle()
    val liveSellerFilter by viewModel.liveSellerFilter.collectAsStateWithLifecycle()
    val liveMinYear by viewModel.liveMinYear.collectAsStateWithLifecycle()
    val liveMaxYear by viewModel.liveMaxYear.collectAsStateWithLifecycle()
    val qualityRemoved by viewModel.qualityRemoved.collectAsStateWithLifecycle()
    val liveMaxMileage by viewModel.liveMaxMileage.collectAsStateWithLifecycle()
    val liveListingsState by viewModel.liveListingsState.collectAsStateWithLifecycle()
    val liveScanProgress by viewModel.liveScanProgress.collectAsStateWithLifecycle()
    val isDiscreetClientMode by viewModel.isDiscreetClientMode.collectAsStateWithLifecycle()
    val isLiveWatchEnabled by viewModel.isLiveWatchEnabled.collectAsStateWithLifecycle()
    val isAutoWatchSaveEnabled by viewModel.isAutoWatchSaveEnabled.collectAsStateWithLifecycle()
    val isOnlyRealDealsAlerts by viewModel.isOnlyRealDealsAlerts.collectAsStateWithLifecycle()
    val belgianRegion by viewModel.belgianRegion.collectAsStateWithLifecycle()
    val isFollowedTrackingEnabled by viewModel.isFollowedTrackingEnabled.collectAsStateWithLifecycle()
    val isCheckingFollowed by viewModel.isCheckingFollowed.collectAsStateWithLifecycle()
    val lastLiveSyncLabel by viewModel.lastLiveSyncLabel.collectAsStateWithLifecycle()
    val newDealsCount by viewModel.newDealsCount.collectAsStateWithLifecycle()

    val pendingSharedText by SharedListingIntake.pendingText.collectAsStateWithLifecycle()
    var sharedAssessment by remember { mutableStateOf<SharedListingAssessment?>(null) }
    var sharedFacebookUrl by remember { mutableStateOf<String?>(null) }
    fun routeShared(raw: String) {
        sharedAssessment = GroupWatchShareRouter.route(
            context = context,
            raw = raw,
            analyze = viewModel::analyzeListingLocally,
            importToStock = { text ->
                viewModel.importSharedAds(listOf(text)) { listingId, vehicleId ->
                    GroupWatchStore.markImported(context, listingId, vehicleId)
                }
            }
        )
    }

    /** Text to show in the analyzer, opened as soon as the navigation is ready (the app may just be starting). */
    var analyzerTextToOpen by remember { mutableStateOf<String?>(null) }
    fun startAdvertAnalysis(raw: String) {
        val input = AdvertInput.parse(raw)
        if (input is AdvertInput.FacebookLink) {
            // Facebook needs the user's own session: they open the post themselves in the reader.
            sharedFacebookUrl = input.url
        } else {
            viewModel.analyzeAdvert(raw)
            analyzerTextToOpen = raw
        }
    }

    LaunchedEffect(pendingSharedText) {
        val raw = pendingSharedText?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        SharedListingIntake.consume()
        val watchTakesIt = GroupWatchStore.isAutoImportEnabled(context) && GroupWatchEngine.isLikelyVehicleAd(raw)
        if (AdvertInput.parse(raw) is AdvertInput.Text || watchTakesIt) routeShared(raw) else startAdvertAnalysis(raw)
    }
    val pendingSharedImage by SharedListingIntake.pendingImage.collectAsStateWithLifecycle()
    LaunchedEffect(pendingSharedImage) {
        val image = pendingSharedImage ?: return@LaunchedEffect
        SharedListingIntake.consumeImage()
        viewModel.analyzeAdvertScreenshot { AdvertImageLoader.load(context, image) }
        analyzerTextToOpen = ""
    }
    sharedFacebookUrl?.let { link ->
        GroupReaderDialog(
            title = "Annonce Facebook partagée",
            url = link,
            singlePost = true,
            onCapture = {},
            onAnalyze = { text ->
                sharedFacebookUrl = null
                if (GroupWatchStore.isAutoImportEnabled(context)) routeShared(text) else startAdvertAnalysis(text)
            },
            onDismiss = { sharedFacebookUrl = null }
        )
    }

    val userProfile = (userProfileState as? StreamState.Success)?.data
    val targetMarginPercent = userProfile?.targetMarginPercent ?: 15.0
    val vehicles = (vehiclesState as? StreamState.Success)?.data.orEmpty()
    val listingRecords = (listingRecordsState as? StreamState.Success)?.data.orEmpty()
    val comparables = (comparablesState as? StreamState.Success)?.data.orEmpty()
    val riskAssessments = (riskAssessmentsState as? StreamState.Success)?.data.orEmpty()
    val vehicleChecks = (vehicleChecksState as? StreamState.Success)?.data.orEmpty()
    val expenses = (expensesState as? StreamState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? StreamState.Success)?.data.orEmpty()
    val documents = (documentsState as? StreamState.Success)?.data.orEmpty()
    val notes = (notesState as? StreamState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? StreamState.Success)?.data.orEmpty()

    val kpis = remember(vehicles, expenses, userProfile) {
        viewModel.computeDashboardKpis(
            vehicles = vehicles,
            expenses = expenses,
            targetMarginPercent = userProfile?.targetMarginPercent ?: 15.0
        )
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestinationRoute = navBackStackEntry?.destination?.route.orEmpty()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingPopupAction by remember { mutableStateOf<String?>(null) }

    fun fireTestPopupNotification() {
        val sent = OfferNotificationManager.showNewOfferPopup(
            context = context,
            title = "Alerte test Flipus",
            message = "C'est parti ! Dès qu'une nouvelle voiture ou un utilitaire sort, tu es prévenu direct.",
            listingUrl = ""
        )
        if (!sent) {
            viewModel.setFeedback("Autorisez les notifications Android pour recevoir les pop-ups.")
        } else {
            viewModel.setFeedback("Notification pop-up de test envoyée !")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingPopupAction
        pendingPopupAction = null
        if (granted) {
            when (pending) {
                "WATCH" -> viewModel.setLiveWatchEnabled(true)
                "TEST_POPUP" -> fireTestPopupNotification()
            }
        } else {
            if (pending == "WATCH") {
                viewModel.setLiveWatchEnabled(true)
            }
            viewModel.setFeedback("Permission notifications refusée — alertes affichées dans l'app uniquement.")
        }
    }

    fun requestWatchToggle(enabled: Boolean) {
        if (!enabled) {
            viewModel.setLiveWatchEnabled(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !OfferNotificationManager.hasNotificationPermission(context)
        ) {
            pendingPopupAction = "WATCH"
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setLiveWatchEnabled(true)
        }
    }

    fun requestTestPopup() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !OfferNotificationManager.hasNotificationPermission(context)
        ) {
            pendingPopupAction = "TEST_POPUP"
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            fireTestPopupNotification()
        }
    }

    // Daily background re-check of followed adverts, plus one check of the due ones at start.
    LaunchedEffect(Unit) { FollowedListingsScheduler.sync(context.applicationContext) }
    val vehiclesLoaded = vehiclesState is StreamState.Success
    LaunchedEffect(vehiclesLoaded) {
        if (vehiclesLoaded) viewModel.checkFollowedListings(force = false)
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(tr(msg))
            viewModel.clearFeedback()
        }
    }

    val entitlementLoaded by viewModel.entitlementLoadedState.collectAsStateWithLifecycle()
    val entitlement by viewModel.entitlementState.collectAsStateWithLifecycle()
    val usageToday by viewModel.usageTodayState.collectAsStateWithLifecycle()
    val effectiveTier = entitlement.effectiveTier(System.currentTimeMillis())
    val maxSavedSearches = PlanCatalog.limitsFor(effectiveTier).maxSavedSearches
    val serverAlertsAllowed = PlanCatalog.canUse(effectiveTier, Feature.SERVER_ALERTS)
    val resultsLimit = PlanCatalog.limitsFor(effectiveTier).maxResultsPerSearch
    val proFiltersAllowed = PlanCatalog.canUse(effectiveTier, Feature.REAL_DEAL_ALERTS)
    val liveSearchesToday by viewModel.liveSearchesTodayState.collectAsStateWithLifecycle()
    val paywall by viewModel.paywallState.collectAsStateWithLifecycle()
    LaunchedEffect(entitlementLoaded, effectiveTier) {
        if (entitlementLoaded) viewModel.enforcePlanOptions()
    }
    // Back from the mail app: the confirmed address starts the free Pro days.
    LifecycleResumeEffect(entitlement.trialNeedsEmail) {
        val refresh = if (entitlement.trialNeedsEmail) scope.launch { viewModel.refreshPlan() } else null
        onPauseOrDispose { refresh?.cancel() }
    }
    val savedSearchCount = remember(currentDestinationRoute) { SavedSearchStore.loadSearches(context).size }

    // Sync server alert rules once the plan is known: Pro keeps them with the account uid,
    // Free and local mode remove remote rules so a downgrade or sign-out stops server alerts.
    LaunchedEffect(entitlementLoaded, serverAlertsAllowed, currentUserId, isCloudSynced) {
        if (!entitlementLoaded) return@LaunchedEffect
        runCatching {
            ServerAlertSync.sync(
                context = context.applicationContext,
                userId = if (isCloudSynced) currentUserId else "",
                serverAlertsAllowed = serverAlertsAllowed
            )
        }
    }

    // The server watches the price of the followed adverts too (Pro).
    val followedAdverts = remember(vehiclesState) {
        (vehiclesState as? StreamState.Success)?.data?.let(FollowedAdvertSync::adverts)
    }
    val followedKey = followedAdverts?.map { it.listingUrl to it.askingPrice }
    LaunchedEffect(followedKey, isFollowedTrackingEnabled, entitlementLoaded, serverAlertsAllowed, isCloudSynced) {
        val adverts = followedAdverts
        if (adverts == null || !entitlementLoaded || !isCloudSynced) return@LaunchedEffect
        val app = context.applicationContext
        val cheaper = runCatching { FollowedAdvertSync.sync(app, adverts, allowed = serverAlertsAllowed) }
            .getOrDefault(emptySet())
        if (cheaper.isNotEmpty()) {
            FollowedListingTracker.markDue(app, cheaper)
            viewModel.checkFollowedListings(force = false)
        }
    }

    val unreadCount = notifications.count { !it.readFlag }
    val riskyCount = kpis.riskyCount

    fun navigateSingleTop(route: AutoFlipRoute) {
        navController.navigate(route) {
            launchSingleTop = true
            restoreState = true
        }
    }

    // The analyzer screen also shows the all-sites scan: open its AI card only when it was asked for.
    var analyzerOpensAi by rememberSaveable { mutableStateOf(false) }
    var analyzerInitialText by rememberSaveable { mutableStateOf("") }
    fun openAiAnalysis(listingText: String = "") {
        analyzerOpensAi = true
        analyzerInitialText = listingText
        navigateSingleTop(AutoFlipRoute.Analyzer)
    }

    /** From a shortcut: an empty card, not the result of the previous advert. */
    fun openNewAiAnalysis() {
        viewModel.clearAiExtraction()
        openAiAnalysis()
    }
    LaunchedEffect(analyzerTextToOpen, currentDestinationRoute.isNotEmpty()) {
        val text = analyzerTextToOpen
        if (text != null && currentDestinationRoute.isNotEmpty()) {
            analyzerTextToOpen = null
            openAiAnalysis(text)
        }
    }

    var showIntro by rememberSaveable { mutableStateOf(true) }

    val onboardingPrefs = remember(context) {
        context.getSharedPreferences("autoflip_onboarding", android.content.Context.MODE_PRIVATE)
    }
    var showOnboarding by remember {
        mutableStateOf(!onboardingPrefs.getBoolean("seen", false))
    }

    AuroraBackground {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        FlipusAnimatedLogo(height = 40.dp, animate = false, modifier = Modifier.testTag("topbar_logo"))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = TerminalObsidian,
                        titleContentColor = TextPrimary
                    ),
                    actions = {
                        Surface(
                            onClick = viewModel::toggleDiscreetClientMode,
                            shape = RoundedCornerShape(50),
                            color = if (isDiscreetClientMode) TerminalSurface else SignalOrangeContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isDiscreetClientMode) TerminalBorder else SignalOrange.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("topbar_discreet_mode_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isDiscreetClientMode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = tr(if (isDiscreetClientMode) "Afficher mes marges" else "Cacher mes marges (écran montré à un client)"),
                                    modifier = Modifier.size(14.dp),
                                    tint = if (isDiscreetClientMode) TextSecondary else SignalOrange
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isDiscreetClientMode) "Marges cachées" else "Marges",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDiscreetClientMode) TextSecondary else SignalOrange
                                )
                            }
                        }

                        if (!useRail) {
                            IconButton(
                                onClick = { navigateSingleTop(AutoFlipRoute.Radar) },
                                modifier = Modifier.testTag("topbar_radar_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (riskyCount > 0 && !isDiscreetClientMode) {
                                            Badge(containerColor = AlertRed) {
                                                Text(riskyCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = tr("Radar anti-arnaque"),
                                        tint = if (currentDestinationRoute.contains("Radar")) SignalOrange else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = TerminalSurface,
                        contentColor = TextPrimary,
                        tonalElevation = 0.dp,
                        modifier = Modifier.drawBehind {
                            drawLine(
                                color = TerminalBorder,
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end = androidx.compose.ui.geometry.Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    ) {
                        primaryDestinations.forEach { item ->
                            val selected = currentDestinationRoute.contains(item.route::class.simpleName ?: "")
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateSingleTop(item.route) },
                                icon = {
                                    if (item.route == AutoFlipRoute.Settings) {
                                        BadgedBox(badge = {
                                            if (unreadCount > 0) Badge(containerColor = SignalOrange) { Text(unreadCount.toString()) }
                                        }) {
                                            Icon(item.icon, contentDescription = tr(item.label), modifier = Modifier.size(22.dp))
                                        }
                                    } else {
                                        Icon(item.icon, contentDescription = tr(item.label), modifier = Modifier.size(22.dp))
                                    }
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SignalOrange,
                                    selectedTextColor = SignalOrange,
                                    indicatorColor = SignalOrangeContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = Color.Transparent,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        allRailDestinations.forEach { item ->
                            val selected = currentDestinationRoute.contains(item.route::class.simpleName ?: "")
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateSingleTop(item.route) },
                                icon = { Icon(item.icon, contentDescription = tr(item.label)) },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SignalOrange,
                                    selectedTextColor = SignalOrange,
                                    indicatorColor = SignalOrangeContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = AutoFlipRoute.Dashboard
                    ) {
                        composable<AutoFlipRoute.Dashboard> {
                            TerminalDashboardScreen(
                                kpis = kpis,
                                notifications = notifications,
                                liveListingsState = liveListingsState,
                                scanProgress = liveScanProgress,
                                isSaving = isSaving,
                                onAutoAnalyzeAllSites = {
                                    viewModel.fetchLiveWebListings(
                                        query = viewModel.liveSearchQuery.value.ifBlank { "voitures occasion et utilitaires bonnes affaires" },
                                        countryFilter = viewModel.liveCountryFilter.value,
                                        maxBudget = viewModel.liveMaxBudget.value,
                                        includeCommercial = viewModel.liveIncludeCommercial.value
                                    )
                                    analyzerOpensAi = false
                                    navigateSingleTop(AutoFlipRoute.Analyzer)
                                },
                                onRefreshLiveListings = { viewModel.fetchLiveWebListings() },
                                onFollowLiveListing = { listing ->
                                    viewModel.followLiveListing(listing) {
                                        navigateSingleTop(AutoFlipRoute.Market)
                                    }
                                },
                                onGoToSearch = { navigateSingleTop(AutoFlipRoute.Search) },
                                onGoToAiAnalysis = { openNewAiAnalysis() },
                                onGoToProfile = { navigateSingleTop(AutoFlipRoute.Settings) },
                                isProfileConfigured = userProfile?.displayName
                                    ?.takeUnless { it.contains("Accès Ouvert", ignoreCase = true) }
                                    ?.isNotBlank() == true,
                                onOpenVehicleInCrm = { id ->
                                    viewModel.selectVehicle(id)
                                    navigateSingleTop(AutoFlipRoute.Crm)
                                },
                                onOpenVehicleInRadar = { id ->
                                    viewModel.selectVehicle(id)
                                    navigateSingleTop(AutoFlipRoute.Radar)
                                },
                                onOpenVehicleInMarket = { id ->
                                    viewModel.selectVehicle(id)
                                    navigateSingleTop(AutoFlipRoute.Market)
                                },
                                targetMarginPercent = targetMarginPercent,
                                isDiscreetClientMode = isDiscreetClientMode,
                                isLiveWatchEnabled = isLiveWatchEnabled,
                                lastLiveSyncLabel = lastLiveSyncLabel,
                                newDealsCount = newDealsCount,
                                onToggleLiveWatch = ::requestWatchToggle,
                                onGoToStock = { navigateSingleTop(AutoFlipRoute.Crm) }
                            )
                        }

                        composable<AutoFlipRoute.Search> {
                            MarketplaceSearchScreen(
                                query = liveSearchQuery,
                                countryFilter = liveCountryFilter,
                                maxBudget = liveMaxBudget,
                                includeCommercial = liveIncludeCommercial,
                                liveListingsState = liveListingsState,
                                scanProgress = liveScanProgress,
                                isSaving = isSaving,
                                onQueryChange = viewModel::updateLiveQuery,
                                onCountryChange = viewModel::updateLiveCountryFilter,
                                onMaxBudgetChange = viewModel::updateLiveMaxBudget,
                                onIncludeCommercialChange = viewModel::updateLiveIncludeCommercial,
                                onRunSearch = viewModel::fetchLiveWebListings,
                                onFollowListing = { listing ->
                                    viewModel.followLiveListing(listing) {
                                        navigateSingleTop(AutoFlipRoute.Market)
                                    }
                                },
                                onGoToAnalyzer = { openNewAiAnalysis() },
                                targetMarginPercent = targetMarginPercent,
                                isDiscreetClientMode = isDiscreetClientMode,
                                isLiveWatchEnabled = isLiveWatchEnabled,
                                lastLiveSyncLabel = lastLiveSyncLabel,
                                onToggleLiveWatch = ::requestWatchToggle,
                                minBudget = liveMinBudget,
                                category = liveCategory,
                                euroFilter = liveEuroFilter,
                                sort = liveSort,
                                sourceKind = liveSourceKind,
                                language = liveLanguage,
                                fuel = liveFuel,
                                gearbox = liveGearbox,
                                sellerFilter = liveSellerFilter,
                                minYear = liveMinYear,
                                maxYear = liveMaxYear,
                                qualityRemoved = qualityRemoved,
                                resultsLimit = resultsLimit,
                                proFiltersAllowed = proFiltersAllowed,
                                onUpgradeRequest = { viewModel.requireFeature(Feature.REAL_DEAL_ALERTS) },
                                onLockedResults = {
                                    viewModel.showPaywall(
                                        PaywallPrompt.forLimit(
                                            "Le forfait Gratuit montre $resultsLimit résultats par recherche. " +
                                                "Avec Pro, tu vois toutes les annonces trouvées."
                                        )
                                    )
                                },
                                maxMileage = liveMaxMileage,
                                onMinBudgetChange = viewModel::updateLiveMinBudget,
                                onCategoryChange = viewModel::updateLiveCategory,
                                onEuroFilterChange = viewModel::updateLiveEuroFilter,
                                onSortChange = viewModel::updateLiveSort,
                                onSourceKindChange = viewModel::updateLiveSourceKind,
                                onLanguageChange = viewModel::updateLiveLanguage,
                                onFuelChange = viewModel::updateLiveFuel,
                                onGearboxChange = viewModel::updateLiveGearbox,
                                onSellerFilterChange = viewModel::updateLiveSellerFilter,
                                onMinYearChange = viewModel::updateLiveMinYear,
                                onMaxYearChange = viewModel::updateLiveMaxYear,
                                onMaxMileageChange = viewModel::updateLiveMaxMileage,
                                onOpenCatalog = { navigateSingleTop(AutoFlipRoute.Catalog) },
                                isAutoWatchSaveEnabled = isAutoWatchSaveEnabled,
                                onToggleAutoWatchSave = viewModel::setAutoWatchSaveEnabled,
                                isOnlyRealDealsAlerts = isOnlyRealDealsAlerts,
                                onToggleOnlyRealDeals = viewModel::setOnlyRealDealsAlerts,
                                onImportSharedAds = { texts, onOneImported ->
                                    val ads = texts.flatMap { GroupWatchEngine.splitAds(it) }
                                    viewModel.importSharedAds(ads) { listingId, vehicleId ->
                                        GroupWatchStore.markImported(context, listingId, vehicleId)
                                        onOneImported()
                                    }
                                },
                                maxSavedSearches = maxSavedSearches,
                                serverAlertUserId = currentUserId,
                                serverAlertsAllowed = serverAlertsAllowed
                            )
                        }

                        composable<AutoFlipRoute.Catalog> {
                            SourcingCatalogScreen(
                                baseFilters = SearchFilters(
                                    brandAndModel = liveSearchQuery,
                                    minPrice = liveMinBudget,
                                    maxPrice = liveMaxBudget,
                                    minYear = liveMinYear,
                                    maxMileageKm = liveMaxMileage,
                                    fuel = liveFuel,
                                    gearbox = liveGearbox,
                                    regionOrCountry = liveCountryFilter,
                                    sellerFilter = liveSellerFilter,
                                    includeCommercial = liveIncludeCommercial,
                                    category = liveCategory,
                                    euroFilter = liveEuroFilter,
                                    sort = liveSort,
                                    sourceKind = liveSourceKind,
                                    language = liveLanguage
                                ),
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<AutoFlipRoute.Analyzer> {
                            ListingAnalyzerScreen(
                                liveSearchQuery = liveSearchQuery,
                                liveCountryFilter = liveCountryFilter,
                                liveMaxBudget = liveMaxBudget,
                                liveIncludeCommercial = liveIncludeCommercial,
                                liveListingsState = liveListingsState,
                                aiExtractionState = aiExtractionState,
                                isSaving = isSaving,
                                onQueryChange = viewModel::updateLiveQuery,
                                onCountryChange = viewModel::updateLiveCountryFilter,
                                onMaxBudgetChange = viewModel::updateLiveMaxBudget,
                                onIncludeCommercialChange = viewModel::updateLiveIncludeCommercial,
                                onAutoScanAllSites = viewModel::fetchLiveWebListings,
                                onFollowLiveListing = { listing ->
                                    viewModel.followLiveListing(listing) {
                                        navigateSingleTop(AutoFlipRoute.Market)
                                    }
                                },
                                onAnalyzeAdvert = { startAdvertAnalysis(it) },
                                onAnalyzeScreenshot = { uri ->
                                    viewModel.analyzeAdvertScreenshot { AdvertImageLoader.load(context, uri) }
                                },
                                onImportBatch = viewModel::importBatchVehiclesFromCsvOrJson,
                                onSaveVehicle = { vehicle, raw, format, mode, hints, docs ->
                                    viewModel.saveVehicleFromAnalyzer(
                                        vehicle = vehicle,
                                        rawListingText = raw,
                                        sourceFormat = format,
                                        extractionMode = mode,
                                        scamHintLabels = hints,
                                        attachedDocs = docs,
                                        onSaved = {
                                            navigateSingleTop(AutoFlipRoute.Market)
                                        }
                                    )
                                },
                                targetMarginPercent = targetMarginPercent,
                                isDiscreetClientMode = isDiscreetClientMode,
                                startWithAiAnalysis = analyzerOpensAi,
                                initialListingText = analyzerInitialText
                            )
                        }

                        composable<AutoFlipRoute.Radar> {
                            AntiScamRadarScreen(
                                vehicles = vehicles,
                                selectedVehicleId = selectedVehicleId,
                                riskAssessments = riskAssessments,
                                vehicleChecks = vehicleChecks,
                                onSelectVehicle = viewModel::selectVehicle,
                                onToggleFlag = viewModel::toggleScamFlag,
                                onToggleCheck = viewModel::toggleVerificationCheck,
                                onGoToAnalyzer = { openNewAiAnalysis() },
                                isDiscreetClientMode = isDiscreetClientMode
                            )
                        }

                        composable<AutoFlipRoute.Market> {
                            MarketAndLezScreen(
                                vehicles = vehicles,
                                selectedVehicleId = selectedVehicleId,
                                comparables = comparables,
                                expenses = expenses,
                                defaultMarket = userProfile?.defaultMarket ?: "BE",
                                isSaving = isSaving,
                                onSelectVehicle = viewModel::selectVehicle,
                                onAddComparable = viewModel::addComparable,
                                onImportComparables = viewModel::importComparablesFromFile,
                                onDeleteComparable = viewModel::deleteComparable,
                                onApplyMarketEstimate = viewModel::applyMarketEstimateToVehicle,
                                onSaveProfitability = viewModel::updateVehicleProfitability,
                                onGoToAnalyzer = { openNewAiAnalysis() },
                                targetMarginPercent = targetMarginPercent,
                                isDiscreetClientMode = isDiscreetClientMode
                            )
                        }

                        composable<AutoFlipRoute.Crm> {
                            CrmPipelineScreen(
                                vehicles = vehicles,
                                selectedVehicleId = selectedVehicleId,
                                expenses = expenses,
                                transactions = transactions,
                                documents = documents,
                                notes = notes,
                                negotiationDraftState = negotiationDraftState,
                                onSelectVehicle = viewModel::selectVehicle,
                                onUpdateCrmStatus = viewModel::updateCrmStatus,
                                onUpdateCrmFinancials = viewModel::updateCrmFinancialsAndSpecs,
                                onAddExpense = viewModel::addExpense,
                                onAddTransaction = viewModel::addTransaction,
                                onAddDocument = viewModel::addDocument,
                                onAddNote = viewModel::addNote,
                                onGenerateNegotiation = viewModel::generateNegotiationMessages,
                                onDeleteVehicle = viewModel::deleteVehicle,
                                onGoToAnalyzer = { openNewAiAnalysis() },
                                isDiscreetClientMode = isDiscreetClientMode,
                                onOpenMarket = { id ->
                                    viewModel.selectVehicle(id)
                                    navigateSingleTop(AutoFlipRoute.Market)
                                },
                                onOpenRadar = { id ->
                                    viewModel.selectVehicle(id)
                                    navigateSingleTop(AutoFlipRoute.Radar)
                                }
                            )
                        }

                        composable<AutoFlipRoute.Settings> {
                            SettingsScreen(
                                userProfile = userProfile,
                                userEmail = userEmail,
                                isCloudSynced = isCloudSynced,
                                isConnectingGoogle = isConnectingGoogle,
                                googleConnectError = googleConnectError,
                                notifications = notifications,
                                onSaveSettings = viewModel::updateSettings,
                                belgianRegion = belgianRegion,
                                isFollowedTrackingEnabled = isFollowedTrackingEnabled,
                                isCheckingFollowed = isCheckingFollowed,
                                followedCount = (vehiclesState as? StreamState.Success)?.data?.let { FollowedListingTracker.trackable(it).size } ?: 0,
                                onToggleFollowedTracking = viewModel::setFollowedTrackingEnabled,
                                onCheckFollowedNow = { viewModel.checkFollowedListings(force = true) },
                                onBelgianRegionChange = viewModel::setBelgianRegion,
                                onMarkNotificationRead = viewModel::markNotificationRead,
                                onBuildBackupJson = {
                                    viewModel.buildBackupJson(
                                        profile = userProfile,
                                        vehicles = vehicles,
                                        listings = listingRecords,
                                        comparables = comparables,
                                        riskAssessments = riskAssessments,
                                        vehicleChecks = vehicleChecks,
                                        expenses = expenses,
                                        transactions = transactions,
                                        documents = documents,
                                        notes = notes,
                                        notifications = notifications
                                    )
                                },
                                onImportBackupJson = viewModel::importBackupJson,
                                onConnectGoogle = {
                                    googleConnectError = null
                                    isConnectingGoogle = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isConnectingGoogle = false
                                            onGoogleSignedIn()
                                        },
                                        onAuthError = { msg ->
                                            isConnectingGoogle = false
                                            googleConnectError = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isConnectingGoogle = false
                                        }
                                    )
                                },
                                onSignOut = {
                                    signOutUser(context, credentialManager, scope)
                                },
                                onDeleteAccount = {
                                    deleteAccountError = null
                                    showDeleteAccount = true
                                },
                                availableUpdate = availableUpdate,
                                isLiveWatchEnabled = isLiveWatchEnabled,
                                lastLiveSyncLabel = lastLiveSyncLabel,
                                onToggleLiveWatch = ::requestWatchToggle,
                                onTestPopupNotification = ::requestTestPopup,
                                entitlement = entitlement,
                                usageToday = usageToday,
                                savedSearchCount = savedSearchCount,
                                liveSearchesToday = liveSearchesToday,
                                stockCount = (vehiclesState as? StreamState.Success)?.data?.size ?: 0,
                                onRefreshPlan = viewModel::refreshPlan,
                                canExportBackup = { viewModel.requireFeature(Feature.BACKUP_EXPORT) },
                                onOpenSources = { navigateSingleTop(AutoFlipRoute.Search) }
                            )
                        }
                    }
                }
            }

            paywall?.let { prompt ->
                com.sentinelledigital.autoflip.ui.components.PaywallDialog(
                    prompt = prompt,
                    onSeeOffers = {
                        viewModel.dismissPaywall()
                        navigateSingleTop(AutoFlipRoute.Settings)
                    },
                    onDismiss = viewModel::dismissPaywall
                )
            }

            sharedAssessment?.let { assessment ->
                SharedListingAlertDialog(
                    assessment = assessment,
                    onOpenAnalyzer = {
                        sharedAssessment = null
                        startAdvertAnalysis(assessment.rawText)
                    },
                    onSaveToStock = {
                        val raw = assessment.rawText
                        sharedAssessment = null
                        viewModel.importSharedAds(listOf(raw)) { listingId, vehicleId ->
                            GroupWatchStore.markImported(context, listingId, vehicleId)
                        }
                    },
                    onDismiss = { sharedAssessment = null }
                )
            }
        }
    }
    if (showDeleteAccount) {
        val entitlementNow by viewModel.entitlementState.collectAsStateWithLifecycle()
        DeleteAccountDialog(
            entitlement = entitlementNow,
            isDeleting = isDeletingAccount,
            errorMessage = deleteAccountError,
            onConfirm = {
                isDeletingAccount = true
                deleteAccountError = null
                deleteAccount(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onDeleted = onAccountDeleted,
                    onFailed = { message ->
                        isDeletingAccount = false
                        deleteAccountError = message
                    }
                )
            },
            onDismiss = { showDeleteAccount = false }
        )
    }
    availableUpdate?.takeIf { showUpdate && !showIntro && !showOnboarding && !showDeleteAccount }?.let { update ->
        UpdateAvailableDialog(
            update = update,
            onUpdate = {
                showUpdate = false
                AppUpdates.snooze(context)
                if (!SafeLinks.open(context, update.url)) {
                    viewModel.setFeedback("Aucun navigateur trouvé pour télécharger la mise à jour.")
                }
            },
            onLater = {
                showUpdate = false
                AppUpdates.snooze(context)
            }
        )
    }
    if (entitlementLoaded && !showIntro && !showOnboarding && !showDeleteAccount && !showUpdate && paywall == null) {
        com.sentinelledigital.autoflip.ui.components.TrialNoticeDialog(entitlement, currentUserId)
    }
    if (showIntro) FlipusIntro(onFinished = { showIntro = false })
    if (showOnboarding && !showIntro) {
        com.sentinelledigital.autoflip.ui.components.OnboardingOverlay(
            onFinished = {
                onboardingPrefs.edit().putBoolean("seen", true).apply()
                showOnboarding = false
            }
        )
    }
    }
}
