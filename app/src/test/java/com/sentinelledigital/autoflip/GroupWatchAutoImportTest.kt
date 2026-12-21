package com.sentinelledigital.autoflip

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.groups.GroupWatchStore
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.ui.screens.CommunityGroupsSection
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme
import com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GroupWatchAutoImportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var viewModel: AutoFlipViewModel
    private lateinit var repository: FakeAutoFlipDataSource
    private val dispatcher = UnconfinedTestDispatcher()

    private val peugeotAd = "Peugeot 208 2019 90000 km 8500 €\nContact 06 12 34 56 78"
    private val clioAd = "Renault Clio 2020 70000 km Diesel 12000 €"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        context = ApplicationProvider.getApplicationContext()
        GroupWatchStore.clear(context)
        GroupWatchStore.setAutoImportEnabled(context, false)
        repository = FakeAutoFlipDataSource()
        viewModel = AutoFlipViewModel(
            repository = repository,
            aiService = object : AutoFlipAiService() {
                override suspend fun searchLiveWebListings(
                    query: String,
                    countryFilter: String,
                    maxBudget: String,
                    includeCommercial: Boolean,
                    category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                    onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
                ) = Result.failure<LiveWebSearchResult>(IllegalStateException("offline"))
            },
            currentUserId = USER_ID
        )
    }

    @After
    fun tearDown() {
        GroupWatchStore.clear(context)
        GroupWatchStore.setAutoImportEnabled(context, false)
        Dispatchers.resetMain()
    }

    private fun setGroupsContent() {
        composeRule.setContent {
            AutoFlipTheme {
                CommunityGroupsSection(
                    onImportSharedAds = { ads, onOneImported ->
                        val split = ads.flatMap { GroupWatchEngine.splitAds(it) }
                        viewModel.importSharedAds(split) { listingId, vehicleId ->
                            GroupWatchStore.markImported(context, listingId, vehicleId)
                            onOneImported()
                        }
                    }
                )
            }
        }
        composeRule.onNodeWithContentDescription("Afficher les groupes").performClick()
    }

    @Test
    fun `pasting ads with auto import on fills stock without tapping and skips duplicates`() {
        GroupWatchStore.setAutoImportEnabled(context, true)
        setGroupsContent()

        composeRule.onNodeWithTag("group_watch_paste_input")
            .performTextInput("$peugeotAd\n\n$clioAd")

        composeRule.waitUntil(5_000) {
            repository.observeVehicles(USER_ID).value.size == 2 &&
                GroupWatchStore.loadPosts(context).size == 2 &&
                GroupWatchStore.loadPosts(context).all { it.imported }
        }
        composeRule.waitForIdle()

        assertEquals(listOf("GROUP_WATCH", "GROUP_WATCH"), repository.savedModes)
        composeRule.onNodeWithText("Ajout auto : 2 annonce(s) envoyée(s) dans ton stock.").assertExists()
        // Le champ est vidé pour éviter un nouvel import en boucle.
        composeRule.onNodeWithTag("group_watch_paste_input").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )

        // Coller à nouveau une annonce déjà importée ne crée pas de doublon.
        composeRule.onNodeWithTag("group_watch_paste_input").performTextInput(peugeotAd)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Doublon ignoré : aucune nouvelle annonce à ajouter.")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        assertEquals(2, repository.observeVehicles(USER_ID).value.size)
        assertEquals(2, GroupWatchStore.loadPosts(context).size)
        assertEquals(2, repository.savedModes.size)

        // Lot mixte : une nouvelle annonce entre, le doublon présent dans le même lot est ignoré.
        val bmwAd = "BMW 320d 2020 100000 km 18500 €"
        composeRule.onNodeWithTag("group_watch_paste_input").performTextInput("$bmwAd\n\n$peugeotAd")
        composeRule.waitUntil(5_000) {
            repository.observeVehicles(USER_ID).value.size == 3 &&
                GroupWatchStore.loadPosts(context).size == 3 &&
                GroupWatchStore.loadPosts(context).all { it.imported }
        }
        composeRule.waitForIdle()

        assertEquals(3, repository.savedModes.size)
        composeRule.onNodeWithText("Ajout auto : 1 annonce(s) envoyée(s) dans ton stock.").assertExists()
    }

    @Test
    fun `pasting with auto import off waits for the manual button`() {
        setGroupsContent()

        composeRule.onNodeWithTag("group_watch_paste_input").performTextInput(peugeotAd)
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        assertTrue(repository.observeVehicles(USER_ID).value.isEmpty())
        assertTrue(GroupWatchStore.loadPosts(context).isEmpty())

        composeRule.onNodeWithTag("group_watch_import_button")
            .assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(5_000) {
            repository.observeVehicles(USER_ID).value.size == 1 &&
                GroupWatchStore.loadPosts(context).singleOrNull()?.imported == true
        }
        composeRule.waitForIdle()

        assertEquals(listOf("GROUP_WATCH"), repository.savedModes)
        composeRule.onNodeWithText("1 annonce(s) envoyée(s) dans ton stock.").assertExists()
    }

    companion object {
        private const val USER_ID = "local_open_user"
    }
}
