package com.sentinelledigital.autoflip.domain.engine

/**
 * Turns the text the in-app group reader sees (Facebook group, Telegram Web chat) into
 * separate vehicle ads, and recognises the same post when it comes back longer after the
 * user tapped "Voir plus".
 */
object GroupReaderEngine {
    /** Posts kept per reading session. */
    const val MAX_CAPTURES = 80

    /** Same post = same first words once the interface text is gone. */
    fun postKey(text: String): String =
        VehicleModelCatalog.words(stripSeeMore(ListingParserEngine.normalizeAdText(text))).take(10).joinToString(" ")

    private val seeMore = Regex("(?:…|\\.\\.\\.)?\\s*(?:voir plus|see more|meer weergeven|mehr anzeigen|ver más|afficher la suite)\\s*$", RegexOption.IGNORE_CASE)

    /** Facebook cuts long posts with "… Voir plus". */
    fun stripSeeMore(text: String): String = text.replace(seeMore, "").trimEnd()

    /**
     * [blocks] are the texts of the posts on screen (one per post when the page exposes them,
     * otherwise the whole visible text). Returns the ads to record: new posts, or posts that
     * are now longer than the version already captured.
     */
    fun newAds(captured: Map<String, String>, blocks: List<String>): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        blocks.asSequence()
            .flatMap { block -> if (block.length > 1_500) GroupWatchEngine.splitAds(block).asSequence() else sequenceOf(block) }
            .map { stripSeeMore(ListingParserEngine.normalizeAdText(it).trim()) }
            .filter { it.length in 16..4_000 && GroupWatchEngine.isLikelyVehicleAd(it) }
            .forEach { ad ->
                val key = postKey(ad)
                if (key.isBlank()) return@forEach
                val known = captured[key] ?: out[key]
                if (known == null || ad.length > known.length + 20) out[key] = ad
            }
        return out.entries.map { it.key to it.value }
    }

    /** True for a shared text that is only a link (Facebook did not send the advert text). */
    fun isLinkOnly(text: String): Boolean {
        val withoutUrls = text.replace(Regex("https?://\\S+"), "").trim()
        return Regex("https?://\\S+").containsMatchIn(text) && withoutUrls.length < 90 && !GroupWatchEngine.isLikelyVehicleAd(withoutUrls)
    }

    private val FACEBOOK_HOSTS = listOf("facebook.com", "fb.com", "fb.me", "fb.watch")
    private val READER_HOSTS = FACEBOOK_HOSTS + listOf("messenger.com", "telegram.org", "t.me")

    /** Host of an http(s) URL, parsed (never a substring match: "evil.tld/#facebook.com" is not Facebook). */
    fun hostOf(url: String): String? = runCatching {
        val uri = java.net.URI(url.trim())
        if (uri.scheme?.lowercase() !in setOf("http", "https")) null
        else uri.host?.lowercase()?.trimEnd('.')
    }.getOrNull()

    private fun hostIn(url: String, allowed: List<String>): Boolean {
        val host = hostOf(url) ?: return false
        return allowed.any { host == it || host.endsWith(".$it") }
    }

    fun isFacebookUrl(url: String): Boolean = hostIn(url, FACEBOOK_HOSTS)

    /** Sites the in-app reader may display (and whose pages may talk to the reader bridge). */
    fun isReaderUrl(url: String): Boolean = hostIn(url, READER_HOSTS)

    fun firstUrl(text: String): String? = Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ')')

    /**
     * What the reader does with a link the page wants to open. Facebook (and Telegram) push
     * their app with fb://, intent:// or tg:// links, which a WebView cannot open: the page
     * shows "net::ERR_UNKNOWN_URL_SCHEME". Web links load, app links become a web page when
     * we can tell which one, otherwise they are ignored and the current page stays.
     */
    fun webTarget(url: String): WebTarget {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            // Any other site leaves the reader and opens in the user's browser.
            return if (isReaderUrl(trimmed)) WebTarget.Load else WebTarget.External(trimmed)
        }
        if (lower.startsWith("about:") || lower.startsWith("blob:")) return WebTarget.Load
        if (lower.startsWith("intent:")) {
            val fallback = Regex("S\\.browser_fallback_url=([^;]+)").find(trimmed)?.groupValues?.get(1)
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                return if (isReaderUrl(fallback)) WebTarget.Open(fallback) else WebTarget.External(fallback)
            }
            return WebTarget.Ignore
        }
        if (lower.startsWith("fb://")) {
            val path = trimmed.substringAfter("://").substringBefore("?")
            val parts = path.split('/').filter { it.isNotBlank() }
            val kind = parts.getOrNull(0)?.lowercase()
            val id = parts.getOrNull(1)?.takeIf { it.all(Char::isDigit) }
            return when {
                id != null && kind in setOf("profile", "page") -> WebTarget.Open("https://m.facebook.com/$id")
                id != null && kind == "group" -> WebTarget.Open("https://m.facebook.com/groups/$id")
                id != null && kind in setOf("post", "story") -> WebTarget.Open("https://m.facebook.com/$id")
                id != null && kind == "marketplace_item" -> WebTarget.Open("https://m.facebook.com/marketplace/item/$id/")
                else -> WebTarget.Ignore // fb://native_post/<encoded>: the web page already shows the post
            }
        }
        return WebTarget.Ignore
    }

    sealed interface WebTarget {
        data object Load : WebTarget
        data class Open(val url: String) : WebTarget
        data object Ignore : WebTarget
        /** Not a reader site: open in the external browser, never inside the reader. */
        data class External(val url: String) : WebTarget
    }
}
