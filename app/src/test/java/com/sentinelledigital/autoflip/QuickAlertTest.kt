package com.sentinelledigital.autoflip

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.domain.engine.AlertFrequency
import com.sentinelledigital.autoflip.domain.engine.QuickAlert
import com.sentinelledigital.autoflip.domain.engine.QuickAlertOutcome
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchFilters
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.ui.screens.QuickAlertCard
import com.sentinelledigital.autoflip.ui.screens.rememberQuickAlertState
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class QuickAlertTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val filters = SavedSearchFilters("volkswagen", "Tous", "", true)

    @Before
    fun clearSearches() {
        context.getSharedPreferences("autoflip_saved_searches", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun newAlertIsOneTheServerAccepts() {
        val search = QuickAlert.build(null, filters, "srch_1", 5L)
        assertEquals("volkswagen", search.name)
        assertTrue(QuickAlert.alertsOnNewAdverts(search))
    }

    @Test
    fun sameSearchIsTurnedBackOnInsteadOfDuplicated() {
        val old = SavedSearch(
            id = "srch_old", name = "VW", query = "Volkswagen",
            enabled = false, frequency = AlertFrequency.DESACTIVEE, onlyRealDeals = true
        )
        val found = QuickAlert.findExisting(listOf(old), filters)
        assertEquals(old, found)
        assertFalse(QuickAlert.alertsOnNewAdverts(old))
        val rebuilt = QuickAlert.build(found, filters, "unused", 5L)
        assertEquals("srch_old", rebuilt.id)
        assertEquals("VW", rebuilt.name)
        assertTrue(QuickAlert.alertsOnNewAdverts(rebuilt))
        assertNull(QuickAlert.findExisting(listOf(old), filters.copy(maxBudget = "9000")))
    }

    @Test
    fun anotherYearOrFuelIsAnotherAlert() {
        val diesel = filters.copy(vehicleFilters = VehicleFilters(minYear = "2018", fuel = "Diesel"))
        val search = QuickAlert.build(null, diesel, "srch_1", 5L)
        assertEquals("volkswagen • dès 2018 • Diesel", search.name)
        assertEquals(search, QuickAlert.findExisting(listOf(search), diesel))
        assertNull(QuickAlert.findExisting(listOf(search), filters))
    }

    @Test
    fun outcomeOnlyClaimsTheServerWhenItAccepted() {
        fun outcome(status: Int?) = QuickAlertOutcome.from(skipped = false, planBlocked = false, status = status)
        assertEquals(QuickAlertOutcome.SERVER_ACTIVE, outcome(201))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_SIGN_IN, outcome(401))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_PLAN, outcome(403))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_FULL, outcome(409))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_UNREACHABLE, outcome(503))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_UNREACHABLE, outcome(null))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_NOT_CONFIGURED, QuickAlertOutcome.from(true, false, null))
        assertEquals(QuickAlertOutcome.PHONE_ONLY_PLAN, QuickAlertOutcome.from(false, true, null))
    }

    @Test
    fun emptySearchAsksForABrandAndLimitIsRespected() {
        val query = mutableStateOf("")
        SavedSearchStore.upsertSearch(context, SavedSearch(id = "srch_1", name = "Audi", query = "audi"))
        compose.setContent {
            AutoFlipTheme {
                QuickAlertCard(
                    state = rememberQuickAlertState(),
                    query = query.value,
                    countryFilter = "Tous",
                    maxBudget = "",
                    includeCommercial = true,
                    vehicleFilters = VehicleFilters(),
                    hasOtherFilters = false,
                    maxSavedSearches = 1,
                    serverAlertUserId = "",
                    serverAlertsAllowed = false,
                    alertsListOpen = false,
                    onToggleAlertsList = {},
                    onSaved = {}
                )
            }
        }
        compose.onNodeWithTag("quick_alert_button").performClick()
        compose.onNodeWithTag("quick_alert_message").assertTextContains("Tape d'abord", substring = true)
        query.value = "volkswagen"
        compose.waitForIdle()
        compose.onNodeWithTag("quick_alert_button").performClick()
        compose.onNodeWithTag("quick_alert_message").assertTextContains("Limite du forfait", substring = true)
        assertEquals(1, SavedSearchStore.loadSearches(context).size)
    }
}
