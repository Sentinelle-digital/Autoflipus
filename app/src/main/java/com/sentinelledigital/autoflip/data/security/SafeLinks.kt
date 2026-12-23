package com.sentinelledigital.autoflip.data.security

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Ouvre seulement des liens web. Les URL d'annonces viennent de sites tiers, de l'IA ou de
 * textes partagés : un lien « intent: », « file: » ou « content: » ne doit jamais être lancé.
 */
object SafeLinks {
    fun isWebUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        return trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)
    }

    fun webUri(url: String?): Uri? = url?.trim()?.takeIf(::isWebUrl)?.let(Uri::parse)

    /** Ouvre le lien dans le navigateur ; renvoie faux si le lien est refusé ou rien ne peut l'ouvrir. */
    fun open(context: Context, url: String?): Boolean {
        val uri = webUri(url) ?: return false
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        }.isSuccess
    }
}
