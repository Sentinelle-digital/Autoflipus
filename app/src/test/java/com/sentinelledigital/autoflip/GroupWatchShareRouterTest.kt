package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.groups.GroupWatchShareRouter
import com.sentinelledigital.autoflip.data.groups.GroupWatchStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GroupWatchShareRouterTest {

    private lateinit var context: Context
    private val peugeotAd = "Peugeot 208 2019 90000 km 8500 €\nContact 06 12 34 56 78"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        GroupWatchStore.clear(context)
        GroupWatchStore.setAutoImportEnabled(context, false)
    }

    @After
    fun tearDown() {
        GroupWatchStore.clear(context)
        GroupWatchStore.setAutoImportEnabled(context, false)
    }

    @Test
    fun `already captured shared vehicle ad is ignored without analysis or dialog`() {
        val analyzed = mutableListOf<String>()
        val imported = mutableListOf<String>()

        // Premier partage : capté, analysé et proposé dans la boîte d'analyse.
        val first = GroupWatchShareRouter.route(
            context = context,
            raw = peugeotAd,
            analyze = { rawText, _ -> analyzed += rawText },
            importToStock = { imported += it }
        )
        assertNotNull(first)
        assertEquals(1, analyzed.size)
        assertTrue(imported.isEmpty())
        assertEquals(1, GroupWatchStore.loadPosts(context).size)
        analyzed.clear()

        // Même partage une seconde fois : ignoré avant toute analyse (pas de boîte).
        val duplicate = GroupWatchShareRouter.route(
            context = context,
            raw = peugeotAd,
            analyze = { rawText, _ -> analyzed += rawText },
            importToStock = { imported += it }
        )
        assertNull(duplicate)
        assertTrue(analyzed.isEmpty())
        assertTrue(imported.isEmpty())
        assertEquals(1, GroupWatchStore.loadPosts(context).size)
    }

    @Test
    fun `shared vehicle ad auto imports once and its duplicate is ignored`() {
        GroupWatchStore.setAutoImportEnabled(context, true)
        val analyzed = mutableListOf<String>()
        val imported = mutableListOf<String>()

        val first = GroupWatchShareRouter.route(
            context = context,
            raw = peugeotAd,
            analyze = { rawText, _ -> analyzed += rawText },
            importToStock = { imported += it }
        )
        assertNull(first)
        assertEquals(1, analyzed.size)
        assertEquals(listOf(peugeotAd), imported)
        assertEquals(1, GroupWatchStore.loadPosts(context).size)
        analyzed.clear()
        imported.clear()

        val duplicate = GroupWatchShareRouter.route(
            context = context,
            raw = peugeotAd,
            analyze = { rawText, _ -> analyzed += rawText },
            importToStock = { imported += it }
        )
        assertNull(duplicate)
        assertTrue(analyzed.isEmpty())
        assertTrue(imported.isEmpty())
        assertEquals(1, GroupWatchStore.loadPosts(context).size)
    }

    @Test
    fun `non vehicle shared text keeps the normal analysis flow`() {
        val analyzed = mutableListOf<String>()
        val imported = mutableListOf<String>()

        val assessment = GroupWatchShareRouter.route(
            context = context,
            raw = "Bonjour à tous, voici le programme du week-end",
            analyze = { rawText, _ -> analyzed += rawText },
            importToStock = { imported += it }
        )

        assertNotNull(assessment)
        assertEquals(1, analyzed.size)
        assertTrue(imported.isEmpty())
        assertTrue(GroupWatchStore.loadPosts(context).isEmpty())
    }
}
