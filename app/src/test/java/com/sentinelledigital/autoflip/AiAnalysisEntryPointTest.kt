package com.sentinelledigital.autoflip

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.screens.AiAnalysisResultBanner
import com.sentinelledigital.autoflip.ui.screens.ListingAnalyzerScreen
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** L'analyse IA doit être ouverte et utilisable dès qu'on arrive par un raccourci « Analyse IA ». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class AiAnalysisEntryPointTest {
    @get:Rule
    val compose = createComposeRule()

    private var analyzed: String? = null

    private fun showAnalyzer(startWithAiAnalysis: Boolean, text: String = "", aiEnabled: Boolean = true) = compose.setContent {
        AutoFlipTheme { ListingAnalyzerScreen(
            liveSearchQuery = "",
            liveCountryFilter = "Tous",
            liveMaxBudget = "",
            liveIncludeCommercial = true,
            liveListingsState = AiTaskState.Idle,
            aiExtractionState = AiTaskState.Idle,
            isSaving = false,
            onQueryChange = {},
            onCountryChange = {},
            onMaxBudgetChange = {},
            onIncludeCommercialChange = {},
            onAutoScanAllSites = { _, _, _, _ -> },
            onFollowLiveListing = {},
            onAnalyzeAdvert = { analyzed = it },
            onAnalyzeScreenshot = {},
            onImportBatch = { _, _ -> },
            onSaveVehicle = { _, _, _, _, _, _ -> },
            startWithAiAnalysis = startWithAiAnalysis,
            initialListingText = text,
            aiEnabled = aiEnabled
        ) }
    }

    @Test
    fun shortcutOpensTheAiCardWithTheSharedText() {
        showAnalyzer(startWithAiAnalysis = true, text = "Golf 7 2017 9500 euros")
        compose.onNodeWithTag("analyzer_ai_extract_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("Golf 7 2017 9500 euros", analyzed)
    }

    @Test
    fun scanKeepsTheAiCardFoldedUntilItsHeaderIsTapped() {
        showAnalyzer(startWithAiAnalysis = false)
        compose.onNodeWithTag("analyzer_ai_extract_button").assertDoesNotExist()
        compose.onNodeWithTag("analyzer_ai_card_header").performClick()
        compose.onNodeWithTag("analyzer_ai_extract_button").assertExists()
    }

    @Test
    fun cardOnlyAsksForALinkUntilTheUserWantsMore() {
        showAnalyzer(startWithAiAnalysis = true)
        compose.onNodeWithTag("analyzer_paste_input").assertExists()
        compose.onNodeWithTag("analyzer_screenshot_button").assertExists()
        compose.onNodeWithTag("analyzer_brand_input").assertDoesNotExist()
        compose.onNodeWithTag("analyzer_other_ways_button").performScrollTo().performClick()
        compose.onNodeWithText("Manuel").performScrollTo().performClick()
        compose.onNodeWithTag("analyzer_brand_input").assertExists()
    }

    @Test
    fun withoutAiTheCardOnlyTakesALinkOrAText() {
        showAnalyzer(startWithAiAnalysis = true, aiEnabled = false)
        compose.onNodeWithTag("analyzer_paste_input").assertExists()
        compose.onNodeWithTag("analyzer_screenshot_button").assertDoesNotExist()
        compose.onNodeWithText("Analyse IA", substring = true).assertDoesNotExist()
    }

    @Test
    fun resultSaysWhetherTheAiAnswered() {
        val vehicle = Vehicle(brand = "BMW", model = "320d", year = 2019, askingPrice = 15000.0)
        compose.setContent {
            Column {
                AiAnalysisResultBanner(ParsedListingDraft(vehicle, emptyList(), "Analyse IA Gemini (Firebase AI Logic)"), aiEnabled = true)
                AiAnalysisResultBanner(ParsedListingDraft(vehicle, emptyList(), "Analyse locale — l'IA n'a pas répondu : réponse trop lente"), aiEnabled = true)
            }
        }
        compose.onNodeWithText("Analyse IA terminée").assertIsDisplayed()
        compose.onNodeWithText("Analyse locale — l'IA n'a pas répondu : réponse trop lente").assertIsDisplayed()
    }
}
