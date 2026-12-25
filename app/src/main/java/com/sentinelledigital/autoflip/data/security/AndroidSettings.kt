package com.sentinelledigital.autoflip.data.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** The two Android pages where a refused permission can be given back. */
object AndroidSettings {
    fun openNotifications(context: Context) {
        val page = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            appPage(context)
        }
        open(context, page)
    }

    fun openApp(context: Context) = open(context, appPage(context))

    private fun appPage(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    private fun open(context: Context, page: Intent) {
        runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
