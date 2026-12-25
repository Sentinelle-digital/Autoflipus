package com.sentinelledigital.autoflip.data.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Optional lock of the app with the phone's own fingerprint, face or code. Flipus never sees any of
 * them: Android shows its own screen and only answers yes or no.
 */
object AppLock {
    const val PREF_NAME = "autoflip_app_lock"
    /** Short trips to another app (an advert, a photo) do not ask again. */
    const val GRACE_MS = 60_000L

    private var unlocked = false
    private var leftAtMs = 0L

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean("enabled", false)

    /** The phone needs a screen lock of its own. */
    fun isAvailable(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled", enabled).apply()
        unlocked = true
    }

    /** Without a screen lock on the phone there is nothing to ask, so the app stays open. */
    fun mustAsk(context: Context): Boolean = isEnabled(context) && !unlocked && isAvailable(context)

    fun onUnlocked() {
        unlocked = true
    }

    fun onLeft(nowMs: Long = SystemClock.elapsedRealtime()) {
        leftAtMs = nowMs
    }

    fun onReturned(nowMs: Long = SystemClock.elapsedRealtime()) {
        if (leftAtMs > 0L && nowMs - leftAtMs > GRACE_MS) unlocked = false
        leftAtMs = 0L
    }

    @Suppress("DEPRECATION") // The replacement (BiometricPrompt) needs one more library for old phones.
    fun askIntent(context: Context, title: String, text: String): Intent? =
        context.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, text)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
