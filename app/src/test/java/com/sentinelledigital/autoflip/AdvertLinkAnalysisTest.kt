package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.marketplace.AdvertPage
import com.sentinelledigital.autoflip.data.marketplace.AdvertPageReader
import com.sentinelledigital.autoflip.data.media.AdvertImageLoader
import com.sentinelledigital.autoflip.domain.engine.AdvertInput
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Coller ou partager un simple lien doit suffire pour analyser une annonce. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdvertLinkAnalysisTest {
    private val link = "https://www.autoscout24.be/fr/offres/bmw-320d-123"
    private val aiTexts = mutableListOf<Pair<String, String>>()
    private var foundVehicle = Vehicle(brand = "BMW", model = "320d", year = 2019, askingPrice = 15900.0)

    private val fakeAi = object : AutoFlipAiService(isEnabled = true) {
        override suspend fun extractListingDetails(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> {
            aiTexts += rawText to sourcePlatform
            return Result.success(ParsedListingDraft(foundVehicle, emptyList(), "Analyse IA"))
        }
    }

    private fun viewModel(page: AdvertPage, ai: AutoFlipAiService = fakeAi) = AutoFlipViewModel(
        repository = FakeAutoFlipDataSource(),
        aiService = ai,
        currentUserId = "local_open_user",
        readAdvertPage = { page }
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun recognisesLinksSharedTitlesAndTexts() {
        assertEquals(AdvertInput.Link(link, ""), AdvertInput.parse(" $link "))
        assertEquals(
            AdvertInput.Link(link, "BMW 320d 2019 15.900 €"),
            AdvertInput.parse("BMW 320d 2019 15.900 €\n$link")
        )
        assertEquals(
            AdvertInput.FacebookLink("https://www.facebook.com/share/abc"),
            AdvertInput.parse("https://www.facebook.com/share/abc")
        )
        assertTrue(AdvertInput.parse("Golf 7 2017 120000 km 9500 €") is AdvertInput.Text)
        assertTrue(AdvertInput.parse("x".repeat(400) + " " + link) is AdvertInput.Text)
        // Never opens a device of the home network.
        assertTrue(AdvertInput.parse("http://192.168.1.1/admin") is AdvertInput.Text)
        assertTrue(AdvertInput.isFromTelegram("https://t.me/carsbelgium/12"))
        assertFalse(AdvertInput.isFromTelegram("https://www.smart.me/12"))
    }

    @Test
    fun keepsTheAdvertAndDropsMenusFromAPage() {
        val html = """
            <html><head><title>BMW 320d</title><meta property="og:description" content="Diesel, 15 900 €">
            <script type="application/ld+json">{"@type":"Car","mileageFromOdometer":98000}</script>
            <script>var secret = 1</script></head>
            <body><nav>Connexion Aide</nav><h1>BMW 320d 2019</h1><p>${"Carnet complet, un seul propriétaire. ".repeat(5)}</p>
            <footer>Mentions légales</footer></body></html>
        """
        val text = (AdvertPageReader.toPage(200, html, link) as AdvertPage.Read).text
        assertTrue("15 900 €" in text && "98000" in text && "Carnet complet" in text)
        assertFalse("Connexion" in text || "Mentions" in text || "secret" in text)
    }

    @Test
    fun saysWhyAPageCannotBeRead() {
        fun reason(code: Int, html: String?) = (AdvertPageReader.toPage(code, html, link) as AdvertPage.Unreadable).reason
        assertTrue("n'existe plus" in reason(404, null))
        assertTrue("connexion" in reason(0, null))
        assertTrue("ne laisse pas" in reason(403, null))
        assertTrue("ne laisse pas" in reason(200, "<body>${"Please solve the captcha. ".repeat(10)}</body>"))
    }

    @Test
    fun linkIsReadThenAnalysedAndKeptOnTheVehicle() {
        val vm = viewModel(AdvertPage.Read("BMW 320d diesel"))
        vm.analyzeAdvert(link)
        val state = vm.aiExtractionState.value as AiTaskState.Success
        assertEquals(link, state.data.vehicle.listingUrl)
        assertEquals(listOf("BMW 320d diesel" to "AutoScout24.be"), aiTexts)
    }

    @Test
    fun blockedPageOffersAScreenshotAndCostsNoAnalysis() {
        val vm = viewModel(AdvertPage.Unreadable("Ce site ne laisse pas Flipus lire l'annonce."))
        vm.analyzeAdvert("https://www.leboncoin.fr/ad/voitures/1")
        assertTrue("capture d'écran" in (vm.aiExtractionState.value as AiTaskState.Error).message)
        vm.analyzeAdvert("https://www.facebook.com/marketplace/item/1/")
        assertTrue("Facebook" in (vm.aiExtractionState.value as AiTaskState.Error).message)
        assertTrue(aiTexts.isEmpty())
    }

    @Test
    fun telegramAdvertNeverReachesTheAi() {
        val vm = viewModel(AdvertPage.Read("BMW 320d 2019 98000 km 15900 €"))
        vm.analyzeAdvert("https://t.me/carsbelgium/12")
        assertTrue("Telegram" in (vm.aiExtractionState.value as AiTaskState.Success).data.extractionSource)
        assertTrue(aiTexts.isEmpty())
    }

    @Test
    fun withoutAiALinkIsStillReadAndNothingMentionsIt() {
        val vm = viewModel(AdvertPage.Read("BMW 320d 2019 98000 km 15900 €"), AutoFlipAiService(isEnabled = false))
        vm.analyzeAdvert(link)
        val draft = (vm.aiExtractionState.value as AiTaskState.Success).data
        assertEquals("BMW", draft.vehicle.brand)
        assertEquals(15900.0, draft.vehicle.askingPrice, 0.0)
        assertEquals(link, draft.vehicle.listingUrl)
        assertFalse("IA" in draft.extractionSource)

        vm.analyzeAdvert("https://www.facebook.com/marketplace/item/1/")
        val message = (vm.aiExtractionState.value as AiTaskState.Error).message
        assertTrue("colle-le" in message)
        assertFalse("capture" in message)
        vm.analyzeAdvertScreenshot { error("the picture must not be opened") }
        assertTrue(vm.aiExtractionState.value is AiTaskState.Error)
    }

    @Test
    fun pageWithoutVehicleIsNotShownAsASuccess() {
        foundVehicle = Vehicle(brand = "À préciser", model = "À préciser")
        val vm = viewModel(AdvertPage.Read("Recette de gaufres"))
        vm.analyzeAdvert("https://www.example.com/gaufres")
        assertTrue(vm.aiExtractionState.value is AiTaskState.Error)
    }

    @Test
    fun screenshotIsReducedOnlyWhenTooLarge() {
        assertEquals(1, AdvertImageLoader.sampleSize(1080, 2340))
        assertEquals(2, AdvertImageLoader.sampleSize(1440, 3200))
    }
}
