package com.sentinelledigital.autoflip.data.groups

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class CommunityNetwork(val label: String) {
    FACEBOOK_GROUP("Groupe Facebook"),
    FACEBOOK_MARKETPLACE("Facebook Marketplace"),
    WHATSAPP_GROUP("Groupe / canal WhatsApp")
}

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

    @Synchronized
    fun loadGroups(context: Context): List<CommunityGroup> {
        val raw = prefs(context).getString(KEY_GROUPS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<CommunityGroup>>(raw) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.createdAtMs }
    }

    @Synchronized
    fun saveGroups(context: Context, groups: List<CommunityGroup>) {
        prefs(context).edit().putString(KEY_GROUPS, json.encodeToString(groups.take(100))).apply()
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
