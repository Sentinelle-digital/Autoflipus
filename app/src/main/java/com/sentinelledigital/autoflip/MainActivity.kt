package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.ui.components.AppLockGate
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.sentinelledigital.autoflip.data.catalog.VehicleCatalogLoader
import com.sentinelledigital.autoflip.data.groups.CommunityGroupStore
import com.sentinelledigital.autoflip.data.firebase.configureAppCheck
import com.sentinelledigital.autoflip.data.security.SafeLinks
import com.sentinelledigital.autoflip.domain.engine.SharedListingIntake
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.sentinelledigital.autoflip.ui.AutoFlipApp
import com.sentinelledigital.autoflip.ui.theme.AutoFlipTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModel initialization
        configureAppCheck(this, intent)

        // Channel used by backend FCM alerts and saved-search notifications
        OfferNotificationManager.ensureAlertsChannel(this)

        // Full brand / model catalogue for the picker and the search (read off the main thread)
        VehicleCatalogLoader.preload(this)
        // Makes the user's Telegram channels part of the first search.
        CommunityGroupStore.loadGroups(this)

        // Shared ad text from WhatsApp / Facebook / other apps
        handleShareIntent(intent)
        if (savedInstanceState == null) openTappedAdvert(intent)

        // STEP 2: Enable Edge-to-Edge and render AutoFlip Pro BE/DE terminal
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            AutoFlipTheme {
                AppLockGate { AutoFlipApp() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        openTappedAdvert(intent)
    }

    /** Tap on a server alert received while the app was closed: show the advert, Flipus stays behind. */
    private fun openTappedAdvert(intent: Intent?) {
        OfferNotificationManager.takeTappedAdvert(intent)?.let { SafeLinks.open(this, it) }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type.orEmpty()
        if (mime.startsWith("image/")) {
            SharedListingIntake.pushImage(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            return
        }
        if (mime.isNotBlank() && !mime.startsWith("text/")) return
        val shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val subject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()
        val combined = listOf(subject.orEmpty(), shared.orEmpty())
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
            // Untrusted input from any app: a real advert is a few kB at most.
            .take(MAX_SHARED_CHARS)
        if (combined.isNotBlank()) {
            SharedListingIntake.push(combined)
        }
    }

    private companion object {
        const val MAX_SHARED_CHARS = 20_000
    }
}
