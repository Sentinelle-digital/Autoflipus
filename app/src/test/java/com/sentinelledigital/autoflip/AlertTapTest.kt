package com.sentinelledigital.autoflip

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlertTapTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val advert = "https://www.marktplaats.nl/v/auto-s/volkswagen/m1"

    private fun tapTarget(url: String): Intent {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancelAll()
        assertTrue(OfferNotificationManager.showServerAlert(app, "Golf", "9000 €", url, "7"))
        val notification = shadowOf(manager).allNotifications.single()
        return shadowOf(notification.contentIntent).savedIntent
    }

    @Test
    fun `a tap opens the advert, or Flipus without a link`() {
        assertEquals(advert, tapTarget(advert).dataString)
        listOf("", "intent://evil").forEach {
            assertEquals(MainActivity::class.java.name, tapTarget(it).component?.className)
        }
    }

    @Test
    fun `an alert shown by Android opens its advert once`() {
        val tap = Intent().putExtra("google.message_id", "1").putExtra("url", advert)
        assertEquals(advert, OfferNotificationManager.takeTappedAdvert(tap))
        assertNull(OfferNotificationManager.takeTappedAdvert(tap))
        assertNull(OfferNotificationManager.takeTappedAdvert(Intent().putExtra("url", advert)))
        assertNull(OfferNotificationManager.takeTappedAdvert(null))
        val unsafe = Intent().putExtra("google.message_id", "1").putExtra("url", "file:///data")
        assertNull(OfferNotificationManager.takeTappedAdvert(unsafe))
        val fromRecents = Intent(tap).putExtra("url", advert).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(OfferNotificationManager.takeTappedAdvert(fromRecents))
    }
}
