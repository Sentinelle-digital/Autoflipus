package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.marketplace.CachedLiveView
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceImageEnricher
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceProgressiveEnricher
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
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
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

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
                assertTrue(vm.lastLiveSyncLabel.value.startsWith("Dernier scan"))

                // A silent background refresh is started, but its failure keeps the cached page.
                assertEquals(1, refreshCalls)
                assertTrue(vm.liveListingsState.value is AiTaskState.Success)
                assertEquals(300, (vm.liveListingsState.value as AiTaskState.Success).data.listings.size)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `progressive enrichment fills partial cards early and final reuses the cache`() = runBlocking {
        val calls = Collections.synchronizedList(mutableListOf<String>())
        val enricher = LiveMarketplaceProgressiveEnricher(
            fetchMeta = { item ->
                calls += item.id
                LiveMarketplaceImageEnricher.DetailMeta(
                    imageUrl = "https://img.example/${item.id}.jpg",
                    phone = "+32470000001",
                    sellerName = "Garage ${item.id}"
                )
            }
        )
        val missing = listing(1).copy(imageUrl = "", sellerPhone = "")
        val complete = listing(2)
        val later = listing(3).copy(imageUrl = "", sellerPhone = "")
        val updates = AtomicInteger(0)

        val started = enricher.startMissing(listOf(missing, complete), this) { updates.incrementAndGet() }
        assertEquals(1, started)
        coroutineContext[Job]!!.children.toList().forEach { it.join() }

        val partial = enricher.applyCached(listOf(missing, complete))
        assertEquals("https://img.example/listing-1.jpg", partial[0].imageUrl)
        assertEquals("+32470000001", partial[0].sellerPhone)
        assertEquals("https://img.autoscout24.be/2.jpg", partial[1].imageUrl)
        assertTrue(updates.get() >= 1)
        assertEquals(listOf("listing-1"), calls)

        // The same listing on a later partial never triggers a second lookup.
        assertEquals(0, enricher.startMissing(listOf(missing), this) { })
        // The final result only looks up candidates that were never tried.
        val finalListings = enricher.enrichNow(listOf(missing, complete, later))
        assertEquals(listOf("listing-1", "listing-3"), calls)
        assertEquals("https://img.example/listing-3.jpg", finalListings[2].imageUrl)
        assertEquals(2, enricher.launchedCount)
        assertEquals(2, enricher.filledCount)
    }

    @Test
    fun `progressive enrichment respects the lookup cap and skips completed listings`() = runBlocking {
        var calls = 0
        val enricher = LiveMarketplaceProgressiveEnricher(
            maxLookups = 2,
            fetchMeta = {
                calls += 1
                LiveMarketplaceImageEnricher.DetailMeta(imageUrl = "https://img.example/${it.id}.jpg")
            }
        )
        val candidates = (1..5).map { listing(it).copy(imageUrl = "", sellerPhone = "") }
        val complete = listing(9)

        val first = enricher.enrichNow(listOf(complete) + candidates)
        assertEquals(2, calls)
        assertEquals(2, enricher.launchedCount)
        assertEquals(2, first.count { it.imageUrl.startsWith("https://img.example/") })

        val second = enricher.enrichNow(candidates)
        assertEquals(2, calls)
        assertEquals(2, enricher.launchedCount)
        assertEquals(2, second.count { it.imageUrl.startsWith("https://img.example/") })
    }

    @Test
    fun `progressive enrichment prioritizes missing photos and reserves phone lookups`() = runBlocking {
        val calls = Collections.synchronizedList(mutableListOf<String>())
        val enricher = LiveMarketplaceProgressiveEnricher(
            maxLookups = 6,
            fetchMeta = {
                calls += it.id
                LiveMarketplaceImageEnricher.DetailMeta(imageUrl = "https://img.example/${it.id}.jpg")
            }
        )
        val phoneOnly = (1..4).map { listing(it).copy(sellerPhone = "") } // photo already present
        val noPhoto = listing(10).copy(imageUrl = "", sellerPhone = "")

        // Partial without any photo-less listing: only 2 phone-only lookups are allowed.
        assertEquals(2, enricher.startMissing(phoneOnly, this) { })
        // A photo-less listing arriving later still gets its lookup before extra phones.
        assertEquals(1, enricher.startMissing(phoneOnly.drop(2) + noPhoto, this) { })
        coroutineContext[Job]!!.children.toList().forEach { it.join() }
        assertTrue("listing-10" in calls)
        assertEquals(3, calls.size)
    }
}
