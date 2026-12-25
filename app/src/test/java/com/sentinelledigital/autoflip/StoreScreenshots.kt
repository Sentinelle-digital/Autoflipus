package com.sentinelledigital.autoflip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.location.NearMeStore
import com.sentinelledigital.autoflip.domain.engine.NearMe
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.AuroraBackground
import com.sentinelledigital.autoflip.ui.components.FlipusAnimatedLogo
import com.sentinelledigital.autoflip.ui.screens.AntiScamRadarScreen
import com.sentinelledigital.autoflip.ui.screens.CrmPipelineScreen
import com.sentinelledigital.autoflip.ui.screens.MarketAndLezScreen
import com.sentinelledigital.autoflip.ui.screens.MarketplaceSearchScreen
import com.sentinelledigital.autoflip.ui.screens.PrivacyCard
import com.sentinelledigital.autoflip.ui.screens.TerminalDashboardScreen
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.DashboardKpis
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Draws the Play Store screenshots (1080 x 1920) from the real screens, with invented cars.
 * Runs only with FLIPUS_SCREENSHOTS set to the output folder: see `.github/workflows/play-store.yml`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xxhdpi")
class StoreScreenshots {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val folder: String? = System.getenv("FLIPUS_SCREENSHOTS")
    private val phoneLocale = Locale.getDefault()

    @Before
    fun onlyOnRequest() = assumeTrue(!folder.isNullOrBlank())

    @After
    fun restoreLocale() = Locale.setDefault(phoneLocale)

    @Test
    fun french() = draw("fr", Locale("fr", "BE"))

    @Test
    fun dutch() = draw("nl", Locale("nl", "BE"))

    private val cars = listOf(
        car("1", "Volkswagen", "Golf 7 1.6 TDI", 2017, 128_000, "Diesel", 115, 9_450.0, 11_900.0, "Namur"),
        car("2", "Peugeot", "208 1.2 PureTech", 2019, 74_000, "Essence", 82, 8_900.0, 10_700.0, "Gent"),
        car("3", "Renault", "Clio 0.9 TCe", 2018, 91_500, "Essence", 90, 7_250.0, 8_600.0, "Liège"),
        car("4", "Skoda", "Octavia Combi 2.0 TDI", 2018, 146_000, "Diesel", 150, 11_800.0, 13_700.0, "Antwerpen")
    )

    private fun car(
        id: String, brand: String, model: String, year: Int, km: Int, fuel: String, hp: Int,
        price: Double, median: Double, city: String
    ) = LiveWebListing(
        id = id, title = "$brand $model", brand = brand, model = model, year = year, mileageKm = km, fuel = fuel,
        gearbox = "Manuelle", powerHp = hp, askingPrice = price, location = city, sellerType = "PRIVATE",
        sourcePlatform = "Exemple", sourceDomain = "example.com", listingUrl = "https://example.com/$id",
        retrievedAtMs = System.currentTimeMillis(), publishedAtMs = System.currentTimeMillis() - 1_200_000L,
        confidenceScore = 90, extractionMethod = "JSON_LD", scamRiskLevel = "LOW", scamScore = 95,
        commercialScore = 84, commercialLabel = "Très intéressant", marketMedianPrice = median, comparableCount = 14,
        belowMarketPercent = (median - price) / median * 100
    )

    private val stock = cars.mapIndexed { i, it ->
        it.toVehicle().copy(id = it.id, crmStatus = listOf("NEGOTIATING", "VISIT_PLANNED", "TO_CONTACT", "PURCHASED")[i])
    }
    private val found = AiTaskState.Success(LiveWebSearchResult("golf", cars, listOf("example.com"), listOf("golf")))

    /** File name, number of swipes up before the picture, screen. */
    private val screens: List<Triple<String, Int, @Composable () -> Unit>> = listOf(
        Triple("1-recherche", 0) { Page(1) { Search() } },
        Triple("2-annonces", 2) { Page(1) { Search() } },
        Triple("3-accueil", 0) { Page(0) { Dashboard() } },
        Triple("4-stock", 0) { Page(2) { Stock(stock) } },
        Triple("5-marge", 0) { Page(-1) { Market(stock) } },
        Triple("6-radar", 1) { Page(-1) { Radar(stock) } },
        Triple("7-filtres", 0) { Page(1) { Search() } },
        Triple("8-proche", 0) { Page(1) { Search() } },
        Triple("9-compte", 0) { Page(3) { Box(Modifier.padding(16.dp)) { PrivacyCard() } } }
    )

    /** Panels opened before the picture. */
    private val opened = mapOf("7-filtres" to "open_filters", "8-proche" to "open_near_me")

