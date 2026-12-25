package com.sentinelledigital.autoflip

import android.app.KeyguardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.security.AppLock
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun turnOff() = AppLock.setEnabled(context, false)

    @Test
    fun asksAgainOnlyAfterAWhileAway() {
        val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))
        keyguard.setIsDeviceSecure(true)
        assertFalse(AppLock.mustAsk(context))
        // Turning it on does not lock the person out of the open app.
        AppLock.setEnabled(context, true)
        assertFalse(AppLock.mustAsk(context))

        AppLock.onLeft(1_000L)
        AppLock.onReturned(1_000L + AppLock.GRACE_MS)
        assertFalse(AppLock.mustAsk(context))

        AppLock.onLeft(1_000L)
        AppLock.onReturned(1_001L + AppLock.GRACE_MS)
        assertTrue(AppLock.mustAsk(context))

        // A phone without a code cannot ask for it: the stock stays reachable.
        keyguard.setIsDeviceSecure(false)
        assertFalse(AppLock.mustAsk(context))
        keyguard.setIsDeviceSecure(true)
        AppLock.onUnlocked()
        assertFalse(AppLock.mustAsk(context))
    }
}
