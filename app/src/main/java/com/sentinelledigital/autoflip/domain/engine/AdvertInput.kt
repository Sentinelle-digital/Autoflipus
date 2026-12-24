package com.sentinelledigital.autoflip.domain.engine

/** What the user pasted or shared for the analysis: a link to open, or the advert text itself. */
sealed interface AdvertInput {
    /** [note] is the short text that came with the link (often the page title). */
    data class Link(val url: String, val note: String) : AdvertInput

    /** Facebook shows its adverts to signed-in members only: Flipus cannot read this link alone. */
    data class FacebookLink(val url: String) : AdvertInput

    data class Text(val text: String, val url: String) : AdvertInput

    companion object {
        /** A share from a browser is "title + link"; anything longer already holds the advert. */
        private const val MAX_NOTE_CHARS = 300

        private val urlPattern = Regex("https?://\\S+")
        private val telegramLink = Regex("(?:^|[^a-z0-9.])(?:t|telegram)\\.me/", RegexOption.IGNORE_CASE)
        private val publicHost = Regex("(?:[a-z0-9-]+\\.)+[a-z]{2,}")

        fun parse(raw: String): AdvertInput {
            val text = raw.trim()
            val url = GroupReaderEngine.firstUrl(text).orEmpty()
            val note = text.replace(urlPattern, " ").replace(Regex("\\s+"), " ").trim()
            return when {
                GroupReaderEngine.isFacebookUrl(url) ->
                    if (GroupReaderEngine.isLinkOnly(text)) FacebookLink(url) else Text(text, url)
                note.length <= MAX_NOTE_CHARS && isPublicSite(url) ->
                    Link(url.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://"), note)
                else -> Text(text, url)
            }
        }

        /** Telegram's terms forbid giving its content to an AI: these adverts stay on the phone. */
        fun isFromTelegram(raw: String): Boolean = telegramLink.containsMatchIn(raw)

        private fun isPublicSite(url: String): Boolean =
            GroupReaderEngine.hostOf(url)?.let { publicHost.matches(it) } == true
    }
}
