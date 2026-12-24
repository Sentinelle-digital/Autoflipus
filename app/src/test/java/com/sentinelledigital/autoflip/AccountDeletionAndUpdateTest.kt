package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.account.AccountApi
import com.sentinelledigital.autoflip.data.account.AccountDeletion
import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.update.AppUpdate
import com.sentinelledigital.autoflip.data.update.AppUpdates
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.components.confirmsDeletion
import com.sentinelledigital.autoflip.ui.components.deletionConsequences
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AccountDeletionAndUpdateTest {
    private val requests = mutableListOf<String>()

    private fun client(code: Int, body: String = ""): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests += "${request.method} ${request.url} ${request.header("Authorization")}"
        if (code == 0) throw IOException("offline")
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .body(body.toResponseBody()).build()
    }.build()

    private fun delete(code: Int, url: String = "https://server.example/"): AccountDeletion = runBlocking {
        AccountApi(ServerAlertConfig(url, "key"), client(code)) { "id-token" }.deleteAccount()
    }

    @Test
    fun `deletion is asked with the account's own token`() {
        assertEquals(AccountDeletion.Done, delete(204))
        assertEquals("DELETE https://server.example/v1/account Bearer id-token", requests.single())
    }

    @Test
    fun `nothing but a clear yes from the server counts as deleted`() {
        val expected = mapOf(0 to "connexion", 401 to "reconnecte-toi", 404 to "contact@flipus.be", 503 to "Réessaie")
        expected.forEach { (code, words) ->
            val result = delete(code)
            assertTrue("$code: $result", result is AccountDeletion.Failed && words in result.message)
        }
        requests.clear()
        assertTrue(delete(204, url = "") is AccountDeletion.Failed)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `deletion needs the whole word`() {
        listOf("", "suppr", "SUPPRIMER mon compte").forEach { assertFalse(it, confirmsDeletion(it)) }
        listOf("SUPPRIMER", " Supprimer ").forEach { assertTrue(it, confirmsDeletion(it)) }
    }

    @Test
    fun `the warning names the subscription and the credits only when there are some`() {
        val free = deletionConsequences(UserEntitlement()).joinToString()
        assertFalse("abonnement" in free || "crédits" in free || "essai" in free)
        assertTrue("essai Pro" in deletionConsequences(UserEntitlement(trialEndsAtMs = 1L)).joinToString())
        // Cancelled earlier: the plan is back to free, nothing is left to stop.
        val ended = deletionConsequences(UserEntitlement(paidWithStripe = true)).joinToString()
        assertFalse("abonnement" in ended)
        val paid = UserEntitlement(tier = PlanTier.PRO, paidWithStripe = true, aiCredits = 12)
        val lines = deletionConsequences(paid).joinToString()
        assertTrue("abonnement Pro est résilié" in lines && "12 crédits" in lines)
    }

    private fun feed(code: Int, url: String = "https://flipus.be/telecharger") =
        """{"versionCode":$code,"versionName":"1.0.160","url":"$url"}"""

    @Test
    fun `only a newer version is announced`() {
        val update = AppUpdate(260, "1.0.160", "https://flipus.be/telecharger")
        assertEquals(update, AppUpdates.parse(feed(260), installed = 253))
        assertNull(AppUpdates.parse(feed(260), installed = 260))
        assertNull(AppUpdates.parse(feed(260), installed = 261))
    }

    @Test
    fun `the notice opens the official pages only`() {
        val apk = "https://github.com/Sentinelle-digital/Autoflipus/releases/download/latest-apk/Flipus.apk"
        assertEquals(apk, AppUpdates.parse(feed(260, apk), installed = 1)?.url)
        listOf("https://flipus.be.example/telecharger", "http://flipus.be/telecharger", "").forEach {
            assertNull(it, AppUpdates.parse(feed(260, it), installed = 1))
        }
    }

    @Test
    fun `no answer or an unreadable one stays silent`() = runBlocking {
        assertNull(AppUpdates.findNewer(installed = 1, client = client(0)))
        assertNull(AppUpdates.findNewer(installed = 1, client = client(404, feed(260))))
        assertNull(AppUpdates.findNewer(installed = 1, client = client(200, "<html>")))
        assertEquals(260, AppUpdates.findNewer(installed = 1, client = client(200, feed(260)))?.versionCode)
    }
}
