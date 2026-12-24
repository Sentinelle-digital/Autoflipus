package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.monetization.TrialAnswer
import com.sentinelledigital.autoflip.data.monetization.TrialApi
import com.sentinelledigital.autoflip.data.monetization.withTrial
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.TrialNotice
import com.sentinelledigital.autoflip.domain.monetization.TrialTexts
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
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

class TrialTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val requests = mutableListOf<String>()

    private fun ask(code: Int, body: String, url: String = "https://server.example/"): TrialAnswer = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += "${request.method} ${request.url.encodedPath} ${request.header("Authorization")}"
            if (code == 0) throw IOException("offline")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        TrialApi(ServerAlertConfig(url, "key"), client) { "id-token" }.startOrRead()
    }

    @Test
    fun `the server alone gives the trial`() {
        assertEquals(TrialAnswer.Given(42L, true), ask(200, """{"trial_ends_at_ms":42,"open_ended":true}"""))
        assertEquals("POST /v1/account/trial Bearer id-token", requests.single())
        assertEquals(TrialAnswer.None, ask(200, """{"trial_ends_at_ms":null,"open_ended":false}"""))
        assertEquals(TrialAnswer.EmailNotVerified, ask(403, """{"detail":"email_not_verified"}"""))
        assertEquals(TrialAnswer.None, ask(403, """{"detail":"trial_closed"}"""))
        listOf(0 to "", 401 to "{}", 404 to "{}", 503 to "{}", 200 to "oops").forEach { (code, body) ->
            assertEquals("$code", TrialAnswer.NoAnswer, ask(code, body))
        }
        assertEquals(TrialAnswer.NoAnswer, ask(200, """{"trial_ends_at_ms":42}""", url = ""))
    }

    @Test
    fun `a silent server neither gives nor cuts a trial`() {
        val free = UserEntitlement()
        assertEquals(free, free.withTrial(TrialAnswer.NoAnswer, UserEntitlement(trialEndsAtMs = now, trialOpenEnded = true)))
        val stored = UserEntitlement(trialEndsAtMs = now - day)
        val cached = UserEntitlement(trialEndsAtMs = now - day, trialOpenEnded = true)
        assertTrue(stored.withTrial(TrialAnswer.NoAnswer, cached).isTrialActive(now))
        assertFalse(stored.withTrial(TrialAnswer.NoAnswer, null).isTrialActive(now))
        assertFalse(stored.withTrial(TrialAnswer.Given(now - day, false), cached).isTrialActive(now))
    }

    @Test
    fun `an open ended trial goes on after its date`() {
        val trial = UserEntitlement(trialEndsAtMs = now - day, trialOpenEnded = true)
        assertEquals(PlanTier.PRO, trial.effectiveTier(now))
        assertTrue("continue gratuitement" in TrialTexts.status(trial, now)!!)
        assertFalse(UserEntitlement(trialOpenEnded = true).isTrialActive(now))
    }

    @Test
    fun `a subscriber is reminded in the week before the first charge`() {
        val paid = UserEntitlement(tier = PlanTier.PRO, firstChargeAtMs = now + 6 * day)
        val notice = TrialNotice.next(paid, now, emptySet())!!
        assertTrue(notice.message, "19,99 €" in notice.message && "page Compte" in notice.message)
        assertNull(TrialNotice.next(paid, now, setOf(notice.key)))
        assertNull(TrialNotice.next(paid.copy(firstChargeAtMs = now + 8 * day), now, emptySet()))
        assertNull(TrialNotice.next(paid.copy(firstChargeAtMs = now - 1), now, emptySet()))
        // Cancelled: nothing will be charged.
        val cancelled = paid.copy(subscriptionEndsAtMs = now + 6 * day)
        assertNull(TrialNotice.next(cancelled, now, emptySet()))
        assertTrue("plus rien ne sera débité" in TrialTexts.subscription(cancelled, now)!!)
        assertNull(TrialTexts.subscription(UserEntitlement(tier = PlanTier.PRO), now))
    }

    @Test
    fun `the order says what is charged and when`() {
        assertTrue("Gratuit jusqu'au" in TrialTexts.order("19,99 €", true, now) && "par mois" in TrialTexts.order("19,99 €", true, now))
        assertTrue("aujourd'hui" in TrialTexts.order("19,99 €", true, null))
        assertTrue("une seule fois" in TrialTexts.order("4,99 €", false, null))
    }

    @Test
    fun `days left count the day already started`() {
        fun left(ms: Long) = TrialTexts.daysLeft(UserEntitlement(trialEndsAtMs = now + ms), now)
        assertEquals(listOf(14, 14, 1, 0), listOf(left(14 * day), left(14 * day - 1), left(1), left(-day)))
        val status = TrialTexts.status(UserEntitlement(trialEndsAtMs = now + 3 * day), now)!!
        assertTrue(status, "3 jours" in status && "repasses en Gratuit" in status && "Rien n'est débité" in status)
        assertNull(TrialTexts.status(UserEntitlement(), now))
    }

    @Test
    fun `each notice comes once, and the end is announced a week before`() {
        fun next(entitlement: UserEntitlement, seen: Set<String> = emptySet()) = TrialNotice.next(entitlement, now, seen)
        val fresh = UserEntitlement(trialEndsAtMs = now + 14 * day)
        assertEquals("welcome", next(fresh)?.key)
        assertNull(next(fresh, setOf("welcome")))

        val ending = UserEntitlement(trialEndsAtMs = now + 7 * day)
        val notice = next(ending, setOf("welcome"))!!
        assertTrue(notice.message, notice.key.startsWith("ending_") && "7 jours" in notice.message)
        assertNull(next(ending, setOf("welcome", notice.key)))
        // Nothing stops while Pro is not for sale.
        assertNull(next(ending.copy(trialOpenEnded = true), setOf("welcome")))

        assertTrue(next(UserEntitlement(trialEndsAtMs = now - 1))!!.key.startsWith("ended_"))
        assertTrue(next(UserEntitlement(trialNeedsEmail = true))!!.asksEmailCheck)
        assertNull(next(UserEntitlement()))
        assertNull(next(UserEntitlement(tier = PlanTier.PRO, trialEndsAtMs = now - 1)))
    }
}
