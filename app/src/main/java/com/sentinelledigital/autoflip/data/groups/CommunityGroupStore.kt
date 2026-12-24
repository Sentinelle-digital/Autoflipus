package com.sentinelledigital.autoflip.data.groups

import android.content.Context
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.TelegramPublicChannel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class CommunityNetwork(val label: String) {
    FACEBOOK_GROUP("Groupe Facebook"),
    FACEBOOK_MARKETPLACE("Facebook Marketplace"),
    WHATSAPP_GROUP("Groupe / canal WhatsApp"),
    TELEGRAM_GROUP("Groupe / canal Telegram");

    /** Facebook and Telegram groups can be read in the in-app reader; WhatsApp cannot. */
    val canBeRead: Boolean get() = this != WHATSAPP_GROUP
}

/**
 * Page opened by the in-app reader: Telegram links go through Telegram Web (works for private
 * groups the user belongs to, once signed in); Facebook links open as they are.
 */
fun CommunityGroup.readerUrl(): String {
    if (network != CommunityNetwork.TELEGRAM_GROUP) return url
    val handle = Regex("""(?:t\.me|telegram\.me)/(?:s/)?([A-Za-z0-9_]{4,})/?$""").find(url.trim())?.groupValues?.get(1)
    return when {
        url.contains("web.telegram.org") -> url
        // Public channel preview: readable without signing in.
        url.contains("t.me/s/") -> url
        handle != null -> "https://web.telegram.org/k/#@$handle"
        else -> "https://web.telegram.org/k/"
    }
}

private val telegramLink = Regex(
    """^(?:https?://)?(?:www\.)?(?:t\.me|telegram\.me)/(?:s/)?([A-Za-z][A-Za-z0-9_]{3,31})(?:[/?#].*)?$"""
)
private val telegramReservedPaths = setOf("joinchat", "addlist", "share", "proxy", "login", "addstickers", "iv")

/**
 * Handle of a public Telegram channel ("t.me/carsbelgium", "@carsbelgium"), null for a private
 * invite ("t.me/+abc", "t.me/joinchat/abc", "t.me/c/123"): those have no public page to read.
 */
fun publicTelegramHandle(link: String): String? {
    val cleaned = link.trim()
    val handle = if (cleaned.startsWith("@")) {
        cleaned.drop(1).takeIf { Regex("[A-Za-z][A-Za-z0-9_]{3,31}").matches(it) }
    } else {
        telegramLink.find(cleaned)?.groupValues?.get(1)
    }
    return handle?.takeIf { it.lowercase() !in telegramReservedPaths }
}

/** Channels among [groups] that every search can read through their public web page. */
internal fun telegramSourcesOf(groups: List<CommunityGroup>): List<TelegramPublicChannel> = groups
    .filter { it.enabled && it.network == CommunityNetwork.TELEGRAM_GROUP }
    .mapNotNull { group -> publicTelegramHandle(group.url)?.let { TelegramPublicChannel(it, group.name, group.country) } }
    .distinctBy { it.handle.lowercase() }
    .take(MAX_TELEGRAM_SOURCES)

private const val MAX_TELEGRAM_SOURCES = 30

@Serializable
data class CommunityGroup(
    val id: String,
    val name: String,
    val network: CommunityNetwork,
    val url: String,
    val country: String = "BE",
    val category: String = "Toutes catégories",
    val enabled: Boolean = true,
    val createdAtMs: Long = 0L
)

/**
 * Local directory of Facebook groups, Facebook Marketplace markets and WhatsApp groups/channels
 * that the user follows. The app never reads private WhatsApp messages: it stores the group
 * details and opens the group/page directly. Public Facebook and WhatsApp pages can also appear
 * in the live web feed with their group name and origin country.
 */
object CommunityGroupStore {
    private const val PREF_NAME = "autoflip_community_groups"
    private const val KEY_GROUPS = "community_groups_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** The user's public Telegram channels, refreshed each time the groups are loaded or saved. */
    @Volatile
    internal var telegramSources: List<TelegramPublicChannel> = emptyList()
        private set

    @Synchronized
    fun loadGroups(context: Context): List<CommunityGroup> {
        val groups = prefs(context).getString(KEY_GROUPS, null)
            ?.let { raw -> runCatching { json.decodeFromString<List<CommunityGroup>>(raw) }.getOrNull() }
            .orEmpty()
            .sortedByDescending { it.createdAtMs }
        telegramSources = telegramSourcesOf(groups)
        return groups
    }

    @Synchronized
    fun saveGroups(context: Context, groups: List<CommunityGroup>) {
        prefs(context).edit().putString(KEY_GROUPS, json.encodeToString(groups.take(100))).apply()
        telegramSources = telegramSourcesOf(groups.take(100))
    }

    @Synchronized
    fun upsert(context: Context, group: CommunityGroup): List<CommunityGroup> {
        val normalized = group.copy(
            name = group.name.trim().take(70),
            url = group.url.trim().take(500),
            country = group.country.trim().uppercase().take(8).ifBlank { "BE" },
            category = group.category.trim().take(40).ifBlank { "Toutes catégories" }
        )
        val current = loadGroups(context)
        val next = if (current.any { it.id == normalized.id }) {
            current.map { if (it.id == normalized.id) normalized else it }
        } else {
            current + normalized
        }
        saveGroups(context, next)
        return next.sortedByDescending { it.createdAtMs }
    }

    @Synchronized
    fun delete(context: Context, groupId: String): List<CommunityGroup> {
        val next = loadGroups(context).filterNot { it.id == groupId }
        saveGroups(context, next)
        return next
    }

    fun newId(): String = "grp_${UUID.randomUUID().toString().take(8)}"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
