package com.sentinelledigital.autoflip

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.components.DeleteAccountDialog
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Un compte ne se supprime jamais sur un simple appui. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class DeleteAccountDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun deletionNeedsTheWholeWord() {
        var confirmed = 0
        compose.setContent {
            AutoFlipTheme {
                DeleteAccountDialog(
                    entitlement = UserEntitlement(),
                    isDeleting = false,
                    errorMessage = null,
                    onConfirm = { confirmed++ },
                    onDismiss = {}
                )
            }
        }
        val button = compose.onNodeWithTag("delete_account_confirm")
        button.assertIsNotEnabled()
        compose.onNodeWithTag("delete_account_word").performTextInput("suppr")
        button.assertIsNotEnabled().performClick()
        compose.onNodeWithTag("delete_account_word").performTextInput("imer")
        button.assertIsEnabled().performClick()
        assertEquals(1, confirmed)
    }
}
