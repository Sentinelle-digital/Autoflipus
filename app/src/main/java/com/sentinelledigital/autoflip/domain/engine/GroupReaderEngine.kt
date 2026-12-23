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

    fun isFacebookUrl(url: String): Boolean =
        Regex("https?://(?:[a-z]+\\.)?(?:facebook\\.com|fb\\.com|fb\\.me|fb\\.watch)/", RegexOption.IGNORE_CASE).containsMatchIn(url)

    fun firstUrl(text: String): String? = Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ')')
}
