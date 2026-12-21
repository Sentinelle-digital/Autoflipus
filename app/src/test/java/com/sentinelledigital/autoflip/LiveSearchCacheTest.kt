package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.marketplace.CachedLiveView
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceSourcePlanner
import com.sentinelledigital.autoflip.data.marketplace.LiveSearchCacheStore
import com.sentinelledigital.autoflip.domain.engine.BackendListingMerger
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel
import com.sentinelledigital.autoflip.ui.viewmodel.LiveScanProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveSearchCacheTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun clearCache() {
        context.getSharedPreferences("autoflip_live_search_cache", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun listing(index: Int, domain: String = "autoscout24.be"): LiveWebListing = LiveWebListing(
        id = "listing-$index",
        title = "Peugeot 208 1.2 PureTech $index",
        brand = "Peugeot",
        model = "208",
        version = "Allure",
        year = 2020,
        mileageKm = 50_000 + index,
        fuel = "Essence",
        gearbox = "Manuelle",
        askingPrice = 10_000.0 + index,
        originCountry = "BE",
        location = "Bruxelles",
        sellerType = "DEALER",
        sourcePlatform = "AutoScout24.be",
        sourceDomain = domain,
        listingUrl = "https://www.$domain/fr/offres/$index",
        imageUrl = "https://img.$domain/$index.jpg",
        sellerPhone = "+32470000001",
        summary = "Peugeot 208 en bon état",
        confidenceScore = 80,
        extractionMethod = "NEXT_DATA",
        scamScore = 90,
        commercialScore = 50 + (index % 40)
    )

    private fun resultOf(listings: List<LiveWebListing>, query: String = "peugeot 208"): LiveWebSearchResult =
        LiveWebSearchResult(
            queryUsed = query,
            listings = listings,
            verifiedWebSources = listOf("autoscout24.be", "2ememain.be"),
            searchQueriesExecuted = listOf(query),
            sourceReports = listOf(
                SourceFetchReport(
                    sourceId = "autoscout_be",
                    label = "AutoScout24.be",
                    country = "BE",
                    status = SourceStatus.OK,
                    resultCount = listings.size,
                    durationMs = 1234L
                )
            ),
            duplicatesMerged = 4
        )

    private fun viewOf(): CachedLiveView = CachedLiveView(
        savedAtMs = 1_797_837_913_403L,
        rawQuery = "peugeot 208",
        countryFilter = "BE",
        maxBudget = "50000",
        includeCommercial = true,
        category = VehicleCategory.TOUTES.name,
        minBudget = "500",
        euroFilter = EuroFilter.TOUTES.name,
        sort = SourcingSort.PRIX_CROISSANT.name,
        sourceKind = SourceKind.TOUTES.name,
        language = SourcingLanguage.FR.name,
        fuel = "Tous",
        gearbox = "Toutes",
        sellerFilter = "Tous",
        minYear = "2015",
        maxMileage = "200000"
    )

    @Test
    fun `cache store saves and restores the last search and its filters`() {
        val store = LiveSearchCacheStore(context)
        val result = resultOf((0 until 300).map { listing(it) })
        val view = viewOf()

        store.save(result, view)
        val loaded = store.load()

        assertTrue(loaded != null)
        assertEquals(result, loaded!!.result)
        assertEquals(300, loaded.result.listings.size)
        assertEquals(view, loaded.view)
        assertEquals("BE", loaded.view.countryFilter)
        assertEquals("50000", loaded.view.maxBudget)
    }

    @Test
    fun `saveView updates filters without losing cached listings`() {
        val store = LiveSearchCacheStore(context)
        store.save(resultOf((0 until 10).map { listing(it) }), viewOf())
        val updated = viewOf().copy(
            countryFilter = "Tous",
            sort = SourcingSort.MEILLEURE_AFFAIRE.name,
            category = VehicleCategory.CITADINE.name,
            euroFilter = EuroFilter.EURO_6_PLUS.name,
            sourceKind = SourceKind.PLATEFORME.name,
            language = SourcingLanguage.FR.name
        )

        store.saveView(updated)
        val loaded = store.load()!!

        assertEquals(updated, loaded.view)
        assertEquals(10, loaded.result.listings.size)
    }

    @Test
    fun `planner selection caps results at 300 and keeps every source represented`() {
        val domains = listOf("autoscout24.be", "autoscout24.fr", "2ememain.be", "marktplaats.nl", "kleinanzeigen.de", "autoscout24.de")
        val pool = domains.flatMap { domain -> (0 until 80).map { listing(it, domain).copy(id = "$domain-$it") } }

        val selected = LiveMarketplaceSourcePlanner.selectListingsFairly(pool)

        assertEquals(300, selected.size)
        val byDomain = selected.groupingBy { it.sourceDomain }.eachCount()
        assertEquals(domains.toSet(), byDomain.keys)
        assertEquals(50, byDomain.values.min())
        assertEquals(50, byDomain.values.max())
    }

    @Test
    fun `backend merger default cap is 300`() {
        val primary = (0 until 301).map { listing(it) }
        val merged = BackendListingMerger.merge(primary, emptyList())
        assertEquals(300, merged.size)
        assertEquals("listing-0", merged.first().id)
        assertEquals("listing-299", merged.last().id)

        val secondary = listOf(listing(999, "2ememain.be"))
        val capped = BackendListingMerger.merge((0 until 300).map { listing(it) }, secondary)
        assertEquals(300, capped.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `live scan publishes partial listings before the slowest source finishes`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val partialListings = listOf(listing(1), listing(2, "2ememain.be"))
                val finalListings = partialListings + listing(3, "kleinanzeigen.de")
                var stateDuringPartial: AiTaskState<LiveWebSearchResult>? = null
                var progressDuringPartial: LiveScanProgress? = null
                var calls = 0
                lateinit var vm: AutoFlipViewModel
                val fakeAi = object : AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: VehicleCategory,
                        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
                    ): Result<LiveWebSearchResult> {
                        calls += 1
                        if (calls == 1) return Result.success(resultOf(finalListings, query))
                        onPartialResult?.invoke(resultOf(partialListings, query))
                        stateDuringPartial = vm.liveListingsState.value
                        progressDuringPartial = vm.liveScanProgress.value
                        return Result.success(resultOf(finalListings, query))
                    }
                }
                vm = AutoFlipViewModel(
                    repository = FakeAutoFlipDataSource(),
                    aiService = fakeAi,
                    currentUserId = "progress_user"
                )
                vm.fetchLiveWebListings(query = "peugeot 208")

                val partial = stateDuringPartial as? AiTaskState.Success
                assertTrue(partial != null)
                assertEquals(2, partial!!.data.listings.size)
                assertEquals(2, progressDuringPartial?.listingsCount)
                assertEquals(2, progressDuringPartial?.sourcesCount)

                val finalState = vm.liveListingsState.value as AiTaskState.Success
                assertEquals(3, finalState.data.listings.size)
                assertEquals(null, vm.liveScanProgress.value)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `view model restores cached listings and filters immediately on start`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val store = LiveSearchCacheStore(context)
                val cachedListings = (0 until 300).map { listing(it) }
                store.save(resultOf(cachedListings), viewOf())

                var refreshCalls = 0
                val fakeAi = object : AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: VehicleCategory,
                        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
                    ): Result<LiveWebSearchResult> {
                        refreshCalls += 1
                        return Result.failure(IllegalStateException("offline"))
                    }
                }

                val vm = AutoFlipViewModel(
                    repository = FakeAutoFlipDataSource(),
                    aiService = fakeAi,
                    currentUserId = "cache_user",
                    liveSearchCache = store
                )

                val state = vm.liveListingsState.value
                assertTrue(state is AiTaskState.Success)
                val shown = (state as AiTaskState.Success).data
                assertEquals(300, shown.listings.size)
                assertEquals("peugeot 208", shown.queryUsed)

                assertEquals("peugeot 208", vm.liveSearchQuery.value)
                assertEquals("BE", vm.liveCountryFilter.value)
                assertEquals("50000", vm.liveMaxBudget.value)
                assertEquals("500", vm.liveMinBudget.value)
                assertEquals(true, vm.liveIncludeCommercial.value)
                assertEquals(VehicleCategory.TOUTES, vm.liveCategory.value)
                assertEquals(EuroFilter.TOUTES, vm.liveEuroFilter.value)
                assertEquals(SourcingSort.PRIX_CROISSANT, vm.liveSort.value)
                assertEquals(SourceKind.TOUTES, vm.liveSourceKind.value)
                assertEquals(SourcingLanguage.FR, vm.liveLanguage.value)
                assertEquals("Tous", vm.liveFuel.value)
                assertEquals("Toutes", vm.liveGearbox.value)
                assertEquals("Tous", vm.liveSellerFilter.value)
                assertEquals("2015", vm.liveMinYear.value)
                assertEquals("200000", vm.liveMaxMileage.value)
                assertTrue(vm.lastLiveSyncLabel.value.startsWith("Cache "))

                // A silent background refresh is started, but its failure keeps the cached page.
                assertEquals(1, refreshCalls)
                assertTrue(vm.liveListingsState.value is AiTaskState.Success)
                assertEquals(300, (vm.liveListingsState.value as AiTaskState.Success).data.listings.size)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