    private fun draw(language: String, locale: Locale) {
        Locale.setDefault(locale)
        NearMeStore.save(compose.activity, NearMe("Namur", 50.467, 4.867, 100))
        val shown = mutableIntStateOf(0)
        // Some screens hold endless animations: the clock moves by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { AutoFlipTheme { key(shown.intValue) { screens[shown.intValue].third() } } }
        screens.forEachIndexed { index, (name, swipes) ->
            compose.runOnUiThread {
                shown.intValue = index
                Snapshot.sendApplyNotifications()
            }
            compose.mainClock.advanceTimeBy(3_000)
            repeat(swipes) {
                compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.25f, durationMillis = 600) }
                compose.mainClock.advanceTimeBy(2_000)
            }
            opened[name]?.let {
                compose.onNodeWithTag(it).performClick()
                // The panel first gets its window, then its size, then slides up.
                repeat(6) {
                    compose.runOnUiThread { Snapshot.sendApplyNotifications() }
                    compose.mainClock.advanceTimeBy(500)
                    compose.waitForIdle()
                }
            }
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            compose.runOnUiThread {
                // A panel is a window of its own, above the screen.
                WindowInspector.getGlobalWindowViews().forEach { it.draw(Canvas(image)) }
            }
            File(folder!!, language).apply { mkdirs() }.resolve("$name.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Composable
    private fun Page(selected: Int, content: @Composable () -> Unit) = AuroraBackground {
        Column {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { FlipusAnimatedLogo(height = 36.dp, animate = false) }
            Box(Modifier.weight(1f)) { content() }
            NavigationBar(containerColor = TerminalSurface, tonalElevation = 0.dp, modifier = Modifier.height(72.dp)) {
                listOf(
                    "Accueil" to Icons.Filled.Dashboard, "Sourcing" to Icons.Filled.Search,
                    "Stock" to Icons.Filled.BusinessCenter, "Compte" to Icons.Filled.Person
                ).forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = i == selected, onClick = {},
                        icon = { Icon(icon, contentDescription = null) }, label = { Text(tr(label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SignalOrange, selectedTextColor = SignalOrange,
                            indicatorColor = SignalOrangeContainer,
                            unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun Search() = MarketplaceSearchScreen(
        query = "Golf 7", countryFilter = "BE", maxBudget = "12000", includeCommercial = false,
        liveListingsState = found, isSaving = false, onQueryChange = {}, onCountryChange = {}, onMaxBudgetChange = {},
        onIncludeCommercialChange = {}, onRunSearch = { _, _, _, _ -> }, onFollowListing = {}, onGoToAnalyzer = {}
    )

    @Composable
    private fun Dashboard() = TerminalDashboardScreen(
        kpis = DashboardKpis(
            analyzedCount = 12, opportunitiesCount = 4, negotiatingCount = 1, purchasedCount = 1, soldCount = 3,
            cumulativeNetProfit = 4_350.0, estimatedPipelinePotential = 5_200.0, visitsPlannedCount = 1, recentVehicles = stock
        ),
        notifications = emptyList(), liveListingsState = found, isSaving = false, onAutoAnalyzeAllSites = {},
        onRefreshLiveListings = {}, onFollowLiveListing = {}, onGoToSearch = {}, onGoToAiAnalysis = {}, onGoToProfile = {},
        isProfileConfigured = true, onOpenVehicleInCrm = {}, onOpenVehicleInRadar = {}, onOpenVehicleInMarket = {},
        isLiveWatchEnabled = true
    )

    @Composable
    private fun Stock(vehicles: List<Vehicle>) = CrmPipelineScreen(
        vehicles = vehicles, selectedVehicleId = null, expenses = emptyList(), transactions = emptyList(),
        documents = emptyList(), notes = emptyList(), negotiationDraftState = AiTaskState.Idle, onSelectVehicle = {},
        onUpdateCrmStatus = { _, _ -> }, onUpdateCrmFinancials = { _, _, _, _, _, _, _, _, _ -> },
        onAddExpense = { _, _, _, _, _ -> }, onAddTransaction = { _, _, _, _, _ -> }, onAddDocument = { _, _, _, _, _ -> },
        onAddNote = { _, _, _ -> }, onGenerateNegotiation = { _, _, _ -> }, onDeleteVehicle = {}, onGoToAnalyzer = {}
    )

    @Composable
    private fun Market(vehicles: List<Vehicle>) = MarketAndLezScreen(
        vehicles = vehicles, selectedVehicleId = "1", comparables = emptyList(), expenses = emptyList(), defaultMarket = "BE",
        isSaving = false, onSelectVehicle = {}, onAddComparable = {}, onImportComparables = { _, _, _ -> },
        onDeleteComparable = {}, onApplyMarketEstimate = { _, _, _, _ -> },
        onSaveProfitability = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }, onGoToAnalyzer = {}
    )

    @Composable
    private fun Radar(vehicles: List<Vehicle>) = AntiScamRadarScreen(
        vehicles = vehicles, selectedVehicleId = "1", riskAssessments = emptyList(), vehicleChecks = emptyList(),
        onSelectVehicle = {}, onToggleFlag = { _, _, _, _ -> }, onToggleCheck = { _, _, _, _, _, _ -> }, onGoToAnalyzer = {}
    )
}
