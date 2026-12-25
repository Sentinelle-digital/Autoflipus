package com.sentinelledigital.autoflip.data.groups

import com.sentinelledigital.autoflip.data.security.LocalCrypto
import android.content.Context
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.SharedListingAnalyzer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class GroupWatchPost(
    val id: String,
    val rawText: String,
    val title: String,
    val price: Double = 0.0,
    val year: Int = 0,
    val mileageKm: Int = 0,
    val sourcePlatform: String = "",
    val sourceKind: String = "",
    val scamScore: Int = 100,
    val scamRiskLevel: String = "LOW",
    val scamFlags: List<String> = emptyList(),
    val receivedAtMs: Long = 0L,
    val imported: Boolean = false,
    val importedVehicleId: String = ""
)

/**
 * Local inbox for ads shared from WhatsApp / Facebook groups or pasted in the app.
 * Nothing here connects to a WhatsApp account or reads private conversations: the user
 * explicitly shares or pastes each ad. The inbox deduplicates captures and remembers the
 * auto-import preference.
 */
object GroupWatchStore {
    private const val PREF_NAME = "autoflip_group_watch"
    private const val KEY_POSTS = "group_watch_posts_v1"
    private const val KEY_AUTO_IMPORT = "group_watch_auto_import"
    private const val MAX_POSTS = 100
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun loadPosts(context: Context): List<GroupWatchPost> {
        val raw = prefs(context).getString(KEY_POSTS, null) ?: return emptyList()
        val posts = runCatching { json.decodeFromString<List<GroupWatchPost>>(LocalCrypto.decrypt(raw)) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.receivedAtMs }
        // Older versions wrote the posts, with sellers' numbers, in clear.
        if (posts.isNotEmpty() && !LocalCrypto.isEncrypted(raw)) savePosts(context, posts)
        return posts
    }

    @Synchronized
    private fun savePosts(context: Context, posts: List<GroupWatchPost>) {
        prefs(context).edit().putString(KEY_POSTS, LocalCrypto.encrypt(json.encodeToString(posts.take(MAX_POSTS)))).apply()
    }

    /** Records a raw shared/pasted text. Returns null for chatter or a duplicate capture. */
    @Synchronized
    fun record(context: Context, rawText: String, platformHint: String = "Partage Android"): GroupWatchPost? {
        val cleaned = rawText.trim()
        if (!GroupWatchEngine.isLikelyVehicleAd(cleaned)) return null
        val assessment = SharedListingAnalyzer.assess(cleaned, platformHint)
        val current = loadPosts(context)
        if (current.any { it.id == assessment.listing.id }) return null
        val post = GroupWatchPost(
            id = assessment.listing.id,
            rawText = cleaned.take(4_000),
            title = assessment.listing.title,
            price = assessment.displayPrice,
            year = assessment.listing.year,
            mileageKm = assessment.listing.mileageKm,
            sourcePlatform = assessment.listing.sourcePlatform,
            sourceKind = assessment.listing.sourceKind,
            scamScore = assessment.scam.score,
            scamRiskLevel = assessment.scam.riskLevel.name,
            scamFlags = assessment.scam.flags.take(5),
            receivedAtMs = System.currentTimeMillis(),
            imported = false
        )
        savePosts(context, listOf(post) + current)
        return post
    }

    @Synchronized
    fun markImported(context: Context, listingId: String, vehicleId: String): List<GroupWatchPost> {
        val next = loadPosts(context).map { post ->
            if (post.id == listingId) post.copy(imported = true, importedVehicleId = vehicleId.take(80)) else post
        }
        savePosts(context, next)
        return next
    }

    @Synchronized
    fun clear(context: Context): List<GroupWatchPost> {
        savePosts(context, emptyList())
        return emptyList()
    }

    fun isAutoImportEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_IMPORT, false)

    fun setAutoImportEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_IMPORT, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
