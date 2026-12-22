package com.sentinelledigital.autoflip.domain.engine

import java.util.Locale

/**
 * Finds a seller's public e-mail in an advert page or text. Portal, tracking and
 * no-reply addresses are ignored: only an address the buyer can really write to is kept.
 */
object SellerEmailExtractor {
    private val emailRegex = Regex("""(?<![A-Za-z0-9._%+-])([A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]+\.[A-Za-z]{2,10})(?![A-Za-z0-9])""")
    private val mailtoRegex = Regex("""mailto:([^"'?\s>]+)""", RegexOption.IGNORE_CASE)

    private val blockedLocalParts = listOf("noreply", "no-reply", "donotreply", "privacy", "dpo", "abuse", "webmaster", "support", "jobs", "press")
    private val blockedDomains = listOf(
        "example.", "sentry", "wixpress", "schema.org", "w3.org", "googlemail.com.invalid",
        "autoscout24", "mobile.de", "leboncoin", "lacentrale", "2ememain", "2dehands", "marktplaats",
        "kleinanzeigen", "ebay", "facebook", "wallapop", "coches.net", "autotrack", "gaspedaal", "vroom"
    )
    private val fileExtensions = listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".js", ".css")

    fun extract(raw: String, sourceDomain: String = ""): String {
        if (raw.isBlank()) return ""
        val source = sourceDomain.lowercase(Locale.ROOT).removePrefix("www.").substringBefore('.')
        val candidates = mailtoRegex.findAll(raw).map { it.groupValues[1] } +
            emailRegex.findAll(raw).map { it.groupValues[1] }
        return candidates
            .map { java.net.URLDecoder.decode(it, "UTF-8").trim().trimEnd('.').lowercase(Locale.ROOT) }
            .firstOrNull { isUsable(it, source) }
            .orEmpty()
    }

    private fun isUsable(email: String, source: String): Boolean {
        if (!emailRegex.matches(email)) return false
        val local = email.substringBefore('@')
        val domain = email.substringAfter('@')
        if (fileExtensions.any { domain.endsWith(it) }) return false
        if (blockedLocalParts.any { local.startsWith(it) }) return false
        if (blockedDomains.any { it in domain }) return false
        if (source.length >= 4 && source in domain) return false
        return true
    }
}
