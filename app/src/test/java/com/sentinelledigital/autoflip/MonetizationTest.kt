package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.monetization.LocalMonetizationRepository
import com.sentinelledigital.autoflip.data.monetization.MonetizationCache
import com.sentinelledigital.autoflip.data.monetization.MonetizationRepository
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
import com.sentinelledigital.autoflip.domain.monetization.Feature
import com.sentinelledigital.autoflip.domain.monetization.OfferCatalog
import com.sentinelledigital.autoflip.domain.monetization.PaywallPrompt
import com.sentinelledigital.autoflip.domain.monetization.PlanCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel
import com.sentinelledigital.autoflip.ui.viewmodel.MonetizationController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonetizationTest {

    /** 1_800_000_000_000 ms = 2027-01-15T08:00:00Z. */
    private val now = 1_800_000_000_000L

    @Before
    fun clearPrefs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf(
            "autoflip_monetization",
            "autoflip_monetization_cache_user-a",
            "autoflip_monetization_cache_user-b"
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun `catalog gates features by plan tier`() {
        assertEquals("2027-01-15", EntitlementsEngine.todayKey(now))
        assertTrue(PlanCatalog.canUse(PlanTier.FREE, Feature.AI_LISTING_ANALYSIS))
        assertFalse(PlanCatalog.canUse(PlanTier.FREE, Feature.SERVER_ALERTS))
        assertTrue(PlanCatalog.canUse(PlanTier.PRO, Feature.SERVER_ALERTS))
        assertFalse(PlanCatalog.canUse(PlanTier.PRO, Feature.MULTI_ACCOUNT))
        assertTrue(PlanCatalog.canUse(PlanTier.BUSINESS, Feature.MULTI_ACCOUNT))
        assertEquals(2, PlanCatalog.limitsFor(PlanTier.FREE).maxAiAnalysesPerDay)
        assertFalse(PlanCatalog.canUse(PlanTier.FREE, Feature.AI_NEGOTIATION))
        assertFalse(PlanCatalog.canUse(PlanTier.FREE, Feature.LIVE_WATCH))
        assertFalse(PlanCatalog.canUse(PlanTier.PRO, Feature.FACEBOOK_SOURCES))
        assertTrue(PlanCatalog.canUse(PlanTier.BUSINESS, Feature.FACEBOOK_SOURCES))
        assertNull(PlanCatalog.limitsFor(PlanTier.PRO).remainingAiAnalyses(99))
    }

    @Test
    fun `free daily AI quota blocks after limit and resets next day`() {
        val free = UserEntitlement(tier = PlanTier.FREE)
        val today = EntitlementsEngine.todayKey(now)
        val allowed = EntitlementsEngine.checkAiAnalysis(free, UsageCounters(dayKey = today, aiAnalyses = 1), now)
        assertTrue(allowed.allowed)
        assertEquals(1, allowed.remaining)

        val blocked = EntitlementsEngine.checkAiAnalysis(free, UsageCounters(dayKey = today, aiAnalyses = 2), now)
        assertFalse(blocked.allowed)
        assertTrue(blocked.message.orEmpty().contains("Limite du plan Gratuit"))
        assertEquals(0, blocked.remaining)

        // A new UTC day ignores yesterday's counters.
        val nextDay = EntitlementsEngine.checkAiAnalysis(
            free,
            UsageCounters(dayKey = today, aiAnalyses = 5),
            now + 86_400_000L
        )
        assertTrue(nextDay.allowed)
    }

    @Test
    fun `pro plan and active trial are unlimited and usage increments`() {
        val pro = EntitlementsEngine.checkAiAnalysis(
            UserEntitlement(tier = PlanTier.PRO),
            UsageCounters(aiAnalyses = 500),
            now
        )
        assertTrue(pro.allowed)
        assertNull(pro.remaining)

        val trial = UserEntitlement(tier = PlanTier.FREE, trialEndsAtMs = now + 86_400_000L)
        assertEquals(PlanTier.PRO, trial.effectiveTier(now))
        assertTrue(EntitlementsEngine.checkAiAnalysis(trial, UsageCounters(aiAnalyses = 99), now).allowed)
        assertEquals(PlanTier.FREE, trial.effectiveTier(now + 2 * 86_400_000L))

        val base = UsageCounters(dayKey = EntitlementsEngine.todayKey(now), aiAnalyses = 2, negotiationDrafts = 1)
        val updated = EntitlementsEngine.recordAiAnalysis(base, negotiationDraft = true, nowMs = now)
        assertEquals(3, updated.aiAnalyses)
        assertEquals(2, updated.negotiationDrafts)
        assertEquals(3, EntitlementsEngine.usageToday(updated, now).aiAnalyses)
    }

    @Test
    fun `saved search quota allows one on free and is unlimited on pro`() {
        val free = UserEntitlement(tier = PlanTier.FREE)
        assertTrue(EntitlementsEngine.checkSavedSearch(free, 0, now).allowed)
        assertEquals(1, EntitlementsEngine.checkSavedSearch(free, 0, now).remaining)
        val blocked = EntitlementsEngine.checkSavedSearch(free, 1, now)
        assertFalse(blocked.allowed)
        assertTrue(blocked.message.orEmpty().contains("1 recherches sauvegardées"))
        assertTrue(EntitlementsEngine.checkSavedSearch(UserEntitlement(tier = PlanTier.PRO), 50, now).allowed)
        assertNull(EntitlementsEngine.checkSavedSearch(UserEntitlement(tier = PlanTier.PRO), 50, now).remaining)
    }

    @Test
    fun `free plan caps live searches and stock, pro does not`() {
        val free = UserEntitlement(tier = PlanTier.FREE)
        assertTrue(EntitlementsEngine.checkLiveSearch(free, 4, now).allowed)
        assertEquals(1, EntitlementsEngine.checkLiveSearch(free, 4, now).remaining)
        assertFalse(EntitlementsEngine.checkLiveSearch(free, 5, now).allowed)
        assertTrue(EntitlementsEngine.checkLiveSearch(UserEntitlement(tier = PlanTier.PRO), 500, now).allowed)
        assertTrue(EntitlementsEngine.checkStock(free, 4, now).allowed)
        assertFalse(EntitlementsEngine.checkStock(free, 5, now).allowed)
        assertTrue(EntitlementsEngine.checkStock(UserEntitlement(tier = PlanTier.BUSINESS), 900, now).allowed)
    }

    @Test
    fun `pro is sold at 19,99 and business is announced as coming soon`() {
        val pro = OfferCatalog.plans.first { it.tier == PlanTier.PRO }
        val business = OfferCatalog.plans.first { it.tier == PlanTier.BUSINESS }
        assertEquals("19,99 € / mois", pro.priceLabel)
        assertFalse(pro.comingSoon)
        assertEquals("Bientôt · 49,99 € / mois", business.priceLabel)
        assertTrue(business.comingSoon)
        assertTrue(PaywallPrompt.forFeature(Feature.LIVE_WATCH).message.contains("est inclus dans le forfait Pro (19,99"))
        assertTrue(PaywallPrompt.forFeature(Feature.FACEBOOK_SOURCES).message.contains("arrivera bientôt avec le forfait Business"))
    }

    @Test
    fun `local repository stays free and resets usage per day`() = runTest {
        var clock = now
        val repo = LocalMonetizationRepository(ApplicationProvider.getApplicationContext(), nowMs = { clock })
        assertEquals(PlanTier.FREE, repo.currentEntitlement().tier)
        assertEquals(UsageCounters(dayKey = "2027-01-15", aiAnalyses = 0), repo.todayUsage())
        repo.recordAiAnalysis(negotiationDraft = false)
        repo.recordAiAnalysis(negotiationDraft = true)
        val usage = repo.todayUsage()
        assertEquals(2, usage.aiAnalyses)
        assertEquals(1, usage.negotiationDrafts)
        clock += 86_400_000L
        assertEquals(0, repo.todayUsage().aiAnalyses)
    }

    @Test
    fun `cloud plan cache is isolated per account, expires and never leaks to local mode`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var clock = now
        val userA = MonetizationCache(context, "user-a", nowMs = { clock })
        val userB = MonetizationCache(context, "user-b", nowMs = { clock })
        val pro = UserEntitlement(tier = PlanTier.PRO, updatedAtMs = now)

        userA.storeEntitlement(pro)
        assertEquals(PlanTier.PRO, userA.readEntitlement()?.tier)
        assertNull(userB.readEntitlement())

        // After sign-out the local mode must show Gratuit, even if a Pro plan was cached.
        val local = LocalMonetizationRepository(context, nowMs = { clock })
        assertEquals(PlanTier.FREE, local.currentEntitlement().tier)

        // Cached plan expires after 7 days offline.
        clock += 8L * 24 * 60 * 60 * 1000
        assertNull(userA.readEntitlement())

        // A removed server plan clears the cache; usage cache is per account and per day.
        userA.storeEntitlement(pro)
        userA.clearEntitlement()
        assertNull(userA.readEntitlement())
        userA.storeUsage(UsageCounters(dayKey = "2027-01-15", aiAnalyses = 3, negotiationDrafts = 1))
        assertEquals(3, userA.readUsage("2027-01-15").aiAnalyses)
        assertEquals(0, userB.readUsage("2027-01-15").aiAnalyses)
        assertEquals(0, userA.readUsage("2027-01-16").aiAnalyses)
    }

    @Test
    fun `credits pay only the analyses beyond the daily limit`() = runBlocking {
        val today = EntitlementsEngine.todayKey()
        val repo = object : MonetizationRepository {
            var usage = UsageCounters(dayKey = today, aiAnalyses = 1)
            var credits = 1
            override suspend fun currentEntitlement() = UserEntitlement(aiCredits = credits)
            override suspend fun todayUsage() = usage
            override suspend fun recordAiAnalysis(negotiationDraft: Boolean): UsageCounters {
                usage = usage.copy(aiAnalyses = usage.aiAnalyses + 1)
                return usage
            }
            override suspend fun consumeAiCredit(): Int = --credits
        }
        val controller = MonetizationController(repo)

        // Last free analysis of the day: the credit stays.
        assertEquals(null, controller.checkAiQuotaMessage())
        controller.recordAiAnalysis(negotiationDraft = false)
        assertEquals(1, repo.credits)

        // Beyond the limit: one credit, and the daily counter does not move.
        assertEquals(null, controller.checkAiQuotaMessage())
        controller.recordAiAnalysis(negotiationDraft = false)
        assertEquals(0, repo.credits)
        assertEquals(0, controller.entitlementState.value.aiCredits)
        assertEquals(2, repo.usage.aiAnalyses)

        assertTrue(controller.checkAiQuotaMessage().orEmpty().contains("achète des crédits"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `view model blocks AI extraction when free quota is exhausted`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val monetization = object : MonetizationRepository {
                    var usedToday = 5
                    override suspend fun currentEntitlement(): UserEntitlement =
                        UserEntitlement(tier = PlanTier.FREE)
                    override suspend fun todayUsage(): UsageCounters =
                        UsageCounters(dayKey = EntitlementsEngine.todayKey(), aiAnalyses = usedToday)
                    override suspend fun recordAiAnalysis(negotiationDraft: Boolean): UsageCounters {
                        usedToday += 1
                        return todayUsage()
                    }
                }
                var aiCalls = 0
                val fakeAi = object : AutoFlipAiService(isEnabled = true) {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
                    ): Result<LiveWebSearchResult> = Result.success(
                        LiveWebSearchResult(
                            queryUsed = query,
                            listings = emptyList(),
                            verifiedWebSources = emptyList(),
                            searchQueriesExecuted = emptyList()
                        )
                    )

                    override suspend fun extractListingDetails(
                        rawText: String,
                        sourcePlatform: String
                    ): Result<ParsedListingDraft> {
                        aiCalls += 1
                        return Result.success(
                            ParsedListingDraft(
                                vehicle = Vehicle(brand = "Audi", model = "A3"),
                                detectedScamHints = emptyList(),
                                extractionSource = "test"
                            )
                        )
                    }
                }
                val vm = AutoFlipViewModel(
                    repository = FakeAutoFlipDataSource(),
                    aiService = fakeAi,
                    currentUserId = "local_open_user",
                    monetization = monetization
                )
                vm.analyzeListingWithGemini("Audi A3 2020 90000 km 15000 EUR", "2dehands")
                val blocked = vm.aiExtractionState.value
                assertTrue(blocked is AiTaskState.Error)
                assertTrue((blocked as AiTaskState.Error).message.contains("Limite du plan Gratuit"))
                assertEquals(0, aiCalls)

                // Next day the quota resets and a successful call is counted.
                monetization.usedToday = 0
                vm.analyzeListingWithGemini("Audi A3 2020 90000 km 15000 EUR", "2dehands")
                assertTrue(vm.aiExtractionState.value is AiTaskState.Success)
                assertEquals(1, aiCalls)
                assertEquals(1, vm.usageTodayState.value.aiAnalyses)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `only the searches of the person use the free daily ones`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val counted = object : MonetizationRepository {
                    var searches = 0
                    override suspend fun currentEntitlement() = UserEntitlement()
                    override suspend fun todayUsage() = UsageCounters(dayKey = EntitlementsEngine.todayKey())
                    override suspend fun recordAiAnalysis(negotiationDraft: Boolean) = todayUsage()
                    override suspend fun liveSearchesToday() = searches
                    override suspend fun recordLiveSearch() = ++searches
                }
                val queries = mutableListOf<String>()
                val ai = object : AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
                    ): Result<LiveWebSearchResult> {
                        queries += query
                        return Result.success(LiveWebSearchResult(query, emptyList(), emptyList(), emptyList()))
                    }
                }
                val vm = AutoFlipViewModel(FakeAutoFlipDataSource(), ai, "new_user", monetization = counted)
                assertEquals(1, queries.size)
                assertEquals(0, counted.searches)

                vm.fetchLiveWebListings(query = "peugeot 208")
                assertEquals("peugeot 208", queries.last())
                assertEquals(1, counted.searches)
                assertEquals(1, vm.liveSearchesTodayState.value)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `offers promise no AI while it is off`() {
        val promised = OfferCatalog.plans.flatMap { it.perks }.any { "IA" in it }
        assertEquals(com.sentinelledigital.autoflip.BuildConfig.AI_ENABLED, promised)
    }
}
